// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import android.Manifest
import android.app.ActivityManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream

sealed class ExportResult {
    data class Success(val uri: Uri, val width: Int, val height: Int, val metadataCopied: Boolean) : ExportResult()
    data class Failure(val error: ExportError, val detail: String) : ExportResult()
    object Cancelled : ExportResult()
}

/**
 * Exportación de una copia editada a resolución original.
 *
 * 1. Renderiza sólo la zona recortada (ExportRenderer).
 * 2. Comprime a JPEG con la calidad elegida en un archivo temporal privado.
 * 3. Copia los metadatos compatibles, sin GPS por defecto.
 * 4. Publica la copia en Pictures/Nuvora: MediaStore en Android 10+, archivo en Android 8 y 9.
 *
 * Nunca quedan archivos a medias: ante un error o una cancelación se borran el temporal y
 * la entrada pendiente. La foto original sólo se lee.
 */
object Exporter {

    private const val TAG = "Nuvora"
    private const val RELATIVE_DIR = "Nuvora"
    private const val TEMP_PREFIX = "nuvora-export-"
    private const val PENDING_PREFIX = ".pending-"

    data class Options(
        val quality: Int = 95,
        val includeLocation: Boolean = false,
        val displayName: String = "Nuvora_${System.currentTimeMillis()}.jpg"
    )

    /** Inicia la exportación fuera de cualquier pantalla y avisa del resultado en el hilo principal. */
    fun start(context: Context, uri: Uri, recipe: Recipe, options: Options, onResult: (ExportResult) -> Unit): Job {
        val app = context.applicationContext
        return Background.scope.launch {
            val result = try {
                export(app, uri, recipe, options)
            } catch (_: CancellationException) {
                ExportResult.Cancelled
            }
            withContext(NonCancellable + kotlinx.coroutines.Dispatchers.Main) { onResult(result) }
        }
    }

    fun needsStoragePermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < 29 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED

    fun systemBudget(context: Context) = MemoryBudget {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return@MemoryBudget null
        val info = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        if (info.availMem <= 0L) null else ((info.availMem - info.threshold).coerceAtLeast(0L) * 3) / 4
    }

    /** Lanza CancellationException si se cancela; cualquier otro problema se devuelve como Failure. */
    suspend fun export(
        context: Context,
        uri: Uri,
        recipe: Recipe,
        options: Options = Options(),
        budget: MemoryBudget = systemBudget(context),
        source: (Context, Uri) -> ExportSource = { c, u -> UriExportSource.open(c, u) },
        legacyStorage: Boolean = Build.VERSION.SDK_INT < 29,
        hasStoragePermission: () -> Boolean = { !needsStoragePermission(context) },
        onStage: (String) -> Unit = {}
    ): ExportResult = withContext(kotlinx.coroutines.Dispatchers.IO) {
        val ctx = currentCoroutineContext()
        val check = { ctx.ensureActive() }
        cleanStaleTemporaries(context, legacyStorage)
        val temp = File(context.cacheDir, "$TEMP_PREFIX${System.nanoTime()}.jpg")
        var stage = "lectura"
        try {
            if (legacyStorage && !hasStoragePermission()) {
                return@withContext ExportResult.Failure(ExportError.STORAGE_PERMISSION_REQUIRED, "Android ${Build.VERSION.SDK_INT}")
            }
            onStage("lectura")
            val src = source(context, uri)
            onStage("procesado")
            val bitmap = ExportRenderer.render(src, recipe, budget, check)
            val width = bitmap.width
            val height = bitmap.height
            stage = "escritura"
            onStage("compresión")
            try {
                temp.outputStream().use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, options.quality.coerceIn(50, 100), out)) {
                        throw IOException("no se pudo comprimir el JPEG")
                    }
                }
            } finally {
                bitmap.recycle()
            }
            check()
            onStage("metadatos")
            val metadataCopied = try {
                ExifMetadata.copy({ context.contentResolver.openInputStream(uri) }, temp, width, height, options.includeLocation)
            } catch (error: Exception) {
                Log.w(TAG, "No se pudieron escribir los metadatos", error)
                false
            }
            check()
            onStage("publicación")
            val published = if (legacyStorage) {
                publishLegacy(context, temp, options.displayName, dateTaken(context, uri), check)
            } else {
                publishMediaStore(context, temp, options.displayName, dateTaken(context, uri), check)
            }
            ExportResult.Success(published, width, height, metadataCopied)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: ExportException) {
            Log.w(TAG, "Exportación fallida: ${error.error}", error)
            ExportResult.Failure(error.error, error.message ?: "")
        } catch (error: FileNotFoundException) {
            val reason = if (stage == "lectura") ExportError.SOURCE_NOT_FOUND else ExportError.WRITE_FAILED
            Log.w(TAG, "Exportación fallida: $reason", error)
            ExportResult.Failure(reason, error.message ?: "")
        } catch (error: SecurityException) {
            Log.w(TAG, "Exportación fallida: permiso", error)
            ExportResult.Failure(ExportError.PERMISSION_DENIED, error.message ?: "")
        } catch (error: IOException) {
            val reason = if (stage == "lectura") ExportError.UNSUPPORTED_FORMAT else ExportError.WRITE_FAILED
            Log.w(TAG, "Exportación fallida: $reason", error)
            ExportResult.Failure(reason, error.message ?: "")
        } catch (error: OutOfMemoryError) {
            Log.w(TAG, "Exportación fallida: memoria", error)
            ExportResult.Failure(ExportError.OUT_OF_MEMORY, error.message ?: "")
        } catch (error: RuntimeException) {
            val reason = if (stage == "lectura") ExportError.UNSUPPORTED_FORMAT else ExportError.WRITE_FAILED
            Log.w(TAG, "Exportación fallida: $reason", error)
            ExportResult.Failure(reason, error.message ?: error.javaClass.simpleName)
        } finally {
            temp.delete()
        }
    }

    private fun dateTaken(context: Context, uri: Uri): Long? = try {
        context.contentResolver.query(uri, arrayOf(MediaStore.Images.Media.DATE_TAKEN), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0).takeIf { it > 0 } else null
        }
    } catch (_: Exception) {
        null
    }

    private suspend fun publishMediaStore(context: Context, temp: File, name: String, dateTaken: Long?, check: () -> Unit): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/" + RELATIVE_DIR)
            put(MediaStore.Images.Media.IS_PENDING, 1)
            dateTaken?.let { put(MediaStore.Images.Media.DATE_TAKEN, it) }
        }
        val target = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("MediaStore no creó la entrada")
        try {
            (resolver.openOutputStream(target) ?: throw IOException("sin flujo de salida")).use { out ->
                temp.inputStream().use { input -> copy(input, out, check) }
            }
            check()
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(target, values, null, null)
            return target
        } catch (error: Throwable) {
            withContext(NonCancellable) { runCatching { resolver.delete(target, null, null) } }
            throw error
        }
    }

    /**
     * Android 8 y 9. Si la app puede escribir en Pictures/Nuvora, se escribe el archivo
     * directamente. Si no (por ejemplo, el permiso se acaba de conceder y el sistema aún no
     * dio acceso al almacenamiento a este proceso), MediaStore crea y escribe el archivo.
     */
    private suspend fun publishLegacy(context: Context, temp: File, name: String, dateTaken: Long?, check: () -> Unit): Uri {
        val dir = legacyDirectory()
        val writable = (dir.isDirectory || dir.mkdirs()) && dir.canWrite()
        if (!writable) {
            Log.i(TAG, "Sin acceso directo a $dir; se guarda a través de MediaStore")
            return publishLegacyMediaStore(context, temp, File(dir, name), dateTaken, check)
        }
        val partial = File(dir, PENDING_PREFIX + name)
        var final = File(dir, name)
        var n = 1
        while (final.exists()) final = File(dir, name.removeSuffix(".jpg") + "_${n++}.jpg")
        try {
            partial.outputStream().use { out -> temp.inputStream().use { input -> copy(input, out, check) } }
            check()
            if (!partial.renameTo(final)) throw IOException("no se pudo renombrar $partial")
        } catch (error: Throwable) {
            withContext(NonCancellable) { partial.delete(); }
            throw error
        }
        MediaScannerConnection.scanFile(context, arrayOf(final.absolutePath), arrayOf("image/jpeg"), null)
        return Uri.fromFile(final)
    }

    private suspend fun publishLegacyMediaStore(
        context: Context, temp: File, target: File, dateTaken: Long?, check: () -> Unit
    ): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, target.name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            @Suppress("DEPRECATION")
            put(MediaStore.Images.Media.DATA, target.absolutePath)
            dateTaken?.let { put(MediaStore.Images.Media.DATE_TAKEN, it) }
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("MediaStore no creó la entrada para $target")
        try {
            (resolver.openOutputStream(uri) ?: throw IOException("sin flujo de salida")).use { out ->
                temp.inputStream().use { input -> copy(input, out, check) }
            }
            check()
        } catch (error: Throwable) {
            withContext(NonCancellable) { runCatching { resolver.delete(uri, null, null) } }
            throw error
        }
        MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), arrayOf("image/jpeg"), null)
        return uri
    }

    private fun copy(input: InputStream, out: java.io.OutputStream, check: () -> Unit) {
        val buffer = ByteArray(256 * 1024)
        while (true) {
            check()
            val read = input.read(buffer)
            if (read < 0) break
            out.write(buffer, 0, read)
        }
    }

    /** Restos de exportaciones interrumpidas (por ejemplo, si el sistema cerró la app). */
    /** Carpeta de las copias en Android 8 y 9. */
    @Suppress("DEPRECATION")
    fun legacyDirectory(): File =
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), RELATIVE_DIR)

    private fun cleanStaleTemporaries(context: Context, legacyStorage: Boolean) {
        val limit = System.currentTimeMillis() - 60 * 60 * 1000L
        context.cacheDir.listFiles { f -> f.name.startsWith(TEMP_PREFIX) && f.lastModified() < limit }
            ?.forEach { it.delete() }
        if (legacyStorage) {
            legacyDirectory().listFiles { f -> f.name.startsWith(PENDING_PREFIX) && f.lastModified() < limit }?.forEach { it.delete() }
        }
    }
}
