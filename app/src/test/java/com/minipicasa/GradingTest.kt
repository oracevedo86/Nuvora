// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/** Gradación de color (Alpha 6): pesos, tinte, gama, continuidad y saneado. Sin Android. */
class GradingTest {

    private fun luma(c: FloatArray) = HslTable.LUMA_R * c[0] + HslTable.LUMA_G * c[1] + HslTable.LUMA_B * c[2]
    private fun u(c: FloatArray) = c[2] - luma(c)
    private fun v(c: FloatArray) = c[0] - luma(c)
    private fun chroma(c: FloatArray) = hypot(u(c), v(c))
    private fun maxDiff(a: FloatArray, b: FloatArray) = maxOf(abs(a[0] - b[0]), abs(a[1] - b[1]), abs(a[2] - b[2]))
    private fun angleDeg(u: Float, v: Float) = Math.toDegrees(atan2(v.toDouble(), u.toDouble()))
    private fun angleDistance(a: Double, b: Double): Double { val d = abs(a - b) % 360.0; return minOf(d, 360.0 - d) }

    private fun grade(g: ColorGrading, c: FloatArray): FloatArray {
        val out = FloatArray(3)
        val t = g.table() ?: return c.copyOf()
        t.apply(c[0], c[1], c[2], out)
        return out
    }
    private fun gray(v: Float) = floatArrayOf(v, v, v)
    private fun tone(h: Float, s: Float, l: Float = 0f) = GradingTone(h, s, l)

    private val shadowsCool = ColorGrading(shadows = tone(210f, 50f))
    private val highlightsWarm = ColorGrading(highlights = tone(40f, 50f))
    private val midMagenta = ColorGrading(midtones = tone(300f, 50f))
    private val extreme = ColorGrading(shadows = tone(200f, 100f, 100f), midtones = tone(330f, 100f, -100f), highlights = tone(50f, 100f, 100f), blend = 100f, balance = 100f)

    // ---------- Pesos, Mezcla y Balance ----------

    @Test
    fun pesos_sumanUnoNoNegativosYContinuos() {
        val w = FloatArray(3)
        val prev = FloatArray(3)
        for (blend in listOf(0f, 25f, 50f, 75f, 100f)) for (balance in listOf(-100f, -50f, 0f, 50f, 100f)) {
            GradingTable.weights(0f, blend, balance, prev)
            for (i in 1..4096) {
                GradingTable.weights(i / 4096f, blend, balance, w)
                assertEquals(1f, w[0] + w[1] + w[2], 1e-5f)
                assertTrue(w.all { it >= 0f })
                for (k in 0..2) assertTrue("salto en $blend/$balance", abs(w[k] - prev[k]) < 0.02f)
                w.copyInto(prev)
            }
            // Extremos: negro es sombra y blanco es luz (salvo balance extremo con mezcla máxima).
            GradingTable.weights(0f, blend, balance, w); assertTrue(w[0] > 0.5f)
            GradingTable.weights(1f, blend, balance, w); assertTrue(w[2] > 0.5f)
        }
    }

    /** Luminancia (0..1) donde el peso de sombras (o de luces) vale 0,5. */
    private fun crossover(blend: Float, balance: Float, shadows: Boolean): Float {
        val w = FloatArray(3)
        var lo = if (shadows) 0f else 0.3f
        var hi = if (shadows) 0.7f else 1f
        repeat(60) {
            val m = (lo + hi) / 2f
            GradingTable.weights(m, blend, balance, w)
            val above = if (shadows) w[0] > 0.5f else w[2] < 0.5f
            if (above) lo = m else hi = m
        }
        return (lo + hi) / 2f
    }

    /** Ancho (en luminancia) de la transición sombras→medios: donde el peso de sombras va de 0,95 a 0,05. */
    private fun transitionWidth(blend: Float, balance: Float): Float {
        val w = FloatArray(3)
        var start = -1f; var end = -1f
        for (i in 0..10000) {
            val t = i / 10000f
            GradingTable.weights(t, blend, balance, w)
            if (start < 0f && w[0] < 0.95f) start = t
            if (end < 0f && w[0] < 0.05f) end = t
        }
        return end - start
    }

    @Test
    fun mezcla_ensanchaSinMoverLosCortes() {
        val c1 = crossover(50f, 0f, true)
        val c2 = crossover(50f, 0f, false)
        var prevWidth = 0f
        for (blend in listOf(0f, 25f, 50f, 75f, 100f)) {
            assertEquals(c1, crossover(blend, 0f, true), 1e-3f)
            assertEquals(c2, crossover(blend, 0f, false), 1e-3f)
            val width = transitionWidth(blend, 0f)
            assertTrue("mezcla $blend: ancho $width > $prevWidth", width > prevWidth)
            prevWidth = width
        }
        assertEquals(0.25f, c1, 1e-3f)
        assertEquals(0.75f, c2, 1e-3f)
    }

    @Test
    fun balance_mueveLosCortesSinCambiarElAncho() {
        val width = transitionWidth(50f, 0f)
        var prevC1 = 1f
        for (balance in listOf(-100f, -50f, 0f, 50f, 100f)) {
            // (con |balance| > 50 la transición de sombras empieza antes de 0 y se ve recortada)
            if (abs(balance) <= 50f) assertEquals(width, transitionWidth(50f, balance), 2e-3f)
            val c1 = crossover(50f, balance, true)
            assertTrue("balance $balance mueve el corte hacia abajo", c1 < prevC1)
            prevC1 = c1
        }
        // Balance positivo: más rango para las luces en los medios-altos.
        val w0 = FloatArray(3); val w1 = FloatArray(3)
        GradingTable.weights(0.65f, 50f, 0f, w0)
        GradingTable.weights(0.65f, 50f, 60f, w1)
        assertTrue(w1[2] > w0[2])
    }

    // ---------- Bypass y saneado ----------

    @Test
    fun neutro_sinTabla() {
        assertNull(ColorGrading.Default.table())
        // Tono sin saturación, Mezcla y Balance solos: no cambian la imagen.
        assertNull(ColorGrading(shadows = tone(200f, 0f), midtones = tone(30f, 0f), blend = 90f, balance = -40f).table())
        assertTrue(ColorGrading.Default.isDefault)
        assertTrue(!ColorGrading(blend = 60f).isDefault)
    }

    @Test
    fun valoresInvalidos_seSanean() {
        val bad = ColorGrading(
            shadows = GradingTone(Float.NaN, 150f, -300f),
            midtones = GradingTone(720f, -5f, Float.POSITIVE_INFINITY),
            highlights = GradingTone(-30f, 40f, 20f),
            blend = Float.NaN, balance = 500f
        ).sanitizedGrading()
        assertEquals(GradingTone(0f, 100f, -100f), bad.shadows)
        assertEquals(GradingTone(0f, 0f, 0f), bad.midtones)
        assertEquals(GradingTone(330f, 40f, 20f), bad.highlights)
        assertEquals(50f, bad.blend, 0f)
        assertEquals(100f, bad.balance, 0f)
        // 360 es válido (equivale a 0) y lo válido no cambia.
        val ok = ColorGrading(shadows = tone(360f, 20f))
        assertTrue(ok.sanitizedGrading() === ok)
    }

    // ---------- Tinte ----------

    @Test
    fun tono_esCircular() {
        val c = gray(60f)
        val at0 = grade(ColorGrading(shadows = tone(0f, 60f)), c)
        val at360 = grade(ColorGrading(shadows = tone(360f, 60f)), c)
        assertArrayEquals(at0, at360, 0f)
        // 359,9° y 0,1° casi iguales; el tinte gira de forma continua alrededor del círculo.
        assertTrue(maxDiff(grade(ColorGrading(shadows = tone(359.9f, 60f)), c), grade(ColorGrading(shadows = tone(0.1f, 60f)), c)) < 0.1f)
        var prev = grade(ColorGrading(shadows = tone(0f, 60f)), c)
        for (h in 1..360) {
            val cur = grade(ColorGrading(shadows = tone(h.toFloat(), 60f)), c)
            assertTrue("tono $h", maxDiff(cur, prev) < 1f)
            prev = cur
        }
    }

    @Test
    fun grises_seTinenEnLaDireccionDelTono() {
        for (h in listOf(0f, 40f, 120f, 210f, 300f)) {
            val out = grade(ColorGrading(midtones = tone(h, 40f)), gray(128f))
            val d = GradingTable.hueDirection(h)
            assertTrue("tono $h: tiñe", chroma(out) > 5f)
            assertTrue("tono $h: dirección", angleDistance(angleDeg(u(out), v(out)), angleDeg(d[0], d[1])) < 1.0)
            assertEquals(128f, luma(out), 0.01f)
        }
        // El tono 0° tiñe de rojo, 120° de verde y 240° de azul.
        val red = grade(ColorGrading(midtones = tone(0f, 60f)), gray(128f)); assertTrue(red[0] > red[1] && red[0] > red[2])
        val green = grade(ColorGrading(midtones = tone(120f, 60f)), gray(128f)); assertTrue(green[1] > green[0] && green[1] > green[2])
        val blue = grade(ColorGrading(midtones = tone(240f, 60f)), gray(128f)); assertTrue(blue[2] > blue[0] && blue[2] > blue[1])
    }

    @Test
    fun ajustesModerados_sinDominantesFuertes() {
        // Saturación 25 desplaza como mucho 60 × 0,25^1,5 = 7,5 niveles; 50, unos 21.
        for (c in listOf(gray(40f), gray(128f), gray(220f), floatArrayOf(224f, 172f, 140f))) {
            val o25 = grade(ColorGrading(shadows = tone(210f, 25f), midtones = tone(30f, 25f), highlights = tone(50f, 25f)), c)
            assertTrue(hypot(u(o25) - u(c), v(o25) - v(c)) <= 7.5f + 0.01f)
            val o50 = grade(ColorGrading(midtones = tone(30f, 50f)), c)
            assertTrue(hypot(u(o50) - u(c), v(o50) - v(c)) <= GradingTable.chromaAmount(50f) + 0.01f)
        }
        assertEquals(7.5f, GradingTable.chromaAmount(25f), 0.01f)
        assertEquals(60f, GradingTable.chromaAmount(100f), 0f)
    }

    // ---------- Rangos ----------

    @Test
    fun rangos_independientes() {
        val dark = gray(20f); val mid = gray(128f); val bright = gray(235f)
        // Sombras: tiñen lo oscuro, casi nada lo claro; luces al revés; medios, sobre todo el centro.
        assertTrue(chroma(grade(shadowsCool, dark)) > 8f)
        assertTrue(chroma(grade(shadowsCool, bright)) < 0.01f)
        assertTrue(chroma(grade(highlightsWarm, bright)) > 8f)
        assertTrue(chroma(grade(highlightsWarm, dark)) < 0.01f)
        assertTrue(chroma(grade(midMagenta, mid)) > chroma(grade(midMagenta, dark)))
        assertTrue(chroma(grade(midMagenta, mid)) > chroma(grade(midMagenta, bright)))
        // Cambiar un rango no altera lo que hace otro donde ese otro no pesa.
        val both = ColorGrading(shadows = shadowsCool.shadows, highlights = highlightsWarm.highlights)
        assertTrue(maxDiff(grade(both, bright), grade(highlightsWarm, bright)) < 0.01f)
        assertTrue(maxDiff(grade(both, dark), grade(shadowsCool, dark)) < 0.01f)
    }

    @Test
    fun rangos_seSumanDondeSeSolapan() {
        // Sin luminosidad y dentro de la gama, el tinte combinado es la suma de los tintes.
        val c = gray(80f) // sombras y medios se solapan aquí
        val combined = ColorGrading(shadows = tone(210f, 40f), midtones = tone(30f, 30f), highlights = tone(60f, 40f))
        val o = grade(combined, c)
        var su = 0f; var sv = 0f
        for (r in GradingRange.values()) {
            val single = grade(ColorGrading.Default.with(r, combined[r]), c)
            su += u(single) - u(c); sv += v(single) - v(c)
        }
        assertEquals(su, u(o) - u(c), 0.01f)
        assertEquals(sv, v(o) - v(c), 0.01f)
    }

    @Test
    fun luminosidadPorRango() {
        val lift = ColorGrading(shadows = tone(0f, 0f, 60f))
        assertTrue(luma(grade(lift, gray(30f))) > 60f)
        assertEquals(240f, luma(grade(lift, gray(240f))), 0.01f)
        val dim = ColorGrading(highlights = tone(0f, 0f, -60f))
        assertTrue(luma(grade(dim, gray(230f))) < 180f)
        assertEquals(15f, luma(grade(dim, gray(15f))), 0.01f)
    }

    // ---------- Continuidad, gama y extremos ----------

    @Test
    fun continuidad_sinBandasEnUnaRampa() {
        // Rampa de grises en pasos de 1/16 de nivel: el resultado cambia poco en cada paso y la
        // luminancia (sin ajustes de luminosidad) sigue siendo la de entrada.
        val gradings = listOf(shadowsCool, highlightsWarm, midMagenta,
            ColorGrading(shadows = tone(210f, 60f), midtones = tone(30f, 30f), highlights = tone(45f, 60f), blend = 0f),
            ColorGrading(shadows = tone(210f, 60f), highlights = tone(45f, 60f), blend = 100f, balance = -80f))
        for (g in gradings) {
            var prev = grade(g, gray(0f))
            var i = 1
            while (i <= 255 * 16) {
                val c = gray(i / 16f)
                val o = grade(g, c)
                assertTrue("$g en ${i / 16f}: salto ${maxDiff(o, prev)}", maxDiff(o, prev) < 0.6f)
                assertEquals(luma(c), luma(o), 0.02f)
                prev = o
                i++
            }
        }
    }

    @Test
    fun negrosYBlancosPuros_noTomanColorSinLuminosidad() {
        val strong = ColorGrading(shadows = tone(210f, 100f), midtones = tone(30f, 100f), highlights = tone(50f, 100f))
        assertArrayEquals(floatArrayOf(0f, 0f, 0f), grade(strong, gray(0f)), 1e-3f)
        assertArrayEquals(floatArrayOf(255f, 255f, 255f), grade(strong, gray(255f)), 1e-3f)
        // Con luminosidad salen del extremo y entonces sí se tiñen.
        val lifted = grade(strong.copy(shadows = tone(210f, 100f, 50f)), gray(0f))
        assertTrue(luma(lifted) > 30f && chroma(lifted) > 5f)
    }

    @Test
    fun extremos_dentroDeLaGamaConservandoLuminanciaYTono() {
        val rnd = java.util.Random(6)
        val tintOnly = extreme.copy(shadows = extreme.shadows.copy(luminance = 0f), midtones = extreme.midtones.copy(luminance = 0f), highlights = extreme.highlights.copy(luminance = 0f))
        repeat(4000) {
            val c = floatArrayOf(rnd.nextInt(256).toFloat(), rnd.nextInt(256).toFloat(), rnd.nextInt(256).toFloat())
            for (g in listOf(extreme, tintOnly)) {
                val o = grade(g, c)
                assertTrue(o.all { it in 0f..255f && !it.isNaN() })
            }
            // Sin luminosidad la compresión de gama no cambia la luminancia.
            val o = grade(tintOnly, c)
            assertEquals("${c.toList()}", luma(c), luma(o), 0.02f)
        }
        // Colores muy saturados: siguen dentro de la gama y no pierden su luminancia.
        for (c in listOf(floatArrayOf(255f, 0f, 0f), floatArrayOf(0f, 255f, 0f), floatArrayOf(0f, 0f, 255f), floatArrayOf(255f, 255f, 0f), floatArrayOf(255f, 0f, 255f))) {
            val o = grade(tintOnly, c)
            assertEquals(luma(c), luma(o), 0.02f)
        }
    }

    @Test
    fun compresion_conservaElTonoDelResultado() {
        // Donde comprime, sólo acorta la crominancia: el ángulo es el del color sin comprimir.
        val g = ColorGrading(highlights = tone(220f, 100f))
        val c = gray(245f)
        val o = grade(g, c)
        val d = GradingTable.hueDirection(220f)
        assertTrue(chroma(o) > 0.5f && chroma(o) < GradingTable.chromaAmount(100f))
        assertTrue(angleDistance(angleDeg(u(o), v(o)), angleDeg(d[0], d[1])) < 1.0)
    }

    @Test
    fun pieles_conAjustesModeradosCambianPoco() {
        val natural = ColorGrading(shadows = tone(200f, 15f), midtones = tone(30f, 10f), highlights = tone(40f, 20f))
        for (c in listOf(floatArrayOf(241f, 194f, 167f), floatArrayOf(224f, 172f, 140f), floatArrayOf(141f, 85f, 36f), floatArrayOf(255f, 224f, 196f))) {
            val o = grade(natural, c)
            assertTrue("${c.toList()}: ${maxDiff(o, c)}", maxDiff(o, c) < 8f)
            assertEquals(luma(c), luma(o), 0.02f)
        }
    }

    @Test
    fun determinista() {
        val g = ColorGrading(shadows = tone(210f, 37f, -12f), midtones = tone(31f, 18f), highlights = tone(44f, 52f, 9f), blend = 63f, balance = -21f)
        val a = g.table()!!; val b = g.table()!!
        val oa = FloatArray(3); val ob = FloatArray(3)
        for (v in 0..255 step 3) for (k in 0..255 step 17) {
            a.apply(v.toFloat(), k.toFloat(), (255 - v).toFloat(), oa)
            b.apply(v.toFloat(), k.toFloat(), (255 - v).toFloat(), ob)
            assertArrayEquals(oa, ob, 0f)
        }
    }
}
