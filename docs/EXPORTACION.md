# Exportación en Nuvora

La exportación guarda una copia editada a **resolución original** en `Pictures/Nuvora`.
La foto original sólo se lee.

## Cómo funciona (Alpha 4, entrega 4)

1. **Plan** (`ExportPlanner`, sin Android): la orientación EXIF y el giro y espejo de la receta
   se combinan en una sola transformación. El recorte se traslada a los píxeles guardados, con
   exactamente las mismas reglas de redondeo que alpha 3.9.
2. **Región** (`ExportRenderer`): se decodifica sólo la zona recortada con
   `BitmapRegionDecoder` (JPEG, PNG, WebP; HEIF desde Android 9), directamente sobre un mapa de
   bits propio. Si el formato o el archivo no lo permiten, se decodifica la foto completa.
3. **Orientación**: una sola copia, sin filtrado (los giros de 90° sólo cambian píxeles de sitio).
4. **Color**: el motor de siempre (`applyColor`), sobre esa misma copia.
5. **JPEG** con la calidad elegida, en un archivo temporal privado.
6. **Metadatos** (`ExifMetadata`): fecha, cámara, objetivo y exposición. Sin ubicación GPS por
   defecto. La orientación pasa a 1 y las dimensiones son las reales.
7. **Publicación**: MediaStore con `IS_PENDING` en Android 10+; en Android 8 y 9, archivo en
   `Pictures/Nuvora` (permiso `WRITE_EXTERNAL_STORAGE`, sólo hasta API 28) y escaneo de medios.

El resultado es idéntico píxel a píxel al de alpha 3.9: `ExportPlannerTest` (1.800 combinaciones)
y `ExportRendererTest` (8 orientaciones × 8 geometrías, presets y ajustes).

## Memoria

Los mapas de bits viven en la memoria nativa desde Android 8: `largeHeap` no los limita y
capturar `OutOfMemoryError` no garantiza evitar que el sistema cierre la app.

### Mediciones reales

Emuladores x86_64 del CI (4 GB de RAM), pico del montón nativo por encima del nivel previo
(`Debug.getNativeHeapAllocatedSize`, muestreo cada 1 ms). Foto sintética de 8000 × 6000 (48 MP)
con EXIF 6, receta con giro, espejo, recorte al 80 % × 80 % y color. Salida: 6400 × 4800 en ambos casos.

| Emulador | Alpha 3.9 (foto completa) | Alpha 4 (por regiones) | Reducción |
| --- | --- | --- | --- |
| Android 14 (API 34) | 549,4 MB | 234,4 MB | 57 % |
| Android 9 (API 28) | 576,1 MB | 256,0 MB | 56 % |

"Alpha 3.9" es el camino anterior ejecutado en el mismo emulador (`loadOriginalBitmap` +
`applyRecipe`), sin la compresión JPEG. "Alpha 4" es `ExportRenderer.render`, también sin compresión.

Exportación completa de la misma foto **sin girar ni recortar** (incluye compresión JPEG,
metadatos y publicación): pico de 320,8 MB en API 34 y 336,9 MB en API 28. No hay una
medición de alpha 3.9 para este caso.

Ejecución: [Tests #47221834930](https://github.com/oracevedo86/Nuvora/actions/runs/47221834930).

### Estimaciones (no medidas)

Bytes de mapas de bits en el peor caso: foto con orientación EXIF que requiere giro, receta con
giro y espejo. F = foto completa a 4 bytes por píxel; R = zona recortada.

- Alpha 3.9: unas 3 F (foto decodificada, orientada, girada y reflejada conviven en algún momento).
  Las mediciones (549–576 MB para F = 183 MB) concuerdan.
- Alpha 4: 2 R (región + copia orientada), o 1 R si no hay que orientar.
  Con R = 64 % de F (117 MB), 2 R = 234 MB: concuerda con la medición.

| Foto | F | Alpha 3.9 (≈ 3 F) | Alpha 4 sin recorte (2 F) | Alpha 4 recorte 50 % × 50 % (2 R) |
| --- | --- | --- | --- | --- |
| 12 MP | 46 MB | 137 MB | 92 MB | 23 MB |
| 48 MP | 183 MB | 549 MB | 366 MB | 92 MB |
| 108 MP | 412 MB | 1.236 MB | 824 MB | 206 MB |
| 200 MP | 763 MB | 2.289 MB | 1.526 MB | 381 MB |

A esto se suma la memoria del compresor JPEG y de la propia app, que no está en la tabla.
Una foto sin orientación EXIF, sin giro ni recorte necesita lo mismo que antes (1 F): ahí la
mejora es nula.

### Presupuesto

Antes de decodificar se calcula el pico previsto (`ExportPlanner.peakBytes`) y se compara con
la memoria disponible del sistema (`ActivityManager.MemoryInfo`: disponible menos umbral, al 75 %).
Si no alcanza, la exportación falla con un mensaje claro (`TOO_LARGE`). Nunca se reduce la
resolución en silencio. Es una estimación del sistema, no una garantía.

## Errores

| Error | Cuándo |
| --- | --- |
| `SOURCE_NOT_FOUND` | La foto ya no existe. |
| `PERMISSION_DENIED` | Nuvora perdió el permiso para leerla. |
| `UNSUPPORTED_FORMAT` | El archivo no se reconoce o no se puede decodificar. |
| `TOO_LARGE` | El pico previsto supera la memoria disponible. |
| `OUT_OF_MEMORY` | La memoria se agotó durante el proceso. |
| `WRITE_FAILED` | No se pudo escribir la copia. |
| `STORAGE_PERMISSION_REQUIRED` | Android 8 y 9 sin permiso de almacenamiento. |
| `STORAGE_UNAVAILABLE` | Android 8 y 9: permiso concedido, pero el proceso aún no puede escribir. |

Ante cualquier error o cancelación se borran el archivo temporal y la entrada o el archivo
parcial. Los temporales de más de una hora (por ejemplo, si el sistema cerró la app) se
limpian al empezar la siguiente exportación. La exportación no depende de la pantalla del
editor: cerrarlo no la interrumpe.

## Limitaciones conocidas

- **Android 8 y 9, permiso concedido con la app abierta.** En el emulador de Android 9, tras
  conceder el permiso en tiempo de ejecución, el proceso seguía sin poder escribir en `Pictures`
  (diagnóstico en el CI: permiso concedido, carpeta no creable tras 5 s). Nuvora lo informa con
  `STORAGE_UNAVAILABLE` y pide volver a abrir la app. Falta comprobarlo en un teléfono real.
- Las pruebas instrumentadas instalan la app con los permisos concedidos (`-g`), como si el
  usuario los hubiera concedido en un uso anterior.
- Las mediciones son de emuladores; en teléfonos reales los valores absolutos pueden variar.
