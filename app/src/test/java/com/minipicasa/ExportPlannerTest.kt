// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import com.minipicasa.testutil.Pixels
import com.minipicasa.testutil.Transforms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Exportación por regiones, sin Android: recortar primero en los píxeles guardados y
 * orientar después debe dar exactamente lo mismo que el camino de alpha 3.9
 * (orientar EXIF → girar → reflejar → recortar), para todas las combinaciones.
 */
class ExportPlannerTest {

    private fun image(w: Int, h: Int) = Pixels(w, h, IntArray(w * h) { it * 7 + 1 })

    private fun orient(p: Pixels, o: Orientation): Pixels {
        var out = p
        repeat(o.turns) { out = Transforms.rot90cw(out) }
        if (o.flipHorizontal) out = Transforms.flipH(out)
        return out
    }

    /** Camino de alpha 3.9, paso a paso. */
    private fun alpha39(raw: Pixels, exif: Int, r: Recipe): Pixels {
        val oriented = orient(raw, Orientation.fromExif(exif))
        val geo = orient(oriented, Orientation(normalizeTurns(r.turns), r.flipHorizontal))
        val c = ExportPlanner.cropRect(geo.width, geo.height, r)
        return geo.crop(c.left, c.top, c.right, c.bottom)
    }

    private fun byRegion(raw: Pixels, exif: Int, r: Recipe): Pixels {
        val plan = ExportPlanner.plan(raw.width, raw.height, exif, r)
        val s = plan.sourceRect
        return orient(raw.crop(s.left, s.top, s.right, s.bottom), plan.orientation)
    }

    private val crops = listOf(
        floatArrayOf(0f, 0f, 1f, 1f),
        floatArrayOf(0.1f, 0.2f, 0.7f, 0.9f),
        floatArrayOf(0f, 0.5f, 0.33f, 1f),
        floatArrayOf(0.999f, 0f, 1f, 0.0005f), // casi vacío: se fuerza a 1 píxel
        floatArrayOf(0.0005f, 0.0005f, 0.9995f, 0.9995f) // umbral de "completo"
    )

    @Test
    fun mismoResultadoQueAlpha39_todasLasCombinaciones() {
        var cases = 0
        for ((w, h) in listOf(7 to 5, 5 to 7, 13 to 13, 1 to 4, 31 to 17)) for (exif in 0..8) {
            val raw = image(w, h)
            for (turns in 0..3) for (flip in listOf(false, true)) for (c in crops) {
                val r = Recipe(turns = turns, flipHorizontal = flip, cropL = c[0], cropT = c[1], cropR = c[2], cropB = c[3])
                val expected = alpha39(raw, exif, r)
                val actual = byRegion(raw, exif, r)
                val what = "${w}x$h EXIF $exif giros=$turns espejo=$flip recorte=${c.toList()}"
                assertEquals("$what: tamaño", expected.width to expected.height, actual.width to actual.height)
                assertEquals(what, expected.data.toList(), actual.data.toList())
                cases++
            }
        }
        assertEquals(5 * 9 * 8 * crops.size, cases)
    }

    @Test
    fun laRegionNuncaSaleDeLaFoto() {
        for (exif in 1..8) for (turns in 0..3) for (flip in listOf(false, true)) {
            val p = ExportPlanner.plan(4000, 3000, exif, Recipe(turns = turns, flipHorizontal = flip, cropL = 0.2f, cropR = 0.6f, cropT = 0.1f, cropB = 0.4f))
            val s = p.sourceRect
            assertTrue("$p", s.left >= 0 && s.top >= 0 && s.right <= 4000 && s.bottom <= 3000 && s.width > 0 && s.height > 0)
            assertEquals("misma área", p.outputRect.area, s.area)
        }
    }

    @Test
    fun memoriaEstimada() {
        val plan = ExportPlanner.plan(8000, 6000, 6, Recipe(cropR = 0.5f))
        // Foto 48 MP girada por EXIF y recortada a la mitad: región de 24 MP + copia orientada.
        assertEquals(24_000_000L * 4 * 2, ExportPlanner.peakBytes(plan, 8000, 6000, regionSupported = true))
        val straight = ExportPlanner.plan(8000, 6000, 1, Recipe())
        assertEquals("sin orientar no hay copia", 48_000_000L * 4, ExportPlanner.peakBytes(straight, 8000, 6000, true))
        assertEquals("sin regiones se suma la foto completa", 48_000_000L * 4 * 2, ExportPlanner.peakBytes(straight, 8000, 6000, false))
    }
}
