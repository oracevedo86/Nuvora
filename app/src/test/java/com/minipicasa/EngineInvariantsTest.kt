// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import android.graphics.Bitmap
import com.minipicasa.testutil.Pixels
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
 * Propiedades del motor que no dependen de imágenes de referencia:
 * cada resultado se compara con una transformación escrita a mano.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EngineInvariantsTest {

    private val source = TestImages.synthetic()

    private fun render(recipe: Recipe): Pixels = Pixels.of(applyRecipe(source.toBitmap(), recipe))

    private fun assertSame(expected: Pixels, actual: Pixels, what: String) {
        assertEquals("$what: ancho", expected.width, actual.width)
        assertEquals("$what: alto", expected.height, actual.height)
        assertEquals("$what: diferencia máxima por canal", 0, maxChannelDiff(expected, actual))
    }

    @Test
    fun recetaNeutraNoAlteraNingunPixel() {
        assertSame(source, render(Recipe()), "receta neutra")
    }

    @Test
    fun girosCoincidenConLaReferencia() {
        assertSame(Transforms.rot90cw(source), render(Recipe(turns = 1)), "1 giro a la derecha")
        assertSame(Transforms.rot180(source), render(Recipe(turns = 2)), "2 giros")
        assertSame(Transforms.rot90ccw(source), render(Recipe(turns = 3)), "3 giros")
    }

    @Test
    fun espejoHorizontal() {
        assertSame(Transforms.flipH(source), render(Recipe(flipHorizontal = true)), "espejo")
    }

    @Test
    fun ordenGiroEspejoRecorte() {
        // Orden documentado en Crop.kt: primero gira, luego refleja y por último recorta.
        val recipe = Recipe(turns = 1, flipHorizontal = true, cropL = 0.25f, cropT = 0.25f, cropR = 0.75f, cropB = 0.75f)
        val rotatedFlipped = Transforms.flipH(Transforms.rot90cw(source)) // 80 x 120
        val expected = rotatedFlipped.crop(20, 30, 60, 90)
        assertSame(expected, render(recipe), "giro + espejo + recorte")
    }

    @Test
    fun recorteEnFraccionesSobreLaImagenTransformada() {
        val recipe = Recipe(cropL = 0.25f, cropT = 0.25f, cropR = 0.75f, cropB = 0.75f)
        assertSame(source.crop(30, 20, 90, 60), render(recipe), "recorte central")
    }

    @Test
    fun exportacionConservaLaResolucionOriginal() {
        val big = Bitmap.createBitmap(1200, 800, Bitmap.Config.ARGB_8888)
        val rotated = applyRecipe(big, Recipe(turns = 1, brightness = 10f))
        assertEquals(800, rotated.width)
        assertEquals(1200, rotated.height)

        val cropped = applyRecipe(big, Recipe(turns = 1, cropL = 0.1f, cropT = 0.1f, cropR = 0.9f, cropB = 0.9f))
        assertEquals(640, cropped.width)
        assertEquals(960, cropped.height)
    }

    @Test
    fun laPrevisualizacionNoModificaNiLiberaElOriginal() {
        val original = source.toBitmap()
        applyRecipe(original, Recipe(brightness = 40f, turns = 1, flipHorizontal = true, cropR = 0.6f))
        assertFalse("el original no debe liberarse", original.isRecycled)
        assertSame(source, Pixels.of(original), "original tras la previsualización")
    }

    @Test
    fun cancelarDejaIntactoElOriginal() {
        val original = source.toBitmap()
        var rows = 0
        try {
            applyRecipe(original, Recipe(brightness = 40f), cancellationCheck = {
                if (++rows == 5) throw CancellationException("cancelado en la prueba")
            })
            fail("se esperaba la cancelación")
        } catch (_: CancellationException) {
            // esperado
        }
        assertTrue("debe haberse procesado alguna fila", rows >= 5)
        assertFalse("el original no debe liberarse", original.isRecycled)
        assertSame(source, Pixels.of(original), "original tras cancelar")
    }

    @Test
    fun matrizDeColorNeutraEsIdentidad() {
        val m = Recipe().toColorMatrix().values
        val identity = floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        for (i in identity.indices) assertEquals("posición $i", identity[i], m[i], 1e-6f)
    }
}
