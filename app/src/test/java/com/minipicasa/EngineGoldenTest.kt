// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import com.minipicasa.testutil.Golden
import com.minipicasa.testutil.RecipeFixtures
import com.minipicasa.testutil.TestImages
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Regresión visual del motor fotográfico de alpha 3.9.
 *
 * Cada receta se aplica a una imagen sintética con applyRecipe, la misma función que usan
 * la previsualización, la exportación y Wallpaper Studio, y el resultado se compara con
 * su referencia (tolerancia ±1 por canal). Un cambio intencionado del render obliga a
 * regenerar las referencias y a revisarlas en el pull request.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EngineGoldenTest {

    private fun render(recipe: Recipe) = applyRecipe(TestImages.synthetic().toBitmap(), recipe)

    @Test
    fun entradaSintetica() {
        Golden.assertAll(listOf(Golden.checkImage("entrada", TestImages.synthetic().toBitmap(), tolerance = 0)))
    }

    @Test
    fun ajustesDeLuzColorYEfectos() {
        Golden.assertAll(RecipeFixtures.adjustments.map { (name, recipe) -> Golden.checkImage(name, render(recipe)) })
    }

    @Test
    fun presetsDelEditor() {
        Golden.assertAll(RecipeFixtures.presets.map { (name, recipe) -> Golden.checkImage(name, render(recipe)) })
    }

    @Test
    fun geometria() {
        Golden.assertAll(RecipeFixtures.geometry.map { (name, recipe) -> Golden.checkImage(name, render(recipe)) })
    }

    @Test
    fun retoqueAutomatico() {
        val normal = TestImages.synthetic().toBitmap()
        val dark = TestImages.dark().toBitmap()
        val autoNormal = autoRecipe(normal)
        val autoDark = autoRecipe(dark)
        Golden.assertAll(
            listOf(
                // Los valores exactos importan: cualquier cambio del algoritmo debe ser visible.
                Golden.checkText("retoque_automatico", "normal=$autoNormal\noscura=$autoDark\n"),
                Golden.checkImage("retoque_automatico_oscura", applyRecipe(dark, autoDark))
            )
        )
    }
}
