// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin

/**
 * Mezcla de colores HSL (Alpha 5): tono, saturación y luminosidad por rango de color.
 *
 * Cómo se aplica a un píxel (ver [HslTable.apply]):
 * 1. Pertenencia: se calcula una sola vez, del píxel original, su tono (0..360°) y su croma
 *    (máximo − mínimo). Ningún ajuste se aplica antes de conocerla, así que los tres no se
 *    influyen entre sí ni se acumulan.
 * 2. Rangos: el tono reparte el píxel entre los dos centros vecinos con pesos de coseno que
 *    suman 1 (transición suave, también entre magenta y rojo al cruzar 360°). Los ajustes de
 *    esos dos colores se mezclan con esos pesos; la mezcla está precalculada en una tabla.
 * 3. Neutros: todo se escala por un factor de croma: un gris (croma ≤ 2) no cambia en
 *    absoluto y los casi grises cambian de forma gradual. Lo que cambia el color (giro de tono
 *    y aumento de saturación) usa además una protección más amplia ([HslTable.protectFactor],
 *    hasta croma 48): blancos cálidos, beige claro y grises tintados no viran ni se tiñen con
 *    ajustes extremos, y pasteles y pieles (croma mayor) se editan como antes.
 * 4. Ajuste en el plano de crominancia, alrededor del eje gris y con la luma del motor
 *    (0,299 R + 0,587 G + 0,114 B):
 *    - tono: rotación de hasta ±30°, que conserva la luma;
 *    - saturación: escala de la crominancia entre 0 y 2 veces, que conserva la luma;
 *    - luminosidad: desplaza la luma hacia negro o blanco, hasta un 50 %.
 *    Si el resultado se saldría de la gama, la crominancia se comprime con una rodilla suave
 *    (sin cambiar luma ni tono): no hay recortes por canal, que cambiarían el color.
 */
enum class HslColor(val id: String, val centerDegrees: Float) {
    RED("red", 0f),
    ORANGE("orange", 30f),
    YELLOW("yellow", 60f),
    GREEN("green", 120f),
    AQUA("aqua", 180f),
    BLUE("blue", 240f),
    PURPLE("purple", 270f),
    MAGENTA("magenta", 300f);

    companion object {
        fun fromId(id: String): HslColor? = values().firstOrNull { it.id == id }
    }
}

/** Ajuste de un color: los tres valores van de −100 a +100; 0 es neutro. */
data class HslAdjust(val hue: Float = 0f, val saturation: Float = 0f, val luminance: Float = 0f) {
    val isNeutral: Boolean get() = hue == 0f && saturation == 0f && luminance == 0f

    override fun toString(): String = "HslAdjust(hue=$hue, saturation=$saturation, luminance=$luminance)"

    companion object {
        val Neutral = HslAdjust()
        const val MIN = -100f
        const val MAX = 100f
    }
}

/** Los ocho ajustes, en el orden de [HslColor]. */
data class HslMix(val adjustments: List<HslAdjust> = List(COLOR_COUNT) { HslAdjust.Neutral }) {
    init {
        require(adjustments.size == COLOR_COUNT) { "HslMix necesita $COLOR_COUNT ajustes" }
    }

    val isIdentity: Boolean get() = adjustments.all { it.isNeutral }

    operator fun get(color: HslColor): HslAdjust = adjustments[color.ordinal]

    fun with(color: HslColor, adjust: HslAdjust): HslMix =
        HslMix(adjustments.toMutableList().also { it[color.ordinal] = adjust })

    /** Tabla precalculada para el motor, o null si todo es neutro (bypass: sin coste). */
    fun table(): HslTable? = if (isIdentity) null else HslTable(this)

    /** Sólo los colores modificados, para que el texto sea legible. */
    override fun toString(): String =
        HslColor.values().filter { !get(it).isNeutral }.joinToString(", ", "HslMix(", ")") { "${it.id}=${get(it)}" }

    companion object {
        private const val COLOR_COUNT = 8
        val Identity = HslMix()
    }
}

/**
 * Pertenencia a los rangos: pesos de los ocho colores para un tono (grados). Como mucho dos
 * son distintos de cero y siempre suman 1. Con coseno entre centros vecinos la transición es
 * continua y suave (sin pendiente en los centros).
 */
object HslRanges {
    private val centers = HslColor.values().map { it.centerDegrees }

    fun weights(hueDegrees: Float): FloatArray {
        val w = FloatArray(centers.size)
        val h = wrap(hueDegrees)
        // Tramo [c_i, c_{i+1}); el último va de magenta (300°) a rojo (360°).
        var i = centers.lastIndex
        for (k in 0 until centers.lastIndex) if (h >= centers[k] && h < centers[k + 1]) { i = k; break }
        val start = centers[i]
        val end = if (i == centers.lastIndex) centers[0] + 360f else centers[i + 1]
        val t = (h - start) / (end - start)
        val a = (0.5 * (1.0 + cos(PI * t))).toFloat()
        w[i] = a
        w[(i + 1) % centers.size] += 1f - a
        return w
    }

    fun wrap(h: Float): Float {
        val r = h - 360f * floor(h / 360f)
        return if (r >= 360f) 0f else r
    }
}

/**
 * Mezcla precalculada por tono: para cada una de [SIZE] posiciones del círculo, la matriz de
 * rotación y escala de la crominancia y el desplazamiento de luminosidad.
 */
class HslTable internal constructor(mix: HslMix) {
    private val rotCos = FloatArray(SIZE)
    private val rotSin = FloatArray(SIZE)
    private val scale = FloatArray(SIZE)
    private val lightness = FloatArray(SIZE)
    /** false donde la mezcla es neutra: esos tonos no se tocan (exactos y sin coste). */
    private val active = BooleanArray(SIZE)

    init {
        val colors = HslColor.values()
        for (i in 0 until SIZE) {
            val w = HslRanges.weights(i * 360f / SIZE)
            var dh = 0f
            var ds = 0f
            var dl = 0f
            for (c in colors) {
                val wc = w[c.ordinal]
                if (wc == 0f) continue
                val adj = mix[c]
                dh += wc * adj.hue.coerceIn(HslAdjust.MIN, HslAdjust.MAX)
                ds += wc * adj.saturation.coerceIn(HslAdjust.MIN, HslAdjust.MAX)
                dl += wc * adj.luminance.coerceIn(HslAdjust.MIN, HslAdjust.MAX)
            }
            val angle = dh / 100.0 * MAX_HUE_DEGREES * PI / 180.0
            val scale = 1.0 + ds / 100.0
            rotCos[i] = cos(angle).toFloat()
            rotSin[i] = sin(angle).toFloat()
            this.scale[i] = scale.toFloat()
            lightness[i] = dl / 100f * MAX_LIGHTNESS
            active[i] = dh != 0f || ds != 0f || dl != 0f
        }
    }

    /**
     * Aplica la mezcla a un color (0..255 por canal) y deja el resultado en [out].
     * Devuelve false (y no escribe) si el píxel queda igual: gris, o de un tono sin ajustes.
     */
    fun apply(r: Float, g: Float, b: Float, out: FloatArray): Boolean {
        val max = if (r > g) (if (r > b) r else b) else (if (g > b) g else b)
        val min = if (r < g) (if (r < b) r else b) else (if (g < b) g else b)
        val chroma = max - min
        if (chroma <= NEUTRAL_CHROMA) return false

        // 1. Pertenencia, del píxel original: tono HSV en [0, 360).
        var hue = when (max) {
            r -> 60f * ((g - b) / chroma)
            g -> 60f * ((b - r) / chroma) + 120f
            else -> 60f * ((r - g) / chroma) + 240f
        }
        if (hue < 0f) hue += 360f
        var index = (hue * (SIZE / 360f) + 0.5f).toInt()
        if (index >= SIZE) index -= SIZE
        if (!active[index]) return false
        val k = chromaFactor(chroma)
        val p = protectFactor(chroma)

        // 2. Plano de crominancia alrededor del eje gris: u = B − Y, v = R − Y.
        val y = LUMA_R * r + LUMA_G * g + LUMA_B * b
        val u = b - y
        val v = r - y
        val c = rotCos[index]
        val s = rotSin[index]
        // Giro de tono, mezclado con el original según la protección de colores poco saturados.
        val ur = u + p * ((c * u - s * v) - u)
        val vr = v + p * ((s * u + c * v) - v)
        // Saturación: el aumento también usa la protección; la reducción, el factor de croma
        // (desaturar un beige o un blanco cálido sigue funcionando como antes).
        val sc = scale[index]
        val se = 1f + (if (sc > 1f) p else k) * (sc - 1f)
        val u1 = se * ur
        val v1 = se * vr
        val l = k * lightness[index]
        val y1 = if (l >= 0f) y + l * (255f - y) else y + l * y

        // 3. Gama: comprime la crominancia (no recorta canales) si se saldría. La mayoría de
        //    los píxeles queda por debajo de la rodilla y no necesita más cálculo.
        val q1 = gamutRatio(y1, u1, v1)
        var f = 1f
        if (q1 > KNEE) {
            val q0 = gamutRatio(y, u, v)
            val limit = if (q0 > KNEE) q0 else KNEE
            if (q1 > limit) {
                val q = if (limit >= 1f) 1f else limit + (1f - limit) * (1f - exp(-(q1 - limit) / (1f - limit)))
                f = q / q1
            }
        }
        val ro = y1 + v1 * f
        val bo = y1 + u1 * f
        val go = (y1 - LUMA_R * ro - LUMA_B * bo) * INV_LUMA_G
        out[0] = if (ro < 0f) 0f else if (ro > 255f) 255f else ro
        out[1] = if (go < 0f) 0f else if (go > 255f) 255f else go
        out[2] = if (bo < 0f) 0f else if (bo > 255f) 255f else bo
        return true
    }

    companion object {
        const val SIZE = 1024
        const val MAX_HUE_DEGREES = 30f
        const val MAX_LIGHTNESS = 0.5f
        /** Croma (0..255) hasta la que un píxel se considera gris y no se toca. */
        const val NEUTRAL_CHROMA = 2f
        /** Croma a partir de la cual el ajuste se aplica completo. */
        const val FULL_CHROMA = 26f
        /**
         * Croma a partir de la cual el giro de tono y el aumento de saturación se aplican
         * completos (Alpha 5.1). Por debajo quedan blancos cálidos, beige claro y grises
         * tintados; por encima, pasteles y pieles.
         */
        const val PROTECT_CHROMA = 48f
        /** Fracción de la gama a partir de la cual se comprime la crominancia. */
        const val KNEE = 0.85f
        const val LUMA_R = 0.299f
        const val LUMA_G = 0.587f
        const val LUMA_B = 0.114f
        private const val INV_LUMA_G = 1f / LUMA_G
        private const val INV_CHROMA_RAMP = 1f / (FULL_CHROMA - NEUTRAL_CHROMA)
        private const val INV_PROTECT_RAMP = 1f / (PROTECT_CHROMA - NEUTRAL_CHROMA)

        /** 0 en los grises, 1 desde [FULL_CHROMA]; transición suave (smoothstep). */
        fun chromaFactor(chroma: Float): Float {
            if (chroma >= FULL_CHROMA) return 1f
            if (chroma <= NEUTRAL_CHROMA) return 0f
            val t = (chroma - NEUTRAL_CHROMA) * INV_CHROMA_RAMP
            return t * t * (3f - 2f * t)
        }

        /**
         * Protección de colores poco saturados para el giro de tono y el aumento de saturación:
         * 0 en los grises, 1 desde [PROTECT_CHROMA], smoothstep entre medio. Nunca es mayor que
         * [chromaFactor], así que sólo reduce el efecto.
         */
        fun protectFactor(chroma: Float): Float {
            if (chroma >= PROTECT_CHROMA) return 1f
            if (chroma <= NEUTRAL_CHROMA) return 0f
            val t = (chroma - NEUTRAL_CHROMA) * INV_PROTECT_RAMP
            return t * t * (3f - 2f * t)
        }

        /**
         * Qué fracción de la gama ocupa la crominancia (u, v) con luma y: 1 = justo en el
         * borde, > 1 = algún canal saldría de 0..255.
         */
        fun gamutRatio(y: Float, u: Float, v: Float): Float {
            val dr = v
            val db = u
            val dg = -(LUMA_R * dr + LUMA_B * db) * INV_LUMA_G
            // Mayor desplazamiento hacia arriba y hacia abajo entre los tres canales.
            // (comparaciones simples: maxOf/minOf de Float tratan NaN y −0 y son más lentos)
            var upMove = if (dr > dg) dr else dg
            if (db > upMove) upMove = db
            var lowest = if (dr < dg) dr else dg
            if (db < lowest) lowest = db
            val downMove = -lowest
            val up = 255f - y
            var q = 0f
            if (upMove > 0f) q = if (up <= 1e-3f) Float.MAX_VALUE else upMove / up
            if (downMove > 0f) {
                val qd = if (y <= 1e-3f) Float.MAX_VALUE else downMove / y
                if (qd > q) q = qd
            }
            return q
        }
    }
}
