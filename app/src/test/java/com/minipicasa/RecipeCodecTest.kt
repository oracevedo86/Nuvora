// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Formato v2 (RecipeCodec). Robolectric aporta org.json real de Android. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecipeCodecTest {

    private val full = Recipe(
        brightness = 12.5f, contrast = 1.18f, saturation = 0.82f, warmth = -37f, shadows = 44f,
        effect = 1, vignette = 18f, turns = 3, cropL = 0.1f, cropT = 0.2f, cropR = 0.85f, cropB = 0.95f,
        flipHorizontal = true
    )

    private fun roundTrip(r: Recipe) = RecipeCodec.decode(RecipeCodec.parse(RecipeCodec.encode(r).toString())!!)!!

    @Test
    fun idaYVueltaExacta() {
        val d = roundTrip(full)
        assertEquals(full, d.recipe)
        assertEquals(2, d.version)
        assertFalse(d.sanitized)
    }

    @Test
    fun idaYVueltaDeLosPresetsYExtremos() {
        val cases = com.minipicasa.testutil.RecipeFixtures.presets.values +
            com.minipicasa.testutil.RecipeFixtures.adjustments.values +
            com.minipicasa.testutil.RecipeFixtures.geometry.values
        for (r in cases) assertEquals(r, roundTrip(r).recipe)
    }

    @Test
    fun recetaNeutraNoEscribeAjustes() {
        assertEquals("{\"v\":2}", RecipeCodec.encode(Recipe()).toString())
    }

    @Test
    fun losDecimalesSeEscribenSinRuido() {
        val text = RecipeCodec.encode(Recipe(contrast = 1.04f)).toString()
        assertEquals("{\"v\":2,\"light\":{\"contrast\":1.04}}", text)
    }

    @Test
    fun seccionesAusentesSonNeutras() {
        val d = RecipeCodec.decode(JSONObject("{\"v\":2,\"color\":{\"warmth\":20}}"))!!
        assertEquals(Recipe(warmth = 20f), d.recipe)
    }

    @Test
    fun conservaClavesDesconocidasYMetadatos() {
        val base = JSONObject(
            "{\"v\":2,\"name\":\"Atardecer\",\"favorite\":true," +
                "\"light\":{\"brightness\":5,\"exposure\":0.3}," +
                "\"texture\":{\"clarity\":[[0,0],[0.5,0.6],[1,1]]},\"meta\":{\"origin\":\"legacy-13\"}}"
        )
        val out = RecipeCodec.encode(Recipe(brightness = 9f), base)
        assertEquals("Atardecer", out.getString("name"))
        assertTrue(out.getBoolean("favorite"))
        assertEquals(0.3, out.getJSONObject("light").getDouble("exposure"), 1e-9)
        // "curves" (entrega 6) y "grading" (Alpha 6) son claves conocidas; se usa "texture" (futura) como desconocida.
        assertEquals(3, out.getJSONObject("texture").getJSONArray("clarity").length())
        assertEquals("legacy-13", out.getJSONObject("meta").getString("origin"))
        assertEquals(9f, RecipeCodec.decode(out)!!.recipe.brightness, 0f)
        // Volver a neutro borra el ajuste conocido, pero no lo desconocido.
        val neutral = RecipeCodec.encode(Recipe(), out)
        assertFalse(neutral.getJSONObject("light").has("brightness"))
        assertTrue(neutral.getJSONObject("light").has("exposure"))
    }

    @Test
    fun versionFuturaSeLeeYSeConservaLoDesconocido() {
        // Desde Alpha 5 "hsl" es una sección conocida; se usa "texture" (futura) como desconocida.
        val json = JSONObject("{\"v\":5,\"light\":{\"brightness\":10},\"texture\":{\"clarity\":5}}")
        val d = RecipeCodec.decode(json)!!
        assertEquals(5, d.version)
        assertEquals(Recipe(brightness = 10f), d.recipe)
        assertTrue(RecipeCodec.encode(d.recipe, json).has("texture"))
    }

    @Test
    fun formatosDesconocidosOCorruptos() {
        assertNull("JSON roto", RecipeCodec.parse("{\"v\":2,"))
        assertNull("texto heredado no es JSON", RecipeCodec.parse("5.0|1.0|1.0|0.0|0|0.0"))
        assertNull("sin versión", RecipeCodec.decode(JSONObject("{\"light\":{}}")))
        assertNull("versión no numérica", RecipeCodec.decode(JSONObject("{\"v\":\"dos\"}")))
        assertNull("versión anterior a 2", RecipeCodec.decode(JSONObject("{\"v\":1}")))
    }

    @Test
    fun valoresInvalidosSeSaneanYSeMarcan() {
        val d = RecipeCodec.decode(
            JSONObject(
                "{\"v\":2,\"light\":{\"brightness\":\"mucho\",\"contrast\":1.2}," +
                    "\"effects\":{\"effect\":9},\"geometry\":{\"turns\":1.5,\"flipH\":\"si\",\"crop\":[0.9,0,0.1,1]}}"
            )
        )!!
        assertTrue(d.sanitized)
        assertEquals(Recipe(contrast = 1.2f), d.recipe)
    }

    @Test
    fun recorteIncompletoSeIgnora() {
        val d = RecipeCodec.decode(JSONObject("{\"v\":2,\"geometry\":{\"turns\":2,\"crop\":[0.1,0.2]}}"))!!
        assertTrue(d.sanitized)
        assertEquals(Recipe(turns = 2), d.recipe)
    }
}
