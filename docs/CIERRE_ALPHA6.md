# Cierre de Alpha 6 (gradación de color)

Fecha: 12 de diciembre de 2026. Rama `alpha6/color-grading`.

- **Código validado:** commit `9b3fe03` (15 commits sobre `98d1806`, Alpha 5.1).
- **Este documento:** commit documental posterior; no cambia código ni pruebas.

## Integridad

- Local y remoto coinciden en `9b3fe03`; sin cambios pendientes.
- 34 archivos tocados, todos dentro del alcance: motor y modelo de gradación, recetas, panel
  y textos, pruebas JVM e instrumentadas, 6 referencias nuevas, documentación y una línea de
  `tests.yml` (ramas `alpha6/**` e impresión de referencias). Sin cambios en Nuvora Desktop,
  `release.yml`, `build.gradle.kts`, firma, `versionCode` ni manifiesto.
- Nota: `GradingPerformanceInstrumentedTest` entró en el commit `44b00cb`, cuyo mensaje
  describe otro cambio.

## Evidencia del CI sobre `9b3fe03`

Tests: run 48933241490. Build APK: run 48933262354.

| Comprobación | Resultado | Evidencia |
| --- | --- | --- |
| Pruebas JVM | 269 aprobadas, 0 fallos, 0 omitidas | Resumen de `unit-tests` |
| Instrumentadas API 28 | 11 de 11, 0 fallos, 0 omitidas | `connectedDebugAndroidTest` |
| Instrumentadas API 34 | 11 de 11, 0 fallos, 0 omitidas | `connectedDebugAndroidTest` |
| Compilación de cada commit | Correcta | `commits-compile` |
| APK debug | Compilado; artefacto `Nuvora-debug` de 16 855 393 bytes (≈16,1 MiB, zip con el APK; el tamaño exacto del APK no figura en el registro); disponible hasta el 12-03-2027 | Build APK |
| Referencias | 52 en total: 51 imágenes y `retoque_automatico.txt` | Carpeta `golden/alpha-3.9` |
| 46 referencias anteriores | Sin modificar en el repositorio y dentro de la tolerancia (comparación en los runs 48932314051, 48932366022 y 48933241490) | `EngineGoldenTest`, `CurvesEngineTest`, `HslEngineTest` |
| `hsl_cielo` | Difiere en bytes de la versionada desde Alpha 5.1: la protección de colores poco saturados cambia 14 de 9600 píxeles en 1 nivel, dentro de la tolerancia, y en 5.1 se decidió no regenerarla | `PRUEBAS.md` |
| Bypass con gradación neutra | Resultado idéntico bit a bit (presets y recetas HSL con tono sin saturación, Mezcla y Balance) | `GradingEngineTest.gradacionNeutra_identicaBitABit` |
| Recetas anteriores | Cargan neutras sin marcarse como saneadas; formato v2; claves desconocidas conservadas | `GradingRecipeTest`, `RecipeCodecTest` |
| Previsualización, exportación y Wallpaper Studio | Idénticas bit a bit en las 6 recetas de referencia | `GradingEngineTest.exportacionYWallpaperIgualAPrevisualizacion` |
| Historial | Un paso por gesto; deshacer y rehacer correctos | `GradingRecipeTest` (`EditorSession`), `GradingWheelTest` |
| Persistencia | Almacén conserva la gradación junto con el resto de la receta | `GradingRecipeTest.almacenConservaGradacionConElResto` |

**Demostrado sólo en parte:**
- Deshacer/rehacer y persistencia están probados a nivel de sesión y almacén, no con gestos
  dentro del editor completo (limitación de Robolectric; ver `RIESGOS.md`).
- La interfaz está verificada en Robolectric, no en la tablet.
- El rendimiento es de emuladores x86.

## Rendimiento (emuladores del CI)

- **API 28, consistente (tres ejecuciones):** la gradación activa añade, sobre la receta de
  Alpha 5.1 con HSL de ocho colores:

  | Tamaño | Costo extra |
  | --- | --- |
  | 720 px | +25 a +44 % |
  | 1280 px | +27 a +41 % (≈24–29 ms) |
  | 12 MP | +28 a +38 % |
  | Exportación 48 MP | +24 a +37 % (≈1 s) |

- **API 34:** alta variabilidad (por ejemplo, de −37 a +91 % en 12 MP); no sirve para comparar.
- **Memoria:** pico de exportación de 48 MP sin cambio (336 MB en API 28; 320,7 MB en API 34).
- **Gradación neutra:** sin procesamiento adicional; la etapa no existe (bypass comprobado bit
  a bit).
- **Pruebas físicas (OPPO Reno10 5G):** Orlando no percibió pérdida de rendimiento respecto a
  Alpha 5.1. Es una observación subjetiva, no una medición.

Detalle: `GRADACION.md`.

## Pruebas físicas

| Prueba | Estado |
| --- | --- |
| Gradación en el OPPO Reno10 5G: respuesta, selector, precisión de la rueda, tintes por rango, rendimiento percibido | Satisfactoria (manual) |
| Redmi Pad SE | Pendiente |
| Virado de fotos en blanco y negro | Pendiente |
| Gradación con HSL y curvas RGB | Pendiente |
| Deshacer y rehacer en el editor completo | Pendiente |
| Persistencia y exportación | Pendiente |
| Wallpaper Studio | Pendiente |
| Fotos de alta resolución | Pendiente |

## Riesgos y bloqueantes

- **Bloqueantes de publicación (siguen abiertos):**
  - Actualización desde alpha 3.9 con un APK firmado.
  - Exportación en Android 8 y 9 en un dispositivo físico.
- **Otros riesgos:**
  - Visibilidad parcial de la rueda y de algunos controles en teléfonos, que obliga a desplazar.
  - Pruebas de gestos dentro del editor completo limitadas en Robolectric.
  - Variabilidad de rendimiento en API 34.

Ver `RIESGOS.md`.

## Próxima jornada

1. Completar las pruebas físicas pendientes. Empezar por la Redmi Pad SE y el flujo completo
   en el teléfono: virado de B/N, gradación con HSL y curvas, deshacer/rehacer, salir y volver,
   exportar, Wallpaper Studio y una foto de alta resolución.
2. Si aparece algún problema, corregirlo en `alpha6/color-grading` antes de seguir.
3. Después, la segunda entrega de Alpha 6: recetas fotográficas nuevas.
