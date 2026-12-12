# Riesgos pendientes de Alpha 4 a Alpha 6

Actualizado en Alpha 6 (gradación de color). Cada riesgo indica cómo se cerraría.

## Antes de publicar Alpha 4 (bloqueantes)

| Riesgo | Situación | Cómo se cierra |
| --- | --- | --- |
| Actualización desde alpha 3.9 | No probada con datos reales. El APK de prueba está firmado con la clave de debug y no se instala encima de la Alpha firmada. | APK firmado (con autorización) instalado sobre alpha 3.9 con recetas reales: migración, compensación EXIF y exportación. |
| Android 8 y 9 con el permiso recién concedido | En el emulador de Android 9 el proceso no puede escribir en Pictures tras conceder el permiso con la app abierta. Nuvora lo informa con `STORAGE_UNAVAILABLE`. | Probar en un teléfono real con Android 8 o 9. Si ocurre, decidir entre pedir el permiso al iniciar la app o guardar mediante otra vía. |

## Conocidos, no bloqueantes

| Riesgo | Situación | Siguiente paso |
| --- | --- | --- |
| Exportación sin transformaciones | Pico medido de 321–337 MB para 48 MP sin girar ni recortar (la foto ocupa 183 MB). No se midió alpha 3.9 en ese caso ni se desglosó compresión y publicación. | Medición instrumentada separando decodificación, compresión y publicación, y comparación con alpha 3.9. |
| Presupuesto de memoria | Basado en `ActivityManager.MemoryInfo`, que es una estimación. | Ajustar con mediciones en teléfonos reales. |
| Origen de recetas de 13 campos | Se asume 1.0.3–alpha 3.9. Registrado y reversible (`reinterpretLegacyOrigin`), sin opción en la interfaz. | Pantalla de diagnóstico o soporte, si hace falta. |
| Recetas escritas por compilaciones de prueba de la entrega 2 | Se tratarían como recetas de alpha 3.9. Sólo afecta a teléfonos donde se instalaron esas compilaciones. | Ninguno, salvo que se detecte. |
| Previsualización a mayor resolución | En teléfonos Full HD pasa de 900 a ~1440 px: más nítida, pero cada render final al soltar el slider tarda más (~2,5 veces). Durante el arrastre se usa 720 px. | Medir en el teléfono del usuario; ajustar `PreviewResolution`. |
| Detalles de la foto | Ahora se consultan en segundo plano: al abrir el diálogo puede verse "No disponible" durante un instante. | Aceptable; revisar si se nota. |
| Gestos del editor de curvas | Probados en un teléfono (Oppo, tema Graphite): arrastrar, crear, quitar y restablecer funcionan; extremos visibles, histograma estable y distribución lateral sin desplazamiento confirmados en el teléfono. | Probar en tablet y con el teléfono en horizontal. |
| Barra inferior del editor con 5 pestañas | En teléfonos estrechos o con texto grande, las etiquetas pueden recortarse. | Revisar en el diseño definitivo. |
| Textos de ayuda | Redactados como primera versión; pendientes de revisión de contenido didáctico. | Revisión de ChatGPT y del usuario en la etapa de diseño. |
| Curvas y cuantización | La etapa de curvas redondea cada canal a 0..255 antes de los efectos. Sólo con curvas activas; invisible en la práctica. | Ninguno salvo que se detecte banding. |
| Rama `alpha4/tmp-prueba-negativa` | El entorno de trabajo no puede borrar ramas. | Borrarla manualmente. |
| Acciones de GitHub con Node 20 | Avisos de obsolescencia. | Actualizar versiones de acciones cuando haya alternativas estables. |
| Maven Central (HTTP 429) | Mitigado con reintentos. | Caché compartida entre workflows. |

## Alpha 5: mezcla HSL

| Riesgo | Situación | Siguiente paso |
| --- | --- | --- |
| Interfaz HSL sin probar en un teléfono | Alpha 5.1: colores con área táctil de 48 dp (una fila desde 384 dp, dos filas de cuatro por debajo) y sliders en una línea en teléfonos. Probado sólo en Robolectric (capturas a 360 y 393 dp, letra ampliada, Graphite y Adaptive, tablet). | Prueba manual en el teléfono, en la Redmi Pad SE y en horizontal. |
| Espacio vertical en teléfonos de 360 dp | Con dos filas de colores no siempre se ven los tres sliders a la vez; con letra al 130 % o más se apilan y hay que desplazar. Se prioriza el área táctil y el recorrido del slider. | Revisar en el teléfono; si molesta, dar más alto al panel cuando está abierta la Mezcla HSL. |
| Recorrido de los sliders compactos | En una línea el slider tiene 200–240 dp en vez de ~330–360 dp (≈1 dp por unidad). | Comprobar en el teléfono si el ajuste fino es cómodo; si no, subir el mínimo de 200 dp. |
| Beige medio y piel muy pálida | Comparten croma (40–50): el beige medio casi no se protege para no quitar efecto a las pieles pálidas y a los pasteles. Blancos cálidos y beige claro sí se protegen. | Revisión visual con fotos reales; ajustar `PROTECT_CHROMA` sólo si hace falta. |
| Barra superior del editor con letra grande | Preexistente, fuera de HSL: en 360 dp el título "Estudio" se parte en dos líneas incluso con letra normal, y en 393 dp con letra al 130 % (visible en las capturas de `HslPanelLayoutTest`). | Revisar en el diseño definitivo de la barra superior. |
| Rendimiento en teléfono | Medido en emuladores x86 (ver `HSL.md`): en API 28, con 8 colores, unos +60–65 % en la etapa de color y +57–60 % en la exportación de 48 MP; API 34 muy variable; sin cambio de memoria. Con HSL neutro no hay coste. La protección de Alpha 5.1 no añade un coste medible. | Medir en el teléfono; si el render al soltar el slider se nota lento, procesar filas en paralelo o reducir la previsualización durante el gesto. |
| Rotación de tono no perceptual | La rotación se hace en el plano de crominancia (YCbCr sin escalar), no en un espacio perceptual: ±100 desplaza unos 26–28° en vez de exactamente 30°, y no todos los colores giran lo mismo. | Aceptable; revisar si se ven diferencias entre colores. |
| Pieles | Están sobre todo en el naranja (y algo en rojo y amarillo): ajustes fuertes de esos colores cambian las pieles. Las transiciones son suaves y la luminosidad se mantiene (probado). | Mencionado en la ayuda; revisión visual con fotos reales. |
| Blanco y negro | HSL va antes del efecto: la luminosidad (y también el tono y la saturación) por color cambian el gris resultante. Es intencionado (mezcla de canales). | Ninguno; documentado en la ayuda. |
| Volver a una versión anterior | Alpha 4 conserva la sección `hsl` de una receta al guardarla, pero no la aplica: la foto se vería sin los ajustes HSL. | Ninguno, salvo que se distribuyan ambas versiones a la vez. |
| Textos de ayuda de HSL | Primera versión. | Revisión en la etapa de diseño. |

## Alpha 6: gradación de color

| Riesgo | Situación | Siguiente paso |
| --- | --- | --- |
| Validación física de la gradación incompleta | Primeras pruebas manuales en el OPPO Reno10 5G satisfactorias (respuesta inmediata, selector y rueda correctos y precisos, sin pérdida de rendimiento perceptible, tintes correctos en los tres rangos; observación subjetiva, no medición). Pendiente: Redmi Pad SE, virado de B/N, gradación con HSL y curvas, deshacer/rehacer en el editor completo, persistencia y exportación, Wallpaper Studio, fotos de alta resolución, horizontal y TalkBack. | Completar en la próxima jornada (ver `CIERRE_ALPHA6.md`). |
| Espacio vertical en teléfonos | En 393 dp la rueda entera se ve tras desplazar unos 50 dp (el selector Global / Mezcla HSL / Gradación ocupa ese espacio); en 360 dp y con letra grande hay que desplazar más. Luminosidad, Mezcla y Balance siempre requieren desplazar. La foto no se redujo. | Revisar en el teléfono; si molesta, dar más alto al panel mientras está abierta la Gradación. |
| Precisión de la rueda | Rueda de 120–150 dp en teléfonos (≈0,7 dp por unidad de saturación) y 150–168 dp en tablet. El toque fija el valor bajo el dedo (no hay modo fino). | Los sliders dan el ajuste exacto; si hace falta, añadir arrastre relativo o doble toque para volver al centro. |
| Coste con la gradación activa | En API 28, la etapa de color tarda un 25–35 % más que la receta de Alpha 5.1 con HSL de ocho colores (≈+50 % sobre una receta sin HSL) y la exportación de 48 MP, ≈+27 %; memoria sin cambio. Con la gradación neutra no hay coste. Ver `GRADACION.md`. | Medir en el teléfono; si el render al soltar se nota lento, procesar filas en paralelo (también beneficiaría a HSL). |
| Intensidad máxima | Saturación 100 desplaza 60 niveles de crominancia: intencionadamente fuerte. | Calibrar con fotos reales si resulta excesiva o escasa. |
| Pruebas de interfaz con gestos en Robolectric | Una composición montada después de otra que recibió gestos a veces no llega a quedar inactiva (sólo en Robolectric). Las pruebas del editor completo se abren con una gradación guardada y los gestos se prueban sobre el panel aislado en una sola composición. | Ninguno mientras las pruebas sigan estables; investigar si reaparece. |
| Selector Global / Mezcla HSL / Gradación | Ahora tiene 48 dp de área táctil (antes 42 dp) con el mismo aspecto; el panel de HSL baja 6 dp. Las pruebas de HSL siguen viendo los tres sliders a la vez en 393 dp. | Ninguno. |
| Volver a una versión anterior | Alpha 5.1 conserva la sección `grading` al guardar, pero no la aplica. | Ninguno, salvo que se distribuyan ambas versiones a la vez. |
| Textos de ayuda de gradación | Primera versión (nueve temas, español e inglés). | Revisión en la etapa de diseño. |
