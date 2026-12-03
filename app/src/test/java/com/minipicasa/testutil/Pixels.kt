// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa.testutil

import android.graphics.Bitmap

/**
 * Imagen en memoria, independiente del motor de Nuvora.
 * Sirve para construir entradas de prueba y calcular resultados esperados
 * sin reutilizar el código que se está probando.
 */
class Pixels(val width: Int, val height: Int, val data: IntArray = IntArray(width * height)) {
    operator fun get(x: Int, y: Int): Int = data[y * width + x]
    operator fun set(x: Int, y: Int, value: Int) { data[y * width + x] = value }

    /** Bitmap mutable ARGB_8888 con estos píxeles. */
    fun toBitmap(): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
            it.setPixels(data, 0, width, 0, 0, width, height)
        }

    fun crop(left: Int, top: Int, right: Int, bottom: Int): Pixels {
        val out = Pixels(right - left, bottom - top)
        for (y in 0 until out.height) for (x in 0 until out.width) out[x, y] = this[left + x, top + y]
        return out
    }

    companion object {
        fun of(bitmap: Bitmap): Pixels {
            val p = Pixels(bitmap.width, bitmap.height)
            bitmap.getPixels(p.data, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            return p
        }

        fun argb(r: Int, g: Int, b: Int): Int =
            (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
    }
}

/** Diferencia máxima por canal entre dos imágenes del mismo tamaño. */
fun maxChannelDiff(a: Pixels, b: Pixels): Int {
    require(a.width == b.width && a.height == b.height) {
        "Tamaños distintos: ${a.width}x${a.height} frente a ${b.width}x${b.height}"
    }
    var max = 0
    for (i in a.data.indices) {
        val p = a.data[i]
        val q = b.data[i]
        for (shift in intArrayOf(24, 16, 8, 0)) {
            val d = kotlin.math.abs(((p ushr shift) and 0xFF) - ((q ushr shift) and 0xFF))
            if (d > max) max = d
        }
    }
    return max
}

/**
 * Transformaciones geométricas de referencia, escritas a mano.
 * Cada lambda recibe una coordenada de salida y devuelve la de origen.
 */
object Transforms {
    private fun map(src: Pixels, outW: Int, outH: Int, from: (Int, Int) -> Pair<Int, Int>): Pixels {
        val out = Pixels(outW, outH)
        for (y in 0 until outH) for (x in 0 until outW) {
            val (sx, sy) = from(x, y)
            out[x, y] = src[sx, sy]
        }
        return out
    }

    fun flipH(s: Pixels) = map(s, s.width, s.height) { x, y -> (s.width - 1 - x) to y }
    fun flipV(s: Pixels) = map(s, s.width, s.height) { x, y -> x to (s.height - 1 - y) }
    fun rot180(s: Pixels) = map(s, s.width, s.height) { x, y -> (s.width - 1 - x) to (s.height - 1 - y) }

    /** Giro de 90° en sentido horario. */
    fun rot90cw(s: Pixels) = map(s, s.height, s.width) { x, y -> y to (s.height - 1 - x) }

    /** Giro de 90° en sentido antihorario. */
    fun rot90ccw(s: Pixels) = map(s, s.height, s.width) { x, y -> (s.width - 1 - y) to x }

    /** Reflejo sobre la diagonal principal (EXIF 5). */
    fun transpose(s: Pixels) = map(s, s.height, s.width) { x, y -> y to x }

    /** Reflejo sobre la diagonal secundaria (EXIF 7). */
    fun transverse(s: Pixels) = map(s, s.height, s.width) { x, y -> (s.width - 1 - y) to (s.height - 1 - x) }
}
