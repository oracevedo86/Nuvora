// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.abs

/**
 * Mezcla HSL: pertenencia a los rangos, continuidad (también al cruzar 360°), neutros,
 * luma, gama y bypass. Sin Android.
 */
class HslTest {

    // ---- utilidades ----

    private fun hsv(h: Float, s: Float, v: Float): FloatArray {
        val c = v * s
        val hp = (h / 60f) % 6f
        val x = c * (1 - abs(hp % 2 - 1))
        val m = v - c
        val (r, g, b) = when {
            hp < 1 -> Triple(c, x, 0f); hp < 2 -> Triple(x, c, 0f); hp < 3 -> Triple(0f, c, x)
            hp < 4 -> Triple(0f, x, c); hp < 5 -> Triple(x, 0f, c); else -> Triple(c, 0f, x)
        }
        return floatArrayOf((r + m) * 255f, (g + m) * 255f, (b + m) * 255f)
    }

    private fun hueOf(c: FloatArray): Float {
        val (r, g, b) = Triple(c[0], c[1], c[2])
        val mx = maxOf(r, g, b); val mn = minOf(r, g, b); val ch = mx - mn
        var h = when (mx) { r -> 60f * ((g - b) / ch); g -> 60f * ((b - r) / ch) + 120f; else -> 60f * ((r - g) / ch) + 240f }
        if (h < 0) h += 360f
        return h
    }

    /** Distancia entre dos tonos en el círculo (0° y 360° son el mismo). */
    private fun hueDistance(a: Float, b: Float): Float { val d = abs(a - b) % 360f; return minOf(d, 360f - d) }

    private fun luma(c: FloatArray) = 0.299f * c[0] + 0.587f * c[1] + 0.114f * c[2]

    private fun apply(mix: HslMix, c: FloatArray): FloatArray {
        val out = FloatArray(3)
        return if (mix.table()!!.apply(c[0], c[1], c[2], out)) out else c.copyOf()
    }

    private fun maxDiff(a: FloatArray, b: FloatArray) = maxOf(abs(a[0] - b[0]), abs(a[1] - b[1]), abs(a[2] - b[2]))

    private fun single(color: HslColor, adj: HslAdjust) = HslMix.Identity.with(color, adj)

    private val strongMixes = listOf(
        single(HslColor.RED, HslAdjust(hue = 100f)),
        single(HslColor.RED, HslAdjust(saturation = -100f)),
        single(HslColor.ORANGE, HslAdjust(hue = -100f, saturation = 100f)),
        single(HslColor.MAGENTA, HslAdjust(luminance = -100f)),
        single(HslColor.BLUE, HslAdjust(hue = 60f, saturation = 80f, luminance = 70f)),
        HslColor.values().fold(HslMix.Identity) { m, c -> m.with(c, HslAdjust(100f, 100f, 100f)) }
    )

    // ---- pertenencia ----

    @Test
    fun pesos_sumanUnoYComoMuchoDosColores() {
        var h = 0f
        while (h < 360f) {
            val w = HslRanges.weights(h)
            assertEquals("suma en $h°", 1f, w.sum(), 1e-5f)
            assertTrue("más de dos colores en $h°", w.count { it > 0f } <= 2)
            h += 0.1f
        }
    }

    @Test
    fun pesos_enCadaCentroSoloEseColor() {
        for (c in HslColor.values()) {
            val w = HslRanges.weights(c.centerDegrees)
            assertEquals(c.name, 1f, w[c.ordinal], 1e-6f)
        }
    }

    @Test
    fun pesos_continuosAlCruzar360() {
        val before = HslRanges.weights(359.999f)
        val after = HslRanges.weights(0f)
        for (i in before.indices) assertEquals(before[i], after[i], 1e-3f)
        assertEquals(HslRanges.weights(-30f).toList(), HslRanges.weights(330f).toList())
        assertEquals(HslRanges.weights(390f).toList(), HslRanges.weights(30f).toList())
    }

    @Test
    fun pesos_rojoYMagentaSeRepartenEntre300y360() {
        val w = HslRanges.weights(330f)
        assertEquals(0.5f, w[HslColor.MAGENTA.ordinal], 1e-5f)
        assertEquals(0.5f, w[HslColor.RED.ordinal], 1e-5f)
    }

    // ---- bypass y neutros ----

    @Test
    fun neutro_sinTabla() {
        assertTrue(HslMix.Identity.isIdentity)
        assertNull("todo neutro: bypass", HslMix.Identity.table())
        assertNull(HslMix.Identity.with(HslColor.GREEN, HslAdjust.Neutral).table())
    }

    @Test
    fun grises_intactosConCualquierAjuste() {
        val out = FloatArray(3)
        for (mix in strongMixes) {
            val t = mix.table()!!
            for (v in 0..255) {
                val f = v.toFloat()
                assertFalse("gris $v", t.apply(f, f, f, out))
                // Casi grises (croma ≤ 2, ruido de JPEG): tampoco.
                assertFalse("casi gris $v", t.apply(f, (f + 1f).coerceAtMost(255f), (f + 2f).coerceAtMost(255f), out))
            }
        }
    }

    @Test
    fun casiGrises_cambianPocoYDeFormaGradual() {
        val mix = HslColor.values().fold(HslMix.Identity) { m, c -> m.with(c, HslAdjust(100f, 100f, 100f)) }
        var previous = 0f
        for (step in 0..30) {
            val c = floatArrayOf(128f + step, 128f, 128f)
            val change = maxDiff(apply(mix, c), c)
            if (step <= 2) assertEquals(0f, change, 0f)
            assertTrue("el cambio crece con la croma ($step)", change + 1e-3f >= previous * 0.5f)
            previous = change
        }
        assertTrue(HslTable.chromaFactor(2f) == 0f && HslTable.chromaFactor(26f) == 1f)
    }

    @Test
    fun coloresSinAjuste_exactos() {
        val mix = single(HslColor.BLUE, HslAdjust(hue = 100f, saturation = 100f, luminance = 100f))
        // Lejos del azul (rojo puro a amarillo): el píxel no se toca, ni por redondeo.
        val out = FloatArray(3)
        for (h in 0..90) assertFalse("tono $h", mix.table()!!.apply(hsv(h.toFloat(), 0.8f, 0.9f)[0], hsv(h.toFloat(), 0.8f, 0.9f)[1], hsv(h.toFloat(), 0.8f, 0.9f)[2], out))
    }

    // ---- efecto de cada ajuste ----

    @Test
    fun tono_rotaHastaUnos30GradosEnAmbosSentidos() {
        val red = hsv(0f, 0.8f, 0.85f)
        val plus = hueOf(apply(single(HslColor.RED, HslAdjust(hue = 100f)), red))
        val minus = hueOf(apply(single(HslColor.RED, HslAdjust(hue = -100f)), red))
        assertTrue("+100 lleva el rojo hacia el naranja: $plus", plus in 20f..35f)
        assertTrue("−100 lleva el rojo hacia el magenta: $minus", minus in 325f..340f)
    }

    @Test
    fun tonoYSaturacion_conservanLaLuminosidad() {
        val rnd = Random(7)
        repeat(20000) {
            val c = floatArrayOf(rnd.nextInt(256).toFloat(), rnd.nextInt(256).toFloat(), rnd.nextInt(256).toFloat())
            val mix = HslColor.values().fold(HslMix.Identity) { m, k ->
                m.with(k, HslAdjust(hue = rnd.nextInt(201) - 100f, saturation = rnd.nextInt(201) - 100f))
            }
            val o = apply(mix, c)
            assertEquals("luma de ${c.toList()}", luma(c), luma(o), 0.01f)
        }
    }

    @Test
    fun saturacionMenos100_dejaElColorEnGris() {
        val o = apply(single(HslColor.GREEN, HslAdjust(saturation = -100f)), hsv(120f, 0.7f, 0.6f))
        assertTrue(maxOf(o[0], o[1], o[2]) - minOf(o[0], o[1], o[2]) < 0.01f)
    }

    @Test
    fun luminosidad_oscureceYAclaraSinCambiarElTono() {
        val blue = hsv(230f, 0.6f, 0.7f)
        val dark = apply(single(HslColor.BLUE, HslAdjust(luminance = -100f)), blue)
        val light = apply(single(HslColor.BLUE, HslAdjust(luminance = 100f)), blue)
        assertTrue(luma(dark) < luma(blue) - 20f)
        assertTrue(luma(light) > luma(blue) + 20f)
        assertTrue(hueDistance(hueOf(blue), hueOf(dark)) < 3f)
        assertTrue(hueDistance(hueOf(blue), hueOf(light)) < 3f)
    }

    // ---- gama ----

    @Test
    fun gama_sinRecortesPorCanal() {
        // Ningún canal se recorta: si el ajuste sale de la gama se reduce la crominancia,
        // así que la luma y el tono se mantienen aunque se sature al máximo.
        val rnd = Random(11)
        val mix = HslColor.values().fold(HslMix.Identity) { m, c -> m.with(c, HslAdjust(saturation = 100f)) }
        repeat(20000) {
            val c = floatArrayOf(rnd.nextInt(256).toFloat(), rnd.nextInt(256).toFloat(), rnd.nextInt(256).toFloat())
            val o = apply(mix, c)
            assertTrue(o.all { it in 0f..255f })
            assertEquals(luma(c), luma(o), 0.01f)
            val ch = maxOf(c[0], c[1], c[2]) - minOf(c[0], c[1], c[2])
            if (ch > 30f) assertTrue("tono de ${c.toList()}", hueDistance(hueOf(c), hueOf(o)) < 1.5f)
        }
    }

    @Test
    fun gama_unColorYaSaturadoNoSeDegrada() {
        // Más saturación sobre un color al borde de la gama no debe apagarlo ni cambiarlo.
        val pureRed = floatArrayOf(255f, 0f, 0f)
        val o = apply(single(HslColor.RED, HslAdjust(saturation = 100f)), pureRed)
        assertTrue(maxDiff(o, pureRed) < 1f)
    }

    // ---- continuidad ----

    @Test
    fun continuidad_barridoDeTonosSinSaltos() {
        // Paso de 0,25°: el cambio de un color al siguiente debe ser pequeño y proporcional
        // al paso (sin escalones) en todo el círculo, incluido el cruce de 360°.
        for (mix in strongMixes) for (sat in listOf(1f, 0.5f, 0.2f)) {
            var prev = apply(mix, hsv(0f, sat, 0.8f))
            var h = 0.25f
            while (h <= 360f) {
                val cur = apply(mix, hsv(h % 360f, sat, 0.8f))
                assertTrue("$mix sat=$sat en $h°: salto ${maxDiff(cur, prev)}", maxDiff(cur, prev) < 4f)
                prev = cur
                h += 0.25f
            }
        }
    }

    @Test
    fun continuidad_elSaltoSeReduceConElPaso() {
        // Prueba de continuidad: un paso 16 veces menor da un salto ~16 veces menor.
        for (mix in strongMixes) {
            var h = 0f
            while (h < 360f) {
                val base = apply(mix, hsv(h, 1f, 0.8f))
                val big = maxDiff(apply(mix, hsv((h + 0.25f) % 360f, 1f, 0.8f)), base)
                val small = maxDiff(apply(mix, hsv((h + 0.25f / 16f) % 360f, 1f, 0.8f)), base)
                assertTrue("$mix en $h°: $small vs $big", small <= big / 8f + 0.05f)
                h += 7.5f
            }
        }
    }

    @Test
    fun pieles_transicionNatural() {
        // Tonos de piel (10° a 45°, saturación baja-media) con un ajuste típico de naranja:
        // el resultado varía de forma monótona y gradual, sin cambiar la luminosidad.
        val mix = single(HslColor.ORANGE, HslAdjust(hue = 20f, saturation = 40f))
        for (s in listOf(0.2f, 0.35f, 0.5f)) for (v in listOf(0.45f, 0.7f, 0.9f)) {
            var lastHue = -1f
            var h = 10f
            while (h <= 45f) {
                val c = hsv(h, s, v)
                val o = apply(mix, c)
                val hue = hueOf(o)
                assertTrue("tono monótono en $h° (s=$s v=$v)", hue > lastHue)
                assertTrue("desplazamiento moderado en $h°", hue - h in 0f..8f)
                assertEquals(luma(c), luma(o), 0.01f)
                lastHue = hue
                h += 1f
            }
        }
    }

    // ---- modelo ----

    @Test
    fun modelo_withYGet() {
        val adj = HslAdjust(10f, -20f, 30f)
        val mix = HslMix.Identity.with(HslColor.AQUA, adj)
        assertEquals(adj, mix[HslColor.AQUA])
        assertFalse(mix.isIdentity)
        assertEquals(HslAdjust.Neutral, mix[HslColor.RED])
        assertEquals("HslMix(aqua=HslAdjust(hue=10.0, saturation=-20.0, luminance=30.0))", mix.toString())
        assertEquals(HslColor.AQUA, HslColor.fromId("aqua"))
        assertNull(HslColor.fromId("teal"))
    }
}
