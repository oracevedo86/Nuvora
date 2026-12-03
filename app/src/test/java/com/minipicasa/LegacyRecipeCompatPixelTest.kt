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
 * Una receta heredada de una foto con EXIF 5 o 7, una vez migrada y aplicada sobre la
 * imagen derecha actual, debe dar exactamente el mismo resultado que daba en la versión
 * que la creó. Se comprueba con el motor real, para las 8 combinaciones de giro y espejo,
 * con recorte y ajustes de color.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LegacyRecipeCompatPixelTest {

    private val upright = TestImages.synthetic() // lo que hoy se ve de la foto

    /** Imagen que mostraba el editor antiguo. */
    private fun oldEditorImage(tag: Int, authoring: LegacyGeometry.Authoring): Pixels = when (authoring) {
        LegacyGeometry.Authoring.RAW_PREVIEW ->
            if (tag == 5) Transforms.transpose(upright) else Transforms.transverse(upright)
        LegacyGeometry.Authoring.ROTATED_180 -> Transforms.rot180(upright)
    }

    @Test
    fun recetasCompensadasReproducenElResultadoAntiguo() {
        for (tag in listOf(5, 7)) for (authoring in LegacyGeometry.Authoring.values()) {
            for (turns in 0..3) for (flip in listOf(false, true)) {
                val old = Recipe(
                    brightness = 8f, warmth = 15f, turns = turns, flipHorizontal = flip,
                    cropL = 0.125f, cropT = 0.25f, cropR = 0.75f, cropB = 0.875f
                )
                val before = Pixels.of(applyRecipe(oldEditorImage(tag, authoring).toBitmap(), old))
                val migrated = LegacyGeometry.compensate(old, LegacyGeometry.oldPreview(tag, authoring)!!)
                val after = Pixels.of(applyRecipe(upright.toBitmap(), migrated))
                val what = "EXIF $tag, ${authoring.id}, giros=$turns espejo=$flip"
                assertEquals("$what: tamaño", before.width to before.height, after.width to after.height)
                assertEquals("$what: diferencia máxima", 0, maxChannelDiff(before, after))
            }
        }
    }
}
