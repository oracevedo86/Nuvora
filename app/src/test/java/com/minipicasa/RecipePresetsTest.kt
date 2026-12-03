// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import com.minipicasa.testutil.RecipeFixtures
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Los presets del editor (RecipePresets) deben ser exactamente los de alpha 3.9, que son los
 * que generaron las imágenes de referencia preset_*.png (copiados en RecipeFixtures).
 */
class RecipePresetsTest {

    @Test
    fun mismosValoresYOrdenQueAlpha39() {
        assertEquals(RecipeFixtures.presets.values.toList(), RecipePresets.all.map { it.recipe })
    }

    @Test
    fun cadaPresetTieneNombreYDescripcion() {
        for (p in RecipePresets.all) {
            assertEquals(true, p.icon.isNotBlank())
            assertEquals(true, p.title != 0 && p.description != 0)
        }
    }
}
