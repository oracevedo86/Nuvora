# Gradación de color (Alpha 6)

Tinte y luminosidad independientes para sombras, tonos medios y altas luces, con Mezcla y
Balance. Inspirada en el Color Grading de Lightroom, con la filosofía de Nuvora: potente para
quien sabe, sencilla para quien aprende.

Código: `Grading.kt` (modelo y motor), `GradingPanel.kt` (interfaz), `ColorEngine.kt`
(posición en la cadena), `RecipeCodec.kt` (recetas).

## Controles

| Control | Rango | Por defecto | Qué hace |
| --- | --- | --- | --- |
| Tono (por rango) | 0–360° | 0 | Color del tinte: 0 rojo, 60 amarillo, 120 verde, 180 cian, 240 azul, 300 magenta |
| Saturación (por rango) | 0–100 | 0 | Intensidad del tinte; sin saturación el tono no tiene efecto |
| Luminosidad (por rango) | −100 a +100 | 0 | Aclara u oscurece sólo ese rango |
| Mezcla | 0–100 | 50 | Ancho de las transiciones entre rangos (no las mueve) |
| Balance | −100 a +100 | 0 | Desplaza los cortes: > 0 más rango para las luces, < 0 para las sombras (no cambia el ancho) |

## Orden en la cadena

`sombras → matriz → temperatura → HSL → curvas → efecto (sepia, B/N) → gradación → viñeta`

- **Después del efecto:** si fuera antes, el B/N borraría el tinte. Así se puede virar una
  foto en blanco y negro (el viraje clásico) y la gradación se suma al sepia.
- **Después de HSL y curvas:** los rangos se calculan sobre el tono final de la foto, como en
  Lightroom; las curvas deciden qué es sombra y qué es luz.
- **Antes de la viñeta:** la viñeta sólo multiplica, conserva el tono.

## Algoritmo

1. **Pesos por luminancia.** Para la luminancia Y (0..1, BT.601 como el resto del motor), los
   pesos de sombras, medios y luces suman siempre 1 y son continuos. Dos transiciones
   smoothstep centradas en `c1 = 0,25 + d` y `c2 = 0,75 + d`, con `d = −0,2 × balance/100`;
   semiancho `w = 0,25 × (0,15 + 0,85 × mezcla/100)`, como máximo 0,25 (con mezcla 100 los
   medios sólo valen 1 en el centro). Con mezcla 0 las transiciones siguen siendo suaves
   (unos 19 niveles), para evitar bandas.
2. **Tinte.** Cada rango suma un desplazamiento en el plano de crominancia (u = B − Y,
   v = R − Y) en la dirección del color puro de su tono (así el tinte coincide con la rueda),
   de módulo `60 × (saturación/100)^1,5`: 25 da 7,5 niveles, 50 unos 21 y 100, 60. Suave al
   principio para que los ajustes moderados no creen dominantes. La luminancia no cambia, así
   que también tiñe grises y fotos en B/N.
3. **Luminosidad.** Y sube hacia 255 o baja hacia 0 en proporción al margen (como en HSL).
4. **Gama.** Si el color se saldría, se comprime su crominancia con la misma rodilla suave de
   HSL: no se recorta ningún canal y la luminancia y el tono del resultado se conservan.
   Negros y blancos puros no toman color (no hay margen); los casi negros y casi blancos, un
   poco; si la luminosidad del rango los saca del extremo, sí se tiñen.
5. **Tabla.** Todo depende sólo de Y: por receta se precalcula una tabla de 1024 intervalos
   (desplazamientos de u, v y luminosidad) y por píxel se interpola entre dos entradas. Sin
   asignaciones por píxel; unas pocas operaciones más la comprobación de gama.
6. **Bypass.** Si los tres rangos tienen saturación 0 y luminosidad 0, no hay tabla y la etapa
   no existe: el resultado es idéntico bit a bit al de Alpha 5.1. Mezcla y Balance solos no
   cambian la imagen.

Previsualización, exportación y Wallpaper Studio usan la misma función, así que el resultado
es el mismo (comprobado bit a bit en las pruebas) y determinista.

## Recetas

Sección `grading` del formato v2 (ver `RECETAS.md`):

```json
"grading":{"shadows":{"h":205,"s":38,"l":-6},"highlights":{"h":42,"s":30},"blend":60,"balance":-10}
```

- Se omite lo que vale lo mismo que por defecto; las recetas anteriores cargan neutras.
- Claves y rangos desconocidos dentro de `grading` se conservan al guardar.
- Al leer: tono envuelto a 0..360, saturación 0..100, luminosidad ±100, mezcla 0..100,
  balance ±100; valores no numéricos o infinitos → valor por defecto (la receta se marca como
  saneada).
- Presets y retoque automático conservan la gradación, como las curvas y HSL.
- La versión sigue siendo 2: no hay migración.

## Interfaz

Pestaña Color → selector **Global · Mezcla HSL · Gradación** (un punto indica gradación
modificada). Las cinco pestañas inferiores no cambian.

**Teléfono** (o panel estrecho):
- Selector **Sombras · Medios · Luces** (nombres completos para TalkBack), 48 dp de alto, con
  un círculo del color del tinte y un punto si el rango está modificado; ayuda de gradación y
  rangos a la derecha.
- Rueda de 120–150 dp con los sliders exactos de Tono (pista con el círculo cromático) y
  Saturación al lado; si no hay sitio (letra muy grande), la rueda va centrada y los sliders
  debajo.
- Luminosidad, Mezcla y Balance debajo, y **Restablecer rango** / **Restablecer gradación**.
  Se alcanzan desplazando el panel; la foto no se reduce.

**Tablet** (modo ancho, panel de 300–420 dp a la derecha):
- Tres ruedas en triángulo: Tonos medios arriba (hasta 168 dp), Sombras y Altas luces debajo
  (hasta 150 dp). Tocar una rueda o su nombre la elige (anillo y nombre resaltados).
- Debajo, los sliders del rango elegido y los comunes.
- Si cada rueda inferior quedara por debajo de 128 dp, se usa la distribución del teléfono.

**Rueda:** el ángulo es el tono (0° a la derecha, sentido antihorario) y la distancia al
centro, la saturación. Tocar o arrastrar fija el valor bajo el dedo; fuera del círculo la
saturación es 100. El gesto no desplaza el panel. Precisión: en una rueda de 150 dp, unos
0,7 dp por unidad de saturación; para ajustes finos están los sliders.

**Accesibilidad:** la rueda se anuncia como "Rueda de color de Sombras" con su estado ("Tono
205 grados, saturación 38") y acciones para subir y bajar tono (5°) y saturación (5). Los
sliders son la alternativa exacta al gesto. Selectores y botones de 48 dp; el selector
Global / Mezcla HSL / Gradación también tiene ahora 48 dp de área táctil, con el mismo aspecto.

**Deshacer:** un arrastre de rueda o slider es un solo paso (se confirma al soltar); cada
acción de TalkBack y cada restablecimiento, otro.

**Ayuda:** nueve temas en español e inglés: gradación, sombras, tonos medios, altas luces,
tono, saturación, luminosidad, mezcla y balance.

## Rendimiento

Ver "Mediciones" (se completa con los resultados del CI).
