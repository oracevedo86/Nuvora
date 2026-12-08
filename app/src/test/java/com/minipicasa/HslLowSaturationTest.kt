// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Alpha 5.1: protección de colores poco saturados (blancos cálidos, beige, grises tintados)
 * frente al giro de tono y al aumento de saturación, sin cambiar pasteles ni pieles. Sin Android.
 */
class HslLowSaturationTest {

    private fun luma(c: FloatArray) = HslTable.LUMA_R * c[0] + HslTable.LUMA_G * c[1] + HslTable.LUMA_B * c[2]
    private fun chroma(c: FloatArray) = maxOf(c[0], c[1], c[2]) - minOf(c[0], c[1], c[2])

    /** Ángulo (grados) y radio del color en el plano de crominancia del motor. */
    private fun angle(c: FloatArray): Double { val y = luma(c); return Math.toDegrees(atan2((c[0] - y).toDouble(), (c[2] - y).toDouble())) }
    private fun radius(c: FloatArray): Double { val y = luma(c); return hypot((c[2] - y).toDouble(), (c[0] - y).toDouble()) }
    private fun angleDistance(a: Double, b: Double): Double { val d = abs(a - b) % 360.0; return minOf(d, 360.0 - d) }

    private fun apply(mix: HslMix, c: FloatArray): FloatArray {
        val out = FloatArray(3)
        return if (mix.table()!!.apply(c[0], c[1], c[2], out)) out else c.copyOf()
    }

    private fun maxDiff(a: FloatArray, b: FloatArray) = maxOf(abs(a[0] - b[0]), abs(a[1] - b[1]), abs(a[2] - b[2]))

    /** Mismo ajuste en los ocho colores: el resultado no depende del rango del píxel. */
    private fun all(adj: HslAdjust) = HslColor.values().fold(HslMix.Identity) { m, c -> m.with(c, adj) }

    private val warmWhites = listOf(
        floatArrayOf(250f, 244f, 232f), floatArrayOf(245f, 238f, 225f), floatArrayOf(255f, 250f, 240f),
        floatArrayOf(240f, 236f, 228f)
    )
    private val beiges = listOf(floatArrayOf(235f, 225f, 205f), floatArrayOf(225f, 212f, 192f), floatArrayOf(214f, 204f, 186f))
    private val tintedGrays = listOf(floatArrayOf(200f, 195f, 188f), floatArrayOf(128f, 124f, 118f), floatArrayOf(60f, 58f, 54f), floatArrayOf(180f, 182f, 190f))
    private val lightSkins = listOf(floatArrayOf(241f, 194f, 167f), floatArrayOf(232f, 190f, 160f), floatArrayOf(255f, 205f, 178f), floatArrayOf(224f, 172f, 140f))
    private val pastels = listOf(
        floatArrayOf(255f, 200f, 215f), floatArrayOf(200f, 230f, 255f), floatArrayOf(190f, 245f, 205f),
        floatArrayOf(255f, 240f, 180f), floatArrayOf(220f, 200f, 255f)
    )

    private val extremes = listOf(
        HslAdjust(hue = 100f), HslAdjust(hue = -100f), HslAdjust(saturation = 100f),
        HslAdjust(hue = 100f, saturation = 100f), HslAdjust(hue = -100f, saturation = 100f)
    )

    /**
     * Referencia sin protección (Alpha 5) para colores con croma ≥ 26: giro y escala completos.
     * Fuera de la gama el motor comprime, así que se usa sólo donde no hace falta.
     */
    private fun unprotected(c: FloatArray, adj: HslAdjust): FloatArray {
        val y = luma(c); val u = c[2] - y; val v = c[0] - y
        val a = Math.toRadians(adj.hue / 100.0 * HslTable.MAX_HUE_DEGREES)
        val sc = 1.0 + adj.saturation / 100.0
        val u1 = sc * (cos(a) * u - sin(a) * v); val v1 = sc * (sin(a) * u + cos(a) * v)
        val r = y + v1; val b = y + u1; val g = (y - HslTable.LUMA_R * r - HslTable.LUMA_B * b) / HslTable.LUMA_G
        return floatArrayOf(r.toFloat(), g.toFloat(), b.toFloat())
    }

    /** Alpha 5: giro y escala mezclados sólo con el factor de croma (2..26). Sin gama. */
    private fun alpha5(c: FloatArray, adj: HslAdjust): FloatArray {
        val k = HslTable.chromaFactor(chroma(c))
        val y = luma(c); val u = c[2] - y; val v = c[0] - y
        val a = Math.toRadians(adj.hue / 100.0 * HslTable.MAX_HUE_DEGREES)
        val sc = 1.0 + adj.saturation / 100.0
        val u1 = u + k * (sc * (cos(a) * u - sin(a) * v) - u); val v1 = v + k * (sc * (sin(a) * u + cos(a) * v) - v)
        val r = y + v1; val b = y + u1; val g = (y - HslTable.LUMA_R * r - HslTable.LUMA_B * b) / HslTable.LUMA_G
        return floatArrayOf(r.toFloat(), g.toFloat(), b.toFloat())
    }

    @Test
    fun factor_limitesYOrden() {
        assertEquals(0f, HslTable.protectFactor(0f), 0f)
        assertEquals(0f, HslTable.protectFactor(HslTable.NEUTRAL_CHROMA), 0f)
        assertEquals(1f, HslTable.protectFactor(HslTable.PROTECT_CHROMA), 0f)
        assertEquals(1f, HslTable.protectFactor(200f), 0f)
        var prev = 0f
        var ch = 0f
        while (ch <= 60f) {
            val p = HslTable.protectFactor(ch)
            assertTrue("monótono en $ch", p >= prev)
            assertTrue("nunca mayor que el factor de croma en $ch", p <= HslTable.chromaFactor(ch) + 1e-6f)
            prev = p
            ch += 0.05f
        }
    }

    @Test
    fun blancosCalidosYGrisesTintados_noViranConAjustesExtremos() {
        for (c in warmWhites + tintedGrays) for (adj in extremes) {
            val o = apply(all(adj), c)
            val p = HslTable.protectFactor(chroma(c))
            // El giro es como mucho la parte protegida de 30°, y el croma crece como mucho en p.
            if (radius(c) > 1.0) {
                val turn = angleDistance(angle(c), angle(o))
                assertTrue("${c.toList()} $adj: giro $turn°", turn <= HslTable.MAX_HUE_DEGREES * p + 0.5)
            }
            assertTrue("${c.toList()} $adj: croma ${radius(o)} vs ${radius(c)}", radius(o) <= radius(c) * (1.0 + p) + 0.05)
            assertTrue("${c.toList()} $adj: cambio ${maxDiff(o, c)}", maxDiff(o, c) <= 6f)
            // Frente a Alpha 5 (sólo el factor de croma), el cambio se reduce a menos de la mitad.
            val before = alpha5(c, adj)
            if (before.all { it in 1f..254f }) assertTrue("${c.toList()} $adj: ${maxDiff(o, c)} vs ${maxDiff(before, c)}", maxDiff(o, c) <= 0.5f * maxDiff(before, c) + 0.05f)
            assertEquals(luma(c), luma(o), 0.01f)
        }
    }

    @Test
    fun beige_cambiaMenosQueSinProteccion() {
        for (c in beiges) for (adj in extremes) {
            val o = apply(all(adj), c)
            val reference = unprotected(c, adj)
            assertTrue("${c.toList()} $adj", maxDiff(o, c) < maxDiff(reference, c))
            assertEquals(luma(c), luma(o), 0.01f)
        }
    }

    @Test
    fun pastelesYPieles_comoAntesDesdeCroma48() {
        // Donde el resultado no se acerca al borde de la gama (allí el motor comprime igual que
        // en Alpha 5 y la referencia simple no vale), debe coincidir con el giro y la escala completos.
        val moderate = listOf(HslAdjust(hue = 60f), HslAdjust(hue = -60f), HslAdjust(saturation = 20f), HslAdjust(hue = 40f, saturation = -50f))
        for (c in lightSkins + pastels) {
            assertTrue("${c.toList()} es croma ≥ 48", chroma(c) >= HslTable.PROTECT_CHROMA)
            for (adj in moderate) {
                val o = apply(all(adj), c)
                val reference = unprotected(c, adj)
                val yr = luma(reference)
                val inside = HslTable.gamutRatio(yr, reference[2] - yr, reference[0] - yr) <= HslTable.KNEE
                if (inside) assertTrue("${c.toList()} $adj: ${o.toList()} vs ${reference.toList()}", maxDiff(o, reference) < 0.05f)
            }
        }
    }

    @Test
    fun reduccionDeSaturacion_sinCambios() {
        // Desaturar sigue usando sólo el factor de croma (como en Alpha 5).
        for (c in warmWhites + beiges + tintedGrays + lightSkins + pastels) for (s in listOf(-100f, -50f)) {
            val o = apply(all(HslAdjust(saturation = s)), c)
            val k = HslTable.chromaFactor(chroma(c))
            assertEquals("${c.toList()} s=$s", radius(c) * (1.0 + k * s / 100.0), radius(o), 0.05)
        }
        // El beige con −100 queda gris.
        for (c in beiges) assertTrue(chroma(apply(all(HslAdjust(saturation = -100f)), c)) < 0.05f)
    }

    @Test
    fun continuidad_rampaDeCromaSinSaltos() {
        // Del gris al color pleno, en tonos cálidos (piel/beige) y fríos: cada paso de 0,25 de
        // croma cambia el resultado poco, y un paso 16 veces menor da un cambio mucho menor.
        val mixes = extremes.map { all(it) } + all(HslAdjust(-100f, 100f, 100f)) + all(HslAdjust(100f, -100f, -100f))
        for (mix in mixes) for (dir in listOf(floatArrayOf(1f, 0.5f, 0f), floatArrayOf(1f, 0.8f, 0.4f), floatArrayOf(0f, 0.4f, 1f))) for (y0 in listOf(120f, 200f, 235f)) {
            val yd = luma(dir)
            fun color(ch: Float) = FloatArray(3) { y0 + ch * (dir[it] - yd) }
            var prev = apply(mix, color(0f))
            var ch = 0.25f
            while (ch <= 80f && color(ch).all { it in 0f..255f }) {
                val cur = apply(mix, color(ch))
                val jump = maxDiff(cur, prev)
                assertTrue("$mix croma $ch: salto $jump", jump < 2.5f)
                val tiny = maxDiff(apply(mix, color(ch - 0.25f + 0.25f / 16f)), prev)
                assertTrue("$mix croma $ch: $tiny vs $jump", tiny <= jump / 4f + 0.05f)
                prev = cur
                ch += 0.25f
            }
        }
    }

    @Test
    fun bypassYGrises_intactos() {
        assertNull(HslMix.Identity.table())
        val out = FloatArray(3)
        for (adj in extremes) {
            val t = all(adj).table()!!
            for (v in 0..255) assertTrue(!t.apply(v.toFloat(), v.toFloat(), v.toFloat(), out))
        }
    }
}
