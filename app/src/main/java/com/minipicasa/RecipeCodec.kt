// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.math.BigDecimal

/**
 * Formato versionado de recetas (v2), en JSON:
 *
 * ```
 * {"v":2,
 *  "light":{"brightness":5,"contrast":1.04,"shadows":12},
 *  "color":{"saturation":1.08,"warmth":28},
 *  "effects":{"effect":1,"vignette":8},
 *  "geometry":{"turns":1,"flipH":true,"crop":[0.1,0.2,0.9,0.8]},
 *  "curves":{"master":[[0,0],[0.25,0.2],[0.75,0.82],[1,1]],"r":[[0,0.05],[1,1]]},
 *  "hsl":{"orange":{"h":-10,"s":25},"blue":{"l":-30}},
 *  "grading":{"shadows":{"h":205,"s":38,"l":-6},"highlights":{"h":42,"s":30},"blend":60,"balance":-10},
 *  "meta":{...}}
 * ```
 *
 * Reglas para ampliarlo sin romper nada:
 * - Los valores neutros no se escriben: una sección o clave ausente es neutra. Así una
 *   herramienta nueva (curvas, HSL…) no altera las recetas existentes.
 * - Al guardar se parte del JSON ya almacenado: claves y secciones desconocidas (de
 *   versiones futuras o metadatos como nombres o favoritos) se conservan tal cual.
 * - "meta" es de uso interno (origen, migración) y no afecta al resultado.
 */
object RecipeCodec {

    const val VERSION = 2

    data class Decoded(val recipe: Recipe, val version: Int, val sanitized: Boolean)

    fun parse(text: String): JSONObject? = try {
        JSONObject(text)
    } catch (_: JSONException) {
        null
    }

    /** null si no es una receta v2 o posterior. */
    fun decode(root: JSONObject): Decoded? {
        val version = (root.opt("v") as? Number)?.toInt() ?: return null
        if (version < VERSION) return null
        var invalid = false
        val neutral = Recipe()

        fun float(section: String, key: String, fallback: Float): Float {
            val s = root.optJSONObject(section) ?: return fallback
            if (!s.has(key)) return fallback
            val value = (s.opt(key) as? Number)?.toFloat()
            if (value == null || value.isNaN() || value.isInfinite()) {
                invalid = true
                return fallback
            }
            return value
        }

        fun int(section: String, key: String, fallback: Int): Int {
            val s = root.optJSONObject(section) ?: return fallback
            if (!s.has(key)) return fallback
            val value = s.opt(key) as? Number
            if (value == null || value.toDouble() != value.toInt().toDouble()) {
                invalid = true
                return fallback
            }
            return value.toInt()
        }

        val geometry = root.optJSONObject("geometry")
        val flip = when (val raw = geometry?.opt("flipH")) {
            null -> false
            is Boolean -> raw
            else -> { invalid = true; false }
        }
        var crop = floatArrayOf(0f, 0f, 1f, 1f)
        if (geometry != null && geometry.has("crop")) {
            val array = geometry.optJSONArray("crop")
            val values = array?.let { a -> (0 until a.length()).map { (a.opt(it) as? Number)?.toFloat() } }
            if (values != null && values.size == 4 && values.all { it != null }) {
                crop = values.map { it!! }.toFloatArray()
            } else {
                invalid = true
            }
        }

        val recipe = Recipe(
            brightness = float("light", "brightness", neutral.brightness),
            contrast = float("light", "contrast", neutral.contrast),
            shadows = float("light", "shadows", neutral.shadows),
            saturation = float("color", "saturation", neutral.saturation),
            warmth = float("color", "warmth", neutral.warmth),
            effect = int("effects", "effect", neutral.effect),
            vignette = float("effects", "vignette", neutral.vignette),
            turns = int("geometry", "turns", neutral.turns),
            flipHorizontal = flip,
            cropL = crop[0], cropT = crop[1], cropR = crop[2], cropB = crop[3]
        )
        var curves = Curves.Identity
        root.optJSONObject("curves")?.let { section ->
            for (channel in CurveChannel.values()) {
                if (!section.has(channel.id)) continue
                val points = section.optJSONArray(channel.id)?.let { array ->
                    (0 until array.length()).map { i ->
                        val pair = array.optJSONArray(i)
                        val x = (pair?.opt(0) as? Number)?.toFloat()
                        val y = (pair?.opt(1) as? Number)?.toFloat()
                        if (pair == null || pair.length() != 2 || x == null || y == null) {
                            invalid = true
                            null
                        } else CurvePoint(x, y)
                    }.filterNotNull()
                }
                if (points == null) { invalid = true; continue }
                val (curve, fixed) = ToneCurve.sanitized(points)
                if (fixed) invalid = true
                curves = curves.with(channel, curve)
            }
        }

        var hsl = HslMix.Identity
        root.optJSONObject("hsl")?.let { section ->
            for (color in HslColor.values()) {
                if (!section.has(color.id)) continue
                val entry = section.optJSONObject(color.id)
                if (entry == null) { invalid = true; continue }
                fun component(key: String): Float {
                    if (!entry.has(key)) return 0f
                    val value = (entry.opt(key) as? Number)?.toFloat()
                    if (value == null || value.isNaN() || value.isInfinite()) { invalid = true; return 0f }
                    return value
                }
                hsl = hsl.with(color, HslAdjust(component("h"), component("s"), component("l")))
            }
        }

        var grading = ColorGrading.Default
        root.optJSONObject("grading")?.let { section ->
            fun gradingNumber(obj: JSONObject, key: String, fallback: Float): Float {
                if (!obj.has(key)) return fallback
                val value = (obj.opt(key) as? Number)?.toFloat()
                if (value == null || value.isNaN() || value.isInfinite()) { invalid = true; return fallback }
                return value
            }
            for (range in GradingRange.values()) {
                if (!section.has(range.id)) continue
                val entry = section.optJSONObject(range.id)
                if (entry == null) { invalid = true; continue }
                grading = grading.with(range, GradingTone(gradingNumber(entry, "h", 0f), gradingNumber(entry, "s", 0f), gradingNumber(entry, "l", 0f)))
            }
            grading = grading.copy(
                blend = gradingNumber(section, "blend", ColorGrading.DEFAULT_BLEND),
                balance = gradingNumber(section, "balance", ColorGrading.DEFAULT_BALANCE)
            )
        }

        val (clean, changed) = recipe.copy(curves = curves, hsl = hsl, grading = grading).sanitized()
        return Decoded(clean, version, invalid || changed)
    }

    /**
     * Escribe la receta sobre una copia de [base], conservando todo lo que no sea un
     * ajuste conocido. El resultado siempre lleva "v": 2.
     */
    fun encode(recipe: Recipe, base: JSONObject? = null): JSONObject {
        val root = if (base != null) JSONObject(base.toString()) else JSONObject()
        val n = Recipe()
        root.put("v", VERSION)

        section(root, "light") {
            number("brightness", recipe.brightness, n.brightness)
            number("contrast", recipe.contrast, n.contrast)
            number("shadows", recipe.shadows, n.shadows)
        }
        section(root, "color") {
            number("saturation", recipe.saturation, n.saturation)
            number("warmth", recipe.warmth, n.warmth)
        }
        section(root, "effects") {
            if (recipe.effect != n.effect) put("effect", recipe.effect) else remove("effect")
            number("vignette", recipe.vignette, n.vignette)
        }
        section(root, "geometry") {
            val turns = normalizeTurns(recipe.turns)
            if (turns != 0) put("turns", turns) else remove("turns")
            if (recipe.flipHorizontal) put("flipH", true) else remove("flipH")
            val full = recipe.cropL == 0f && recipe.cropT == 0f && recipe.cropR == 1f && recipe.cropB == 1f
            if (full) remove("crop") else put(
                "crop",
                JSONArray().put(decimal(recipe.cropL)).put(decimal(recipe.cropT))
                    .put(decimal(recipe.cropR)).put(decimal(recipe.cropB))
            )
        }
        section(root, "curves") {
            for (channel in CurveChannel.values()) {
                val curve = recipe.curves.get(channel)
                if (curve.isIdentity) remove(channel.id) else put(
                    channel.id,
                    JSONArray().apply {
                        for (p in curve.points) put(JSONArray().put(decimal(p.x)).put(decimal(p.y)))
                    }
                )
            }
        }
        section(root, "hsl") {
            for (color in HslColor.values()) {
                val adj = recipe.hsl[color]
                if (adj.isNeutral) remove(color.id) else {
                    val entry = optJSONObject(color.id) ?: JSONObject()
                    entry.number("h", adj.hue, 0f)
                    entry.number("s", adj.saturation, 0f)
                    entry.number("l", adj.luminance, 0f)
                    put(color.id, entry)
                }
            }
        }
        section(root, "grading") {
            for (range in GradingRange.values()) {
                val tone = recipe.grading[range]
                if (tone == GradingTone.Neutral) remove(range.id) else {
                    val entry = optJSONObject(range.id) ?: JSONObject()
                    entry.number("h", tone.hue, 0f)
                    entry.number("s", tone.saturation, 0f)
                    entry.number("l", tone.luminance, 0f)
                    put(range.id, entry)
                }
            }
            number("blend", recipe.grading.blend, ColorGrading.DEFAULT_BLEND)
            number("balance", recipe.grading.balance, ColorGrading.DEFAULT_BALANCE)
        }
        return root
    }

    private inline fun section(root: JSONObject, name: String, block: JSONObject.() -> Unit) {
        val existing = root.optJSONObject(name)
        val s = existing ?: JSONObject()
        s.block()
        if (s.length() == 0) root.remove(name) else root.put(name, s)
    }

    private fun JSONObject.number(key: String, value: Float, neutral: Float) {
        if (value == neutral) remove(key) else put(key, decimal(value))
    }

    /** Texto más corto que reproduce el Float exacto: 1.04 y no 1.0399999618530273. */
    private fun decimal(value: Float): BigDecimal = BigDecimal(value.toString())
}
