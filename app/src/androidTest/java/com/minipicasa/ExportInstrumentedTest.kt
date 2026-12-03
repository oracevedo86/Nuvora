// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import android.Manifest
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Debug
import android.provider.MediaStore
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Exportación real en un dispositivo o emulador: decodificación por regiones, MediaStore
 * (Android 10+) o archivo (Android 8 y 9), metadatos, cancelación y memoria.
 *
 * Las mediciones de memoria se escriben en Logcat con la etiqueta NuvoraMemory; el CI las
 * recoge y las muestra en el resumen. Son mediciones reales del montón nativo, donde viven
 * los mapas de bits desde Android 8.
 */
@RunWith(AndroidJUnit4::class)
class ExportInstrumentedTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val created = mutableListOf<Uri>()
    private val tempFiles = mutableListOf<File>()

    @Before
    fun grantLegacyStorage() {
        if (Build.VERSION.SDK_INT < 29) {
            InstrumentationRegistry.getInstrumentation().uiAutomation
                .grantRuntimePermission(context.packageName, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    @After
    fun cleanUp() {
        for (u in created) {
            if (u.scheme == "file") File(u.path!!).delete() else context.contentResolver.delete(u, null, null)
        }
        tempFiles.forEach { it.delete() }
    }

    // ---- Utilidades ----

    /** JPEG sintético de [w] × [h] con metadatos y GPS, guardado en la caché de la app. */
    private fun makeJpeg(name: String, w: Int, h: Int, orientation: Int, quality: Int = 90): File {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val row = IntArray(w)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val r = (x * 255 / w)
                val g = (y * 255 / h)
                val b = ((x + y) * 3) and 0xFF
                row[x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
            if (y < h / 10) for (x in 0 until w / 10) row[x] = 0xFFFFD800.toInt() // marcador asimétrico
            bmp.setPixels(row, 0, w, 0, y, w, 1)
        }
        val file = File(context.cacheDir, name)
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, quality, it) }
        bmp.recycle()
        ExifInterface(file.absolutePath).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2026:11:20 18:30:05")
            setAttribute(ExifInterface.TAG_MAKE, "OPPO")
            setAttribute(ExifInterface.TAG_MODEL, "Reno 10 5G")
            setLatLong(-33.39, -70.73)
            saveAttributes()
        }
        tempFiles += file
        return file
    }

    private fun sha(f: File) = MessageDigest.getInstance("SHA-256").digest(f.readBytes()).joinToString("") { "%02x".format(it) }

    /** Pico del montón nativo durante [block], por encima del nivel previo, en bytes. */
    private fun <T> measurePeak(block: () -> T): Pair<T, Long> {
        System.gc(); System.runFinalization(); System.gc()
        Thread.sleep(200)
        val baseline = Debug.getNativeHeapAllocatedSize()
        val peak = AtomicLong(baseline)
        val running = AtomicBoolean(true)
        val sampler = Thread {
            while (running.get()) {
                val now = Debug.getNativeHeapAllocatedSize()
                if (now > peak.get()) peak.set(now)
                Thread.sleep(1)
            }
        }.apply { start() }
        try {
            val result = block()
            return result to (peak.get() - baseline)
        } finally {
            running.set(false)
            sampler.join()
        }
    }

    private fun mb(bytes: Long) = "%.1f MB".format(bytes / 1048576.0)

    private fun export(uri: Uri, recipe: Recipe, name: String, includeLocation: Boolean = false): ExportResult.Success {
        val result = runBlocking {
            Exporter.export(context, uri, recipe, Exporter.Options(quality = 92, displayName = name, includeLocation = includeLocation))
        }
        assertTrue("resultado: $result", result is ExportResult.Success)
        return (result as ExportResult.Success).also { created += it.uri }
    }

    private fun boundsOf(uri: Uri): Pair<Int, Int> {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, o) }
        return o.outWidth to o.outHeight
    }

    private fun exifOf(uri: Uri): ExifInterface =
        context.contentResolver.openInputStream(uri)!!.use { ExifInterface(it) }

    // ---- Pruebas ----

    @Test
    fun diagnosticoAlmacenamiento() {
        val dir = Exporter.legacyDirectory()
        val granted = androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        var created = dir.isDirectory || dir.mkdirs()
        var waited = 0
        while (!created && waited < 5000) { Thread.sleep(250); waited += 250; created = dir.isDirectory || dir.mkdirs() }
        Log.i(
            "NuvoraMemory",
            "API ${Build.VERSION.SDK_INT} diagnóstico: permiso=${granted == 0} estado=${android.os.Environment.getExternalStorageState()} " +
                "dir=$dir creado=$created tras ${waited} ms parentWritable=${dir.parentFile?.canWrite()}"
        )
    }

    @Test
    fun regionDecodificadaEsMutable() {
        val file = makeJpeg("nuvora-mutable.jpg", 1600, 1200, 1)
        val source = UriExportSource.open(context, Uri.fromFile(file))
        val region = source.decodeRegion(PixelRect(0, 0, 800, 600))
        Log.i("NuvoraMemory", "API ${Build.VERSION.SDK_INT} región mutable=${region.isMutable} config=${region.config}")
        region.recycle()
    }

    @Test
    fun foto48MP_memoriaAntesYDespues() {
        // 8000 × 6000 guardada con EXIF 6 (se ve 6000 × 8000), giro + espejo + recorte.
        val file = makeJpeg("nuvora-48mp.jpg", 8000, 6000, 6)
        val uri = Uri.fromFile(file)
        val recipe = Recipe(brightness = 8f, warmth = 12f, vignette = 10f, turns = 1, flipHorizontal = true,
            cropL = 0.1f, cropT = 0.1f, cropR = 0.9f, cropB = 0.9f)

        // Antes: camino de alpha 3.9 (foto completa + orientación + giro + espejo + recorte + color).
        val loadAlpha39 = Class.forName("com.minipicasa.SaveKt")
            .getDeclaredMethod("loadOriginalBitmap", Context::class.java, Uri::class.java)
            .apply { isAccessible = true }
        val (oldSize, oldPeak) = measurePeak {
            val original = loadAlpha39.invoke(null, context, uri) as Bitmap
            val edited = applyRecipe(original, recipe, inPlaceColor = true)
            val size = edited.width to edited.height
            if (edited !== original) edited.recycle()
            original.recycle()
            size
        }

        // Después: exportación por regiones.
        val (newSize, newPeak) = measurePeak {
            val out = ExportRenderer.render(UriExportSource.open(context, uri), recipe)
            val size = out.width to out.height
            out.recycle()
            size
        }

        val line = "API ${Build.VERSION.SDK_INT} 48MP EXIF6 giro+espejo+recorte 80%: " +
            "alpha3.9 pico=${mb(oldPeak)} salida=$oldSize | Alpha4 pico=${mb(newPeak)} salida=$newSize | " +
            "reducción=${"%.0f".format(100.0 * (oldPeak - newPeak) / oldPeak)}%"
        Log.i("NuvoraMemory", line)
        assertEquals("misma resolución de salida", oldSize, newSize)
        assertEquals(6400 to 4800, newSize) // 6000 × 8000 girada → 8000 × 6000, recortada al 80 %
        assertTrue("Alpha 4 debe usar menos memoria: $line", newPeak < oldPeak)
    }

    @Test
    fun foto48MP_exportacionCompletaAResolucionOriginal() {
        val file = makeJpeg("nuvora-48mp-b.jpg", 8000, 6000, 1)
        val (result, peak) = measurePeak { export(Uri.fromFile(file), Recipe(contrast = 1.1f), "Nuvora_test_48mp.jpg") }
        Log.i("NuvoraMemory", "API ${Build.VERSION.SDK_INT} 48MP exportación completa (sin girar): pico=${mb(peak)}")
        assertEquals(8000 to 6000, boundsOf(result.uri))
    }

    @Test
    fun metadatosSinGpsYOriginalIntacto() {
        val file = makeJpeg("nuvora-meta.jpg", 1200, 900, 6)
        val before = sha(file)
        val result = export(Uri.fromFile(file), Recipe(cropR = 0.5f), "Nuvora_test_meta.jpg")
        assertEquals(sha(file), before)
        assertEquals(450 to 1200, boundsOf(result.uri)) // 900 × 1200 orientada, mitad izquierda
        val exif = exifOf(result.uri)
        assertEquals("1", exif.getAttribute(ExifInterface.TAG_ORIENTATION))
        assertEquals("2026:11:20 18:30:05", exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
        assertEquals("OPPO", exif.getAttribute(ExifInterface.TAG_MAKE))
        assertEquals("450", exif.getAttribute(ExifInterface.TAG_PIXEL_X_DIMENSION))
        assertNull(exif.latLong)
    }

    @Test
    fun cancelarNoDejaEntradasNiArchivos() {
        val file = makeJpeg("nuvora-cancel.jpg", 3000, 2000, 1)
        val name = "Nuvora_test_cancel_${System.nanoTime()}.jpg"
        lateinit var job: Job
        val outcome = runBlocking {
            val d = async {
                Exporter.export(context, Uri.fromFile(file), Recipe(), Exporter.Options(displayName = name),
                    onStage = { if (it == "publicación") job.cancel() })
            }
            job = d
            runCatching { d.await() }
        }
        assertTrue(outcome.isFailure)
        val projection = arrayOf(MediaStore.Images.Media._ID)
        val count = context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, projection,
            "${MediaStore.Images.Media.DISPLAY_NAME} = ?", arrayOf(name), null
        )?.use { it.count } ?: 0
        assertEquals("sin entradas en MediaStore", 0, count)
        if (Build.VERSION.SDK_INT < 29) {
            assertTrue(Exporter.legacyDirectory().listFiles()?.none { it.name.contains(name) } ?: true)
        }
        assertTrue(context.cacheDir.listFiles()!!.none { it.name.startsWith("nuvora-export-") })
    }

    @Test
    fun rutaDeGuardadoSegunLaVersion() {
        val file = makeJpeg("nuvora-ruta.jpg", 800, 600, 1)
        val result = export(Uri.fromFile(file), Recipe(), "Nuvora_test_ruta.jpg")
        Log.i("NuvoraMemory", "API ${Build.VERSION.SDK_INT}: copia publicada en ${result.uri}")
        if (Build.VERSION.SDK_INT >= 29) {
            assertEquals("content", result.uri.scheme)
        } else {
            // Archivo directo, o MediaStore si este proceso aún no puede escribir en Pictures.
            @Suppress("DEPRECATION")
            val path = if (result.uri.scheme == "file") result.uri.path!! else
                context.contentResolver.query(result.uri, arrayOf(MediaStore.Images.Media.DATA), null, null, null)!!
                    .use { it.moveToFirst(); it.getString(0) }
            Log.i("NuvoraMemory", "API ${Build.VERSION.SDK_INT}: ruta real $path")
            assertTrue(path, path.contains("/Pictures/Nuvora/"))
        }
        assertEquals(800 to 600, boundsOf(result.uri))
    }
}
