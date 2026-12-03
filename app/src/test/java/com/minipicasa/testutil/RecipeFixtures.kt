// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa.testutil

import com.minipicasa.Recipe

/** Recetas de prueba. Cada nombre es estable porque da nombre a su imagen de referencia. */
object RecipeFixtures {

    /**
     * Copia literal de los presets definidos en Editor.kt (alpha 3.9, líneas 620–626).
     * Hoy viven dentro de un @Composable y no se pueden referenciar desde las pruebas.
     * Cuando la entrega 5 los mueva al modelo, esta copia se sustituirá por la lista real.
     */
    val presets: Map<String, Recipe> = linkedMapOf(
        "preset_luz_calida" to Recipe(brightness = 5f, contrast = 1.04f, saturation = 1.08f, warmth = 28f, shadows = 12f),
        "preset_vivido" to Recipe(brightness = 3f, contrast = 1.10f, saturation = 1.32f, shadows = 8f),
        "preset_blanco_negro" to Recipe(brightness = 3f, contrast = 1.12f, shadows = 10f, effect = 2, vignette = 8f),
        "preset_retrato_suave" to Recipe(brightness = 5f, contrast = 0.96f, saturation = 0.94f, warmth = 5f, shadows = 18f, vignette = 3f),
        "preset_analogico" to Recipe(brightness = 4f, contrast = 0.92f, saturation = 0.82f, warmth = 12f, shadows = 8f, vignette = 12f),
        "preset_cinematico" to Recipe(brightness = -2f, contrast = 1.18f, saturation = 1.08f, warmth = 9f, shadows = 5f, vignette = 18f),
        "preset_comida" to Recipe(brightness = 6f, contrast = 1.08f, saturation = 1.18f, warmth = 14f, shadows = 10f)
    )

    /** Extremos de cada ajuste, con los mismos rangos que los sliders del editor. */
    val adjustments: Map<String, Recipe> = linkedMapOf(
        "neutral" to Recipe(),
        "brillo_max" to Recipe(brightness = 100f),
        "brillo_min" to Recipe(brightness = -100f),
        "contraste_max" to Recipe(contrast = 1.5f),
        "contraste_min" to Recipe(contrast = 0.5f),
        "sombras_max" to Recipe(shadows = 100f),
        "sombras_min" to Recipe(shadows = -100f),
        "saturacion_max" to Recipe(saturation = 2f),
        "saturacion_min" to Recipe(saturation = 0f),
        "temperatura_max" to Recipe(warmth = 100f),
        "temperatura_min" to Recipe(warmth = -100f),
        "efecto_sepia" to Recipe(effect = 1),
        "efecto_blanco_negro" to Recipe(effect = 2),
        "vineta_max" to Recipe(vignette = 100f),
        "sepia_calida" to Recipe(effect = 1, warmth = 60f),
        "blanco_negro_calido" to Recipe(effect = 2, warmth = 60f),
        "combinado" to Recipe(brightness = 20f, contrast = 1.2f, saturation = 1.3f, warmth = -25f, shadows = 40f, vignette = 30f)
    )

    /** Geometría: giros, espejo y recorte, solos y combinados con color. */
    val geometry: Map<String, Recipe> = linkedMapOf(
        "giro_1" to Recipe(turns = 1),
        "giro_2" to Recipe(turns = 2),
        "giro_3" to Recipe(turns = 3),
        "espejo" to Recipe(flipHorizontal = true),
        "espejo_giro_1" to Recipe(turns = 1, flipHorizontal = true),
        "espejo_giro_3" to Recipe(turns = 3, flipHorizontal = true),
        "recorte" to Recipe(cropL = 0.1f, cropT = 0.2f, cropR = 0.7f, cropB = 0.9f),
        "recorte_espejo_giro_1" to Recipe(turns = 1, flipHorizontal = true, cropL = 0.15f, cropT = 0.05f, cropR = 0.8f, cropB = 0.6f),
        "cinematico_geometria" to Recipe(
            brightness = -2f, contrast = 1.18f, saturation = 1.08f, warmth = 9f, shadows = 5f, vignette = 18f,
            turns = 1, flipHorizontal = true, cropL = 0.1f, cropT = 0.1f, cropR = 0.9f, cropB = 0.75f
        )
    )
}
