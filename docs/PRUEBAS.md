# Pruebas de Nuvora

Red de seguridad de Alpha 4 (entrega 1). Las pruebas se ejecutan en la JVM con
JUnit 4 y Robolectric con gráficos nativos, sin emulador ni dispositivo.

## Ejecutar

```bash
./gradlew testDebugUnitTest
```

El workflow `Tests` las ejecuta en cada push a `develop/nuvora-2.0` y a las ramas
`alpha4/**`, y en cada pull request hacia `develop/nuvora-2.0`. `Build APK`
también las ejecuta antes de compilar.

## Qué cubren

| Clase | Qué protege |
| --- | --- |
| `RecipeStorageTest` | Formato heredado de recetas: 12 campos (1.0.0–1.0.1) y 13 campos (1.0.2 en adelante). Es lo que la migración de la entrega 3 debe leer sin pérdidas. |
| `CropMathTest` | Recuadro de recorte: proporciones, límites, tamaño mínimo y desplazamiento. |
| `ExifOrientationTest` | Las 8 orientaciones EXIF en la previsualización y en la exportación. |
| `EngineInvariantsTest` | Receta neutra idéntica, giros, espejo, orden giro → espejo → recorte, resolución original, cancelación sin dañar el original. |
| `EngineGoldenTest` | Regresión visual de ajustes, efectos, presets, geometría y retoque automático contra las referencias de alpha 3.9. Se toleran diferencias de ±1 por canal en píxeles aislados, pero falla si cambia más del 0,5 % de los píxeles, aunque sea en 1 nivel. |

## Imágenes de referencia

Están en `app/src/test/resources/golden/alpha-3.9/` y se generaron con el código de
`v2.0-alpha.3.9` (commit `cfd6ece`) a partir de imágenes sintéticas, sin fotos personales.

Un cambio intencionado del render obliga a regenerarlas y revisarlas:

```bash
./gradlew testDebugUnitTest -Pnuvora.updateGoldens=true
# resultado en app/build/golden-out/alpha-3.9/
```

En el CI se regeneran sólo en ramas de trabajo y si el mensaje del commit incluye
`[update-goldens]`; en `develop/nuvora-2.0` siempre se compara. Si una comparación
falla, el resultado obtenido queda en `app/build/golden-diff/` (artefacto `golden-diff`).

## Errores conocidos fijados en las pruebas

- **B1 — EXIF 5 y 7 intercambiadas.** `alpha39_orientaciones5y7_quedanGiradas180_errorConocido`
  fija el comportamiento actual; `orientaciones5y7_correctas` está desactivada hasta la entrega 2.
- **Receta ilegible.** `alpha39_recetaIlegibleSeDescartaEnSilencio` fija que hoy se devuelve
  una receta neutra; la entrega 3 cambiará ese comportamiento.
