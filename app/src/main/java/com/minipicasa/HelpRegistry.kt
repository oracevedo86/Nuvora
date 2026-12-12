// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes

/**
 * Tema de ayuda contextual. Funciona sin conexión: los textos son recursos de la app
 * (español en values/, inglés en values-en/) y el ejemplo visual, si hay, un drawable.
 *
 * El [id] es estable: no cambia aunque cambien los textos, para poder enlazarlo desde
 * cualquier pantalla o guardar qué ayudas se han visto.
 */
data class HelpTopic(
    val id: String,
    @StringRes val title: Int,
    @StringRes val explanation: Int,
    @StringRes val tip: Int,
    @DrawableRes val example: Int? = null
)

object HelpRegistry {

    object Ids {
        const val BRIGHTNESS = "light.brightness"
        const val CONTRAST = "light.contrast"
        const val SHADOWS = "light.shadows"
        const val TEMPERATURE = "color.temperature"
        const val SATURATION = "color.saturation"
        const val HSL = "color.hsl"
        const val HSL_HUE = "color.hsl.hue"
        const val HSL_SATURATION = "color.hsl.saturation"
        const val HSL_LUMINANCE = "color.hsl.luminance"
        const val GRADING = "color.grading"
        const val GRADING_SHADOWS = "color.grading.shadows"
        const val GRADING_MIDTONES = "color.grading.midtones"
        const val GRADING_HIGHLIGHTS = "color.grading.highlights"
        const val GRADING_HUE = "color.grading.hue"
        const val GRADING_SATURATION = "color.grading.saturation"
        const val GRADING_LUMINANCE = "color.grading.luminance"
        const val GRADING_BLEND = "color.grading.blend"
        const val GRADING_BALANCE = "color.grading.balance"
        const val CURVES = "curves"
        const val EFFECTS = "effects.color"
        const val VIGNETTE = "effects.vignette"
        const val PRESETS = "recipes.presets"
        const val AUTO_ENHANCE = "tools.auto_enhance"
        const val HISTOGRAM = "tools.histogram"
        const val COMPARE = "tools.compare"
        const val UNDO_REDO = "tools.undo_redo"
        const val CROP_RATIO = "crop.ratio"
        const val CROP_ROTATE_FLIP = "crop.rotate_flip"
        const val EXPORT_QUALITY = "export.quality"
        const val WALLPAPER = "wallpaper.framing"
    }

    /** Todos los temas, en el orden del índice de ayuda. */
    val topics: List<HelpTopic> = listOf(
        HelpTopic(Ids.BRIGHTNESS, R.string.help_brightness_title, R.string.help_brightness_body, R.string.help_brightness_tip),
        HelpTopic(Ids.CONTRAST, R.string.help_contrast_title, R.string.help_contrast_body, R.string.help_contrast_tip),
        HelpTopic(Ids.SHADOWS, R.string.help_shadows_title, R.string.help_shadows_body, R.string.help_shadows_tip),
        HelpTopic(Ids.TEMPERATURE, R.string.help_temperature_title, R.string.help_temperature_body, R.string.help_temperature_tip),
        HelpTopic(Ids.SATURATION, R.string.help_saturation_title, R.string.help_saturation_body, R.string.help_saturation_tip),
        HelpTopic(Ids.HSL, R.string.help_hsl_title, R.string.help_hsl_body, R.string.help_hsl_tip),
        HelpTopic(Ids.HSL_HUE, R.string.help_hsl_hue_title, R.string.help_hsl_hue_body, R.string.help_hsl_hue_tip),
        HelpTopic(Ids.HSL_SATURATION, R.string.help_hsl_saturation_title, R.string.help_hsl_saturation_body, R.string.help_hsl_saturation_tip),
        HelpTopic(Ids.HSL_LUMINANCE, R.string.help_hsl_luminance_title, R.string.help_hsl_luminance_body, R.string.help_hsl_luminance_tip),
        HelpTopic(Ids.GRADING, R.string.help_grading_title, R.string.help_grading_body, R.string.help_grading_tip),
        HelpTopic(Ids.GRADING_SHADOWS, R.string.help_grading_shadows_title, R.string.help_grading_shadows_body, R.string.help_grading_shadows_tip),
        HelpTopic(Ids.GRADING_MIDTONES, R.string.help_grading_midtones_title, R.string.help_grading_midtones_body, R.string.help_grading_midtones_tip),
        HelpTopic(Ids.GRADING_HIGHLIGHTS, R.string.help_grading_highlights_title, R.string.help_grading_highlights_body, R.string.help_grading_highlights_tip),
        HelpTopic(Ids.GRADING_HUE, R.string.help_grading_hue_title, R.string.help_grading_hue_body, R.string.help_grading_hue_tip),
        HelpTopic(Ids.GRADING_SATURATION, R.string.help_grading_saturation_title, R.string.help_grading_saturation_body, R.string.help_grading_saturation_tip),
        HelpTopic(Ids.GRADING_LUMINANCE, R.string.help_grading_luminance_title, R.string.help_grading_luminance_body, R.string.help_grading_luminance_tip),
        HelpTopic(Ids.GRADING_BLEND, R.string.help_grading_blend_title, R.string.help_grading_blend_body, R.string.help_grading_blend_tip),
        HelpTopic(Ids.GRADING_BALANCE, R.string.help_grading_balance_title, R.string.help_grading_balance_body, R.string.help_grading_balance_tip),
        HelpTopic(Ids.CURVES, R.string.help_curves_title, R.string.help_curves_body, R.string.help_curves_tip, R.drawable.help_curves_example),
        HelpTopic(Ids.EFFECTS, R.string.help_effects_title, R.string.help_effects_body, R.string.help_effects_tip),
        HelpTopic(Ids.VIGNETTE, R.string.help_vignette_title, R.string.help_vignette_body, R.string.help_vignette_tip),
        HelpTopic(Ids.PRESETS, R.string.help_presets_title, R.string.help_presets_body, R.string.help_presets_tip),
        HelpTopic(Ids.AUTO_ENHANCE, R.string.help_auto_title, R.string.help_auto_body, R.string.help_auto_tip),
        HelpTopic(Ids.HISTOGRAM, R.string.help_histogram_title, R.string.help_histogram_body, R.string.help_histogram_tip),
        HelpTopic(Ids.COMPARE, R.string.help_compare_title, R.string.help_compare_body, R.string.help_compare_tip),
        HelpTopic(Ids.UNDO_REDO, R.string.help_undo_title, R.string.help_undo_body, R.string.help_undo_tip),
        HelpTopic(Ids.CROP_RATIO, R.string.help_crop_title, R.string.help_crop_body, R.string.help_crop_tip),
        HelpTopic(Ids.CROP_ROTATE_FLIP, R.string.help_rotate_title, R.string.help_rotate_body, R.string.help_rotate_tip),
        HelpTopic(Ids.EXPORT_QUALITY, R.string.help_export_title, R.string.help_export_body, R.string.help_export_tip),
        HelpTopic(Ids.WALLPAPER, R.string.help_wallpaper_title, R.string.help_wallpaper_body, R.string.help_wallpaper_tip)
    )

    private val byId = topics.associateBy { it.id }

    fun get(id: String): HelpTopic? = byId[id]
}
