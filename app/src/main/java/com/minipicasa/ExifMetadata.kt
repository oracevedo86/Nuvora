// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.InputStream

/**
 * Metadatos fotográficos de la copia exportada.
 *
 * Se copian fecha, cámara, objetivo y parámetros de exposición. No se copian:
 * - la ubicación GPS, salvo que se pida expresamente;
 * - ajustes internos de la cámara (contraste, saturación, nitidez), que ya no describen la imagen editada;
 * - números de serie y la nota del fabricante (MakerNote).
 * La orientación pasa a 1 (la imagen ya está derecha) y las dimensiones son las reales.
 */
object ExifMetadata {

    val COPIED_TAGS: List<String> = listOf(
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_OFFSET_TIME,
        ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
        ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
        ExifInterface.TAG_SUBSEC_TIME,
        ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
        ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        ExifInterface.TAG_LENS_MAKE,
        ExifInterface.TAG_LENS_MODEL,
        ExifInterface.TAG_LENS_SPECIFICATION,
        ExifInterface.TAG_F_NUMBER,
        ExifInterface.TAG_APERTURE_VALUE,
        ExifInterface.TAG_EXPOSURE_TIME,
        ExifInterface.TAG_SHUTTER_SPEED_VALUE,
        ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
        ExifInterface.TAG_EXPOSURE_BIAS_VALUE,
        ExifInterface.TAG_EXPOSURE_PROGRAM,
        ExifInterface.TAG_EXPOSURE_MODE,
        ExifInterface.TAG_METERING_MODE,
        ExifInterface.TAG_FLASH,
        ExifInterface.TAG_FOCAL_LENGTH,
        ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
        ExifInterface.TAG_WHITE_BALANCE,
        ExifInterface.TAG_SCENE_CAPTURE_TYPE,
        ExifInterface.TAG_DIGITAL_ZOOM_RATIO,
        ExifInterface.TAG_ARTIST,
        ExifInterface.TAG_COPYRIGHT,
        ExifInterface.TAG_IMAGE_DESCRIPTION
    )

    val LOCATION_TAGS: List<String> = listOf(
        ExifInterface.TAG_GPS_LATITUDE,
        ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE,
        ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_TIMESTAMP,
        ExifInterface.TAG_GPS_DATESTAMP,
        ExifInterface.TAG_GPS_PROCESSING_METHOD
    )

    /**
     * Escribe en el JPEG [target] los metadatos de la foto de origen.
     * Devuelve false si no se pudieron copiar (la exportación sigue siendo válida).
     */
    fun copy(
        source: () -> InputStream?,
        target: File,
        width: Int,
        height: Int,
        includeLocation: Boolean = false
    ): Boolean {
        val out = ExifInterface(target.absolutePath)
        val tags = if (includeLocation) COPIED_TAGS + LOCATION_TAGS else COPIED_TAGS
        val copied = try {
            source()?.use { input ->
                val original = ExifInterface(input)
                for (tag in tags) original.getAttribute(tag)?.let { out.setAttribute(tag, it) }
            }
            true
        } catch (_: Exception) {
            false
        }
        out.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
        out.setAttribute(ExifInterface.TAG_IMAGE_WIDTH, width.toString())
        out.setAttribute(ExifInterface.TAG_IMAGE_LENGTH, height.toString())
        out.setAttribute(ExifInterface.TAG_PIXEL_X_DIMENSION, width.toString())
        out.setAttribute(ExifInterface.TAG_PIXEL_Y_DIMENSION, height.toString())
        out.setAttribute(ExifInterface.TAG_SOFTWARE, "Nuvora")
        out.saveAttributes()
        return copied
    }
}
