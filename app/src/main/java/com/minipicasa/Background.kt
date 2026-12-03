// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import java.util.concurrent.Executors

/**
 * Trabajo fuera del hilo principal que no depende de una pantalla:
 * - [storage]: un solo hilo para recetas. Lecturas y escrituras se ejecutan en orden, así
 *   una pantalla que se abre justo después de guardar siempre ve lo último guardado.
 * - [scope]: vive mientras viva el proceso; salir del editor no cancela una exportación.
 */
object Background {
    val storage: CoroutineDispatcher = Executors.newSingleThreadExecutor { r ->
        Thread(r, "nuvora-recetas").apply { isDaemon = true }
    }.asCoroutineDispatcher()

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}
