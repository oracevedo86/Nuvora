# Mezcla de colores HSL (Alpha 5)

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
(matriz de rotación y escala, desplazamiento de luminosidad y si el tono tiene ajuste). Si los
24 valores son 0, `HslMix.table()` devuelve null y la etapa no existe (bypass).

### Propiedades comprobadas (`HslTest`, `HslEngineTest`)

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

## Rendimiento

Medido en los emuladores de CI (`HslPerformanceInstrumentedTest`, run 47452720282) con una
imagen sintética parecida a una foto (tonos variados, saturación baja-media, grises y pieles)
y una receta base con contraste, temperatura y sombras. Mediana de 7 ejecuciones (3 en 12 MP).
"1 color": naranja; "8 colores": todos con tono, saturación y luminosidad.

**Etapa de color (ms)**

| Tamaño | API | HSL neutro | 1 color | 8 colores |
| --- | --- | --- | --- | --- |
| 720 px (borrador durante el gesto) | 34 | 24 | 51 (+112 %)¹ | 33 (+37 %) |
| | 28 | 15 | 21 (+40 %) | 25 (+66 %) |
| 1280 px (previsualización al soltar) | 34 | 47 | 70 (+48 %) | 74 (+57 %) |
| | 28 | 50 | 68 (+36 %) | 82 (+64 %) |
| 12 MP | 34 | 579 | 714 (+23 %) | 693 (+19 %) |
| | 28 | 490 | 661 (+34 %) | 765 (+56 %) |

¹ Valor atípico del emulador (el de 8 colores, que hace más trabajo, es menor); a 720 px los
tiempos son tan cortos que el ruido pesa mucho.

**Exportación completa de 48 MP**

| API | HSL neutro | 8 colores | Pico de memoria (neutro / 8 colores) |
| --- | --- | --- | --- |
| 34 | 2,20 s | 3,08 s (+40 %) | 320,7 / 320,7 MB |
| 28 | 2,28 s | 3,43 s (+50 %) | 336,3 / 336,1 MB |

Conclusiones:
- **HSL neutro no cuesta nada**: la etapa no existe (bypass). Los tiempos con HSL neutro son los
  del motor de Alpha 4, y las mediciones de memoria de Alpha 4 no cambian (48 MP con giro,
  espejo y recorte: 234/256 MB, −56/57 % frente a alpha 3.9).
- **Con HSL activo**: unos +10–30 ms por render en el editor (borrador y previsualización) y
  +0,9–1,2 s al exportar 48 MP. Dentro de lo estimado en la propuesta (+40–60 % en la etapa).
- **Memoria**: sin cambios (la tabla ocupa ~13 KB por receta; nada por imagen).
- Son emuladores x86: en un teléfono los tiempos absolutos serán otros. La proporción es la
  referencia; queda pendiente medir en el teléfono (`RIESGOS.md`).
