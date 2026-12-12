// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Gradación en recetas v2, presets, retoque automático, deshacer/rehacer y almacén. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GradingRecipeTest {

    private val grading = ColorGrading(
        shadows = GradingTone(205f, 38f, -6f),
        highlights = GradingTone(42.5f, 30f),
        blend = 60f, balance = -10f
    )

    @Test
    fun idaYVueltaExacta() {
        val r = Recipe(brightness = 5f, grading = grading)
        val text = RecipeCodec.encode(r).toString()
        val d = RecipeCodec.decode(JSONObject(text))!!
        assertEquals(r, d.recipe)
        assertFalse(d.sanitized)
        assertTrue(text, text.contains("\"grading\":{\"shadows\":{\"h\":205,\"s\":38,\"l\":-6},\"highlights\":{\"h\":42.5,\"s\":30},\"blend\":60,\"balance\":-10}"))
        assertEquals(RecipeCodec.VERSION, JSONObject(text).getInt("v"))
    }

    @Test
    fun gradacionPorDefectoNoSeEscribe() {
        assertEquals("{\"v\":2}", RecipeCodec.encode(Recipe(grading = ColorGrading.Default)).toString())
        // Un tono sin saturación sí se guarda (el usuario lo eligió), aunque no cambie la imagen.
        val text = RecipeCodec.encode(Recipe(grading = ColorGrading(midtones = GradingTone(hue = 120f)))).toString()
        assertTrue(text, text.contains("\"midtones\":{\"h\":120}"))
    }

    @Test
    fun recetasAnterioresTienenGradacionNeutra() {
        val hslRecipe = "{\"v\":2,\"light\":{\"brightness\":3},\"curves\":{\"r\":[[0,0.1],[1,1]]},\"hsl\":{\"blue\":{\"l\":-30}}}"
        val d = RecipeCodec.decode(JSONObject(hslRecipe))!!
        assertEquals(ColorGrading.Default, d.recipe.grading)
        assertFalse(d.sanitized)
        assertEquals(ColorGrading.Default, LegacyRecipeFormat.decode("5.0|1.0|1.0|0.0|0|0.0|0|0.0|0.0|1.0|1.0|false|0.0")!!.recipe.grading)
    }

    @Test
    fun conservaClavesDesconocidasDentroDeGradacion() {
        // Un rango o campo de una versión futura se mantiene al guardar.
        val stored = JSONObject("{\"v\":2,\"grading\":{\"shadows\":{\"h\":200,\"s\":20,\"x\":1},\"global\":{\"h\":10,\"s\":5},\"mode\":\"lab\"}}")
        val decoded = RecipeCodec.decode(stored)!!.recipe
        assertEquals(GradingTone(200f, 20f), decoded.grading.shadows)
        val out = RecipeCodec.encode(decoded.copy(grading = decoded.grading.with(GradingRange.SHADOWS, GradingTone(210f, 25f))), stored)
        val g = out.getJSONObject("grading")
        assertEquals(10, g.getJSONObject("global").getInt("h"))
        assertEquals("lab", g.getString("mode"))
        assertEquals(1, g.getJSONObject("shadows").getInt("x"))
        assertEquals(210, g.getJSONObject("shadows").getInt("h"))
        // Volver a neutro borra lo conocido y conserva lo desconocido.
        val neutral = RecipeCodec.encode(Recipe(), out).getJSONObject("grading")
        assertFalse(neutral.has("blend"))
        assertTrue(neutral.has("global"))
    }

    @Test
    fun volverANeutroBorraElRango() {
        val stored = RecipeCodec.encode(Recipe(grading = grading))
        val out = RecipeCodec.encode(Recipe(grading = grading.with(GradingRange.SHADOWS, GradingTone.Neutral)), stored)
        val g = out.getJSONObject("grading")
        assertFalse(g.has("shadows"))
        assertTrue(g.has("highlights"))
        assertEquals("{\"v\":2}", RecipeCodec.encode(Recipe(), out).toString())
    }

    @Test
    fun valoresInvalidosSeSanean() {
        val d = RecipeCodec.decode(
            JSONObject("{\"v\":2,\"grading\":{\"shadows\":{\"h\":-90,\"s\":180,\"l\":\"mucho\"},\"midtones\":\"roto\",\"highlights\":{\"h\":725,\"s\":12},\"blend\":300,\"balance\":\"x\"}}")
        )!!
        assertTrue(d.sanitized)
        assertEquals(GradingTone(270f, 100f, 0f), d.recipe.grading.shadows)
        assertEquals(GradingTone.Neutral, d.recipe.grading.midtones)
        assertEquals(GradingTone(5f, 12f), d.recipe.grading.highlights)
        assertEquals(100f, d.recipe.grading.blend, 0f)
        assertEquals(0f, d.recipe.grading.balance, 0f)
        val nan = Recipe(grading = ColorGrading(shadows = GradingTone(Float.NaN, Float.NaN, Float.NaN), blend = Float.POSITIVE_INFINITY)).sanitized()
        assertTrue(nan.second)
        assertEquals(ColorGrading.Default, nan.first.grading)
    }

    @Test
    fun textoDeLaRecetaSinCambiosCuandoEsNeutra() {
        val r = Recipe(brightness = 2f)
        assertFalse(r.toString().contains("grading"))
        assertTrue(r.copy(grading = grading).toString().endsWith("grading=ColorGrading(shadows=(205.0,38.0,-6.0), highlights=(42.5,30.0,0.0), blend=60.0, balance=-10.0))"))
    }

    @Test
    fun presetsYRetoqueAutomaticoConservanGradacion() {
        val current = Recipe(brightness = 30f, effect = 2, curves = Curves(master = CurvesEngineTest.S), grading = grading)
        for (spec in RecipePresets.all) assertEquals(grading, spec.recipe.asPresetFor(current).grading)
        assertEquals(grading, Recipe(brightness = 4f, contrast = 1.2f).asAutoEnhanceFor(current).grading)
        assertEquals(grading, current.preservedAdvanced().grading)
    }

    @Test
    fun deshacerYRehacer_unPasoPorGesto() {
        val s = EditorSession(Recipe(), RecipeAutosave { })
        // Un arrastre de la rueda: muchos cambios intermedios, un solo paso al soltar.
        for (i in 1..30) s.adjust(Recipe(grading = ColorGrading(shadows = GradingTone(i * 7f, i.toFloat()))))
        s.finishAdjustment()
        val afterDrag = s.recipe.grading
        assertEquals(GradingTone(210f, 30f), afterDrag.shadows)
        s.adjust(Recipe(grading = afterDrag.copy(blend = 80f)))
        s.finishAdjustment()
        s.undo()
        assertEquals(afterDrag, s.recipe.grading)
        s.undo()
        assertEquals(ColorGrading.Default, s.recipe.grading)
        s.redo()
        assertEquals(afterDrag, s.recipe.grading)
    }

    @Test
    fun almacenConservaGradacionConElResto() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val uri = android.net.Uri.parse("content://media/external/images/media/78")
        val store = RecipeStore(context) { 1 }
        val hsl = HslMix.Identity.with(HslColor.BLUE, HslAdjust(luminance = -20f))
        val full = Recipe(turns = 1, cropL = 0.1f, effect = 2, vignette = 10f, curves = Curves(master = CurvesEngineTest.S), hsl = hsl, grading = grading)
        store.save(uri, full)
        assertEquals(full, store.load(uri))
    }
}
