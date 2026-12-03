// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import android.content.Context
import android.net.Uri
import com.minipicasa.LegacyGeometry.Authoring
import com.minipicasa.RecipeStore.Reinterpretation
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Recuperación de recetas migradas cuya versión de origen se identificó mal. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecipeReinterpretTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val uri = Uri.parse("content://media/external/images/media/55")
    private val store get() = RecipeStore(context) { 5 } // foto con EXIF 5
    private val legacyText = "5.0|1.0|1.0|0.0|0|0.0|1|0.1|0.2|0.9|0.8|true|0.0" // 13 campos, 1 giro + espejo
    private val legacy = LegacyRecipeFormat.decode(legacyText)!!.recipe

    private fun meta() = JSONObject(
        context.getSharedPreferences(RecipeStore.PREFS_V2, Context.MODE_PRIVATE).getString(uri.toString(), null)!!
    ).getJSONObject("meta")

    private fun expectedFor(a: Authoring) = LegacyGeometry.compensate(legacy, LegacyGeometry.oldPreview(5, a)!!)

    private fun migrate(): Recipe {
        context.getSharedPreferences(RecipeStore.PREFS_LEGACY, Context.MODE_PRIVATE).edit().putString(uri.toString(), legacyText).commit()
        return store.load(uri)
    }

    @Test
    fun cambiarA102YVolver_esReversible() {
        val migrated = migrate()
        assertEquals(expectedFor(Authoring.ROTATED_180).turns, migrated.turns)

        assertEquals(Reinterpretation.APPLIED, store.reinterpretLegacyOrigin(uri, Authoring.RAW_PREVIEW))
        val asRaw = store.load(uri)
        assertEquals(expectedFor(Authoring.RAW_PREVIEW).turns, asRaw.turns)
        assertEquals(expectedFor(Authoring.RAW_PREVIEW).flipHorizontal, asRaw.flipHorizontal)
        assertEquals("1.0.0-1.0.2", meta().getJSONObject("exifCompensation").getString("authoring"))
        assertFalse("confirmado por el usuario", meta().getJSONObject("exifCompensation").getBoolean("assumed"))
        assertEquals("1.0.3-2.0-alpha.3.9", meta().getString("reinterpretedFrom"))

        assertEquals(Reinterpretation.APPLIED, store.reinterpretLegacyOrigin(uri, Authoring.ROTATED_180))
        assertEquals(migrated, store.load(uri))
    }

    @Test
    fun sinCompensacion_vuelveALosValoresHeredados() {
        migrate()
        assertEquals(Reinterpretation.APPLIED, store.reinterpretLegacyOrigin(uri, null))
        val r = store.load(uri)
        assertEquals(legacy.turns, r.turns)
        assertEquals(legacy.flipHorizontal, r.flipHorizontal)
        assertFalse(meta().has("exifCompensation"))
        // Y desde ahí se puede volver a compensar.
        assertEquals(Reinterpretation.APPLIED, store.reinterpretLegacyOrigin(uri, Authoring.ROTATED_180))
        assertEquals(expectedFor(Authoring.ROTATED_180).turns, store.load(uri).turns)
    }

    @Test
    fun conservaColorYRecorteEditadosDespues() {
        migrate()
        store.save(uri, store.load(uri).copy(brightness = 40f, cropR = 0.7f))
        assertEquals(Reinterpretation.APPLIED, store.reinterpretLegacyOrigin(uri, Authoring.RAW_PREVIEW))
        val r = store.load(uri)
        assertEquals(40f, r.brightness, 0f)
        assertEquals(0.7f, r.cropR, 0f)
    }

    @Test
    fun noTocaNadaSiElUsuarioCambioLaGeometria() {
        val migrated = migrate()
        val edited = migrated.copy(turns = (migrated.turns + 1) % 4)
        store.save(uri, edited)
        assertEquals(Reinterpretation.GEOMETRY_CHANGED, store.reinterpretLegacyOrigin(uri, Authoring.RAW_PREVIEW))
        assertEquals(edited, store.load(uri))
    }

    @Test
    fun noAplicaARecetasSinOrigenHeredado() {
        store.save(uri, Recipe(turns = 1))
        assertEquals(Reinterpretation.NOT_APPLICABLE, store.reinterpretLegacyOrigin(uri, Authoring.RAW_PREVIEW))
        val other = Uri.parse("content://media/external/images/media/56")
        assertEquals(Reinterpretation.NOT_APPLICABLE, store.reinterpretLegacyOrigin(other, null))
    }
}
