// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import org.junit.Assert.assertEquals
import org.junit.Test

/** Regla aprobada: presets y retoque automático conservan geometría y curvas. */
class RecipeAdvancedPreservationTest {

    private val curves = Curves(master = ToneCurve(listOf(CurvePoint(0f, 0.1f), CurvePoint(1f, 0.9f))))
    private val current = Recipe(
        brightness = 30f, effect = 2, vignette = 40f, turns = 1, flipHorizontal = true,
        cropL = 0.1f, cropR = 0.8f, curves = curves
    )

    @Test
    fun presetConservaGeometriaYCurvas() {
        for (spec in RecipePresets.all) {
            val applied = spec.recipe.asPresetFor(current)
            assertEquals(curves, applied.curves)
            assertEquals(current.preservedAdvanced(), applied.preservedAdvanced())
            assertEquals("luz, color y efectos del preset", spec.recipe.brightness, applied.brightness, 0f)
            assertEquals(spec.recipe.effect, applied.effect)
        }
    }

    @Test
    fun retoqueAutomaticoConservaGeometriaEfectoViñetaYCurvas() {
        val auto = Recipe(brightness = 4f, contrast = 1.2f, saturation = 1.15f, shadows = 20f)
        val applied = auto.asAutoEnhanceFor(current)
        assertEquals(curves, applied.curves)
        assertEquals(current.preservedAdvanced(), applied.preservedAdvanced())
        assertEquals(2, applied.effect)
        assertEquals(40f, applied.vignette, 0f)
        assertEquals(4f, applied.brightness, 0f)
    }

    @Test
    fun curvasEnDeshacerYRehacer() {
        val s = EditorSession(Recipe(), RecipeAutosave { })
        val withCurve = Recipe(curves = curves)
        s.adjust(withCurve)
        s.finishAdjustment()
        s.undo()
        assertEquals(Curves.Identity, s.recipe.curves)
        s.redo()
        assertEquals(curves, s.recipe.curves)
    }
}
