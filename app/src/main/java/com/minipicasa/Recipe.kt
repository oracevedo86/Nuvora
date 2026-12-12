// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import androidx.compose.ui.graphics.ColorMatrix

// La "receta": lo único que guardamos. La foto original no se toca.
data class Recipe(
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val warmth: Float = 0f,     // -100 frío, 0 neutro, 100 cálido
    val shadows: Float = 0f,
    val effect: Int = 0,        // 0 = ninguno, 1 = sepia, 2 = blanco y negro
    val vignette: Float = 0f,   // 0 a 100
    val turns: Int = 0,         // giros de 90° a la derecha (0 a 3)
    val cropL: Float = 0f,      // recorte, en fracciones (0 a 1)
    val cropT: Float = 0f,
    val cropR: Float = 1f,
    val cropB: Float = 1f,
    val flipHorizontal: Boolean = false,
    val curves: Curves = Curves.Identity, // curvas RGB (Alpha 4); neutras por defecto
    val hsl: HslMix = HslMix.Identity,     // mezcla HSL por color (Alpha 5); neutra por defecto
    val grading: ColorGrading = ColorGrading.Default // gradación de color (Alpha 6); neutra por defecto
) {
    /**
     * Mismo texto que alpha 3.9 cuando las curvas, la mezcla HSL y la gradación son neutras
     * (lo usan referencias de prueba y registros).
     */
    override fun toString(): String {
        val base = "Recipe(brightness=$brightness, contrast=$contrast, saturation=$saturation, warmth=$warmth, " +
            "shadows=$shadows, effect=$effect, vignette=$vignette, turns=$turns, cropL=$cropL, cropT=$cropT, " +
            "cropR=$cropR, cropB=$cropB, flipHorizontal=$flipHorizontal"
        val withCurves = if (curves.isIdentity) base else "$base, curves=$curves"
        val withHsl = if (hsl.isIdentity) withCurves else "$withCurves, hsl=$hsl"
        return if (grading.isDefault) "$withHsl)" else "$withHsl, grading=$grading)"
    }
}

fun Recipe.toColorMatrix(): ColorMatrix {
    val s = saturation
    val c = contrast
    val t = 128f * (1f - c) + brightness
    val r = 0.213f
    val g = 0.715f
    val b = 0.072f
    val a = floatArrayOf(
        r * (1 - s) + s, g * (1 - s), b * (1 - s),
        r * (1 - s), g * (1 - s) + s, b * (1 - s),
        r * (1 - s), g * (1 - s), b * (1 - s) + s
    )
    return ColorMatrix(
        floatArrayOf(
            a[0] * c, a[1] * c, a[2] * c, 0f, t,
            a[3] * c, a[4] * c, a[5] * c, 0f, t,
            a[6] * c, a[7] * c, a[8] * c, 0f, t,
            0f, 0f, 0f, 1f, 0f
        )
    )
}
