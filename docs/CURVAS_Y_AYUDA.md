# Curvas RGB y ayuda contextual (Alpha 4, entrega 6)

Interfaz provisional: el diseño definitivo queda para la siguiente etapa.

## Curvas RGB

### Modelo (`Curves.kt`)

- `ToneCurve`: puntos (x, y) de 0 a 1, ordenados por x. Entre 2 y 16 puntos, con al menos
  0,02 de separación en x. Fuera del primer y del último punto la curva es plana.
- Interpolación cúbica monótona (Fritsch–Carlson): entre dos puntos la curva nunca sale del
  rango de sus valores, así que no hay sobreoscilaciones (probado con 300 curvas aleatorias).
- `Curves`: curva maestra (RGB) y una por canal. Se aplica primero la maestra y después la del
  canal, combinadas en una tabla por canal.
- Tablas LUT de 256 valores calculadas una vez por render (1.024 evaluaciones); por píxel sólo
  hay tres lecturas de tabla.
- **Bypass**: si las curvas son neutras, `luts()` devuelve null y la etapa no se ejecuta. Las 36
  referencias de alpha 3.9 se regeneraron idénticas byte a byte.

### Motor

En `applyColor`, después de la temperatura y antes de los efectos: el blanco y negro y la sepia
se aplican sobre el resultado de las curvas (el blanco y negro sigue siendo neutro), y la viñeta
al final. Previsualización, miniaturas, Wallpaper Studio y exportación usan el mismo motor.

### Recetas

Sección `curves` del formato v2 (ver `RECETAS.md`), sólo con los canales no neutros. Puntos
desordenados, repetidos, fuera de rango o no numéricos se sanean al leer. Las recetas anteriores
tienen curvas neutras.

Presets y retoque automático conservan la geometría y las curvas actuales.
"Restablecer" en la cabecera del editor devuelve todo a neutro, también las curvas.

### Interfaz (`CurvesPanel.kt`)

Nueva pestaña "Curvas" entre Color y Efectos:

- canales RGB, Rojo, Verde y Azul (un punto junto al nombre indica que el canal está modificado);
- tocar añade un punto sobre la curva; arrastrar lo mueve (arrastrar fuera de un punto crea uno);
  tocar dos veces lo quita;
- histograma del canal de la **entrada de la etapa de curvas**: la imagen con el resto de
  ajustes pero sin curvas, efecto ni viñeta (`Recipe.curvesInput()`), calculado sobre la versión
  reducida. Coincide con el eje horizontal del gráfico y no cambia al mover la curva (antes se
  calculaba sobre la imagen ya editada y se deformaba tras cada ajuste);
- "Restablecer canal" y "Restablecer curvas";
- margen interior de 14 dp en el gráfico: los puntos (0,0) y (1,1) se ven completos y se pueden
  tomar aunque el dedo quede un poco fuera (`curveCoordinates` limita al borde);
- la pestaña no se desplaza (un arrastre vertical mueve la curva, no el panel). La distribución
  se elige según el espacio disponible:
  - **vertical** (selector, gráfico de hasta 360 dp, instrucciones y botones) si el gráfico puede
    medir al menos 200 dp;
  - **lateral** (gráfico a la izquierda; canales en 2 × 2 y botones a la derecha) cuando falta alto,
    como en un teléfono en vertical con la foto arriba (unos 220 dp de panel en la prueba). Aquí no
    se muestran las instrucciones; están también en la ayuda de Curvas;
  - con desplazamiento sólo si el gráfico no alcanzaría 140 dp de ninguna de las dos formas.

Arrastrar es un paso de deshacer al soltar; añadir, quitar y restablecer son pasos puntuales.
Durante el arrastre la previsualización usa la versión reducida, como con los sliders.

## Ayuda contextual

### Estructura (`HelpRegistry.kt`, `HelpUi.kt`)

```kotlin
data class HelpTopic(id, @StringRes title, @StringRes explanation, @StringRes tip, @DrawableRes example?)
```

- 17 temas: brillo, contraste, sombras, temperatura, saturación, curvas, efecto de color, viñeta,
  recetas, retoque automático, histograma, comparar, deshacer y rehacer, recorte, girar y voltear,
  calidad JPEG y encuadre del fondo.
- Textos en `values/strings.xml` (español) y `values-en/strings.xml` (inglés), con el patrón
  `help_<tema>_title`, `_body` y `_tip`. Funciona sin conexión.
- Ejemplo visual opcional: un drawable (`help_curves_example.xml` para las curvas).
- Los identificadores son estables (`HelpRegistryTest` los fija).

### Dónde aparece

- Botón de información junto a cada slider (luz, color, viñeta y calidad JPEG).
- Junto a "Efecto de color", en la cabecera de las pestañas Curvas y Recetas, en el recorte
  (recorte y girar/voltear) y en el encuadre de Wallpaper Studio.
- Índice de ayuda en la barra superior del editor, con todos los temas (también retoque
  automático, histograma, comparar y deshacer, que no tienen botón propio).

### Añadir un tema

1. Añadir los tres textos en español y en inglés (`TranslationsTest` exige las mismas claves).
2. Añadir el `HelpTopic` a `HelpRegistry.topics` con un identificador nuevo; no reutilizar ni
   cambiar identificadores existentes.
3. Mostrar `HelpButton(id)` junto a la herramienta, o `SliderRow(..., helpId = id)`.
4. Añadir el identificador a la lista fija de `HelpRegistryTest`.
