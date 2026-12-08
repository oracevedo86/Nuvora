# Mezcla de colores HSL (Alpha 5 y 5.1)

Ajuste de tono, saturación y luminosidad por familia de color. Archivos: `Hsl.kt` (modelo y
cálculo), `ColorEngine.kt` (etapa del motor), `HslPanel.kt` (interfaz provisional),
`RecipeCodec.kt` / `RecipeMigration.kt` (recetas).

## Posición en el motor

```
sombras → brillo/contraste/saturación (matriz) → temperatura → HSL → curvas RGB → efecto (sepia, B/N) → viñeta
```

- HSL actúa sobre el color ya corregido por los ajustes globales: lo que el usuario ve al
  elegir "verde" o "naranja".
- Las curvas siguen siendo el último ajuste tonal.
- Sepia y blanco y negro van después: la luminosidad por color decide qué tan claro queda cada
  color en el blanco y negro (mezcla de canales, como en Lightroom).
- El histograma del editor de curvas incluye HSL (es la entrada de la etapa de curvas).

## Algoritmo

Para cada píxel (`HslTable.apply`):

1. **Pertenencia, antes de cualquier ajuste.** Del color que llega a la etapa se calculan una
   sola vez el tono HSV (0..360°) y la croma (máximo − mínimo). Los tres ajustes usan esa misma
   pertenencia: no hay efectos acumulativos (cambiar el tono no hace que el píxel "salte" a otro
   rango y reciba otro ajuste).
2. **Rangos.** Centros: rojo 0°, naranja 30°, amarillo 60°, verde 120°, aguamarina 180°,
   azul 240°, púrpura 270°, magenta 300°. Entre dos centros vecinos el píxel se reparte con
   pesos de coseno `0,5·(1 + cos πt)` que suman 1. El tramo magenta→rojo va de 300° a 360°: el
   cruce de 360° es continuo. Como mucho dos colores influyen en un píxel.
3. **Neutros.** Factor de croma: 0 hasta croma 2 (grises y ruido de JPEG: el píxel no se toca,
   ni por redondeo), transición suave (smoothstep) hasta croma 26, 1 a partir de ahí. Blancos,
   negros y grises quedan intactos con cualquier ajuste.
   **Protección de colores poco saturados (Alpha 5.1).** El giro de tono y el *aumento* de
   saturación usan además un segundo factor, más amplio: 0 hasta croma 2, smoothstep hasta
   croma 48, 1 desde ahí (`HslTable.protectFactor`, nunca mayor que el factor de croma). La
   reducción de saturación y la luminosidad siguen con el factor de croma (desaturar un beige
   sigue llevándolo a gris). Ver "Protección de colores poco saturados" más abajo.
4. **Ajuste en el plano de crominancia**, alrededor del eje gris, con la luma del motor
   (Y = 0,299 R + 0,587 G + 0,114 B), u = B − Y, v = R − Y:
   - **tono**: rotación de (u, v); ±100 = ±30° (aprobado). Conserva la luma.
   - **saturación**: escala de (u, v) entre 0 (−100: gris) y 2 (+100). Conserva la luma y el tono.
   - **luminosidad**: desplaza Y hacia blanco (+) o negro (−), hasta el 50 % de la distancia.
5. **Gama sin recortes.** Si el resultado sacaría algún canal de 0..255, se reduce la
   crominancia (no se recorta canal a canal, que cambiaría el tono y la luminosidad). La
   reducción usa una rodilla suave a partir del 85 % de la gama, y sólo actúa sobre el aumento
   respecto al color original: un color ya saturado no se apaga y los píxeles sin ajuste no
   cambian.

La mezcla de los ocho colores se precalcula una vez por receta en una tabla de 1024 tonos
(giro, escala, desplazamiento de luminosidad y si el tono tiene ajuste; ~17 KB por receta). Si los
24 valores son 0, `HslMix.table()` devuelve null y la etapa no existe (bypass).

### Protección de colores poco saturados (Alpha 5.1)

Problema en Alpha 5: el factor de croma llega a 1 en croma 26, así que un blanco cálido
(croma 18) recibía el 74 % de un giro de ±30° y se veía rosado o verdoso, y un beige
(croma 45) recibía el ajuste completo.

Efecto con el mismo ajuste en los ocho colores (cambio máximo por canal, 0..255):

| Color (RGB) | Croma | Protección | Tono +100: Alpha 5 → 5.1 | Saturación +100: Alpha 5 → 5.1 |
| --- | --- | --- | --- | --- |
| Gris cálido (200, 195, 188) | 12 | 12 % | 1,7 → 0,5 | 2,9 → 0,9 |
| Blanco cálido (250, 244, 232) | 18 | 28 % | 5,2 → 1,9 | 8,9 → 3,5 |
| Blanco cálido (245, 238, 225) | 20 | 34 % | 6,5 → 2,6 | 11,5 → 4,6 |
| Beige claro (235, 225, 205) | 30 | 50 % | 11,6 → 7,7 | 20,7 → 13,7 |
| Beige (225, 205, 180) | 45 | 99 % | 16,3 → 16,1 | 28,1 → 27,8 |
| Piel muy pálida (250, 225, 210) | 40 | 92 % | 13,0 → 11,9 | 5,4 → 5,4 |
| Piel clara (241, 194, 167) | 74 | 100 % | sin cambios | sin cambios |
| Pastel celeste (200, 230, 255) | 55 | 100 % | sin cambios | sin cambios |

(Valores de un prototipo del mismo cálculo; las pruebas comprueban las cotas, no estos números.)

Límite conocido: el beige medio y la piel muy pálida comparten croma (40–50). Proteger más
el beige quitaría efecto a las pieles pálidas y a los pasteles, así que el umbral se dejó en
48 (aprobado). Desaturar, aclarar u oscurecer esos colores funciona como antes.

### Propiedades comprobadas (`HslTest`, `HslEngineTest`, `HslLowSaturationTest`)

| Propiedad | Cómo se prueba |
| --- | --- |
| Pesos suman 1, máximo dos colores | Barrido de 0 a 360° cada 0,1° |
| Continuidad, incluido 360° | Barrido cada 0,25° con ajustes extremos (salto < 4 niveles) y prueba de que un paso 16 veces menor da un salto ~16 veces menor |
| Rojo↔magenta | Pesos en 359,999° = pesos en 0°; 330° reparte 50/50 |
| Pieles | Tonos 10–45°, saturación 0,2–0,5: tono resultante monótono, desplazamiento moderado, luma igual |
| Grises intactos | Rampa de 0 a 255 y casi grises (croma ≤ 2) con todos los ajustes a ±100; en el motor, rampa idéntica con y sin HSL |
| Tono y saturación sin cambios de luminosidad | 20.000 colores aleatorios con ajustes aleatorios: luma igual (±0,01) |
| Sin recortes | Saturación +100 en todo: canales dentro de 0..255, luma y tono conservados |
| Bypass | HSL neutro idéntico bit a bit en todas las recetas de referencia |
| Posición | Composición manual temperatura → HSL → curvas igual al motor |
| Exportación y Wallpaper Studio | Idénticas a la previsualización |
| Poco saturados (5.1) | Blancos cálidos y grises tintados con ±100: giro ≤ 30° × protección, croma ≤ (1 + protección) × original, cambio < la mitad que en Alpha 5 |
| Pieles y pasteles (5.1) | Croma ≥ 48: igual que el giro y la escala completos de Alpha 5 (dentro de la gama) |
| Desaturar (5.1) | Igual que en Alpha 5 para cualquier croma; beige con −100 queda gris |
| Rampa de croma (5.1) | De gris a color pleno en pasos de 0,25: salto < 2,5 niveles, y un paso 16 veces menor da un salto mucho menor |

## Recetas v2

Sección `hsl`, sólo con los colores modificados y sólo los componentes distintos de 0:

```json
"hsl": {"orange": {"h": -10, "s": 25}, "blue": {"l": -30}}
```

Identificadores: `red`, `orange`, `yellow`, `green`, `aqua`, `blue`, `purple`, `magenta`.
Valores fuera de −100..100 se limitan; no numéricos o infinitos pasan a 0 (la receta se marca
como saneada). Claves desconocidas dentro de la sección se conservan. Una versión anterior
(Alpha 4) conserva la sección al guardar, pero no la aplica.

Presets y retoque automático conservan el HSL actual (`preservedAdvanced`, `asPresetFor`,
`asAutoEnhanceFor`), también en las miniaturas de los presets. El botón general de
restablecer del editor sí lo pone a 0, como al resto de ajustes.

## Interfaz (provisional)

- Pestaña Color: selector segmentado **Global / Mezcla HSL** (un punto indica HSL activo).
  Global conserva temperatura y saturación.
- Mezcla HSL: ocho círculos de color (un punto debajo indica que ese color está modificado),
  el nombre del color con su ayuda, sliders de tono, saturación y luminosidad (−100..+100;
  doble toque sobre el valor lo vuelve a 0), **Restablecer color** y **Restablecer HSL**.
- Las cinco pestañas se mantienen. La pestaña Color se desplaza (los sliders son horizontales).
- Ayuda en español e inglés: `color.hsl`, `color.hsl.hue`, `color.hsl.saturation`,
  `color.hsl.luminance`.

### Alpha 5.1: accesibilidad y espacio vertical

- **Colores:** cada uno tiene un área táctil de al menos 48 × 48 dp; las celdas se reparten
  el ancho, sin huecos ni solapes, y el círculo se sigue viendo de 36 dp con su punto de
  modificado. La fila aprovecha el relleno lateral del panel (16 dp por lado): si así caben
  ocho celdas de 48 dp (pantallas de 384 dp o más) van en una fila; si no, en dos filas de cuatro.
- **Teléfonos** (`compact`, cuando el editor no está en modo ancho): cada slider va en una
  línea de 48 dp (etiqueta, slider, valor) si al slider le quedan al menos 200 dp de recorrido;
  el ancho de las etiquetas se mide con el idioma y el tamaño de letra del sistema. El nombre
  del color pasa debajo de los sliders y su ayuda reúne la de los tres sliders. Si no hay
  200 dp (pantalla estrecha o letra grande) se apilan como en tablet.
- **Tablets** (modo ancho): sin cambios respecto de Alpha 5, salvo el área táctil de los colores.

Resultado en `HslPanelLayoutTest` (Robolectric, ventana sin barras del sistema, así que en un
teléfono real hay algo menos de alto):

| Caso | Sliders | Colores | Tono, saturación y luminosidad a la vez |
| --- | --- | --- | --- |
| 393 × 873 dp, Graphite y Adaptive | una línea | una fila | sí |
| 393 dp, letra 130 % | una línea | una fila | sí |
| 360 × 800 dp, Graphite y Adaptive | una línea | dos filas | no: tono y parte de saturación; luminosidad al desplazar |
| 360 dp, letra 130 % | apilados | dos filas | no (se desplaza) |
| 360 dp, letra 200 % | apilados | dos filas | no (se desplaza) |
| Tablet 1280 × 800 dp | apilados (como Alpha 5) | una fila | sí |

## Rendimiento

Medido en los emuladores x86 del CI (`HslPerformanceInstrumentedTest`, Logcat `NuvoraPerf`)
con una imagen sintética parecida a una foto y una receta base con contraste, temperatura y
sombras. "1 color": naranja; "8 colores": todos con tono, saturación y luminosidad. Cada
porcentaje es el aumento de la etapa de color respecto de HSL neutro **en la misma
ejecución** (los tiempos absolutos cambian mucho de una ejecución a otra).

### Informe de validación final de Alpha 5 (commit `6c89db3`)

Rangos entregados en el informe final de Alpha 5, sobre varias ejecuciones; no se conservan
los datos individuales.

| Caso | API 28 | API 34 (alta variabilidad) |
| --- | --- | --- |
| Previsualización 1280 px | +53 a +64 % (~20–30 ms más) | +29 a +57 % |
| Borrador 720 px | +56 a +66 % (~10 ms más) | +8 a +37 % |
| 12 MP | +55 a +66 % | +19 a +67 % |
| Exportación 48 MP | +48 a +50 % (~1,1–1,5 s más) | −4 a +94 % |
| Pico de memoria 48 MP | 336 MB, sin cambio | 321 MB, sin cambio |

### Alpha 5.1 frente a Alpha 5 (8 colores)

Fiable: **API 28**, con poca dispersión. Una ejecución de `6c89db3` (run 48145382146) y tres
con la protección nueva (runs 48147675818, 48149421766, 48151073076, 48152830327):

| Caso (API 28) | Alpha 5 (`6c89db3`) | Alpha 5.1 (4 ejecuciones) |
| --- | --- | --- |
| Borrador 720 px | +66 % | +80 %, +70 %, +59 %, +60 % |
| Previsualización 1280 px | +65 % | +64 %, +60 %, +61 %, +58 % |
| 12 MP | +66 % | +64 %, +65 %, +62 %, +56 % |
| Exportación 48 MP | +60 % | +57 %, +60 %, +58 %, +48 % |
| Pico de memoria 48 MP | 336,6 MB | 336,1–336,2 MB |

Con "1 color" (naranja), API 28: Alpha 5 +38/+39/+39 % (720 px / 1280 px / 12 MP) y
Alpha 5.1 entre +30 y +46 %.

Alta variabilidad: **API 34**. En las mismas ejecuciones dio, por ejemplo, 1280 px con HSL
neutro de 389 ms (y por eso −62 % con un color), 12 MP entre +6 % y +171 % y exportación
48 MP entre −16 % y +58 %. No sirve para comparar versiones; el pico de memoria (320,7 MB) sí
es estable.

Estimaciones: el borrador de 720 px dura 15–35 ms, así que 1–2 ms de ruido mueven el
porcentaje varios puntos; el +80 % de una ejecución está dentro de ese ruido.

Conclusiones:
- **HSL neutro no cuesta nada**: la etapa no existe (bypass), igual que en Alpha 5.
- **La protección nueva no añade un coste medible**: en API 28 los cuatro casos quedan dentro
  de la dispersión entre ejecuciones. Por píxel son unas pocas multiplicaciones más.
- **Memoria**: sin cambios por imagen; la tabla por receta pasa de ~13 a ~17 KB.
- Son emuladores x86: en un teléfono los tiempos absolutos serán otros. Queda pendiente
  medir en el teléfono y en la tablet (`RIESGOS.md`).
