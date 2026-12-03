// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import android.content.Context
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface

/**
 * Único punto de lectura y aplicación de la orientación EXIF para editor, recorte,
 * Wallpaper Studio y exportación. El visor usa Coil, que aplica la misma convención.
 */
object ExifOrientation {

    /** Etiqueta EXIF Orientation (1 a 8) de la imagen, o 1 si no tiene. */
    fun read(context: Context, uri: Uri): Int =
        context.contentResolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL

    /** Matriz que endereza los píxeles guardados según la etiqueta EXIF. */
    fun matrix(exifOrientation: Int): Matrix = matrix(Orientation.fromExif(exifOrientation))

    /** Matriz de una orientación: primero los giros y después el espejo. */
    fun matrix(orientation: Orientation): Matrix = Matrix().apply {
        if (orientation.turns != 0) postRotate(90f * orientation.turns)
        if (orientation.flipHorizontal) postScale(-1f, 1f)
    }
}
