// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Migración y almacenamiento (RecipeStore). La orientación EXIF de cada foto se inyecta:
 * null simula una foto que ahora no se puede leer (permiso temporal, tarjeta retirada).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecipeStoreTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()
    private fun prefs(name: String) = context.getSharedPreferences(name, Context.MODE_PRIVATE)
    private val legacy get() = prefs(RecipeStore.PREFS_LEGACY)
    private val v2 get() = prefs(RecipeStore.PREFS_V2)

    private val uri = Uri.parse("content://media/external/images/media/42")
    private val exif = mutableMapOf<Uri, Int?>()
    private fun store() = RecipeStore(context) { exif[it] }

    private fun putLegacy(raw: String, target: Uri = uri) = legacy.edit().putString(target.toString(), raw).commit()
    private fun stored(target: Uri = uri): JSONObject? = v2.getString(target.toString(), null)?.let { JSONObject(it) }

    private val legacy13Color = "5.0|1.04|1.08|12.0|0|0.0|0|0.0|0.0|1.0|1.0|false|28.0"
    private val legacy13Geometry = "5.0|1.0|1.0|0.0|0|0.0|1|0.1|0.2|0.9|0.8|true|0.0"
    private val legacy12Geometry = "5.0|1.0|1.0|0.0|0|0.0|1|0.1|0.2|0.9|0.8|true"

    // ---- Migración básica ----

    @Test
    fun migraUnaRecetaDe13CamposSinTocarElOriginal() {
        putLegacy(legacy13Color)
        val r = store().load(uri)
        assertEquals(Recipe(brightness = 5f, contrast = 1.04f, saturation = 1.08f, shadows = 12f, warmth = 28f), r)
        assertEquals("el texto heredado queda intacto", legacy13Color, legacy.getString(uri.toString(), null))
        val meta = stored()!!.getJSONObject("meta")
        assertEquals("legacy-13", meta.getString("origin"))
        assertEquals("copia del texto original", legacy13Color, meta.getString("legacy"))
    }

    @Test
    fun migraUnaRecetaDe12Campos() {
        exif[uri] = 1
        putLegacy(legacy12Geometry)
        assertEquals(
            Recipe(brightness = 5f, turns = 1, cropL = 0.1f, cropT = 0.2f, cropR = 0.9f, cropB = 0.8f, flipHorizontal = true),
            store().load(uri)
        )
        assertEquals("legacy-12", stored()!!.getJSONObject("meta").getString("origin"))
    }

    @Test
    fun ejecucionesRepetidasNoCambianNada() {
        exif[uri] = 5
        putLegacy(legacy13Geometry)
        val first = store().load(uri)
        val afterFirst = v2.getString(uri.toString(), null)
        repeat(5) {
            assertEquals(first, store().load(uri)) // instancia nueva: como reiniciar la app
            assertTrue(store().has(uri))
        }
        assertEquals("v2 idéntico tras cargas repetidas", afterFirst, v2.getString(uri.toString(), null))
        assertEquals("heredado intacto", legacy13Geometry, legacy.getString(uri.toString(), null))
        // La compensación se aplicó una sola vez: los giros no se acumulan.
        assertEquals(3, first.turns)
    }

    @Test
    fun recetaGuardadaTrasMigrarSeConservaYNoVuelveAMigrar() {
        putLegacy(legacy13Color)
        store().load(uri)
        store().save(uri, Recipe(brightness = 50f))
        assertEquals(Recipe(brightness = 50f), store().load(uri))
        assertEquals("se conserva el origen", "legacy-13", stored()!!.getJSONObject("meta").getString("origin"))
    }

    @Test
    fun recetaNeutraNoHaceReaparecerLaHeredada() {
        putLegacy(legacy13Color)
        store().save(uri, Recipe())
        assertEquals(Recipe(), store().load(uri))
        assertFalse(store().has(uri))
        assertEquals("el heredado sigue como respaldo", legacy13Color, legacy.getString(uri.toString(), null))
    }

    @Test
    fun recetaNeutraSinNadaQueConservarNoEscribe() {
        store().save(uri, Recipe())
        assertNull(v2.getString(uri.toString(), null))
    }

    // ---- Datos incompletos, corruptos y formatos desconocidos ----

    @Test
    fun heredadaIlegibleSeConservaYNoSeMigra() {
        putLegacy("1.0|abc")
        assertEquals(Recipe(), store().load(uri))
        assertEquals("1.0|abc", prefs(RecipeStore.PREFS_UNREADABLE).getString("legacy:$uri", null))
        assertNull("no se escribe v2", stored())
        assertEquals("1.0|abc", legacy.getString(uri.toString(), null))
        store().load(uri) // repetir no duplica la copia
        assertEquals(1, prefs(RecipeStore.PREFS_UNREADABLE).all.size)
    }

    @Test
    fun v2CorruptaSeCopiaYSeRecuperaDesdeLaHeredada() {
        putLegacy(legacy13Color)
        v2.edit().putString(uri.toString(), "{\"v\":2,\"light\":").commit()
        assertEquals(5f, store().load(uri).brightness, 0f)
        assertEquals("{\"v\":2,\"light\":", prefs(RecipeStore.PREFS_UNREADABLE).getString("v2:$uri", null))
        assertEquals("legacy-13", stored()!!.getJSONObject("meta").getString("origin"))
    }

    @Test
    fun v2CorruptaSinHeredadaDevuelveNeutraYConservaLaCopia() {
        v2.edit().putString(uri.toString(), "basura").commit()
        assertEquals(Recipe(), store().load(uri))
        store().save(uri, Recipe(brightness = 3f))
        assertEquals(Recipe(brightness = 3f), store().load(uri))
        assertEquals("basura", prefs(RecipeStore.PREFS_UNREADABLE).getString("v2:$uri", null))
    }

    @Test
    fun versionFuturaSeRespaldaAntesDeSobrescribir() {
        // Desde Alpha 5 "hsl" es una sección conocida; se usa "texture" (futura) como desconocida.
        val future = "{\"v\":3,\"light\":{\"brightness\":10},\"texture\":{\"clarity\":5},\"name\":\"Mi receta\"}"
        v2.edit().putString(uri.toString(), future).commit()
        assertEquals(Recipe(brightness = 10f), store().load(uri))
        store().save(uri, Recipe(brightness = 20f))
        assertEquals(future, prefs(RecipeStore.PREFS_BACKUP).getString(uri.toString(), null))
        val saved = stored()!!
        assertEquals("Mi receta", saved.getString("name"))
        assertTrue(saved.has("texture"))
    }

    @Test
    fun datosIncompletosEnV2UsanValoresNeutros() {
        v2.edit().putString(uri.toString(), "{\"v\":2,\"geometry\":{\"flipH\":true}}").commit()
        assertEquals(Recipe(flipHorizontal = true), store().load(uri))
    }

    // ---- Compensación geométrica EXIF 5 y 7 ----

    @Test
    fun exif5_recetaDe13CamposSeCompensaYQuedaRegistrada() {
        exif[uri] = 5
        putLegacy(legacy13Geometry) // giros=1, espejo
        val r = store().load(uri)
        // Base antigua girada 180°: (2 giros) y después (1 giro + espejo) = 3 giros + espejo.
        assertEquals(3, r.turns)
        assertTrue(r.flipHorizontal)
        assertEquals("el recorte no cambia", 0.1f, r.cropL, 0f)
        val c = stored()!!.getJSONObject("meta").getJSONObject("exifCompensation")
        assertEquals(5, c.getInt("orientation"))
        assertEquals("1.0.3-2.0-alpha.3.9", c.getString("authoring"))
        assertTrue("con 13 campos la versión se supone", c.getBoolean("assumed"))
        assertEquals(1, c.getInt("previousTurns"))
        assertTrue(c.getBoolean("previousFlipH"))
    }

    @Test
    fun exif7_recetaDe12CamposSeCompensaComoBaseSinTransformar() {
        exif[uri] = 7
        putLegacy(legacy12Geometry)
        val r = store().load(uri)
        val expected = Orientation.fromExif(7).inverse().then(Orientation(1, true))
        assertEquals(expected.turns, r.turns)
        assertEquals(expected.flipHorizontal, r.flipHorizontal)
        val c = stored()!!.getJSONObject("meta").getJSONObject("exifCompensation")
        assertEquals("1.0.0-1.0.2", c.getString("authoring"))
        assertFalse("con 12 campos la versión es segura", c.getBoolean("assumed"))
    }

    @Test
    fun otrasOrientacionesNoSeCompensan() {
        for (o in listOf(1, 2, 3, 4, 6, 8)) {
            val u = Uri.parse("content://media/external/images/media/${100 + o}")
            exif[u] = o
            putLegacy(legacy13Geometry, u)
            assertEquals("EXIF $o", LegacyRecipeFormat.decode(legacy13Geometry)!!.recipe, store().load(u))
            assertFalse(stored(u)!!.getJSONObject("meta").has("exifCompensation"))
        }
    }

    @Test
    fun recetaSinGeometriaNoSeCompensaNiNecesitaLaFoto() {
        exif[uri] = null // la foto no se puede leer
        putLegacy(legacy13Color)
        assertEquals(28f, store().load(uri).warmth, 0f)
        assertTrue("se migra sin leer la foto", stored() != null)
        assertFalse(stored()!!.getJSONObject("meta").has("exifCompensation"))
    }

    @Test
    fun fotoNoIdentificable_noSeMigraHastaPoderLeerla() {
        exif[uri] = null
        putLegacy(legacy13Geometry)
        val pending = store().load(uri)
        assertEquals("sin compensar mientras tanto", 1, pending.turns)
        assertNull("no se escribe nada", stored())
        // Más tarde la foto vuelve a estar disponible.
        exif[uri] = 5
        assertEquals(3, store().load(uri).turns)
        assertTrue(stored()!!.getJSONObject("meta").has("exifCompensation"))
    }
}
