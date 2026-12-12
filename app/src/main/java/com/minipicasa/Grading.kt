// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/*
 * Gradación de color (Alpha 6): tinte y luminosidad independientes para sombras, tonos medios
 * y altas luces, con Mezcla (suavidad de las transiciones) y Balance (desplaza los cortes).
 *
 * Algoritmo (ver docs/GRADACION.md):
 * 1. Pesos por luminancia Y (0..1) de sombras, medios y luces, que siempre suman 1. Las dos
 *    transiciones son smoothstep centradas en c1 = 0,25 + d y c2 = 0,75 + d, con
 *    d = −0,2 × balance/100; su semiancho es w = 0,25 × (0,15 + 0,85 × mezcla/100) ≤ 0,25.
 *    Mezcla sólo cambia el ancho (no mueve los cortes); Balance sólo los mueve (no el ancho).
 * 2. Cada rango suma un desplazamiento en el plano de crominancia (u = B − Y, v = R − Y) en la
 *    dirección de su tono (la del color puro de ese tono, así el tinte coincide con la rueda) y
 *    de módulo 60 × (saturación/100)^1,5: suave al principio para no crear dominantes con
 *    ajustes moderados. No cambia la luminancia, así que también tiñe grises y fotos en B/N.
 * 3. Luminosidad por rango: Y sube hacia 255 o baja hacia 0 en proporción al margen (como HSL).
 * 4. Gama: si el color se saldría, se comprime su crominancia con la rodilla suave de HSL; la
 *    luminancia y el tono se conservan y no se recorta ningún canal. Negros y blancos puros no
 *    toman color (no hay margen) salvo que la luminosidad los saque del extremo.
 *
 * Todo depende sólo de Y, así que se precalcula una tabla de 1024 intervalos por receta (con
 * interpolación lineal: sin escalones). Si los tres rangos tienen saturación y luminosidad 0,
 * [ColorGrading.table] es null y la etapa no existe (bypass exacto); Mezcla y Balance solos no
 * cambian nada.
 */

/** Rango tonal de la gradación. [id] es la clave en las recetas. */
enum class GradingRange(val id: String) {
    SHADOWS("shadows"),
    MIDTONES("midtones"),
    HIGHLIGHTS("highlights")
}

/** Tinte de un rango: tono 0..360°, saturación 0..100, luminosidad −100..+100. */
data class GradingTone(val hue: Float = 0f, val saturation: Float = 0f, val luminance: Float = 0f) {
    /** Sin efecto en la imagen (el tono solo, sin saturación, no cambia nada). */
    val isNeutral: Boolean get() = saturation == 0f && luminance == 0f

    companion object {
        val Neutral = GradingTone()
        const val HUE_MAX = 360f
        const val SATURATION_MAX = 100f
        const val LUMINANCE_MIN = -100f
        const val LUMINANCE_MAX = 100f
    }
}

/** Gradación completa de una receta. Neutra por defecto. */
data class ColorGrading(
    val shadows: GradingTone = GradingTone.Neutral,
    val midtones: GradingTone = GradingTone.Neutral,
    val highlights: GradingTone = GradingTone.Neutral,
    val blend: Float = DEFAULT_BLEND,
    val balance: Float = DEFAULT_BALANCE
) {
    operator fun get(range: GradingRange): GradingTone = when (range) {
        GradingRange.SHADOWS -> shadows
        GradingRange.MIDTONES -> midtones
        GradingRange.HIGHLIGHTS -> highlights
    }

    fun with(range: GradingRange, tone: GradingTone): ColorGrading = when (range) {
        GradingRange.SHADOWS -> copy(shadows = tone)
        GradingRange.MIDTONES -> copy(midtones = tone)
        GradingRange.HIGHLIGHTS -> copy(highlights = tone)
    }

    /** No cambia la imagen: la etapa se omite. */
    val isNeutral: Boolean get() = shadows.isNeutral && midtones.isNeutral && highlights.isNeutral

    /** Igual a la gradación por defecto (nada que guardar ni que indicar). */
    val isDefault: Boolean get() = this == Default

    /** Tabla para el motor; null si es neutra (bypass exacto). */
    fun table(): GradingTable? = if (isNeutral) null else GradingTable(this)

    override fun toString(): String {
        val parts = ArrayList<String>(5)
        for (r in GradingRange.values()) {
            val t = this[r]
            if (t != GradingTone.Neutral) parts += "${r.id}=(${t.hue},${t.saturation},${t.luminance})"
        }
        if (blend != DEFAULT_BLEND) parts += "blend=$blend"
        if (balance != DEFAULT_BALANCE) parts += "balance=$balance"
        return "ColorGrading(${parts.joinToString(", ")})"
    }

    companion object {
        const val DEFAULT_BLEND = 50f
        const val DEFAULT_BALANCE = 0f
        val Default = ColorGrading()
    }
}

/** Valores válidos: tono envuelto a 0..360, el resto recortado; NaN o infinito → neutro. */
fun ColorGrading.sanitizedGrading(): ColorGrading {
    fun finite(v: Float, fallback: Float) = if (v.isNaN() || v.isInfinite()) fallback else v
    fun tone(t: GradingTone): GradingTone {
        var h = finite(t.hue, 0f)
        if (h < 0f || h > GradingTone.HUE_MAX) h = ((h % 360f) + 360f) % 360f
        val fixed = GradingTone(
            h,
            finite(t.saturation, 0f).coerceIn(0f, GradingTone.SATURATION_MAX),
            finite(t.luminance, 0f).coerceIn(GradingTone.LUMINANCE_MIN, GradingTone.LUMINANCE_MAX)
        )
        return if (fixed == t) t else fixed
    }
    val fixed = ColorGrading(
        tone(shadows), tone(midtones), tone(highlights),
        finite(blend, ColorGrading.DEFAULT_BLEND).coerceIn(0f, 100f),
        finite(balance, ColorGrading.DEFAULT_BALANCE).coerceIn(-100f, 100f)
    )
    return if (fixed == this) this else fixed
}

/**
 * Gradación precalculada: por cada intervalo de luminancia, desplazamiento de crominancia
 * (du, dv) y de luminosidad relativa (dl). Inmutable y sin asignaciones en [apply].
 */
class GradingTable internal constructor(grading: ColorGrading) {
    private val du = FloatArray(SIZE + 1)
    private val dv = FloatArray(SIZE + 1)
    private val dl = FloatArray(SIZE + 1)
    private val hasLuminance: Boolean

    init {
        val ranges = GradingRange.values()
        val dirU = FloatArray(3)
        val dirV = FloatArray(3)
        val amount = FloatArray(3)
        val lum = FloatArray(3)
        for ((k, r) in ranges.withIndex()) {
            val t = grading[r]
            val d = hueDirection(t.hue)
            dirU[k] = d[0]; dirV[k] = d[1]
            amount[k] = chromaAmount(t.saturation)
            lum[k] = t.luminance / 100f
        }
        hasLuminance = lum.any { it != 0f }
        val w = FloatArray(3)
        for (i in 0..SIZE) {
            weights(i / SIZE.toFloat(), grading.blend, grading.balance, w)
            var u = 0f; var v = 0f; var l = 0f
            for (k in 0 until 3) {
                u += w[k] * amount[k] * dirU[k]
                v += w[k] * amount[k] * dirV[k]
                l += w[k] * lum[k]
            }
            du[i] = u; dv[i] = v; dl[i] = l
        }
    }

    /** Aplica la gradación a (r, g, b) en 0..255 y escribe el resultado en [out]. */
    fun apply(r: Float, g: Float, b: Float, out: FloatArray) {
        val y = LR * r + LG * g + LB * b
        var f = y * (SIZE / 255f)
        if (f < 0f) f = 0f else if (f > SIZE.toFloat()) f = SIZE.toFloat()
        var i = f.toInt()
        if (i >= SIZE) i = SIZE - 1
        val a = f - i
        val u0 = b - y
        val v0 = r - y
        val u1 = u0 + du[i] + (du[i + 1] - du[i]) * a
        val v1 = v0 + dv[i] + (dv[i + 1] - dv[i]) * a
        var y1 = y
        if (hasLuminance) {
            val l = dl[i] + (dl[i + 1] - dl[i]) * a
            y1 = if (l >= 0f) y + l * 0.5f * (255f - y) else y + l * 0.5f * y
        }
        // Gama: misma rodilla suave que HSL. La mayoría de los píxeles no la alcanza.
        val q1 = HslTable.gamutRatio(y1, u1, v1)
        var k = 1f
        if (q1 > HslTable.KNEE) {
            val q0 = HslTable.gamutRatio(y, u0, v0)
            val limit = if (q0 > HslTable.KNEE) q0 else HslTable.KNEE
            if (q1 > limit) {
                val q = if (limit >= 1f) 1f else limit + (1f - limit) * (1f - exp(-(q1 - limit) / (1f - limit)))
                k = q / q1
            }
        }
        val ro = y1 + v1 * k
        val bo = y1 + u1 * k
        val go = (y1 - LR * ro - LB * bo) * INV_LG
        out[0] = if (ro < 0f) 0f else if (ro > 255f) 255f else ro
        out[1] = if (go < 0f) 0f else if (go > 255f) 255f else go
        out[2] = if (bo < 0f) 0f else if (bo > 255f) 255f else bo
    }

    companion object {
        /** Intervalos de luminancia de la tabla. */
        const val SIZE = 1024
        /** Desplazamiento de crominancia (niveles 0..255) con saturación 100. */
        const val MAX_CHROMA = 60f
        /** Exponente de la saturación: suave al principio. */
        const val SATURATION_GAMMA = 1.5f
        private const val LR = HslTable.LUMA_R
        private const val LG = HslTable.LUMA_G
        private const val LB = HslTable.LUMA_B
        private const val INV_LG = 1f / HslTable.LUMA_G

        private fun smooth(t: Float): Float = if (t <= 0f) 0f else if (t >= 1f) 1f else t * t * (3f - 2f * t)

        /**
         * Pesos de sombras, medios y luces para la luminancia [t] (0..1): suman 1, son continuos
         * y no negativos. Balance > 0 da más rango a las luces; Mezcla ensancha las transiciones.
         */
        fun weights(t: Float, blend: Float, balance: Float, out: FloatArray) {
            val shift = -0.2f * balance / 100f
            val c1 = 0.25f + shift
            val c2 = 0.75f + shift
            val w = 0.25f * (0.15f + 0.85f * blend / 100f)
            val ws = 1f - smooth((t - (c1 - w)) / (2f * w))
            val wh = smooth((t - (c2 - w)) / (2f * w))
            out[0] = ws
            out[1] = max(0f, 1f - ws - wh)
            out[2] = wh
        }

        /** Módulo del tinte para una saturación 0..100. */
        fun chromaAmount(saturation: Float): Float =
            MAX_CHROMA * (saturation.coerceIn(0f, 100f) / 100f).pow(SATURATION_GAMMA)

        /**
         * Dirección unitaria (u, v) del tono [hue] en grados: la del color puro de ese tono
         * (rojo 0°, amarillo 60°, verde 120°…), igual que en la rueda de la interfaz.
         */
        fun hueDirection(hue: Float): FloatArray {
            val rgb = pureHue(hue)
            val y = LR * rgb[0] + LG * rgb[1] + LB * rgb[2]
            val u = rgb[2] - y
            val v = rgb[0] - y
            val n = sqrt(u * u + v * v).let { if (it == 0f) 1f else it }
            return floatArrayOf(u / n, v / n)
        }

        /** Color puro (saturación y valor máximos) de un tono, en 0..1. */
        fun pureHue(hue: Float): FloatArray {
            val h = ((hue % 360f) + 360f) % 360f / 60f
            fun f(n: Float): Float {
                val k = (n + h) % 6f
                return 1f - max(0f, min(min(k, 4f - k), 1f))
            }
            return floatArrayOf(f(5f), f(3f), f(1f))
        }
    }
}
