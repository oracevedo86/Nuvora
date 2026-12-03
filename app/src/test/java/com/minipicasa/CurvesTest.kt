// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Curvas tonales: interpolación, tablas LUT, saneado y edición de puntos. Sin Android. */
class CurvesTest {

    private fun curve(vararg xy: Float) = ToneCurve(xy.toList().chunked(2).map { CurvePoint(it[0], it[1]) })

    @Test
    fun identidad_lutExacta() {
        assertArrayEquals(IntArray(256) { it }, ToneCurve.Identity.lut())
        assertTrue(ToneCurve.Identity.isIdentity)
        assertNull("curvas neutras: sin tablas (bypass)", Curves.Identity.luts())
    }

    @Test
    fun pasaPorLosPuntos() {
        val c = curve(0f, 0f, 0.25f, 0.15f, 0.5f, 0.55f, 0.75f, 0.9f, 1f, 1f)
        for (p in c.points) assertEquals(p.y, c.evaluate(p.x), 1e-5f)
    }

    @Test
    fun sinSobreoscilaciones_curvasAleatorias() {
        val random = Random(6)
        repeat(300) {
            val n = 2 + random.nextInt(8)
            val xs = (0 until n).map { random.nextFloat() }.sorted().distinctBy { (it * 100).toInt() }
            if (xs.size < 2) return@repeat
            val c = ToneCurve(xs.map { CurvePoint(it, random.nextFloat()) })
            for (k in 0 until c.points.size - 1) {
                val a = c.points[k]; val b = c.points[k + 1]
                val lo = minOf(a.y, b.y) - 1e-5f; val hi = maxOf(a.y, b.y) + 1e-5f
                for (s in 0..50) {
                    val x = a.x + (b.x - a.x) * s / 50f
                    val y = c.evaluate(x)
                    assertTrue("tramo $k en x=$x: $y fuera de [$lo, $hi] en ${c.points}", y in lo..hi)
                }
            }
        }
    }

    @Test
    fun datosMonotonosDanCurvaMonotona() {
        val c = curve(0f, 0f, 0.1f, 0.5f, 0.2f, 0.52f, 0.9f, 0.6f, 1f, 1f)
        val lut = c.lut()
        for (i in 1..255) assertTrue("lut[$i]=${lut[i]} < lut[${i - 1}]=${lut[i - 1]}", lut[i] >= lut[i - 1])
    }

    @Test
    fun planaFueraDeLosExtremos() {
        val c = curve(0.2f, 0.1f, 0.8f, 0.9f)
        assertEquals(0.1f, c.evaluate(0f), 0f)
        assertEquals(0.9f, c.evaluate(1f), 0f)
    }

    @Test
    fun maestraYCanalSeComponen() {
        val invert = curve(0f, 1f, 1f, 0f)
        val luts = Curves(master = invert, red = invert).luts()!!
        // Rojo: maestra invertida y luego invertida otra vez → identidad. Verde y azul: invertidos.
        assertArrayEquals(IntArray(256) { it }, luts.red)
        assertArrayEquals(IntArray(256) { 255 - it }, luts.green)
        assertArrayEquals(IntArray(256) { 255 - it }, luts.blue)
    }

    @Test
    fun canalesIndependientes() {
        val lift = curve(0f, 0.2f, 1f, 1f)
        val luts = Curves(green = lift).luts()!!
        assertArrayEquals(IntArray(256) { it }, luts.red)
        assertArrayEquals(IntArray(256) { it }, luts.blue)
        assertEquals(51, luts.green[0])
    }

    @Test
    fun saneado() {
        val (c1, f1) = ToneCurve.sanitized(listOf(CurvePoint(1f, 1f), CurvePoint(0f, 0f), CurvePoint(0.5f, 2f)))
        assertTrue(f1)
        assertEquals(listOf(CurvePoint(0f, 0f), CurvePoint(0.5f, 1f), CurvePoint(1f, 1f)), c1.points)

        val (c2, f2) = ToneCurve.sanitized(listOf(CurvePoint(0f, 0f), CurvePoint(0.5f, 0.3f), CurvePoint(0.505f, 0.7f), CurvePoint(1f, 1f)))
        assertTrue("puntos duplicados: gana el último", f2)
        assertEquals(CurvePoint(0.505f, 0.7f), c2.points[1])
        assertEquals(3, c2.points.size)

        val (c3, f3) = ToneCurve.sanitized(listOf(CurvePoint(Float.NaN, 0f), CurvePoint(0.5f, 0.5f)))
        assertTrue("menos de dos puntos válidos → identidad", f3 && c3.isIdentity)

        val many = (0..30).map { CurvePoint(it / 30f, it / 30f) }
        val (c4, f4) = ToneCurve.sanitized(many)
        assertTrue(f4)
        assertEquals(ToneCurve.MAX_POINTS, c4.points.size)

        val ok = curve(0f, 0f, 0.4f, 0.5f, 1f, 1f)
        assertEquals(ok to false, ToneCurve.sanitized(ok.points))
    }

    @Test
    fun edicion_anadirMoverQuitar() {
        val (withPoint, index) = CurveEditing.add(ToneCurve.Identity, 0.5f)!!
        assertEquals(1, index)
        assertEquals(CurvePoint(0.5f, 0.5f), withPoint.points[1])
        assertNull("demasiado cerca de otro punto", CurveEditing.add(withPoint, 0.51f))

        val moved = CurveEditing.move(withPoint, 1, 0.99f, 1.4f)
        assertEquals("no cruza al vecino", 1f - ToneCurve.MIN_GAP, moved.points[1].x, 1e-6f)
        assertEquals("y limitada a 1", 1f, moved.points[1].y, 0f)

        assertEquals(2, CurveEditing.remove(moved, 1).points.size)
        assertEquals("siempre quedan dos puntos", 2, CurveEditing.remove(ToneCurve.Identity, 0).points.size)
    }

    @Test
    fun edicion_puntoMasCercano() {
        val c = curve(0f, 0f, 0.5f, 0.7f, 1f, 1f)
        assertEquals(1, CurveEditing.nearest(c, 0.52f, 0.68f, 0.05f))
        assertNull(CurveEditing.nearest(c, 0.3f, 0.9f, 0.05f))
    }

    @Test
    fun edicion_maximoDePuntos() {
        var c = ToneCurve.Identity
        var x = 0.05f
        while (c.points.size < ToneCurve.MAX_POINTS) { c = CurveEditing.add(c, x)!!.first; x += 0.05f }
        assertNull(CurveEditing.add(c, 0.97f))
        assertFalse(c.isIdentity)
    }
}
