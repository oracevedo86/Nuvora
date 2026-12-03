// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Estado de una sesión del editor, separado de la interfaz para poder probarlo en la JVM:
 * receta actual, deshacer y rehacer (hasta [MAX_UNDO] pasos), gestos de los sliders y
 * cuándo guardar.
 *
 * Mismas reglas que alpha 3.9:
 * - un arrastre completo de un slider es un solo paso de deshacer;
 * - un cambio puntual (efecto, preset, retoque automático) es un paso;
 * - deshacer cierra primero el gesto en curso.
 * Nuevo en Alpha 4: no se aceptan cambios hasta cargar la receta guardada.
 */
class EditorSession(initial: Recipe?, private val autosave: RecipeAutosave) {

    companion object {
        const val MAX_UNDO = 50
    }

    var recipe by mutableStateOf(initial ?: Recipe())
        private set

    /** Si ya se cargó la receta guardada (o se recibió una al abrir). */
    var loaded by mutableStateOf(initial != null)
        private set

    /** Receta al empezar el gesto en curso, o null si no hay ninguno. */
    var gestureStart by mutableStateOf<Recipe?>(null)
        private set

    private val undoStack = mutableStateListOf<Recipe>()
    private val redoStack = mutableStateListOf<Recipe>()

    val gestureActive: Boolean get() = gestureStart != null
    val canUndo: Boolean get() = undoStack.isNotEmpty() || gestureStart != null
    val canRedo: Boolean get() = redoStack.isNotEmpty() && gestureStart == null

    init {
        if (initial != null) autosave.loaded(initial)
    }

    /** La receta guardada llegó desde el almacenamiento. Sólo cuenta la primera vez. */
    fun onLoaded(stored: Recipe) {
        if (loaded) return
        recipe = stored
        autosave.loaded(stored)
        loaded = true
    }

    /** Un paso de un gesto continuo (slider). */
    fun adjust(next: Recipe) {
        if (!loaded || next == recipe) return
        if (gestureStart == null) gestureStart = recipe
        recipe = next
    }

    /** Fin del gesto: si cambió algo, se convierte en un paso de deshacer. */
    fun finishAdjustment() {
        gestureStart?.let { if (it != recipe) pushUndo(it) }
        gestureStart = null
    }

    /** Cambio puntual. */
    fun commit(next: Recipe) {
        if (!loaded) return
        finishAdjustment()
        if (next != recipe) {
            pushUndo(recipe)
            recipe = next
        }
    }

    fun undo(): Boolean {
        finishAdjustment()
        if (undoStack.isEmpty()) return false
        redoStack.add(recipe)
        recipe = undoStack.removeAt(undoStack.lastIndex)
        return true
    }

    fun redo(): Boolean {
        if (redoStack.isEmpty()) return false
        undoStack.add(recipe)
        recipe = redoStack.removeAt(redoStack.lastIndex)
        return true
    }

    /** Guarda si no hay un gesto en curso (al terminar un gesto o tras un cambio puntual). */
    fun persistIfIdle() = autosave.onChange(recipe, gestureActive)

    /** Guarda lo pendiente aunque haya un gesto en curso (al salir o pasar a segundo plano). */
    fun flush() = autosave.flush(recipe)

    private fun pushUndo(previous: Recipe) {
        undoStack.add(previous)
        if (undoStack.size > MAX_UNDO) undoStack.removeAt(0)
        redoStack.clear()
    }
}
