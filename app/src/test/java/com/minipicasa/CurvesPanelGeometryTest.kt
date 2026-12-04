// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * Panel de curvas: el margen interior del gráfico (los extremos se ven y se tocan) y la
 * receta de la que sale su histograma (no depende de las curvas). Sin Android.
 */
class CurvesPanelGeometryTest {

    private val eps = 1e-5f

    @Test
    fun margen_lasEsquinasInterioresSonLosExtremosDeLaCurva() {
        // Gráfico de 300 px con 14 px de margen: el área útil va de 14 a 286.
        val (x0, y0) = curveCoordinates(Offset(14f, 286f), 300f, 300f, 14f)
        assertEquals(0f, x0, eps); assertEquals(0f, y0, eps)
        val (x1, y1) = curveCoordinates(Offset(286f, 14f), 300f, 300f, 14f)
        assertEquals(1f, x1, eps); assertEquals(1f, y1, eps)
        val (xm, ym) = curveCoordinates(Offset(150f, 150f), 300f, 300f, 14f)
        assertEquals(0.5f, xm, eps); assertEquals(0.5f, ym, eps)
    }

    @Test
    fun margen_tocarEnElBordeSeLimitaAlExtremo() {
        // Un toque en el margen (fuera del área útil) cae sobre el extremo más cercano,
        // así se puede tomar el punto (0,0) o (1,1) aunque el dedo quede algo fuera.
        val (x0, y0) = curveCoordinates(Offset(2f, 299f), 300f, 300f, 14f)
        assertEquals(0f, x0, eps); assertEquals(0f, y0, eps)
        val (x1, y1) = curveCoordinates(Offset(299f, 0f), 300f, 300f, 14f)
        assertEquals(1f, x1, eps); assertEquals(1f, y1, eps)
    }

    @Test
    fun margen_losExtremosQuedanAlAlcanceDeNearest() {
        val inset = 14f
        val curve = ToneCurve.Identity
        val (x, y) = curveCoordinates(Offset(inset + 3f, 300f - inset - 3f), 300f, 300f, inset)
        assertEquals(0, CurveEditing.nearest(curve, x, y, 0.06f))
        val (x2, y2) = curveCoordinates(Offset(300f - inset - 3f, inset + 3f), 300f, 300f, inset)
        assertNotNull(CurveEditing.nearest(curve, x2, y2, 0.06f))
        assertEquals(curve.points.lastIndex, CurveEditing.nearest(curve, x2, y2, 0.06f))
    }

    @Test
    fun margen_tamanoDegeneradoNoDivideEntreCero() {
        val (x, y) = curveCoordinates(Offset(5f, 5f), 10f, 10f, 14f)
        assertEquals(true, x in 0f..1f && y in 0f..1f)
    }

    @Test
    fun histograma_entradaNoDependeDeLasCurvas() {
        val base = Recipe(brightness = 12f, contrast = 1.1f, warmth = -20f, turns = 1, cropL = 0.1f, flipHorizontal = true)
        val s = ToneCurve(listOf(CurvePoint(0f, 0f), CurvePoint(0.25f, 0.15f), CurvePoint(0.75f, 0.9f), CurvePoint(1f, 1f)))
        val conCurvas = base.copy(curves = Curves.Identity.with(CurveChannel.MASTER, s).with(CurveChannel.RED, s))
        assertEquals(base.curvesInput(), conCurvas.curvesInput())
    }

    @Test
    fun histograma_entradaSinEfectosPosteriores_conservaLosAnteriores() {
        val r = Recipe(brightness = 30f, saturation = 1.4f, shadows = 10f, effect = 2, vignette = 50f, turns = 3, cropR = 0.8f)
        val input = r.curvesInput()
        assertEquals("efecto y viñeta se aplican después de las curvas", 0, input.effect)
        assertEquals(0f, input.vignette, 0f)
        assertEquals(r.copy(effect = 0, vignette = 0f), input)
    }
}
