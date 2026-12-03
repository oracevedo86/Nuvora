// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri

// Carga la foto reducida y bien girada.
fun loadScaledBitmap(context: Context, uri: Uri, maxSide: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, bounds)
    }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide * 2) sample *= 2

    val opts = BitmapFactory.Options().apply { inSampleSize = sample; inMutable = true }
    var bmp = context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, opts)
    } ?: return null

    val scale = maxSide.toFloat() / maxOf(bmp.width, bmp.height)
    val matrix = Matrix()
    if (scale < 1f) matrix.postScale(scale, scale)

    // La escala es uniforme, así que da igual aplicarla antes o después de orientar.
    matrix.postConcat(ExifOrientation.matrix(ExifOrientation.read(context, uri)))
    val oriented = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
    if (oriented !== bmp && !bmp.isRecycled) bmp.recycle()
    return oriented
}

/** Mensaje para un fallo al abrir una foto en el editor, el recorte o Wallpaper Studio. */
fun imageLoadErrorMessage(error: Throwable): Int = when (error) {
    is java.io.FileNotFoundException -> R.string.export_error_not_found
    is SecurityException -> R.string.export_error_permission
    is OutOfMemoryError -> R.string.export_error_memory
    is ExportException -> error.error.messageRes
    else -> R.string.export_error_unsupported
}
