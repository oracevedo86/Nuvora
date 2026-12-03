// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import com.minipicasa.testutil.Pixels
import com.minipicasa.testutil.Transforms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Formato heredado, saneado y compensación geométrica. Sin Android. */
class RecipeMigrationTest {

    private val allOrientations = (0..3).flatMap { t -> listOf(false, true).map { f -> Orientation(t, f) } }

    private fun apply(o: Orientation, p: Pixels): Pixels {
        var out = p
        repeat(o.turns) { out = Transforms.rot90cw(out) }
        if (o.flipHorizontal) out = Transforms.flipH(out)
        return out
    }

    private val sample = Pixels(3, 2, intArrayOf(1, 2, 3, 4, 5, 6))

    // ---- Álgebra de orientaciones ----

    @Test
    fun composicionDeOrientaciones_las64Parejas() {
        for (a in allOrientations) for (b in allOrientations) {
            val expected = apply(b, apply(a, sample))
            val actual = apply(a.then(b), sample)
            assertEquals("$a y después $b", expected.data.toList(), actual.data.toList())
        }
    }

    @Test
    fun inversaDeshaceLaOrientacion() {
        for (a in allOrientations) {
            assertEquals("$a", Orientation.Normal, a.then(a.inverse()))
            assertEquals("$a", Orientation.Normal, a.inverse().then(a))
        }
    }

    // ---- Formato heredado ----

    @Test
    fun legado_13Campos() {
        val l = LegacyRecipeFormat.decode("5.0|1.04|1.08|12.0|1|3.0|2|0.1|0.2|0.9|0.8|true|28.0")!!
        assertEquals(13, l.fieldCount)
        assertEquals(
            Recipe(brightness = 5f, contrast = 1.04f, saturation = 1.08f, shadows = 12f, effect = 1, vignette = 3f,
                turns = 2, cropL = 0.1f, cropT = 0.2f, cropR = 0.9f, cropB = 0.8f, flipHorizontal = true, warmth = 28f),
            l.recipe
        )
    }

    @Test
    fun legado_12Campos_sinTemperatura() {
        val l = LegacyRecipeFormat.decode("5.0|1.0|1.0|0.0|0|0.0|1|0.0|0.0|1.0|1.0|false")!!
        assertEquals(12, l.fieldCount)
        assertEquals(Recipe(brightness = 5f, turns = 1), l.recipe)
    }

    @Test
    fun legado_datosIncompletosOIlegibles() {
        assertNull("menos de 6 campos", LegacyRecipeFormat.decode("5.0|1.0|1.0"))
        assertNull("vacío", LegacyRecipeFormat.decode(""))
        assertNull("texto", LegacyRecipeFormat.decode("no|es|una|receta|de|verdad"))
        assertNull("número inválido en un campo opcional", LegacyRecipeFormat.decode("5.0|1.0|1.0|0.0|0|0.0|x"))
    }

    @Test
    fun legado_valoresFueraDeRangoSeSanean() {
        val l = LegacyRecipeFormat.decode("NaN|1.0|1.0|0.0|7|0.0|5|0.5|0.0|0.2|1.0|quizas|Infinity")!!
        assertEquals(0f, l.recipe.brightness, 0f)
        assertEquals("efecto desconocido → ninguno", 0, l.recipe.effect)
        assertEquals("giros normalizados", 1, l.recipe.turns)
        assertEquals("recorte invertido → completo", 0f, l.recipe.cropL, 0f)
        assertEquals(1f, l.recipe.cropR, 0f)
        assertFalse("booleano inválido → sin espejo", l.recipe.flipHorizontal)
        assertEquals(0f, l.recipe.warmth, 0f)
    }

    @Test
    fun saneado_recetaValidaNoCambia() {
        val r = Recipe(brightness = -30f, contrast = 1.4f, effect = 2, turns = 3, cropL = 0.1f, cropR = 0.6f, flipHorizontal = true)
        assertEquals(r to false, r.sanitized())
    }

    // ---- Compensación geométrica EXIF 5 y 7 ----

    private fun base(tag: Int): Pixels = when (tag) { 5 -> Transforms.transpose(sample); else -> Transforms.transverse(sample) }

    /** Imagen que mostraba el editor antiguo para una foto cuyo resultado correcto es [sample]. */
    private fun oldEditorImage(tag: Int, authoring: LegacyGeometry.Authoring): Pixels = when (authoring) {
        LegacyGeometry.Authoring.RAW_PREVIEW -> base(tag)                 // píxeles sin transformar
        LegacyGeometry.Authoring.ROTATED_180 -> Transforms.rot180(sample) // error B1
    }

    @Test
    fun compensacionReproduceElResultadoAntiguo() {
        for (tag in listOf(5, 7)) for (authoring in LegacyGeometry.Authoring.values()) for (g in allOrientations) {
            val old = Recipe(brightness = 4f, turns = g.turns, flipHorizontal = g.flipHorizontal, cropL = 0.2f, cropB = 0.7f)
            val oldResult = apply(g, oldEditorImage(tag, authoring))
            val p = LegacyGeometry.oldPreview(tag, authoring)!!
            val fixed = LegacyGeometry.compensate(old, p)
            val newResult = apply(Orientation(fixed.turns, fixed.flipHorizontal), sample)
            assertEquals("EXIF $tag, $authoring, $g", oldResult.data.toList(), newResult.data.toList())
            assertEquals("tamaño", oldResult.width, newResult.width)
            assertEquals("el recorte no cambia", old.copy(turns = fixed.turns, flipHorizontal = fixed.flipHorizontal), fixed)
        }
    }

    @Test
    fun sinCompensacionParaOtrasOrientaciones() {
        for (tag in listOf(0, 1, 2, 3, 4, 6, 8)) for (authoring in LegacyGeometry.Authoring.values()) {
            assertNull("EXIF $tag", LegacyGeometry.oldPreview(tag, authoring))
        }
    }

    @Test
    fun versionDeOrigenSegunElNumeroDeCampos() {
        assertEquals(LegacyGeometry.Authoring.RAW_PREVIEW, LegacyGeometry.authoringFor(12))
        assertEquals(LegacyGeometry.Authoring.RAW_PREVIEW, LegacyGeometry.authoringFor(6))
        assertEquals(LegacyGeometry.Authoring.ROTATED_180, LegacyGeometry.authoringFor(13))
        assertEquals(LegacyGeometry.Authoring.ROTATED_180, LegacyGeometry.authoringFor(15))
    }

    @Test
    fun intencionGeometrica() {
        assertFalse(LegacyGeometry.hasGeometry(Recipe(brightness = 20f, effect = 1)))
        assertTrue(LegacyGeometry.hasGeometry(Recipe(turns = 2)))
        assertTrue(LegacyGeometry.hasGeometry(Recipe(flipHorizontal = true)))
        assertTrue(LegacyGeometry.hasGeometry(Recipe(cropR = 0.8f)))
    }
}
