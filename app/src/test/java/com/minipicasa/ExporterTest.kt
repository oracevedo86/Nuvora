// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.minipicasa.testutil.Pixels
import com.minipicasa.testutil.TestImages
import com.minipicasa.testutil.Transforms
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileNotFoundException
import java.security.MessageDigest

/**
 * Exportación completa con la ruta de Android 8 y 9 (archivo en Pictures/Nuvora), que se
 * puede ejecutar en la JVM. La ruta MediaStore (Android 10+) se prueba en el emulador.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExporterTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val outDir get() = Exporter.legacyDirectory()
    private val uri = Uri.parse("content://media/external/images/media/777")
    private lateinit var sourceFile: File
    private val raw = TestImages.synthetic() // 120 x 80, guardada con EXIF 6 (debe verse 80 x 120)

    @Before
    fun setUp() {
        sourceFile = temp.newFile("origen.jpg")
        sourceFile.outputStream().use { raw.toBitmap().compress(Bitmap.CompressFormat.JPEG, 100, it) }
        ExifInterface(sourceFile.absolutePath).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, "6")
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2026:11:20 18:30:05")
            setAttribute(ExifInterface.TAG_MAKE, "OPPO")
            setAttribute(ExifInterface.TAG_MODEL, "Reno 10 5G")
            setAttribute(ExifInterface.TAG_F_NUMBER, "1.8")
            setLatLong(-33.39, -70.73)
            saveAttributes()
        }
        shadowOf(context.contentResolver).registerInputStreamSupplier(uri) { sourceFile.inputStream() }
        outDir.deleteRecursively()
    }

    private fun sha(f: File) = MessageDigest.getInstance("SHA-256").digest(f.readBytes()).joinToString("") { "%02x".format(it) }

    private fun export(
        recipe: Recipe = Recipe(),
        options: Exporter.Options = Exporter.Options(quality = 92, displayName = "prueba.jpg"),
        budget: MemoryBudget = MemoryBudget { null },
        permission: Boolean = true,
        target: Uri = uri,
        onStage: (String) -> Unit = {}
    ): ExportResult = runBlocking {
        Exporter.export(
            context, target, recipe, options, budget,
            legacyStorage = true, hasStoragePermission = { permission }, onStage = onStage
        )
    }

    private fun leftovers(): List<String> =
        (outDir.listFiles()?.map { it.name } ?: emptyList()) +
            (context.cacheDir.listFiles()?.filter { it.name.startsWith("nuvora-export-") }?.map { it.name } ?: emptyList())

    @Test
    fun exportaAResolucionOriginalConMetadatosYSinGps() {
        val before = sha(sourceFile)
        val result = export(Recipe(turns = 1, brightness = 10f)) as ExportResult.Success
        val out = File(outDir, "prueba.jpg")
        assertTrue("se creó la copia", out.isFile)
        assertEquals(Uri.fromFile(out), result.uri)
        // EXIF 6 → 80 x 120; un giro más → 120 x 80.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(out.absolutePath, bounds)
        assertEquals(120 to 80, bounds.outWidth to bounds.outHeight)
        assertEquals(120 to 80, result.width to result.height)

        val exif = ExifInterface(out.absolutePath)
        assertEquals("1", exif.getAttribute(ExifInterface.TAG_ORIENTATION))
        assertEquals("2026:11:20 18:30:05", exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
        assertEquals("OPPO", exif.getAttribute(ExifInterface.TAG_MAKE))
        assertEquals("Reno 10 5G", exif.getAttribute(ExifInterface.TAG_MODEL))
        assertEquals("120", exif.getAttribute(ExifInterface.TAG_PIXEL_X_DIMENSION))
        assertEquals("80", exif.getAttribute(ExifInterface.TAG_PIXEL_Y_DIMENSION))
        assertNull("sin GPS por defecto", exif.latLong)
        assertNull(exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        assertTrue(result.metadataCopied)

        assertEquals("la foto original no cambia", before, sha(sourceFile))
        assertEquals("sólo queda la copia", listOf("prueba.jpg"), leftovers())
    }

    @Test
    fun ubicacionSoloSiSePideExpresamente() {
        export(options = Exporter.Options(displayName = "con-gps.jpg", includeLocation = true)) as ExportResult.Success
        val latLong = ExifInterface(File(outDir, "con-gps.jpg").absolutePath).latLong!!
        assertEquals(-33.39, latLong[0], 1e-3)
        assertEquals(-70.73, latLong[1], 1e-3)
    }

    @Test
    fun elContenidoCoincideConLaFotoEditada() {
        val recipe = Recipe(turns = 3, flipHorizontal = true, cropL = 0.1f, cropR = 0.9f, warmth = 30f)
        export(recipe, Exporter.Options(quality = 100, displayName = "c.jpg")) as ExportResult.Success
        val got = Pixels.of(BitmapFactory.decodeFile(File(outDir, "c.jpg").absolutePath))
        val decodedSource = Pixels.of(BitmapFactory.decodeFile(sourceFile.absolutePath))
        val expected = Pixels.of(applyRecipe(Transforms.rot90cw(decodedSource).toBitmap(), recipe))
        assertEquals(expected.width to expected.height, got.width to got.height)
        var sum = 0L
        for (i in got.data.indices) for (s in intArrayOf(16, 8, 0)) {
            sum += kotlin.math.abs(((got.data[i] shr s) and 0xFF) - ((expected.data[i] shr s) and 0xFF))
        }
        val mean = sum.toDouble() / (got.data.size * 3)
        assertTrue("diferencia media $mean (sólo compresión JPEG)", mean < 3.0)
    }

    @Test
    fun cancelarDuranteLaPublicacionNoDejaArchivos() {
        lateinit var job: Job
        val result = runBlocking {
            val deferred = async {
                Exporter.export(
                    context, uri, Recipe(), Exporter.Options(displayName = "cancelada.jpg"), { null },
                    legacyStorage = true, hasStoragePermission = { true },
                    onStage = { if (it == "publicación") job.cancel() }
                )
            }
            job = deferred
            runCatching { deferred.await() }
        }
        assertTrue("se canceló", result.isFailure && result.exceptionOrNull() is kotlinx.coroutines.CancellationException)
        assertEquals("ni copia, ni parcial, ni temporal", emptyList<String>(), leftovers())
    }

    @Test
    fun sinPermisoDeAlmacenamientoEnAndroid8y9() {
        val r = export(permission = false) as ExportResult.Failure
        assertEquals(ExportError.STORAGE_PERMISSION_REQUIRED, r.error)
        assertEquals(emptyList<String>(), leftovers())
    }

    @Test
    fun almacenamientoNoDisponibleSeInformaSinDejarRestos() {
        // La carpeta no se puede crear (aquí, porque hay un archivo con su nombre).
        outDir.parentFile!!.mkdirs()
        outDir.writeText("ocupado")
        val r = export() as ExportResult.Failure
        assertEquals(ExportError.STORAGE_UNAVAILABLE, r.error)
        assertTrue(context.cacheDir.listFiles()!!.none { it.name.startsWith("nuvora-export-") })
        outDir.delete()
    }

    @Test
    fun fotoInexistente() {
        val missing = Uri.parse("content://media/external/images/media/404")
        shadowOf(context.contentResolver).registerInputStreamSupplier(missing) { throw FileNotFoundException("no existe") }
        val r = export(target = missing) as ExportResult.Failure
        assertEquals(ExportError.SOURCE_NOT_FOUND, r.error)
        assertEquals(emptyList<String>(), leftovers())
    }

    @Test
    fun formatoNoReconocido() {
        val text = Uri.parse("content://media/external/images/media/405")
        shadowOf(context.contentResolver).registerInputStreamSupplier(text) { "no soy una imagen".byteInputStream() }
        val r = export(target = text) as ExportResult.Failure
        assertEquals(ExportError.UNSUPPORTED_FORMAT, r.error)
        assertEquals(emptyList<String>(), leftovers())
    }

    @Test
    fun memoriaInsuficiente_noReduceLaResolucionEnSilencio() {
        val r = export(budget = { 10_000L }) as ExportResult.Failure
        assertEquals(ExportError.TOO_LARGE, r.error)
        assertEquals(emptyList<String>(), leftovers())
    }

    @Test
    fun calidadJpegElegidaAfectaAlArchivo() {
        export(options = Exporter.Options(quality = 50, displayName = "q50.jpg"))
        export(options = Exporter.Options(quality = 100, displayName = "q100.jpg"))
        assertTrue(File(outDir, "q100.jpg").length() > File(outDir, "q50.jpg").length())
    }

    @Test
    fun nombresRepetidosNoSobrescriben() {
        export(options = Exporter.Options(displayName = "igual.jpg"))
        export(options = Exporter.Options(displayName = "igual.jpg"))
        assertEquals(listOf("igual.jpg", "igual_1.jpg"), outDir.listFiles()!!.map { it.name }.sorted())
    }
}
