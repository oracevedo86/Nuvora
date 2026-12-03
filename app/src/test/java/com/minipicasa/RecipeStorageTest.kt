// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import android.content.Context
import android.net.Uri
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Locale

/**
 * Formato heredado de recetas (SharedPreferences "recipes", valores separados por "|").
 *
 * Estas pruebas fijan lo que la migración de la entrega 3 tendrá que leer sin pérdidas:
 * - 12 campos: versiones publicadas 1.0.0 y 1.0.1;
 * - 13 campos (temperatura al final): 1.0.2, 1.0.3 y 2.0-alpha.3.9.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecipeStorageTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val prefs get() = context.getSharedPreferences("recipes", Context.MODE_PRIVATE)
    private val uri = Uri.parse("content://media/external/images/media/1234")
    private lateinit var savedLocale: Locale

    @Before fun setUp() { savedLocale = Locale.getDefault() }
    @After fun tearDown() { Locale.setDefault(savedLocale) }

    private val full = Recipe(
        brightness = 12.5f, contrast = 1.18f, saturation = 0.82f, warmth = -37f, shadows = 44f,
        effect = 1, vignette = 18f, turns = 3, cropL = 0.1f, cropT = 0.2f, cropR = 0.85f, cropB = 0.95f,
        flipHorizontal = true
    )

    @Test
    fun idaYVueltaConservaTodosLosCampos() {
        saveRecipe(context, uri, full)
        assertEquals(full, loadRecipe(context, uri))
    }

    @Test
    fun textoGuardadoEnAlpha39() {
        saveRecipe(context, uri, full)
        assertEquals(
            "12.5|1.18|0.82|44.0|1|18.0|3|0.1|0.2|0.85|0.95|true|-37.0",
            prefs.getString(uri.toString(), null)
        )
    }

    @Test
    fun elSeparadorDecimalNoDependeDelIdioma() {
        Locale.setDefault(Locale("es", "CL"))
        saveRecipe(context, uri, full)
        assertFalse(prefs.getString(uri.toString(), null)!!.contains(","))
        assertEquals(full, loadRecipe(context, uri))
    }

    @Test
    fun lee12CamposDeLasVersiones100y101() {
        prefs.edit().putString(uri.toString(), "5.0|1.04|1.08|12.0|0|0.0|1|0.0|0.0|1.0|0.75|false").commit()
        assertEquals(
            Recipe(brightness = 5f, contrast = 1.04f, saturation = 1.08f, shadows = 12f, turns = 1, cropB = 0.75f),
            loadRecipe(context, uri)
        )
    }

    @Test
    fun lee13CamposDeLasVersiones102EnAdelante() {
        prefs.edit().putString(uri.toString(), "5.0|1.04|1.08|12.0|0|0.0|0|0.0|0.0|1.0|1.0|true|28.0").commit()
        assertEquals(
            Recipe(brightness = 5f, contrast = 1.04f, saturation = 1.08f, shadows = 12f, warmth = 28f, flipHorizontal = true),
            loadRecipe(context, uri)
        )
    }

    @Test
    fun leeElFormatoMinimoDeSeisCampos() {
        prefs.edit().putString(uri.toString(), "-10.0|0.9|1.2|0.0|2|30.0").commit()
        assertEquals(
            Recipe(brightness = -10f, contrast = 0.9f, saturation = 1.2f, effect = 2, vignette = 30f),
            loadRecipe(context, uri)
        )
    }

    @Test
    fun ignoraCamposPosterioresDesconocidos() {
        prefs.edit().putString(uri.toString(), "5.0|1.0|1.0|0.0|0|0.0|0|0.0|0.0|1.0|1.0|false|0.0|999|futuro").commit()
        assertEquals(Recipe(brightness = 5f), loadRecipe(context, uri))
    }

    @Test
    fun alpha39_recetaIlegibleSeDescartaEnSilencio() {
        // Caracterización: hoy se pierde la receta. La entrega 3 la conservará aparte.
        prefs.edit().putString(uri.toString(), "no|es|una|receta").commit()
        assertEquals(Recipe(), loadRecipe(context, uri))
        assertTrue("alpha 3.9 no borra el texto original al leer", prefs.contains(uri.toString()))
    }

    @Test
    fun recetaNeutraEliminaLaClave() {
        saveRecipe(context, uri, full)
        assertTrue(hasRecipe(context, uri))
        saveRecipe(context, uri, Recipe())
        assertFalse(hasRecipe(context, uri))
        assertEquals(Recipe(), loadRecipe(context, uri))
    }

    @Test
    fun cadaFotoTieneSuPropiaReceta() {
        val other = Uri.parse("content://media/external/images/media/5678")
        saveRecipe(context, uri, full)
        saveRecipe(context, other, Recipe(brightness = 1f))
        assertEquals(full, loadRecipe(context, uri))
        assertEquals(Recipe(brightness = 1f), loadRecipe(context, other))
    }
}
