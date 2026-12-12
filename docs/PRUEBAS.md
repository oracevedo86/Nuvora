# Pruebas de Nuvora

Red de seguridad de Alpha 4 (entrega 1). Las pruebas se ejecutan en la JVM con
JUnit 4 y Robolectric con gráficos nativos, sin emulador ni dispositivo.

## Ejecutar

```bash
./gradlew testDebugUnitTest
```

El workflow `Tests` las ejecuta en cada push a `develop/nuvora-2.0` y a las ramas
`alpha4/**` y `alpha5/**`, y en cada pull request hacia `develop/nuvora-2.0`. `Build APK`
también las ejecuta antes de compilar.

Trabajos del workflow `Tests`:

| Trabajo | Qué hace |
| --- | --- |
| `unit-tests` | Pruebas JVM y Robolectric. |
| `instrumented` | Pruebas en emulador, Android 9 (API 28) y Android 14 (API 34). |
| `commits-compile` | Compila por separado cada commit nuevo del push (app, pruebas JVM e instrumentadas). |

## Qué cubren

| Clase | Qué protege |
| --- | --- |
| `RecipeStorageTest` | Formato heredado de recetas: 12 campos (1.0.0–1.0.1) y 13 campos (1.0.2 en adelante), leído sin pérdidas a través de las funciones que usa la app. |
| `RecipeCodecTest` | Formato v2: ida y vuelta exacta, neutros omitidos, claves desconocidas conservadas, versiones futuras, JSON corrupto y valores inválidos. |
| `RecipeMigrationTest` | Lectura del formato heredado, saneado, álgebra de orientaciones y compensación EXIF 5/7. Sin Android. |
| `RecipeStoreTest` | Migración idempotente y no destructiva, ejecuciones repetidas, recetas corruptas, versiones futuras, fotos no identificables y compensación registrada. |
| `ExportPlannerTest` | Exportación por regiones: recortar en los píxeles guardados y orientar después da exactamente lo mismo que alpha 3.9 (1.800 combinaciones). Sin Android. |
| `ExportRendererTest` | Renderizado de exportación contra el motor real, idéntico a alpha 3.9 con color y viñeta; sólo se decodifica la zona recortada; presupuesto de memoria y cancelación. |
| `ExporterTest` | Exportación completa (ruta de Android 8 y 9): resolución, calidad JPEG, metadatos sin GPS, foto original intacta, cancelación sin restos, errores tipificados y nombres repetidos. |
| `EditorSessionTest` | Estado del editor: un arrastre es un paso de deshacer, límite de 50 pasos, nada antes de cargar, guardado al terminar y al salir. |
| `RecipeWriterTest` | Cola de escritura: vaciado síncrono, lo pendiente visible antes de escribirse, sin mezclas entre fotos, la última escritura gana con concurrencia. |
| `PreviewResolutionTest` | Resolución de previsualización según pantalla y memoria. Sin Android. |
| `RecipePresetsTest` | Los presets del editor son exactamente los de alpha 3.9 (los de las referencias). |
| `CurvesTest` | Curvas: pasa por los puntos, sin sobreoscilaciones (300 curvas aleatorias), monotonía, tablas LUT, composición maestra + canal, saneado y edición de puntos. Sin Android. |
| `CurvesEngineTest` | Curvas en el motor: cada canal es su tabla, bypass exacto, blanco y negro neutro, exportación igual a previsualización y 5 referencias visuales. |
| `RecipeCodecCurvesTest` | Curvas en el formato v2: ida y vuelta, neutras omitidas, recetas antiguas, saneado. |
| `CurvesPanelGeometryTest` | Panel de curvas: margen interior (extremos al alcance del dedo) y receta del histograma independiente de las curvas. Sin Android. |
| `HslTest` | Mezcla HSL: pesos que suman 1, continuidad (también al cruzar 360°), grises intactos, luma conservada con tono y saturación, gama sin recortes, pieles, bypass. Sin Android. |
| `HslEngineTest` | HSL en el motor: neutro idéntico bit a bit, grises intactos, posición (temperatura → HSL → curvas), blanco y negro, exportación y Wallpaper Studio iguales a la previsualización, 5 referencias visuales. |
| `HslLowSaturationTest` | Alpha 5.1: protección de colores poco saturados. Blancos cálidos y grises tintados giran y se saturan como mucho la parte protegida (menos de la mitad que en Alpha 5); beige cambia menos que sin protección; pieles claras y pasteles (croma ≥ 48) igual que en Alpha 5; desaturar sin cambios; rampa de croma continua; bypass y grises intactos. Sin Android. |
| `HslPanelLayoutTest` | Alpha 5.1: editor completo en Robolectric a 360 y 393 dp (letra 100, 130 y 200 %), Graphite y Adaptive, y tablet 1280 × 800 dp. Colores con área táctil ≥ 48 × 48 dp y sin solapes, toques en los bordes, dos filas de cuatro en 360 dp, sliders apilados con letra al 200 % y en tablet. Guarda capturas y un resumen (`build/ui-screens`, artefacto `ui-screens`; copia reducida en el registro). |
| `GradingTest` | Alpha 6: pesos que suman 1 y continuos, Mezcla ensancha sin mover los cortes, Balance los mueve sin cambiar el ancho, bypass, saneado, tono circular (0 ≡ 360), tinte de grises en la dirección del tono, ajustes moderados sin dominantes, rangos independientes y aditivos, luminosidad por rango, rampa sin bandas, negros y blancos puros, extremos dentro de la gama con luminancia y tono conservados, pieles, determinismo. Sin Android. |
| `GradingEngineTest` | Gradación en el motor: neutra idéntica bit a bit (presets y referencias HSL), modelo exacto por píxel, posición (tras curvas, HSL y efectos; antes de la viñeta), B/N virado con su luminancia, exportación y Wallpaper Studio iguales a la previsualización, 6 referencias visuales. |
| `GradingRecipeTest` | Gradación en recetas v2: ida y vuelta, por defecto no se escribe, recetas anteriores neutras, claves desconocidas dentro de `grading`, volver a neutro, saneado, texto de la receta, presets y retoque automático, deshacer/rehacer (un paso por gesto), almacén con el resto de ajustes. |
| `GradingPanelLayoutTest` | Editor completo abierto con una gradación guardada, a 360 y 393 dp (letra 100, 130 y 200 %), Graphite y Adaptive, y tablet 1280 × 800 dp: selector de rangos de 48 dp sin solapes, indicadores, una rueda en teléfono y tres en triángulo en tablet, controles alcanzables desplazando. Capturas con prefijo `gradacion-`. |
| `GradingWheelTest` | Rueda y panel en una sola composición: toque (ángulo = tono, distancia = saturación), arrastre (un solo paso, saturación máxima fuera del círculo), TalkBack (estado y acciones ±5 con vuelta en 0°/360°), el arrastre sobre la rueda no desplaza el panel, tablet con tres ruedas. |
| `HslRecipeTest` | HSL en recetas v2: ida y vuelta, neutro omitido, claves desconocidas, saneado, presets y retoque automático, deshacer/rehacer, almacén. |
| `RecipeAdvancedPreservationTest` | Presets y retoque automático conservan geometría y curvas; curvas en deshacer/rehacer. |
| `HelpRegistryTest` | Ayuda: identificadores estables, textos en español e inglés, ejemplos visuales. |
| `TranslationsTest` | Español e inglés tienen exactamente las mismas claves de texto. |
| `RecipeAutosaveTest` | Guardado del editor: una escritura por gesto, nada antes de cargar, nada se pierde al salir. |
| `RecipeReinterpretTest` | Recuperación de recetas con la versión de origen mal identificada. |
| `LegacyRecipeCompatPixelTest` | Una receta heredada de una foto EXIF 5 o 7, migrada, produce exactamente el mismo resultado que en la versión que la creó. |
| `CropMathTest` | Recuadro de recorte: proporciones, límites, tamaño mínimo y desplazamiento. |
| `GeometryOpsTest` | Botones de giro y espejo en las 8 combinaciones: la imagen visible gira o se refleja como se espera y el recorte sigue sobre la misma zona de la foto. Orientaciones EXIF con transformaciones escritas a mano. Sin Android. |
| `GeometryPixelTest` | Lo mismo contra el motor real: tras cada botón, la exportación es exactamente la anterior girada o reflejada. |
| `ExifOrientationTest` | Las 8 orientaciones EXIF en el visor (convención de Coil), el editor, el recorte, Wallpaper Studio y la exportación. |
| `EngineInvariantsTest` | Receta neutra idéntica, giros, espejo, orden giro → espejo → recorte, resolución original, cancelación sin dañar el original. |
| `EngineGoldenTest` | Regresión visual de ajustes, efectos, presets, geometría y retoque automático contra las referencias de alpha 3.9. Se toleran diferencias de ±1 por canal en píxeles aislados, pero falla si cambia más del 0,5 % de los píxeles, aunque sea en 1 nivel. |

## Pruebas instrumentadas (emulador)

`app/src/androidTest/` se ejecuta en el CI (trabajo `instrumented`) en emuladores Android 9
(API 28) y Android 14 (API 34):

```bash
./gradlew connectedDebugAndroidTest   # con un emulador o dispositivo conectado
```

Exportan fotos sintéticas de hasta 48 MP, comprueban MediaStore o Pictures/Nuvora, los
metadatos, la cancelación y miden el pico del montón nativo (Logcat: `NuvoraMemory`).
Resultados: `docs/EXPORTACION.md`.

`GradingPerformanceInstrumentedTest` (Alpha 6) compara, en la misma ejecución, la etapa de
color de Alpha 5.1 (receta base y receta con HSL de ocho colores) con la misma receta más una
gradación de tres rangos (720 px, 1280 px, 12 MP) y una exportación de 48 MP (Logcat:
`NuvoraPerf`, líneas "gradación"). Resultados: `docs/GRADACION.md`.

`HslPerformanceInstrumentedTest` (Alpha 5) mide el tiempo de la etapa de color con HSL neutro,
un color y ocho (720 px, 1280 px, 12 MP) y una exportación de 48 MP con HSL activo y neutro
(Logcat: `NuvoraPerf`). Resultados: `docs/HSL.md`.

## Cambios intencionados en pruebas existentes

### Alpha 6 (gradación de color)

Las 228 pruebas JVM de Alpha 5.1 se conservan; se añaden 41 (269 en total).

| Prueba | Cambio | Motivo |
| --- | --- | --- |
| `RecipeCodecTest.conservaClavesDesconocidasYMetadatos` | La clave desconocida de ejemplo pasa de `grading` a `texture`. | `grading` es ahora una sección conocida; la prueba sigue comprobando que se conservan las claves desconocidas. |
| `HelpRegistryTest.identificadoresEstablesYUnicos` | Se añaden los 9 temas de gradación. | Temas nuevos; los anteriores conservan su identificador. |

### Alpha 5.1 (refinamiento de HSL)

Ninguna prueba anterior cambia. Las 212 pruebas JVM de Alpha 5 se conservan; se añaden 16
(`HslLowSaturationTest`, `HslPanelLayoutTest`). Tres referencias HSL se regeneraron (ver
"Imágenes de referencia").

### Alpha 5 (HSL)

| Prueba | Cambio | Motivo |
| --- | --- | --- |
| `RecipeCodecTest.versionFuturaSeLeeYSeConservaLoDesconocido`, `RecipeStoreTest.versionFuturaSeRespaldaAntesDeSobrescribir` | La sección futura de ejemplo pasa de `hsl` a `texture`. | `hsl` es ahora una sección conocida (se lee y se aplica); la regla probada no cambia. |
| `HelpRegistryTest.identificadoresEstablesYUnicos` | Se añaden los 4 temas de HSL a la lista. | Temas nuevos; los anteriores conservan su identificador. |

### Entrega 6

| Prueba | Cambio | Motivo |
| --- | --- | --- |
| `RecipeCodecTest.conservaClavesDesconocidasYMetadatos` | La clave desconocida de ejemplo pasa de `curves` a `grading`. | `curves` es ahora una clave conocida; la prueba sigue comprobando que se conservan las claves desconocidas. |

## Imágenes de referencia

Están en `app/src/test/resources/golden/alpha-3.9/` y se generaron con el código de
`v2.0-alpha.3.9` (commit `cfd6ece`) a partir de imágenes sintéticas, sin fotos personales.
Las 5 de curvas (`curvas_*.png`, entrega 6) se generaron con el código de la entrega 6; al
hacerlo, las 36 anteriores salieron idénticas byte a byte. Las 5 de HSL (`hsl_*.png`, Alpha 5)
se generaron con el código de Alpha 5; las 41 anteriores salieron idénticas byte a byte.

**Alpha 6.** Seis referencias nuevas de gradación, generadas con el código de Alpha 6
(commit con `[update-goldens]`): `grad_sombras_frias`, `grad_luces_calidas`,
`grad_combinada`, `grad_monocromo` (B/N virado), `grad_con_hsl_y_curvas` y `grad_retrato`
(sobre `TestImages.portrait`, un retrato sintético). Las 46 anteriores no cambian: con la
gradación neutra la etapa no existe. Al regenerarlas salieron idénticas byte a byte, salvo
`hsl_cielo`, que ya difería en Alpha 5.1 (14 píxeles, 1 nivel, dentro de la tolerancia) y no
se tocó.

**Alpha 5.1.** La protección de colores poco saturados cambia, por poco, tres referencias HSL
que contienen tonos casi neutros con giro de tono o aumento de saturación. Se regeneraron
(commit con `[update-goldens]`) y se versionaron sólo esas tres:

| Referencia | Píxeles cambiados | Diferencia máxima | Motivo |
| --- | --- | --- | --- |
| `hsl_pieles` | 103 de 9600 | 1 nivel | Fondo y transiciones casi neutros reciben menos giro. |
| `hsl_verdes_otono` | 38 de 9600 | 2 niveles | Zonas grisáceas cerca de los verdes y naranjas. |
| `hsl_con_curvas_y_geometria` | 20 de 7200 | 3 niveles | Píxeles poco saturados; las curvas amplifican la diferencia. |

`hsl_cielo` (14 píxeles, 1 nivel) y `hsl_blanco_negro` siguen dentro de la tolerancia y no
se tocaron. Las 41 referencias anteriores a HSL salieron idénticas byte a byte.

Un cambio intencionado del render obliga a regenerarlas y revisarlas:

```bash
./gradlew testDebugUnitTest -Pnuvora.updateGoldens=true
# resultado en app/build/golden-out/alpha-3.9/
```

En el CI se regeneran sólo en ramas de trabajo y si el mensaje del commit incluye
`[update-goldens]`; en `develop/nuvora-2.0` siempre se compara. Si una comparación
falla, el resultado obtenido queda en `app/build/golden-diff/` (artefacto `golden-diff`).

## Errores corregidos y evidencia del comportamiento anterior

Corregidos en la entrega 2 (`GeometryOps.kt` y `ExifOrientation.kt`). Las pruebas
`alpha39_*` de `GeometryOpsTest` reproducen el comportamiento de alpha 3.9 para que
quede constancia de qué cambió y por qué.

| Error | Alpha 3.9 | Ahora | Prueba de evidencia |
| --- | --- | --- | --- |
| B1. EXIF 5 y 7 | Se aplicaba el espejo antes del giro y la foto quedaba girada 180° en editor, recorte, Wallpaper Studio y exportación (el visor, con Coil, sí la mostraba bien). | Giro y después espejo, en una sola función para todas las pantallas. | `alpha39_exif5y7_quedabanGiradas180` |
| B2. Girar con espejo | Se sumaba siempre un giro, y con el espejo activo la imagen giraba al revés y el recorte quedaba sobre otra zona. | Con espejo activo se resta un giro (espejo·giro·espejo = giro⁻¹). | `alpha39_conEspejoGirarALaDerechaGirabaAlaIzquierda` |
| B3. Espejo y recorte | El recuadro no se reflejaba y pasaba a recortar la zona simétrica. | El recuadro se refleja con la imagen. | `alpha39_espejoNoReflejabaElRecorte` |

Ninguna imagen de referencia cambió: las correcciones afectan a la lectura EXIF y a los
botones de la pantalla de recorte, no a `applyGeometry` ni al motor de color.

## Pruebas que cambiaron de forma intencionada en la entrega 3

Las recetas ya no se guardan en el formato heredado (ver `docs/RECETAS.md`).

| Prueba anterior | Ahora | Motivo |
| --- | --- | --- |
| `RecipeStorageTest.textoGuardadoEnAlpha39` | `formatoAlpha39SeLeeSinPerdidas` | Ya no se escribe ese texto. La prueba usa el texto exacto que escribía alpha 3.9, comprueba que se lee igual y que guardar no lo modifica. |
| `RecipeStorageTest.alpha39_recetaIlegibleSeDescartaEnSilencio` | `recetaIlegibleSeConservaParaRecuperarla` | Antes se perdía en silencio; ahora se devuelve neutra, pero el texto se conserva en `recipes` y se copia a `recipes_unreadable`. |
| `RecipeStorageTest.elSeparadorDecimalNoDependeDelIdioma` | Mismo nombre | Comprueba el JSON v2 en lugar del texto heredado. |
