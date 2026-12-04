# Riesgos pendientes de Alpha 4

Actualizado en la entrega 6. Cada riesgo indica cómo se cerraría.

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
| Gestos del editor de curvas | Probados en un teléfono (Oppo, tema Graphite): arrastrar, crear, quitar y restablecer funcionan. Corregidos tras esa prueba: extremos recortados e histograma deformado (confirmado en el teléfono). El panel aún se desplazaba porque el alto disponible (~220 dp) quedaba bajo el umbral; ahora usa la distribución lateral. Falta confirmarla en el teléfono y probar en tablet y en horizontal. | Prueba manual en teléfono y tablet. |
| Barra inferior del editor con 5 pestañas | En teléfonos estrechos o con texto grande, las etiquetas pueden recortarse. | Revisar en el diseño definitivo. |
| Textos de ayuda | Redactados como primera versión; pendientes de revisión de contenido didáctico. | Revisión de ChatGPT y del usuario en la etapa de diseño. |
| Curvas y cuantización | La etapa de curvas redondea cada canal a 0..255 antes de los efectos. Sólo con curvas activas; invisible en la práctica. | Ninguno salvo que se detecte banding. |
| Rama `alpha4/tmp-prueba-negativa` | El entorno de trabajo no puede borrar ramas. | Borrarla manualmente. |
| Acciones de GitHub con Node 20 | Avisos de obsolescencia. | Actualizar versiones de acciones cuando haya alternativas estables. |
| Maven Central (HTTP 429) | Mitigado con reintentos. | Caché compartida entre workflows. |
