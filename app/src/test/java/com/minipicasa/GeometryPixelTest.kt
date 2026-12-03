// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import com.minipicasa.testutil.Pixels
import com.minipicasa.testutil.TestImages
import com.minipicasa.testutil.Transforms
import com.minipicasa.testutil.maxChannelDiff
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Botones de la pantalla de recorte contra el motor real (applyRecipe), que es el mismo
 * para la previsualización, Wallpaper Studio y la exportación.
 *
 * Para las 8 combinaciones de giro y espejo, con un recorte parcial: lo que se exporta
 * tras pulsar un botón debe ser exactamente lo que se exportaba antes, girado o reflejado.
 * Si el recuadro se desplazara a otra zona de la foto, el contenido no coincidiría.
 * Las fracciones del recorte son exactas en píxeles, así que se exige igualdad exacta.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GeometryPixelTest {

    private val source = TestImages.synthetic() // 120 x 80, con marcador asimétrico
    private val crop = CropRect(0.125f, 0.25f, 0.75f, 0.875f)

    private fun export(state: GeometryState): Pixels =
        Pixels.of(applyRecipe(source.toBitmap(), Recipe(brightness = 6f).withGeometry(state)))

    private fun check(name: String, op: (GeometryState) -> GeometryState, expected: (Pixels) -> Pixels) {
        for (turns in 0..3) for (flip in listOf(false, true)) {
            val before = GeometryState(turns, flip, crop)
            val shownBefore = export(before)
            val shownAfter = export(op(before))
            val reference = expected(shownBefore)
            val what = "$name desde giros=$turns espejo=$flip"
            assertEquals("$what: tamaño", reference.width to reference.height, shownAfter.width to shownAfter.height)
            assertEquals("$what: diferencia máxima", 0, maxChannelDiff(reference, shownAfter))
        }
    }

    @Test
    fun girarALaDerecha() = check("girar a la derecha", GeometryOps::rotateRight, Transforms::rot90cw)

    @Test
    fun girarALaIzquierda() = check("girar a la izquierda", GeometryOps::rotateLeft, Transforms::rot90ccw)

    @Test
    fun espejo() = check("espejo", GeometryOps::flipHorizontal, Transforms::flipH)
}
