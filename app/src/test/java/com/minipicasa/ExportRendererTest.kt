// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import android.graphics.Bitmap
import com.minipicasa.testutil.Pixels
import com.minipicasa.testutil.RecipeFixtures
import com.minipicasa.testutil.TestImages
import com.minipicasa.testutil.Transforms
import com.minipicasa.testutil.maxChannelDiff
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renderizado de exportación por regiones contra el motor real: el resultado debe ser
 * idéntico, píxel a píxel, al camino de alpha 3.9 (orientar la foto entera y aplicar la
 * receta con applyRecipe), incluidos color y viñeta.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExportRendererTest {

    /** Foto en memoria: píxeles guardados + etiqueta EXIF. */
    private class MemorySource(val raw: Pixels, override val exifOrientation: Int) : ExportSource {
        override val width = raw.width
        override val height = raw.height
        override val supportsRegions = true
        var decodedArea = 0L
        override fun decodeRegion(rect: PixelRect): Bitmap {
            decodedArea += rect.area
            return raw.crop(rect.left, rect.top, rect.right, rect.bottom).toBitmap()
        }
    }

    private fun upright(raw: Pixels, exif: Int): Pixels {
        val o = Orientation.fromExif(exif)
        var p = raw
        repeat(o.turns) { p = Transforms.rot90cw(p) }
        if (o.flipHorizontal) p = Transforms.flipH(p)
        return p
    }

    private val color = Recipe(brightness = -2f, contrast = 1.18f, saturation = 1.08f, warmth = 9f, shadows = 5f, vignette = 18f)

    @Test
    fun identicoAAlpha39_ochoOrientacionesPorOchoGeometrias() {
        val raw = TestImages.synthetic(97, 61) // tamaño impar a propósito
        for (exif in 1..8) for (turns in 0..3) for (flip in listOf(false, true)) {
            val recipe = color.copy(turns = turns, flipHorizontal = flip, cropL = 0.1f, cropT = 0.15f, cropR = 0.83f, cropB = 0.9f)
            val expected = Pixels.of(applyRecipe(upright(raw, exif).toBitmap(), recipe, inPlaceColor = true))
            val actual = Pixels.of(ExportRenderer.render(MemorySource(raw, exif), recipe))
            val what = "EXIF $exif giros=$turns espejo=$flip"
            assertEquals("$what: tamaño", expected.width to expected.height, actual.width to actual.height)
            assertEquals("$what: diferencia máxima", 0, maxChannelDiff(expected, actual))
        }
    }

    @Test
    fun identicoAAlpha39_presetsYAjustes() {
        val raw = TestImages.synthetic()
        for ((name, recipe) in RecipeFixtures.presets + RecipeFixtures.adjustments + RecipeFixtures.geometry) {
            val expected = Pixels.of(applyRecipe(raw.toBitmap(), recipe, inPlaceColor = true))
            val actual = Pixels.of(ExportRenderer.render(MemorySource(raw, 1), recipe))
            assertEquals(name, 0, maxChannelDiff(expected, actual))
        }
    }

    @Test
    fun soloSeDecodificaLaZonaRecortada() {
        val source = MemorySource(TestImages.synthetic(), 6)
        ExportRenderer.render(source, Recipe(cropL = 0.5f, cropT = 0.25f, cropR = 1f, cropB = 0.75f))
        assertEquals("la mitad de una mitad", 120L * 80 / 4, source.decodedArea)
    }

    @Test
    fun presupuestoInsuficienteFallaSinDecodificar() {
        val source = MemorySource(TestImages.synthetic(), 6)
        try {
            ExportRenderer.render(source, Recipe(), budget = { 1000L })
            fail("debía fallar")
        } catch (e: ExportException) {
            assertEquals(ExportError.TOO_LARGE, e.error)
        }
        assertEquals("no se llegó a decodificar", 0L, source.decodedArea)
    }

    @Test
    fun presupuestoDesconocidoNoBloquea() {
        val out = ExportRenderer.render(MemorySource(TestImages.synthetic(), 1), Recipe(), budget = { null })
        assertEquals(120, out.width)
    }

    @Test
    fun cancelarDetieneElProceso() {
        var calls = 0
        try {
            ExportRenderer.render(MemorySource(TestImages.synthetic(), 6), color, check = {
                if (++calls == 10) throw CancellationException("prueba")
            })
            fail("debía cancelarse")
        } catch (_: CancellationException) {
        }
        assertTrue(calls >= 10)
    }

    @Test
    fun orientarSinCambiosReutilizaUnMapaMutable() {
        val bmp = TestImages.synthetic().toBitmap()
        assertTrue(ExportRenderer.orient(bmp, Orientation.Normal) === bmp)
        val immutable = bmp.copy(Bitmap.Config.ARGB_8888, false)
        val copy = ExportRenderer.orient(immutable, Orientation.Normal)
        assertTrue(copy.isMutable)
        assertFalse(copy === immutable)
    }
}
