// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import android.content.Context
import androidx.core.content.ContextCompat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Ayuda contextual: temas completos en español e inglés, sin conexión, con identificadores estables. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HelpRegistryTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()

    /** Identificadores publicados: cambiarlos rompería enlaces y "ayudas vistas". */
    private val stableIds = listOf(
        "light.brightness", "light.contrast", "light.shadows", "color.temperature", "color.saturation",
        // Alpha 5: mezcla HSL (temas nuevos; los anteriores no cambian de identificador).
        "color.hsl", "color.hsl.hue", "color.hsl.saturation", "color.hsl.luminance",
        // Alpha 6: gradación de color (temas nuevos; los anteriores no cambian de identificador).
        "color.grading", "color.grading.shadows", "color.grading.midtones", "color.grading.highlights",
        "color.grading.hue", "color.grading.saturation", "color.grading.luminance", "color.grading.blend", "color.grading.balance",
        "curves", "effects.color", "effects.vignette", "recipes.presets", "tools.auto_enhance",
        "tools.histogram", "tools.compare", "tools.undo_redo", "crop.ratio", "crop.rotate_flip",
        "export.quality", "wallpaper.framing"
    )

    @Test
    fun identificadoresEstablesYUnicos() {
        assertEquals(stableIds, HelpRegistry.topics.map { it.id })
        assertEquals(stableIds.size, stableIds.toSet().size)
        for (id in stableIds) assertEquals(id, HelpRegistry.get(id)!!.id)
        assertNull(HelpRegistry.get("no.existe"))
    }

    private fun texts(): List<Triple<String, String, String>> = HelpRegistry.topics.map {
        Triple(context.getString(it.title), context.getString(it.explanation), context.getString(it.tip))
    }

    @Test
    @Config(qualifiers = "es")
    fun textosEnEspanol() {
        val t = texts()
        for ((title, body, tip) in t) assertTrue(title.isNotBlank() && body.length > 20 && tip.length > 20)
        assertEquals("Curvas RGB", context.getString(HelpRegistry.get(HelpRegistry.Ids.CURVES)!!.title))
        assertEquals("Mezcla HSL", context.getString(HelpRegistry.get(HelpRegistry.Ids.HSL)!!.title))
        assertEquals("Consejo", context.getString(R.string.help_tip_label))
    }

    @Test
    @Config(qualifiers = "en")
    fun textosEnIngles() {
        val t = texts()
        for ((title, body, tip) in t) assertTrue(title.isNotBlank() && body.length > 20 && tip.length > 20)
        assertEquals("RGB curves", context.getString(HelpRegistry.get(HelpRegistry.Ids.CURVES)!!.title))
        assertEquals("HSL mix", context.getString(HelpRegistry.get(HelpRegistry.Ids.HSL)!!.title))
        assertNotEquals("Consejo", context.getString(R.string.help_tip_label))
    }

    @Test
    fun ejemplosVisualesDisponiblesSinConexion() {
        val withExample = HelpRegistry.topics.filter { it.example != null }
        assertTrue("al menos un ejemplo visual", withExample.isNotEmpty())
        for (topic in withExample) assertNotNull(topic.id, ContextCompat.getDrawable(context, topic.example!!))
    }

    @Test
    fun cadaTemaTieneTextosDistintos() {
        val titles = texts().map { it.first }
        assertEquals("títulos únicos", titles.size, titles.toSet().size)
    }
}
