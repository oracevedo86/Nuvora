// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.withContext

/**
 * Cuándo guardar la receta del editor. Sin Android: se prueba en la JVM.
 *
 * - Mientras se arrastra un slider no se escribe nada.
 * - Al terminar el gesto, o con un cambio puntual (efecto, preset, deshacer…), se escribe una vez.
 * - [flush] escribe lo pendiente aunque haya un gesto en curso: al salir del editor o
 *   cuando la app pasa a segundo plano, para no perder ajustes.
 * - Nunca se escribe antes de haber cargado la receta guardada.
 */
class RecipeAutosave(private val write: (Recipe) -> Unit) {
    private var lastWritten: Recipe? = null
    private var ready = false

    /** La receta que se cargó (o que ya estaba guardada) y a partir de la cual se edita. */
    fun loaded(recipe: Recipe) {
        lastWritten = recipe
        ready = true
    }

    fun onChange(recipe: Recipe, gestureActive: Boolean) {
        if (!gestureActive) flush(recipe)
    }

    fun flush(recipe: Recipe) {
        if (!ready || recipe == lastWritten) return
        lastWritten = recipe
        write(recipe)
    }
}

// Acceso a recetas fuera del hilo principal. Un solo hilo (Background.storage) mantiene el orden:
// una lectura posterior a una escritura siempre ve lo escrito.

// Las lecturas ven primero lo que está en la cola de escritura (RecipeWriter).

suspend fun loadRecipeInBackground(context: Context, uri: Uri): Recipe {
    val app = context.applicationContext
    return withContext(Background.storage) { RecipeWriter.pending(uri) ?: RecipeStore(app).load(uri) }
}

suspend fun hasRecipeInBackground(context: Context, uri: Uri): Boolean {
    val app = context.applicationContext
    return withContext(Background.storage) {
        RecipeWriter.pending(uri)?.let { it != Recipe() } ?: RecipeStore(app).has(uri)
    }
}

fun saveRecipeInBackground(context: Context, uri: Uri, recipe: Recipe) = RecipeWriter.enqueue(context, uri, recipe)

/** Escribe ya lo pendiente (al cerrar el editor o pasar a segundo plano). */
fun flushRecipesNow(context: Context) = RecipeWriter.flushNow(context)
