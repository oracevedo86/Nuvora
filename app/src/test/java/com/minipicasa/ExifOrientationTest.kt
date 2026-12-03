// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import android.content.Context
import android.graphics.Bitmap
import android.media.ExifInterface
import android.net.Uri
import com.minipicasa.testutil.Pixels
import com.minipicasa.testutil.TestImages
import com.minipicasa.testutil.TestImages.Quadrant
import com.minipicasa.testutil.Transforms
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import androidx.exifinterface.media.ExifInterface as AndroidxExif
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Orientación EXIF en las rutas de carga de Nuvora:
 * - loadScaledBitmap (Editor.kt): editor, recorte y Wallpaper Studio;
 * - loadOriginalBitmap (Save.kt, privada): exportación a resolución original;
 * - visor: Coil, cuya convención (espejo y después giro, según androidx ExifInterface)
 *   se reproduce aquí para comprobar que todas las pantallas muestran lo mismo.
 *
 * Para cada orientación se guarda un JPEG cuyos píxeles están "como los dejó la cámara"
 * y se comprueba qué cuadrante queda en cada esquina tras cargarlo.
 *
 * En alpha 3.9 las orientaciones 5 y 7 aparecían giradas 180° (error B1, corregido en la
 * entrega 2). La evidencia de ese comportamiento está en GeometryOpsTest y docs/PRUEBAS.md.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExifOrientationTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val canonical = TestImages.quadrants()

    /** Píxeles guardados en el archivo para que, al aplicar la orientación, se vea [canonical]. */
    private fun rawFor(orientation: Int): Pixels = when (orientation) {
        ExifInterface.ORIENTATION_NORMAL -> canonical
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> Transforms.flipH(canonical)
        ExifInterface.ORIENTATION_ROTATE_180 -> Transforms.rot180(canonical)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> Transforms.flipV(canonical)
        ExifInterface.ORIENTATION_TRANSPOSE -> Transforms.transpose(canonical)
        ExifInterface.ORIENTATION_ROTATE_90 -> Transforms.rot90ccw(canonical)
        ExifInterface.ORIENTATION_TRANSVERSE -> Transforms.transverse(canonical)
        ExifInterface.ORIENTATION_ROTATE_270 -> Transforms.rot90cw(canonical)
        else -> error("orientación $orientation")
    }

    private var nextId = 9000

    private fun jpegUri(orientation: Int): Uri {
        val jpeg = ByteArrayOutputStream().also {
            rawFor(orientation).toBitmap().compress(Bitmap.CompressFormat.JPEG, 100, it)
        }.toByteArray()
        val file = File.createTempFile("orientacion_${orientation}_", ".jpg", temp.root)
        file.writeBytes(withExifOrientation(jpeg, orientation))
        val uri = Uri.parse("content://media/external/images/media/${nextId++}")
        shadowOf(context.contentResolver).registerInputStreamSupplier(uri) { file.inputStream() }
        return uri
    }

    /**
     * Inserta tras el marcador SOI un segmento APP1 mínimo con la etiqueta Orientation (0x0112).
     * Se construye a mano para no depender de la escritura de ExifInterface en el entorno de prueba.
     */
    private fun withExifOrientation(jpeg: ByteArray, orientation: Int): ByteArray {
        require(jpeg[0] == 0xFF.toByte() && jpeg[1] == 0xD8.toByte()) { "no es un JPEG" }
        val payload = ByteArrayOutputStream().apply {
            write("Exif".toByteArray(Charsets.US_ASCII)); write(0); write(0)
            write(byteArrayOf(0x4D, 0x4D, 0x00, 0x2A, 0x00, 0x00, 0x00, 0x08)) // TIFF big endian, IFD0 en 8
            write(byteArrayOf(0x00, 0x01))                                     // 1 entrada
            write(byteArrayOf(0x01, 0x12, 0x00, 0x03, 0x00, 0x00, 0x00, 0x01)) // Orientation, SHORT, 1 valor
            write(byteArrayOf(0x00, orientation.toByte(), 0x00, 0x00))          // valor + relleno
            write(byteArrayOf(0x00, 0x00, 0x00, 0x00))                         // sin IFD siguiente
        }.toByteArray()
        val length = payload.size + 2
        return ByteArrayOutputStream().apply {
            write(jpeg, 0, 2)
            write(0xFF); write(0xE1); write(length shr 8); write(length and 0xFF)
            write(payload)
            write(jpeg, 2, jpeg.size - 2)
        }.toByteArray()
    }

    @Test
    fun elArchivoDePruebaDeclaraLaOrientacion() {
        for (o in 1..8) {
            val uri = jpegUri(o)
            val read = context.contentResolver.openInputStream(uri)!!.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, -1)
            }
            assertEquals("orientación escrita", o, read)
        }
    }

    /** Cuadrante visible en cada esquina: arriba-izq., arriba-der., abajo-izq., abajo-der. */
    private fun corners(bitmap: Bitmap): List<Quadrant> {
        val p = Pixels.of(bitmap)
        val qx = p.width / 4
        val qy = p.height / 4
        return listOf(
            Quadrant.closest(p[qx, qy]),
            Quadrant.closest(p[p.width - 1 - qx, qy]),
            Quadrant.closest(p[qx, p.height - 1 - qy]),
            Quadrant.closest(p[p.width - 1 - qx, p.height - 1 - qy])
        )
    }

    private val upright = listOf(Quadrant.TOP_LEFT, Quadrant.TOP_RIGHT, Quadrant.BOTTOM_LEFT, Quadrant.BOTTOM_RIGHT)

    private fun loadScaled(orientation: Int): Bitmap =
        loadScaledBitmap(context, jpegUri(orientation), 900) ?: error("no se pudo cargar la orientación $orientation")

    private fun loadOriginal(orientation: Int): Bitmap {
        val method = Class.forName("com.minipicasa.SaveKt")
            .getDeclaredMethod("loadOriginalBitmap", Context::class.java, Uri::class.java)
        method.isAccessible = true
        return method.invoke(null, context, jpegUri(orientation)) as Bitmap?
            ?: error("no se pudo cargar la orientación $orientation")
    }

    private fun assertUpright(bitmap: Bitmap, orientation: Int, path: String) {
        assertEquals("$path, orientación $orientation: tamaño", canonical.width to canonical.height, bitmap.width to bitmap.height)
        assertEquals("$path, orientación $orientation: esquinas", upright, corners(bitmap))
    }

    private val correctlyHandled = listOf(
        ExifInterface.ORIENTATION_NORMAL,
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL,
        ExifInterface.ORIENTATION_ROTATE_180,
        ExifInterface.ORIENTATION_FLIP_VERTICAL,
        ExifInterface.ORIENTATION_ROTATE_90,
        ExifInterface.ORIENTATION_ROTATE_270
    )

    @Test
    fun previsualizacion_orientacionesCorrectas() {
        for (o in correctlyHandled) assertUpright(loadScaled(o), o, "loadScaledBitmap")
    }

    @Test
    fun exportacion_orientacionesCorrectas() {
        for (o in correctlyHandled) assertUpright(loadOriginal(o), o, "loadOriginalBitmap")
    }

    @Test
    fun orientaciones5y7_correctas() {
        for (o in listOf(ExifInterface.ORIENTATION_TRANSPOSE, ExifInterface.ORIENTATION_TRANSVERSE)) {
            assertUpright(loadScaled(o), o, "loadScaledBitmap")
            assertUpright(loadOriginal(o), o, "loadOriginalBitmap")
        }
    }

    /** Lo que muestra el visor: Coil aplica primero el espejo y después el giro de androidx ExifInterface. */
    private fun viewerCorners(orientation: Int): List<Quadrant> {
        val uri = jpegUri(orientation)
        val exif = context.contentResolver.openInputStream(uri)!!.use { AndroidxExif(it) }
        var shown = rawFor(orientation)
        if (exif.isFlipped) shown = Transforms.flipH(shown)
        shown = when (exif.rotationDegrees) {
            90 -> Transforms.rot90cw(shown)
            180 -> Transforms.rot180(shown)
            270 -> Transforms.rot90ccw(shown)
            else -> shown
        }
        return corners(shown.toBitmap())
    }

    @Test
    fun visorEditorRecorteWallpaperYExportacionMuestranLoMismo() {
        for (o in 1..8) {
            assertEquals("visor, orientación $o", upright, viewerCorners(o))
            assertUpright(loadScaled(o), o, "editor, recorte y Wallpaper Studio")
            assertUpright(loadOriginal(o), o, "exportación")
        }
    }

    @Test
    fun matrizCentralizadaParaLasOchoOrientaciones() {
        for (o in 1..8) {
            val raw = rawFor(o).toBitmap()
            val m = ExifOrientation.matrix(o)
            val out = if (m.isIdentity) raw else Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
            assertEquals("orientación $o", canonical.data.toList(), Pixels.of(out).data.toList())
        }
    }

    @Test
    fun previsualizacionYExportacionCoinciden() {
        for (o in 1..8) {
            assertEquals("orientación $o", corners(loadOriginal(o)), corners(loadScaled(o)))
        }
    }
}
