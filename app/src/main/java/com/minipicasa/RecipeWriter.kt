// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.launch

/**
 * Cola de escritura de recetas.
 *
 * - [enqueue] guarda la receta más reciente de cada foto y la escribe en segundo plano.
 *   Varias escrituras seguidas de la misma foto se agrupan en una.
 * - [flushNow] escribe lo pendiente en el hilo que llama, sin esperar al segundo plano.
 *   Se usa al cerrar el editor y en ON_STOP: SharedPreferences.apply() queda registrado
 *   antes de que Android complete la detención de la actividad, que espera a que esas
 *   escrituras lleguen al disco. Así no se pierde el último ajuste aunque el sistema
 *   cierre la app justo después.
 * - [pending] permite que una lectura vea lo que aún no se escribió.
 *
 * Todas las escrituras pasan por el mismo cerrojo, en orden: nunca una versión anterior
 * sobrescribe una posterior.
 */
object RecipeWriter {

    private val lock = Any()
    private val queue = LinkedHashMap<String, Pair<Uri, Recipe>>()

    fun enqueue(context: Context, uri: Uri, recipe: Recipe) {
        val app = context.applicationContext
        synchronized(lock) { queue[uri.toString()] = uri to recipe }
        Background.scope.launch(Background.storage) { drain(app) }
    }

    /** Escribe ahora todo lo pendiente. Seguro de llamar desde el hilo principal: son escrituras breves. */
    fun flushNow(context: Context) = drain(context.applicationContext)

    fun pending(uri: Uri): Recipe? = synchronized(lock) { queue[uri.toString()]?.second }

    private fun drain(context: Context) {
        synchronized(lock) {
            val store = RecipeStore(context)
            while (queue.isNotEmpty()) {
                val key = queue.keys.first()
                val (uri, recipe) = queue.remove(key)!!
                store.save(uri, recipe)
            }
        }
    }
}
