// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.util.Log
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream

/** Motivos de fallo de una exportación, cada uno con su mensaje en español e inglés. */
enum class ExportError(val messageRes: Int) {
    SOURCE_NOT_FOUND(R.string.export_error_not_found),
    PERMISSION_DENIED(R.string.export_error_permission),
    UNSUPPORTED_FORMAT(R.string.export_error_unsupported),
    TOO_LARGE(R.string.export_error_too_large),
    OUT_OF_MEMORY(R.string.export_error_memory),
    WRITE_FAILED(R.string.export_error_write),
    STORAGE_PERMISSION_REQUIRED(R.string.export_error_storage_permission),
    STORAGE_UNAVAILABLE(R.string.export_error_storage_unavailable)
}

class ExportException(val error: ExportError, message: String, cause: Throwable? = null) : Exception(message, cause)

/** Foto de origen: tamaño guardado, orientación EXIF y lectura de una zona. */
interface ExportSource {
    val width: Int
    val height: Int
    val exifOrientation: Int
    /** Si se puede decodificar sólo una zona sin cargar la foto entera. */
    val supportsRegions: Boolean
    /** Píxeles de [rect], en ARGB_8888. */
    fun decodeRegion(rect: PixelRect): Bitmap
}

/** Bytes que se pueden reservar ahora para mapas de bits, o null si no se sabe. */
fun interface MemoryBudget {
    fun availableBytes(): Long?
}

/**
 * Renderizado a resolución original con el menor consumo posible:
 * decodifica sólo la zona recortada, la orienta una sola vez y aplica el color sobre ella.
 * El resultado es idéntico al de alpha 3.9 (ver ExportPlannerTest y ExportRendererTest).
 */
object ExportRenderer {

    private const val TAG = "Nuvora"

    fun render(
        source: ExportSource,
        recipe: Recipe,
        budget: MemoryBudget = MemoryBudget { null },
        check: () -> Unit = {}
    ): Bitmap {
        val plan = ExportPlanner.plan(source.width, source.height, source.exifOrientation, recipe)
        val needed = ExportPlanner.peakBytes(plan, source.width, source.height, source.supportsRegions)
        if (plan.sourceRect.area > Int.MAX_VALUE / 4) {
            throw ExportException(ExportError.TOO_LARGE, "región de ${plan.sourceRect.area} píxeles")
        }
        budget.availableBytes()?.let { available ->
            if (needed > available) {
                throw ExportException(ExportError.TOO_LARGE, "se necesitan $needed bytes y hay $available")
            }
        }
        check()
        var region: Bitmap? = null
        var oriented: Bitmap? = null
        try {
            region = source.decodeRegion(plan.sourceRect)
            check()
            oriented = orient(region, plan.orientation)
            if (oriented !== region) {
                region.recycle()
                region = null
            }
            check()
            val result = applyColor(oriented, recipe, inPlace = true, cancellationCheck = check)
            if (result !== oriented) oriented.recycle()
            oriented = null
            region = null
            return result
        } catch (error: Throwable) {
            oriented?.let { if (!it.isRecycled) it.recycle() }
            region?.let { if (!it.isRecycled) it.recycle() }
            throw error
        }
    }

    /** Aplica [o] con una sola copia y sin filtrado: los giros de 90° sólo mueven píxeles. */
    fun orient(src: Bitmap, o: Orientation): Bitmap {
        if (o == Orientation.Normal) {
            return if (src.isMutable && src.config == Bitmap.Config.ARGB_8888) src
            else src.copy(Bitmap.Config.ARGB_8888, true).also { src.recycle() }
        }
        val (w, h) = ExportPlanner.orientedSize(src.width, src.height, o)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        try {
            val m = ExifOrientation.matrix(o)
            val bounds = RectF(0f, 0f, src.width.toFloat(), src.height.toFloat())
            m.mapRect(bounds)
            m.postTranslate(-bounds.left, -bounds.top)
            Canvas(out).drawBitmap(src, m, null)
            return out
        } catch (error: Throwable) {
            out.recycle()
            throw error
        }
    }
}

/** Foto de origen leída a través de ContentResolver. */
class UriExportSource private constructor(
    private val context: Context,
    private val uri: Uri,
    override val width: Int,
    override val height: Int,
    override val exifOrientation: Int,
    private val mimeType: String?
) : ExportSource {

    // JPEG, PNG y WebP; HEIF desde Android 9. Para el resto se usa la decodificación completa.
    override val supportsRegions: Boolean = when (mimeType) {
        "image/jpeg", "image/png", "image/webp" -> true
        "image/heif", "image/heic" -> Build.VERSION.SDK_INT >= 28
        else -> false
    }

    override fun decodeRegion(rect: PixelRect): Bitmap {
        if (supportsRegions) {
            try {
                decodeWithRegionDecoder(rect)?.let { return it }
            } catch (error: Exception) {
                // Algunos archivos (o entornos) no admiten regiones aunque el formato sí.
                Log.w("Nuvora", "No se pudo decodificar por regiones; se usa la foto completa", error)
            }
        }
        return decodeFullAndCrop(rect)
    }

    @Suppress("DEPRECATION")
    private fun decodeWithRegionDecoder(rect: PixelRect): Bitmap? = open().use { input ->
        val decoder = if (Build.VERSION.SDK_INT >= 31) BitmapRegionDecoder.newInstance(input)
        else BitmapRegionDecoder.newInstance(input, false)
        // BitmapRegionDecoder ignora inMutable y devuelve un mapa inmutable, que obligaría a
        // otra copia completa para aplicar el color. Se decodifica sobre un mapa propio (inBitmap).
        val target = Bitmap.createBitmap(rect.width, rect.height, Bitmap.Config.ARGB_8888)
        try {
            val options = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inBitmap = target
            }
            val decoded = decoder?.decodeRegion(Rect(rect.left, rect.top, rect.right, rect.bottom), options)
            if (decoded !== target) target.recycle()
            decoded
        } catch (error: Throwable) {
            target.recycle()
            throw error
        } finally {
            decoder?.recycle()
        }
    }

    private fun decodeFullAndCrop(rect: PixelRect): Bitmap {
        val options = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = true
        }
        val full = open().use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw ExportException(ExportError.UNSUPPORTED_FORMAT, "no se pudo decodificar $mimeType")
        if (rect.left == 0 && rect.top == 0 && rect.width == full.width && rect.height == full.height) return full
        try {
            return Bitmap.createBitmap(full, rect.left, rect.top, rect.width, rect.height)
        } finally {
            full.recycle()
        }
    }

    private fun open(): InputStream =
        context.contentResolver.openInputStream(uri) ?: throw FileNotFoundException("$uri")

    companion object {
        fun open(context: Context, uri: Uri): UriExportSource {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            val input = context.contentResolver.openInputStream(uri) ?: throw FileNotFoundException("$uri")
            input.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                throw ExportException(ExportError.UNSUPPORTED_FORMAT, "formato no reconocido: ${bounds.outMimeType}")
            }
            return UriExportSource(
                context, uri, bounds.outWidth, bounds.outHeight,
                ExifOrientation.read(context, uri), bounds.outMimeType
            )
        }
    }
}
