// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Estado del editor (EditorSession): mismas reglas de deshacer/rehacer que alpha 3.9. */
class EditorSessionTest {

    private val writes = mutableListOf<Recipe>()
    private fun session(initial: Recipe? = null) = EditorSession(initial, RecipeAutosave { writes += it })

    private fun loaded(r: Recipe = Recipe()) = session().also { it.onLoaded(r) }

    private fun drag(s: EditorSession, vararg values: Float) {
        for (v in values) s.adjust(s.recipe.copy(brightness = v))
        s.finishAdjustment()
    }

    @Test
    fun unArrastreEsUnSoloPasoDeDeshacer() {
        val s = loaded()
        drag(s, 10f, 20f, 30f)
        assertEquals(30f, s.recipe.brightness, 0f)
        assertTrue(s.undo())
        assertEquals(Recipe(), s.recipe)
        assertFalse(s.canUndo)
        assertTrue(s.redo())
        assertEquals(30f, s.recipe.brightness, 0f)
    }

    @Test
    fun deshacerDuranteUnGestoLoCierraPrimero() {
        val s = loaded()
        s.adjust(Recipe(shadows = 40f))
        assertTrue("se puede deshacer en mitad del gesto", s.canUndo)
        assertFalse("no se puede rehacer en mitad del gesto", s.canRedo)
        assertTrue(s.undo())
        assertEquals(Recipe(), s.recipe)
    }

    @Test
    fun unCambioNuevoBorraRehacer() {
        val s = loaded()
        s.commit(Recipe(effect = 1))
        s.undo()
        assertTrue(s.canRedo)
        s.commit(Recipe(effect = 2))
        assertFalse(s.canRedo)
    }

    @Test
    fun cambioIgualNoCreaPaso() {
        val s = loaded(Recipe(effect = 1))
        s.commit(Recipe(effect = 1))
        drag(s, 0f) // mismo brillo: el gesto no cambia nada
        assertFalse(s.canUndo)
    }

    @Test
    fun historialLimitadoA50Pasos() {
        val s = loaded()
        repeat(60) { i -> s.commit(Recipe(brightness = i + 1f)) }
        var steps = 0
        while (s.undo()) steps++
        assertEquals(EditorSession.MAX_UNDO, steps)
        assertEquals("el paso más antiguo se descarta", 10f, s.recipe.brightness, 0f)
    }

    @Test
    fun nadaSeAceptaNiSeGuardaAntesDeCargar() {
        val s = session()
        s.adjust(Recipe(brightness = 5f))
        s.commit(Recipe(effect = 1))
        s.persistIfIdle()
        s.flush()
        assertEquals(Recipe(), s.recipe)
        assertEquals(0, writes.size)
        s.onLoaded(Recipe(warmth = 12f))
        assertEquals(Recipe(warmth = 12f), s.recipe)
        s.onLoaded(Recipe(warmth = 99f)) // sólo cuenta la primera carga
        assertEquals(Recipe(warmth = 12f), s.recipe)
    }

    @Test
    fun guardaAlTerminarElGestoYAlSalir() {
        val s = loaded()
        s.adjust(Recipe(brightness = 10f))
        s.persistIfIdle()
        assertEquals("durante el gesto no se escribe", 0, writes.size)
        s.flush() // salir del editor a mitad del gesto
        assertEquals(listOf(Recipe(brightness = 10f)), writes)
        s.finishAdjustment()
        s.persistIfIdle()
        assertEquals("sin cambios nuevos no se repite", 1, writes.size)
    }

    @Test
    fun recetaRecibidaAlAbrirCuentaComoCargada() {
        val s = session(Recipe(vignette = 20f))
        assertTrue(s.loaded)
        s.commit(Recipe(vignette = 30f))
        s.persistIfIdle()
        assertEquals(listOf(Recipe(vignette = 30f)), writes)
    }
}
