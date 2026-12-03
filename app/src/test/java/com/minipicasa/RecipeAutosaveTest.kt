// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import org.junit.Assert.assertEquals
import org.junit.Test

/** Política de guardado del editor, sin Android. */
class RecipeAutosaveTest {

    private val writes = mutableListOf<Recipe>()
    private val autosave = RecipeAutosave { writes += it }

    @Test
    fun unArrastreDeCienPasosEscribeUnaSolaVez() {
        autosave.loaded(Recipe())
        var r = Recipe()
        repeat(100) { i ->
            r = r.copy(brightness = i.toFloat())
            autosave.onChange(r, gestureActive = true)
        }
        assertEquals(0, writes.size)
        autosave.onChange(r, gestureActive = false) // fin del gesto
        assertEquals(listOf(r), writes)
    }

    @Test
    fun cambioPuntualSeEscribeAlMomento() {
        autosave.loaded(Recipe())
        autosave.onChange(Recipe(effect = 1), gestureActive = false)
        assertEquals(listOf(Recipe(effect = 1)), writes)
    }

    @Test
    fun sinCambiosNoSeEscribe() {
        autosave.loaded(Recipe(brightness = 5f))
        autosave.onChange(Recipe(brightness = 5f), gestureActive = false)
        autosave.flush(Recipe(brightness = 5f))
        assertEquals(0, writes.size)
    }

    @Test
    fun salirAMitadDeUnGestoNoPierdeElAjuste() {
        autosave.loaded(Recipe())
        autosave.onChange(Recipe(shadows = 30f), gestureActive = true)
        autosave.flush(Recipe(shadows = 30f)) // onDispose / ON_STOP
        assertEquals(listOf(Recipe(shadows = 30f)), writes)
        autosave.onChange(Recipe(shadows = 30f), gestureActive = false)
        assertEquals("no se repite", 1, writes.size)
    }

    @Test
    fun nadaSeEscribeAntesDeCargarLaRecetaGuardada() {
        autosave.onChange(Recipe(brightness = 9f), gestureActive = false)
        autosave.flush(Recipe(brightness = 9f))
        assertEquals("no debe pisar la receta guardada con valores provisionales", 0, writes.size)
    }

    @Test
    fun deshacerYRehacerSeEscriben() {
        autosave.loaded(Recipe())
        autosave.onChange(Recipe(warmth = 10f), false)
        autosave.onChange(Recipe(), false) // deshacer
        autosave.onChange(Recipe(warmth = 10f), false) // rehacer
        assertEquals(listOf(Recipe(warmth = 10f), Recipe(), Recipe(warmth = 10f)), writes)
    }
}
