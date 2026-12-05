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

/** Mezcla HSL en recetas v2, presets, retoque automático, deshacer/rehacer y almacén. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HslRecipeTest {

    private val mix = HslMix.Identity
        .with(HslColor.ORANGE, HslAdjust(hue = -10f, saturation = 25f))
        .with(HslColor.BLUE, HslAdjust(luminance = -30.5f))

    @Test
    fun idaYVueltaExacta() {
        val r = Recipe(brightness = 5f, hsl = mix)
        val text = RecipeCodec.encode(r).toString()
        val d = RecipeCodec.decode(JSONObject(text))!!
        assertEquals(r, d.recipe)
        assertFalse(d.sanitized)
        assertTrue(text, text.contains("\"hsl\":{\"orange\":{\"h\":-10,\"s\":25},\"blue\":{\"l\":-30.5}}"))
    }

    @Test
    fun hslNeutroNoSeEscribe() {
        assertEquals("{\"v\":2}", RecipeCodec.encode(Recipe(hsl = HslMix.Identity)).toString())
    }

    @Test
    fun recetasAnterioresTienenHslNeutro() {
        assertEquals(HslMix.Identity, RecipeCodec.decode(JSONObject("{\"v\":2,\"light\":{\"brightness\":3},\"curves\":{\"r\":[[0,0.1],[1,1]]}}"))!!.recipe.hsl)
        assertEquals(HslMix.Identity, LegacyRecipeFormat.decode("5.0|1.0|1.0|0.0|0|0.0|0|0.0|0.0|1.0|1.0|false|0.0")!!.recipe.hsl)
    }

    @Test
    fun conservaClavesDesconocidasDentroDeHsl() {
        // Un color o campo de una versión futura se mantiene al guardar.
        val stored = JSONObject("{\"v\":2,\"hsl\":{\"orange\":{\"h\":5,\"x\":1},\"teal\":{\"h\":3}}}")
        val decoded = RecipeCodec.decode(stored)!!.recipe
        assertEquals(HslAdjust(hue = 5f), decoded.hsl[HslColor.ORANGE])
        val out = RecipeCodec.encode(decoded.copy(hsl = decoded.hsl.with(HslColor.ORANGE, HslAdjust(hue = 8f))), stored)
        val hsl = out.getJSONObject("hsl")
        assertEquals(3, hsl.getJSONObject("teal").getInt("h"))
        assertEquals(1, hsl.getJSONObject("orange").getInt("x"))
        assertEquals(8, hsl.getJSONObject("orange").getInt("h"))
    }

    @Test
    fun volverANeutroBorraElColor() {
        val stored = RecipeCodec.encode(Recipe(hsl = mix))
        val out = RecipeCodec.encode(Recipe(hsl = mix.with(HslColor.ORANGE, HslAdjust.Neutral)), stored)
        val hsl = out.getJSONObject("hsl")
        assertFalse(hsl.has("orange"))
        assertTrue(hsl.has("blue"))
        assertEquals("{\"v\":2}", RecipeCodec.encode(Recipe(), out).toString())
    }

    @Test
    fun valoresInvalidosSeSanean() {
        val d = RecipeCodec.decode(
            JSONObject("{\"v\":2,\"hsl\":{\"red\":{\"h\":250,\"s\":-180},\"green\":{\"l\":\"mucho\"},\"blue\":\"roto\",\"aqua\":{\"s\":12}}}")
        )!!
        assertTrue(d.sanitized)
        assertEquals(HslAdjust(hue = 100f, saturation = -100f), d.recipe.hsl[HslColor.RED])
        assertEquals(HslAdjust.Neutral, d.recipe.hsl[HslColor.GREEN])
        assertEquals(HslAdjust.Neutral, d.recipe.hsl[HslColor.BLUE])
        assertEquals(HslAdjust(saturation = 12f), d.recipe.hsl[HslColor.AQUA])
        assertEquals(HslAdjust.Neutral, Recipe(hsl = HslMix.Identity.with(HslColor.RED, HslAdjust(Float.NaN, 0f, 0f))).sanitized().first.hsl[HslColor.RED])
    }

    @Test
    fun textoDeLaRecetaSinCambiosCuandoHslEsNeutro() {
        val r = Recipe(brightness = 2f)
        assertFalse(r.toString().contains("hsl"))
        assertTrue(r.copy(hsl = mix).toString().endsWith("hsl=HslMix(orange=HslAdjust(hue=-10.0, saturation=25.0, luminance=0.0), blue=HslAdjust(hue=0.0, saturation=0.0, luminance=-30.5)))"))
    }

    @Test
    fun presetsYRetoqueAutomaticoConservanHsl() {
        val current = Recipe(brightness = 30f, effect = 2, curves = Curves(master = CurvesEngineTest.S), hsl = mix)
        for (spec in RecipePresets.all) {
            assertEquals(mix, spec.recipe.asPresetFor(current).hsl)
        }
        val auto = Recipe(brightness = 4f, contrast = 1.2f).asAutoEnhanceFor(current)
        assertEquals(mix, auto.hsl)
        assertEquals(mix, current.preservedAdvanced().hsl)
    }

    @Test
    fun hslEnDeshacerYRehacer() {
        val s = EditorSession(Recipe(), RecipeAutosave { })
        s.adjust(Recipe(hsl = mix))
        s.finishAdjustment()
        s.undo()
        assertEquals(HslMix.Identity, s.recipe.hsl)
        s.redo()
        assertEquals(mix, s.recipe.hsl)
    }

    @Test
    fun almacenConservaHsl() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val uri = android.net.Uri.parse("content://media/external/images/media/77")
        val store = RecipeStore(context) { 1 }
        store.save(uri, Recipe(hsl = mix, curves = Curves(master = CurvesEngineTest.S)))
        val loaded = store.load(uri)
        assertEquals(mix, loaded.hsl)
        assertEquals(Curves(master = CurvesEngineTest.S), loaded.curves)
    }
}
