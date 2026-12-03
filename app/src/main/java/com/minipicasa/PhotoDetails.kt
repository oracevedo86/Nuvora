// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import java.text.DateFormat
import java.util.Date
import java.util.Locale

// Fecha y detalles de una foto desde MediaStore. Hacen consultas: llamarlas fuera del hilo principal.

internal fun photoDateLabel(context: Context, uri: Uri): Pair<String, String>? {
    return try {
        val projection = arrayOf(
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_MODIFIED
        )
        context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return null
            val takenIndex = cursor.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
            val modifiedIndex = cursor.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)
            val taken = if (takenIndex >= 0 && !cursor.isNull(takenIndex)) cursor.getLong(takenIndex) else 0L
            val modified = if (modifiedIndex >= 0 && !cursor.isNull(modifiedIndex)) cursor.getLong(modifiedIndex) * 1000L else 0L
            val timestamp = if (taken > 0L) taken else modified
            if (timestamp <= 0L) return null
            val date = Date(timestamp)
            DateFormat.getDateInstance(DateFormat.LONG, Locale.getDefault()).format(date) to
                DateFormat.getTimeInstance(DateFormat.SHORT, Locale.getDefault()).format(date)
        }
    } catch (_: Exception) {
        null
    }
}

internal data class PhotoDetails(
    val name: String,
    val size: String,
    val resolution: String,
    val dateLabel: String,
    val dateValue: String
)

internal fun readPhotoDetails(context: Context, uri: Uri): PhotoDetails? {
    return try {
        val columns = arrayOf(
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED
        )
        context.contentResolver.query(uri, columns, null, null, null)?.use { c ->
            if (!c.moveToFirst()) return null
            fun value(column: String): Long {
                val i = c.getColumnIndex(column)
                return if (i >= 0 && !c.isNull(i)) c.getLong(i) else 0L
            }
            val nameIndex = c.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
            val name = if (nameIndex >= 0) c.getString(nameIndex) ?: context.getString(R.string.unnamed_photo) else context.getString(R.string.unnamed_photo)
            val bytes = value(MediaStore.Images.Media.SIZE)
            val width = value(MediaStore.Images.Media.WIDTH)
            val height = value(MediaStore.Images.Media.HEIGHT)
            val taken = value(MediaStore.Images.Media.DATE_TAKEN)
            val added = value(MediaStore.Images.Media.DATE_ADDED) * 1000L
            val stamp = if (taken > 0L) taken else added
            val date = if (stamp > 0L)
                DateFormat.getDateTimeInstance(DateFormat.LONG, DateFormat.SHORT, Locale.getDefault()).format(Date(stamp))
            else context.getString(R.string.not_available)
            PhotoDetails(
                name,
                if (bytes > 0L) String.format(Locale.getDefault(), "%.2f MB", bytes / 1048576.0) else context.getString(R.string.not_available),
                if (width > 0L && height > 0L) context.getString(R.string.photo_resolution, width, height) else context.getString(R.string.not_available),
                context.getString(if (taken > 0L) R.string.date_taken else R.string.date_added),
                date
            )
        }
    } catch (_: Exception) { null }
}
