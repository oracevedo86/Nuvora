// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

/**
 * Formato heredado de recetas y su migración. Sin Android: se prueba en la JVM.
 *
 * Formatos publicados (SharedPreferences "recipes", valores separados por "|"):
 * - 12 campos: 1.0.0 y 1.0.1;
 * - 13 campos (temperatura al final): 1.0.2, 1.0.3 y 2.0-alpha.3.9.
 */
data class LegacyRecipe(val recipe: Recipe, val fieldCount: Int)

object LegacyRecipeFormat {

    /**
     * Lee una receta heredada con las mismas reglas que alpha 3.9.
     * Devuelve null si no se puede leer (menos de 6 campos o valores no numéricos):
     * el texto original nunca se borra, se conserva aparte para recuperarlo.
     */
    fun decode(raw: String): LegacyRecipe? {
        val p = raw.split("|")
        if (p.size < 6) return null
        return try {
            val recipe = Recipe(
                brightness = p[0].toFloat(),
                contrast = p[1].toFloat(),
                saturation = p[2].toFloat(),
                warmth = p.getOrNull(12)?.toFloat() ?: 0f,
                shadows = p[3].toFloat(),
                effect = p[4].toInt(),
                vignette = p[5].toFloat(),
                turns = p.getOrNull(6)?.toInt() ?: 0,
                cropL = p.getOrNull(7)?.toFloat() ?: 0f,
                cropT = p.getOrNull(8)?.toFloat() ?: 0f,
                cropR = p.getOrNull(9)?.toFloat() ?: 1f,
                cropB = p.getOrNull(10)?.toFloat() ?: 1f,
                flipHorizontal = p.getOrNull(11)?.toBooleanStrictOrNull() ?: false
            )
            LegacyRecipe(recipe.sanitized().first, p.size)
        } catch (_: NumberFormatException) {
            null
        }
    }
}

/**
 * Valores fuera de lo que el motor admite se sustituyen por los neutros.
 * Devuelve la receta corregida y si hubo que corregir algo.
 */
fun Recipe.sanitized(): Pair<Recipe, Boolean> {
    val neutral = Recipe()
    var changed = false
    fun finite(value: Float, fallback: Float): Float =
        if (value.isNaN() || value.isInfinite()) { changed = true; fallback } else value

    val turnsOk = normalizeTurns(turns)
    if (turnsOk != turns) changed = true
    val effectOk = if (effect in 0..2) effect else { changed = true; 0 }

    var l = finite(cropL, 0f).coerceIn(0f, 1f)
    var t = finite(cropT, 0f).coerceIn(0f, 1f)
    var r = finite(cropR, 1f).coerceIn(0f, 1f)
    var b = finite(cropB, 1f).coerceIn(0f, 1f)
    if (l != cropL || t != cropT || r != cropR || b != cropB) changed = true
    if (r <= l || b <= t) { changed = true; l = 0f; t = 0f; r = 1f; b = 1f }

    val result = Recipe(
        brightness = finite(brightness, neutral.brightness),
        contrast = finite(contrast, neutral.contrast),
        saturation = finite(saturation, neutral.saturation),
        warmth = finite(warmth, neutral.warmth),
        shadows = finite(shadows, neutral.shadows),
        effect = effectOk,
        vignette = finite(vignette, neutral.vignette),
        turns = turnsOk,
        cropL = l, cropT = t, cropR = r, cropB = b,
        flipHorizontal = flipHorizontal,
        curves = curves.sanitizedCurves().also { if (it != curves) changed = true },
        hsl = hsl.sanitizedHsl().also { if (it != hsl) changed = true },
        grading = grading.sanitizedGrading().also { if (it != grading) changed = true }
    )
    return result to changed
}

/**
 * Compatibilidad geométrica de recetas heredadas en fotos con orientación EXIF 5 o 7.
 *
 * El giro, el espejo y el recorte de una receta se definen sobre la imagen que mostraba el
 * editor. Para esas dos orientaciones, esa imagen dependía de la versión:
 * - 1.0.0 a 1.0.2: el editor no las transformaba (píxeles tal como están guardados);
 * - 1.0.3 a 2.0-alpha.3.9: el editor las mostraba giradas 180° (error B1).
 * Desde la entrega 2 se muestran derechas. Para que la receta produzca exactamente el mismo
 * resultado que cuando se creó, su orientación se compone con la de la imagen antigua.
 * El recorte no cambia: está expresado sobre la imagen ya girada y reflejada.
 */
object LegacyGeometry {

    enum class Authoring(val id: String) {
        /** 1.0.0 a 1.0.2: base sin transformar. */
        RAW_PREVIEW("1.0.0-1.0.2"),
        /** 1.0.3 a 2.0-alpha.3.9: base girada 180°. */
        ROTATED_180("1.0.3-2.0-alpha.3.9")
    }

    /**
     * Versión más probable que creó la receta según su número de campos.
     * 12 campos o menos: sólo 1.0.0 y 1.0.1 escribían ese formato, así que es seguro.
     * 13 o más: 1.0.2 (base sin transformar) o 1.0.3 en adelante (base girada). Se asume
     * la segunda, que es la instalada; la suposición queda registrada y es reversible.
     */
    fun authoringFor(fieldCount: Int): Authoring =
        if (fieldCount <= 12) Authoring.RAW_PREVIEW else Authoring.ROTATED_180

    /** Si la receta tiene giro, espejo o recorte, es decir, intención geométrica. */
    fun hasGeometry(r: Recipe): Boolean =
        normalizeTurns(r.turns) != 0 || r.flipHorizontal ||
            r.cropL > 0.001f || r.cropT > 0.001f || r.cropR < 0.999f || r.cropB < 0.999f

    /**
     * Transformación que lleva la imagen derecha actual a la que veía el editor antiguo,
     * o null si para esa orientación no hubo diferencia.
     */
    fun oldPreview(exifOrientation: Int, authoring: Authoring): Orientation? {
        if (exifOrientation != 5 && exifOrientation != 7) return null
        return when (authoring) {
            Authoring.ROTATED_180 -> Orientation(2, false)
            Authoring.RAW_PREVIEW -> Orientation.fromExif(exifOrientation).inverse()
        }
    }

    /** Receta que, sobre la imagen derecha, produce lo mismo que [recipe] sobre la imagen antigua. */
    fun compensate(recipe: Recipe, oldPreview: Orientation): Recipe {
        val combined = oldPreview.then(Orientation(normalizeTurns(recipe.turns), recipe.flipHorizontal))
        return recipe.copy(turns = combined.turns, flipHorizontal = combined.flipHorizontal)
    }
}

private fun Curves.sanitizedCurves(): Curves = Curves(
    ToneCurve.sanitized(master.points).first,
    ToneCurve.sanitized(red.points).first,
    ToneCurve.sanitized(green.points).first,
    ToneCurve.sanitized(blue.points).first
)

/** Valores finitos entre −100 y +100; lo inválido pasa a 0 (neutro). */
private fun HslMix.sanitizedHsl(): HslMix = HslMix(adjustments.map { a ->
    fun clean(v: Float) = if (v.isNaN() || v.isInfinite()) 0f else v.coerceIn(HslAdjust.MIN, HslAdjust.MAX)
    val fixed = HslAdjust(clean(a.hue), clean(a.saturation), clean(a.luminance))
    if (fixed == a) a else fixed
})
