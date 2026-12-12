# Arquitectura de Nuvora 2.0 (Alpha 4 a Alpha 6)

Un solo módulo Android (`app`), paquete `com.minipicasa`. Las piezas sin Android se prueban
en la JVM; el resto con Robolectric o en emulador (ver `PRUEBAS.md`).

## Archivos por responsabilidad

| Capa | Archivo | Qué contiene | Android |
| --- | --- | --- | --- |
| Modelo | `Recipe.kt` | `Recipe` y su matriz de color | No¹ |
| | `RecipePresets.kt` | Los 7 presets del editor | No¹ |
| | `Curves.kt` | Curvas RGB: interpolación monótona, LUT, edición de puntos | No |
| | `Hsl.kt` | Mezcla HSL: rangos, tabla por tono, ajuste por píxel (Alpha 5) | No |
| | `Grading.kt` | Gradación de color: pesos por luminancia, tabla de 1024 valores, ajuste por píxel (Alpha 6) | No |
| | `HelpRegistry.kt` | Temas de ayuda contextual | No¹ |
| | `GeometryOps.kt` | `Orientation` (8 orientaciones), botones de giro y espejo | No |
| | `ExportPlanner.kt` | Plan de exportación por regiones y memoria prevista | No |
| | `PreviewResolution.kt` | Resolución de previsualización según pantalla y memoria | Parcial |
| Motor | `ColorEngine.kt` | `applyColor`, `autoRecipe` (motor de color de alpha 3.9) | Sí |
| | `CropGeometry.kt` | `applyGeometry`, `applyRecipe`, matemática del recuadro | Sí |
| | `ExifOrientation.kt` | Lectura y matriz EXIF únicas | Sí |
| | `ImageLoading.kt` | `loadScaledBitmap` y mensajes de error de carga | Sí |
| Recetas | `RecipeCodec.kt` | Formato v2 (JSON) | org.json |
| | `RecipeMigration.kt` | Formato heredado, saneado, compensación EXIF 5/7 | No |
| | `RecipeStore.kt` | Almacén, migración, copias, recuperación | Sí |
| | `RecipeWriter.kt` | Cola de escritura con vaciado síncrono | Sí |
| | `RecipeAutosave.kt` | Cuándo guardar; acceso en segundo plano | Parcial |
| | `RecipeAccess.kt` | Acceso síncrono (pruebas) | Sí |
| Exportación | `ExportRenderer.kt` | Región, orientación y color; errores tipificados | Sí |
| | `Exporter.kt` | JPEG, metadatos y publicación (MediaStore / Android 8 y 9) | Sí |
| | `ExifMetadata.kt` | Metadatos copiados, sin GPS por defecto | Sí |
| Estado | `EditorSession.kt` | Receta, deshacer/rehacer, gestos, guardado | No² |
| Interfaz | `Editor.kt`, `EditorControls.kt` | Pantalla del editor y `SliderRow` | Sí |
| | `CurvesPanel.kt` | Editor de curvas e histograma compartido | Sí |
| | `HslPanel.kt` | Selector Global / Mezcla HSL / Gradación y panel HSL | Sí |
| | `GradingPanel.kt` | Panel de gradación y rueda cromática (Alpha 6) | Sí |
| | `HelpUi.kt` | Botón, ficha e índice de ayuda | Sí |
| | `CropScreen.kt` | Pantalla de recorte | Sí |
| | `PhotoViewer.kt`, `PhotoDetails.kt` | Visor y consultas a MediaStore | Sí |
| | `WallpaperStudio.kt`, `MainActivity.kt`, `Settings.kt`, `Theme.kt` | Resto de pantallas, Graphite y Adaptive | Sí |
| Infraestructura | `Background.kt` | Hilo de recetas y ámbito del proceso | Sí |

¹ Usa `R.string` o `ColorMatrix` de Compose, pero se prueba en la JVM.
² Usa el estado observable de Compose, que funciona en la JVM.

## Hilos

| Trabajo | Dónde | Cancelación |
| --- | --- | --- |
| Composición e interacción | Hilo principal | — |
| Cargar foto, decodificar | `Dispatchers.IO` | Al salir de la pantalla |
| Previsualización, miniaturas, histograma | `Dispatchers.Default` | Cooperativa, fila a fila: un cambio nuevo cancela el anterior |
| Recetas (leer y escribir) | `Background.storage`, un solo hilo | Las escrituras no se cancelan |
| Exportación | `Background.scope` (vive con el proceso) | Cooperativa; nunca deja archivos a medias |
| Consultas a MediaStore del visor | `Dispatchers.IO` | Al cambiar de foto |

## Flujo de una edición

1. El editor crea un `EditorSession` y lanza a la vez dos cargas: la receta (hilo de recetas,
   viendo primero la cola de `RecipeWriter`) y la foto, a la resolución de `PreviewResolution`.
   Hasta tener la receta no se aceptan cambios.
2. Al mover un slider, `EditorSession.adjust` cambia la receta y la previsualización se procesa
   con la versión reducida (720 px). Al soltar, se cierra el paso de deshacer, se vuelve a la
   resolución completa y `RecipeAutosave` encola una escritura.
3. Al cerrar el editor o pasar a segundo plano, `EditorSession.flush` + `RecipeWriter.flushNow`
   escriben lo pendiente en el momento.
4. Exportar lanza `Exporter.start` en el ámbito del proceso: el resultado llega como mensaje
   aunque el editor ya esté cerrado.

## Orden del motor de color

`sombras → matriz (brillo, contraste, saturación) → temperatura → HSL → curvas → efecto → gradación → viñeta`.
HSL, curvas y gradación tienen bypass: si son neutros, la etapa no existe. La gradación va
después del efecto para poder virar fotos en blanco y negro y sumarse al sepia; la viñeta
sigue al final porque sólo oscurece. Ver `HSL.md` y `GRADACION.md`.

## Mapas de bits

- Previsualización: original a la resolución adaptada, versión reducida para gestos y el
  resultado de cada render. No se reciclan a mano (pueden estar en pantalla); los libera el
  recolector.
- Exportación y Wallpaper Studio: se reciclan los intermedios en cuanto dejan de usarse.
- Recorte: la imagen girada se regenera al girar o reflejar.

## Decisiones

- Sin módulos Gradle separados todavía: el paquete único evita cambiar visibilidades y nombres
  que usan las pruebas (por ejemplo, `SaveKt.loadOriginalBitmap`). La separación por archivos y
  capas prepara una futura división en módulos.
- El motor de color no se modifica: las 36 referencias visuales lo protegen.
