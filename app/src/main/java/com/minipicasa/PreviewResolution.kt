// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import android.app.ActivityManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity

/**
 * Resolución de la previsualización del editor según la pantalla y la memoria.
 *
 * Alpha 3.9 usaba siempre 900 px de lado mayor: borroso en tablets y en pantallas de alta
 * densidad. Ahora se usa lo que el panel de la foto puede mostrar, con límites:
 * - nunca menos de [MIN] ni más de [MAX];
 * - en dispositivos con poca memoria, como mucho [LOW_MEMORY_MAX].
 * Mientras se arrastra un slider se procesa una versión de [DRAFT] px para responder rápido,
 * y al soltar se vuelve a la resolución completa.
 */
object PreviewResolution {
    const val MIN = 720
    const val MAX = 2048
    const val LOW_MEMORY_MAX = 1280
    const val DRAFT = 720

    /** Lado mayor de la previsualización para una pantalla de [widthPx] × [heightPx]. */
    fun editorLongSide(widthPx: Int, heightPx: Int, memoryClassMb: Int, lowRamDevice: Boolean): Int {
        val longest = maxOf(widthPx, heightPx)
        val shortest = minOf(widthPx, heightPx)
        // Vertical: el panel ocupa todo el ancho. Horizontal amplio: ~60 % del ancho.
        val panel = maxOf(shortest, longest * 3 / 5)
        val cap = if (lowRamDevice || memoryClassMb in 1..127) LOW_MEMORY_MAX else MAX
        return panel.coerceIn(MIN, cap)
    }

    /** Lado mayor de la versión reducida para los gestos, o null si no compensa crearla. */
    fun draftLongSide(previewLongSide: Int): Int? = if (previewLongSide > DRAFT * 5 / 4) DRAFT else null
}

@Composable
fun rememberEditorPreviewSide(): Int {
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current.density
    val context = LocalContext.current
    // Se calcula una vez por pantalla del editor: girar el dispositivo no recarga la foto.
    return remember {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        PreviewResolution.editorLongSide(
            (configuration.screenWidthDp * density).toInt(),
            (configuration.screenHeightDp * density).toInt(),
            am?.memoryClass ?: 0,
            am?.isLowRamDevice ?: false
        )
    }
}
