// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * Matemática del recuadro de recorte (Crop.kt): funciones puras, sin Android.
 * Los recuadros están en fracciones (0 a 1) de la foto ya girada y reflejada.
 */
class CropMathTest {

    private val eps = 1e-4f
    private val sizes = listOf(120f to 80f, 80f to 120f, 4000f to 3000f, 3000f to 4000f, 1000f to 1000f)
    private val ratios = listOf(1f, 4f / 3f, 3f / 2f, 16f / 9f, 3f / 4f, 2f / 3f, 9f / 16f)

    private fun assertInside(c: CropRect, what: String) {
        assertTrue("$what fuera de rango: $c", c.l >= -eps && c.t >= -eps && c.r <= 1f + eps && c.b <= 1f + eps)
        assertTrue("$what invertido: $c", c.r > c.l && c.b > c.t)
    }

    private fun pixelRatio(c: CropRect, bw: Float, bh: Float) = ((c.r - c.l) * bw) / ((c.b - c.t) * bh)

    @Test
    fun rectForRatio_centradoMaximoYConLaProporcionPedida() {
        for ((bw, bh) in sizes) for (ratio in ratios) {
            val c = rectForRatio(ratio, bw, bh)
            assertInside(c, "rectForRatio($ratio, $bw x $bh)")
            assertEquals("proporción en píxeles", ratio, pixelRatio(c, bw, bh), 1e-3f)
            assertEquals("centrado horizontal", 0.5f, (c.l + c.r) / 2f, eps)
            assertEquals("centrado vertical", 0.5f, (c.t + c.b) / 2f, eps)
            assertTrue("ocupa todo el ancho o todo el alto: $c", (c.r - c.l) > 1f - eps || (c.b - c.t) > 1f - eps)
        }
    }

    @Test
    fun dragCorner_libreRespetaLimitesYTamanoMinimo() {
        val random = Random(42)
        for ((bw, bh) in sizes) {
            var c = CropRect(0f, 0f, 1f, 1f)
            repeat(400) {
                c = dragCorner(c, random.nextInt(4), random.nextFloat() - 0.5f, random.nextFloat() - 0.5f, null, bw, bh)
                assertInside(c, "arrastre libre")
                assertTrue("ancho mínimo: $c", c.r - c.l >= 0.08f - eps)
                assertTrue("alto mínimo: $c", c.b - c.t >= 0.08f - eps)
            }
        }
    }

    @Test
    fun dragCorner_conProporcionLaConserva() {
        val random = Random(7)
        for ((bw, bh) in sizes) for (ratio in ratios) {
            var c = rectForRatio(ratio, bw, bh)
            repeat(100) {
                c = dragCorner(c, random.nextInt(4), (random.nextFloat() - 0.5f) * 0.4f, (random.nextFloat() - 0.5f) * 0.4f, ratio, bw, bh)
                assertInside(c, "arrastre $ratio en $bw x $bh")
                assertEquals("proporción tras arrastrar ($c)", ratio, pixelRatio(c, bw, bh), 1e-2f)
            }
        }
    }

    @Test
    fun dragCorner_laEsquinaOpuestaNoSeMueve() {
        val start = CropRect(0.2f, 0.2f, 0.8f, 0.8f)
        val moved = dragCorner(start, 3, -0.1f, -0.05f, null, 100f, 100f) // inferior derecha
        assertEquals(0.2f, moved.l, eps)
        assertEquals(0.2f, moved.t, eps)
        assertEquals(0.7f, moved.r, eps)
        assertEquals(0.75f, moved.b, eps)
    }

    @Test
    fun moveRect_conservaTamanoYNoSaleDeLaFoto() {
        val random = Random(3)
        var c = CropRect(0.3f, 0.2f, 0.7f, 0.6f)
        repeat(300) {
            val before = c
            c = moveRect(c, random.nextFloat() - 0.5f, random.nextFloat() - 0.5f)
            assertInside(c, "mover")
            assertEquals("ancho", before.r - before.l, c.r - c.l, eps)
            assertEquals("alto", before.b - before.t, c.b - c.t, eps)
        }
    }
}
