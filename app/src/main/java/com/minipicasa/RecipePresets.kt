// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import androidx.annotation.StringRes

/** Receta predefinida: icono, nombre y descripción localizados y sus ajustes. */
data class RecipePresetSpec(
    val icon: String,
    @StringRes val title: Int,
    @StringRes val description: Int,
    val recipe: Recipe
)

/**
 * Presets del editor, en el orden en que se muestran. Valores idénticos a alpha 3.9
 * (las imágenes de referencia preset_*.png dependen de ellos; ver RecipePresetsTest).
 */
object RecipePresets {
    val all: List<RecipePresetSpec> = listOf(
        RecipePresetSpec("☀️", R.string.recipe_warm_light, R.string.recipe_warm_light_desc, Recipe(brightness = 5f, contrast = 1.04f, saturation = 1.08f, warmth = 28f, shadows = 12f)),
        RecipePresetSpec("🎨", R.string.recipe_vivid, R.string.recipe_vivid_desc, Recipe(brightness = 3f, contrast = 1.10f, saturation = 1.32f, shadows = 8f)),
        RecipePresetSpec("🖤", R.string.recipe_black_white, R.string.recipe_black_white_desc, Recipe(brightness = 3f, contrast = 1.12f, shadows = 10f, effect = 2, vignette = 8f)),
        RecipePresetSpec("✨", R.string.recipe_soft_portrait, R.string.recipe_soft_portrait_desc, Recipe(brightness = 5f, contrast = 0.96f, saturation = 0.94f, warmth = 5f, shadows = 18f, vignette = 3f)),
        RecipePresetSpec("📷", R.string.recipe_analog, R.string.recipe_analog_desc, Recipe(brightness = 4f, contrast = 0.92f, saturation = 0.82f, warmth = 12f, shadows = 8f, vignette = 12f)),
        RecipePresetSpec("🎬", R.string.recipe_cinematic, R.string.recipe_cinematic_desc, Recipe(brightness = -2f, contrast = 1.18f, saturation = 1.08f, warmth = 9f, shadows = 5f, vignette = 18f)),
        RecipePresetSpec("🍽️", R.string.recipe_food, R.string.recipe_food_desc, Recipe(brightness = 6f, contrast = 1.08f, saturation = 1.18f, warmth = 14f, shadows = 10f))
    )
}
