// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import android.graphics.Bitmap
import com.minipicasa.testutil.Golden
import com.minipicasa.testutil.Pixels
import com.minipicasa.testutil.TestImages
import com.minipicasa.testutil.maxChannelDiff
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Curvas RGB en el motor real: previsualización, Wallpaper Studio y exportación. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CurvesEngineTest {

    companion object {
        private fun c(vararg xy: Float) = ToneCurve(xy.toList().chunked(2).map { CurvePoint(it[0], it[1]) })
        val S = c(0f, 0f, 0.25f, 0.18f, 0.75f, 0.85f, 1f, 1f)
        val WARM = Curves(red = c(0f, 0.04f, 1f, 1f), blue = c(0f, 0f, 1f, 0.92f))
        val FADE = c(0f, 0.12f, 0.6f, 0.62f, 1f, 0.95f)

        /** Recetas con curvas que tienen imagen de referencia. */
        val goldens: Map<String, Recipe> = linkedMapOf(
            "curvas_s_maestra" to Recipe(curves = Curves(master = S)),
            "curvas_canales" to Recipe(curves = WARM),
            "curvas_desvanecida_con_ajustes" to Recipe(brightness = 6f, contrast = 1.1f, warmth = 15f, vignette = 20f, curves = Curves(master = FADE, blue = c(0f, 0.08f, 1f, 1f))),
            "curvas_blanco_negro" to Recipe(effect = 2, curves = Curves(master = S, red = c(0f, 0f, 0.5f, 0.7f, 1f, 1f))),
            "curvas_geometria" to Recipe(turns = 1, flipHorizontal = true, cropL = 0.1f, cropR = 0.8f, curves = Curves(master = S, green = c(0f, 0f, 1f, 0.9f)))
        )
    }

    private val source = TestImages.synthetic()
    private fun render(r: Recipe, src: Pixels = source) = Pixels.of(applyRecipe(src.toBitmap(), r))

    @Test
    fun soloCurvas_cadaCanalEsSuTabla() {
        val curves = Curves(master = S, red = c(0f, 0.1f, 1f, 1f), blue = c(0f, 0f, 0.5f, 0.3f, 1f, 1f))
        val luts = curves.luts()!!
        val out = render(Recipe(curves = curves))
        for (i in source.data.indices) {
            val p = source.data[i]; val q = out.data[i]
            assertEquals(luts.red[(p shr 16) and 0xFF], (q shr 16) and 0xFF)
            assertEquals(luts.green[(p shr 8) and 0xFF], (q shr 8) and 0xFF)
            assertEquals(luts.blue[p and 0xFF], q and 0xFF)
        }
    }

    @Test
    fun curvasNeutrasNoCambianNada() {
        val explicitIdentity = Curves(ToneCurve(listOf(CurvePoint(0f, 0f), CurvePoint(1f, 1f))))
        for (r in com.minipicasa.testutil.RecipeFixtures.presets.values) {
            assertEquals(0, maxChannelDiff(render(r), render(r.copy(curves = explicitIdentity))))
        }
    }

    @Test
    fun blancoYNegroSigueSiendoNeutro() {
        val out = render(Recipe(effect = 2, curves = Curves(red = c(0f, 0.3f, 1f, 1f))))
        for (q in out.data) {
            val r = (q shr 16) and 0xFF; val g = (q shr 8) and 0xFF; val b = q and 0xFF
            assertEquals(r, g); assertEquals(g, b)
        }
    }

    @Test
    fun exportacionIgualAPrevisualizacion() {
        for ((name, r) in goldens) {
            val expected = render(r)
            val exported = Pixels.of(ExportRenderer.render(object : ExportSource {
                override val width = source.width
                override val height = source.height
                override val exifOrientation = 1
                override val supportsRegions = true
                override fun decodeRegion(rect: PixelRect): Bitmap = source.crop(rect.left, rect.top, rect.right, rect.bottom).toBitmap()
            }, r))
            assertEquals(name, 0, maxChannelDiff(expected, exported))
        }
    }

    @Test
    fun referenciasVisuales() {
        Golden.assertAll(goldens.map { (name, r) -> Golden.checkImage(name, applyRecipe(source.toBitmap(), r)) })
    }
}
