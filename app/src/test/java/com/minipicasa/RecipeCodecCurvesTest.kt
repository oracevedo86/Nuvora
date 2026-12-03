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

/** Curvas en el formato v2 de recetas. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecipeCodecCurvesTest {

    private val s = ToneCurve(listOf(CurvePoint(0f, 0f), CurvePoint(0.25f, 0.2f), CurvePoint(0.75f, 0.82f), CurvePoint(1f, 1f)))
    private val lift = ToneCurve(listOf(CurvePoint(0f, 0.05f), CurvePoint(1f, 1f)))

    @Test
    fun idaYVueltaExacta() {
        val r = Recipe(brightness = 5f, curves = Curves(master = s, red = lift))
        val text = RecipeCodec.encode(r).toString()
        val d = RecipeCodec.decode(JSONObject(text))!!
        assertEquals(r, d.recipe)
        assertFalse(d.sanitized)
        assertTrue(text, text.contains("\"curves\":{\"master\":[[0,0],[0.25,0.2],[0.75,0.82],[1,1]],\"r\":[[0,0.05],[1,1]]}"))
    }

    @Test
    fun curvasNeutrasNoSeEscriben() {
        assertEquals("{\"v\":2}", RecipeCodec.encode(Recipe(curves = Curves.Identity)).toString())
    }

    @Test
    fun recetasAnterioresTienenCurvasNeutras() {
        assertEquals(Curves.Identity, RecipeCodec.decode(JSONObject("{\"v\":2,\"light\":{\"brightness\":3}}"))!!.recipe.curves)
        assertEquals(Curves.Identity, LegacyRecipeFormat.decode("5.0|1.0|1.0|0.0|0|0.0|0|0.0|0.0|1.0|1.0|false|0.0")!!.recipe.curves)
    }

    @Test
    fun volverANeutroBorraLaCurvaPeroConservaOtrosCanales() {
        val stored = RecipeCodec.encode(Recipe(curves = Curves(master = s, blue = lift)))
        val out = RecipeCodec.encode(Recipe(curves = Curves(blue = lift)), stored)
        val curves = out.getJSONObject("curves")
        assertFalse(curves.has("master"))
        assertTrue(curves.has("b"))
    }

    @Test
    fun puntosInvalidosSeSanean() {
        val d = RecipeCodec.decode(
            JSONObject(
                "{\"v\":2,\"curves\":{" +
                    "\"master\":[[1,1],[0,0],[0.5,1.7]]," +    // desordenados y fuera de rango
                    "\"r\":[[0,0],[0.5,0.3],[0.5,0.6],[1,1]]," + // x repetida: gana el último
                    "\"g\":[[0,\"a\"],[1,1]]," +               // valor no numérico → identidad
                    "\"b\":\"roto\"}}"
            )
        )!!
        assertTrue(d.sanitized)
        val c = d.recipe.curves
        assertEquals(listOf(CurvePoint(0f, 0f), CurvePoint(0.5f, 1f), CurvePoint(1f, 1f)), c.master.points)
        assertEquals(CurvePoint(0.5f, 0.6f), c.red.points[1])
        assertTrue(c.green.isIdentity)
        assertTrue(c.blue.isIdentity)
    }

    @Test
    fun almacenConservaCurvasAlMigrarYGuardar() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val uri = android.net.Uri.parse("content://media/external/images/media/66")
        val store = RecipeStore(context) { 1 }
        store.save(uri, Recipe(curves = Curves(master = s)))
        assertEquals(Curves(master = s), store.load(uri).curves)
    }
}
