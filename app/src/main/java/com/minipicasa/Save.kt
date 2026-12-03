// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri

// Camino de carga de alpha 3.9: decodifica la foto completa y aplica la orientación EXIF.
// La exportación ya no lo usa (ver Exporter.kt); se conserva para las pruebas que comparan
// el resultado y el consumo de memoria con alpha 3.9.
private fun loadOriginalBitmap(context: Context, uri: Uri): Bitmap? {
    val orientation = ExifOrientation.read(context, uri)

    val options = BitmapFactory.Options().apply {
        inMutable = true
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val decoded = context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, options)
    } ?: return null

    val matrix = ExifOrientation.matrix(orientation)
    if (matrix.isIdentity) return decoded
    val oriented = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
    if (oriented !== decoded) decoded.recycle()
    return oriented
}
