# Recetas de Nuvora: formato v2 y migración

Una receta es el conjunto de ajustes de una foto. La foto original nunca se modifica.
Desde Alpha 4 (entrega 3) las recetas se guardan en un formato versionado.

## Dónde se guardan

| SharedPreferences | Contenido | ¿Se modifica? |
| --- | --- | --- |
| `recipes_v2` | Recetas en formato v2 (JSON), con la URI de la foto como clave. | Sí: es el formato activo. |
| `recipes` | Formato heredado (1.0.0 a 2.0-alpha.3.9). | **Nunca.** Queda como respaldo. |
| `recipes_unreadable` | Copia literal de lo que no se pudo leer (`legacy:<uri>` o `v2:<uri>`). | Sólo se añaden copias. |
| `recipes_backup` | Copia de una receta de una versión futura antes de sobrescribirla. | Sólo se añaden copias. |

Ninguna limpieza borra datos automáticamente: ni recetas heredadas ni recetas de fotos
que ya no aparecen (pueden estar en almacenamiento externo o sin permiso temporal).

## Formato v2

```json
{"v":2,
 "light":{"brightness":5,"contrast":1.04,"shadows":12},
 "color":{"saturation":1.08,"warmth":28},
 "effects":{"effect":1,"vignette":8},
 "geometry":{"turns":1,"flipH":true,"crop":[0.1,0.2,0.9,0.8]},
 "meta":{"origin":"legacy-13","legacy":"5.0|1.04|…"}}
```

- Los valores neutros no se escriben. Una sección o clave ausente es neutra, de modo que una
  herramienta nueva (curvas, HSL, Color Grading) no altera las recetas existentes.
- Al guardar se parte del JSON almacenado: las claves desconocidas (de versiones futuras, o
  metadatos como nombres o favoritos si se añaden) se conservan tal cual.
- Los valores inválidos (no numéricos, infinitos, efecto desconocido, recorte invertido) se
  sustituyen por los neutros al leer, sin tocar lo almacenado hasta el siguiente guardado.
- Una receta que vuelve a ser neutra se guarda como `{"v":2, …}` sin ajustes: así la
  heredada no "reaparece".
- `meta` es de uso interno y no afecta al resultado.
- `curves` (entrega 6): `{"master":[[x,y],…],"r":…,"g":…,"b":…}`, puntos de 0 a 1, sólo los
  canales no neutros. Ver `CURVAS_Y_AYUDA.md`.
- `hsl` (Alpha 5): `{"orange":{"h":-10,"s":25},"blue":{"l":-30}}`, valores de −100 a 100,
  sólo los colores y componentes distintos de 0. Ver `HSL.md`.
- `grading` (Alpha 6): `{"shadows":{"h":205,"s":38,"l":-6},"highlights":{"h":42,"s":30},"blend":60,"balance":-10}`.
  Por rango (`shadows`, `midtones`, `highlights`): tono `h` 0..360, saturación `s` 0..100,
  luminosidad `l` −100..100; `blend` 0..100 (por defecto 50) y `balance` −100..100 (por
  defecto 0). Sólo se escribe lo distinto del valor por defecto; un tono sin saturación se
  guarda (el usuario lo eligió) aunque no cambie la imagen. Al leer, el tono se envuelve a
  0..360 y el resto se recorta a su rango. Las recetas sin `grading` cargan neutras y la
  versión sigue siendo 2. Ver `GRADACION.md`.

Nota: en el código actual las recetas no tienen nombre ni favorito. El formato está preparado
para conservarlos cuando existan.

## Migración

Perezosa: ocurre la primera vez que se lee la receta de una foto. Desde la entrega 4 las
lecturas y escrituras se hacen fuera del hilo principal, en un único hilo que mantiene el orden.

1. Si existe en `recipes_v2` y se puede leer, se usa. No se vuelve a migrar (idempotente).
2. Si no, se lee el texto heredado con las mismas reglas que alpha 3.9 (12 o 13 campos).
3. Si no se puede leer, se copia a `recipes_unreadable` y se usa una receta neutra.
4. Si se puede, se escribe en `recipes_v2` con `meta.origin` (`legacy-12`, `legacy-13`…) y
   `meta.legacy` (el texto original).

## Compatibilidad geométrica: fotos con EXIF 5 y 7

El giro, el espejo y el recorte se definen sobre la imagen que mostraba el editor. Para las
orientaciones EXIF 5 y 7 esa imagen dependía de la versión:

| Versión | Lo que mostraba el editor | Formato |
| --- | --- | --- |
| 1.0.0 a 1.0.2 | Píxeles sin transformar | 12 campos (1.0.0–1.0.1) o 13 (1.0.2) |
| 1.0.3 a 2.0-alpha.3.9 | Imagen girada 180° (error B1) | 13 campos |
| Alpha 4 (entrega 2 en adelante) | Imagen derecha | v2 |

Al migrar, la orientación de la receta se compone con la de la imagen antigua para que
produzca **exactamente** el mismo resultado que cuando se creó. El recorte no cambia.

Se compensa sólo si se cumplen todas estas condiciones:

- la receta es heredada;
- tiene intención geométrica (giro, espejo o recorte). Si sólo tiene color, la foto pasa a
  verse derecha, que es la corrección del error;
- la foto de origen se puede leer ahora y su orientación es 5 o 7.

Si la foto no se puede leer, la receta no se migra todavía: se vuelve a intentar la próxima vez.

Versión de origen: con 12 campos sólo pudo ser 1.0.0 o 1.0.1 (seguro). Con 13 campos pudo
ser 1.0.2 o una posterior; se asume la posterior, que es la instalada. La suposición queda
registrada y es reversible:

```json
"meta":{"exifCompensation":{"orientation":5,"authoring":"1.0.3-2.0-alpha.3.9",
        "assumed":true,"previousTurns":1,"previousFlipH":true}}
```

## Recuperación

### Versión de origen mal identificada (EXIF 5 y 7)

`RecipeStore.reinterpretLegacyOrigin(uri, authoring)` recalcula el giro y el espejo a partir
del texto heredado (`meta.legacy`) como si lo hubiera creado otra versión:

| `authoring` | Interpreta la receta como creada en |
| --- | --- |
| `LegacyGeometry.Authoring.RAW_PREVIEW` | 1.0.0 a 1.0.2 (imagen sin transformar) |
| `LegacyGeometry.Authoring.ROTATED_180` | 1.0.3 a 2.0-alpha.3.9 (imagen girada 180°) |
| `null` | Sin compensación (los valores heredados tal cual) |

- Conserva los ajustes de color y el recorte actuales.
- Si el usuario cambió el giro o el espejo después de migrar, no toca nada y devuelve
  `GEOMETRY_CHANGED`.
- Registra la nueva interpretación en `meta.exifCompensation` (`assumed: false`) y la anterior
  en `meta.reinterpretedFrom`. Es reversible: basta con volver a llamarla con la anterior.
- Devuelve `NOT_APPLICABLE` si la receta no proviene del formato heredado o la foto no es 5 ni 7.

Todavía no hay una opción en la interfaz; se usará desde una futura pantalla de diagnóstico
o soporte. Sus casos están probados en `RecipeReinterpretTest`.

### Otros datos

- Receta heredada original: `recipes` (intacta) y `meta.legacy`.
- Compensación aplicada: `meta.exifCompensation` guarda los valores anteriores.
- Datos ilegibles: `recipes_unreadable`.
- Recetas de versiones futuras sobrescritas: `recipes_backup`.
