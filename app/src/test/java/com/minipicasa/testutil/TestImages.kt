// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa.testutil

import com.minipicasa.testutil.Pixels.Companion.argb

/**
 * Imágenes sintéticas deterministas: sólo aritmética entera, sin archivos externos.
 * Así las referencias no dependen de fotos personales ni de la red.
 */
object TestImages {

    /**
     * Imagen apaisada y asimétrica (120 × 80 por defecto):
     * - mitad superior: barrido de tonos con luminosidad creciente hacia abajo;
     * - tercer cuarto: rampa de grises de negro a blanco (sombras y contraste);
     * - último cuarto: rampa de tonos piel;
     * - marcador amarillo de 12 × 12 en la esquina superior izquierda, para detectar giros y reflejos.
     */
    fun synthetic(width: Int = 120, height: Int = 80): Pixels {
        val p = Pixels(width, height)
        val half = height / 2
        val threeQuarters = height * 3 / 4
        for (y in 0 until height) for (x in 0 until width) {
            p[x, y] = when {
                x < 12 && y < 12 -> argb(250, 220, 20)
                y < half -> hue(x, width, 40 + 215 * y / (half - 1).coerceAtLeast(1))
                y < threeQuarters -> {
                    val v = x * 255 / (width - 1)
                    argb(v, v, v)
                }
                else -> argb(
                    60 + x * 180 / (width - 1),
                    40 + x * 140 / (width - 1),
                    30 + x * 110 / (width - 1)
                )
            }
        }
        return p
    }

    /** Variante oscura y de bajo contraste para el retoque automático. */
    fun dark(width: Int = 120, height: Int = 80): Pixels {
        val base = synthetic(width, height)
        val out = Pixels(width, height)
        for (i in base.data.indices) {
            val c = base.data[i]
            val r = ((c shr 16) and 0xFF) * 35 / 100 + 10
            val g = ((c shr 8) and 0xFF) * 35 / 100 + 10
            val b = (c and 0xFF) * 35 / 100 + 10
            out.data[i] = argb(r, g, b)
        }
        return out
    }

    /** Cuatro cuadrantes de colores muy distintos, para las pruebas de orientación EXIF. */
    fun quadrants(width: Int = 64, height: Int = 48): Pixels {
        val p = Pixels(width, height)
        for (y in 0 until height) for (x in 0 until width) {
            val left = x < width / 2
            val top = y < height / 2
            p[x, y] = Quadrant.values().first { it.left == left && it.top == top }.color
        }
        return p
    }

    enum class Quadrant(val left: Boolean, val top: Boolean, val color: Int) {
        TOP_LEFT(true, true, argb(220, 30, 30)),        // rojo
        TOP_RIGHT(false, true, argb(30, 200, 30)),      // verde
        BOTTOM_LEFT(true, false, argb(30, 30, 220)),    // azul
        BOTTOM_RIGHT(false, false, argb(235, 235, 235)); // blanco

        companion object {
            /** Cuadrante cuyo color de referencia está más cerca del píxel dado. */
            fun closest(color: Int): Quadrant = values().minByOrNull { q ->
                val dr = ((q.color shr 16) and 0xFF) - ((color shr 16) and 0xFF)
                val dg = ((q.color shr 8) and 0xFF) - ((color shr 8) and 0xFF)
                val db = (q.color and 0xFF) - (color and 0xFF)
                dr * dr + dg * dg + db * db
            }!!
        }
    }

    /**
     * Retrato sintético (80 × 100 por defecto), sólo aritmética entera: fondo gris azulado con
     * degradado, rostro ovalado con piel iluminada desde la izquierda, pelo oscuro, ojos,
     * labios y una camisa clara. Para las referencias de gradación con tonos de piel.
     */
    fun portrait(width: Int = 80, height: Int = 100): Pixels {
        val p = Pixels(width, height)
        val cx = width / 2
        val cy = height * 2 / 5
        val rx = width * 11 / 40
        val ry = height * 3 / 10
        for (y in 0 until height) for (x in 0 until width) {
            val dx = x - cx
            val dy = y - cy
            // Distancia normalizada al óvalo del rostro (×1000, entera).
            val face = (dx * dx * 1000) / (rx * rx) + (dy * dy * 1000) / (ry * ry)
            val hair = (dx * dx * 1000) / ((rx + 6) * (rx + 6)) + ((dy + 8) * (dy + 8) * 1000) / ((ry + 6) * (ry + 6))
            p[x, y] = when {
                y > height * 4 / 5 -> { val v = 200 + (x * 30) / width; argb(v, v - 6, v - 14) }       // camisa clara
                face <= 1000 -> {
                    val light = 1000 - (dx + rx) * 350 / (2 * rx) - face / 6                          // luz desde la izquierda
                    val eyes = (dy in -6..-3) && (kotlin.math.abs(kotlin.math.abs(dx) - rx / 2) <= 2)
                    val lips = (dy in 12..14) && kotlin.math.abs(dx) <= 6
                    when {
                        eyes -> argb(40, 30, 28)
                        lips -> argb(170 * light / 1000 + 20, 80 * light / 1000 + 10, 80 * light / 1000 + 10)
                        else -> argb(235 * light / 1000 + 10, 180 * light / 1000 + 8, 150 * light / 1000 + 6)
                    }
                }
                hair <= 1000 && y < cy -> argb(45 + x / 8, 32 + x / 10, 26)                                // pelo
                else -> { val v = 70 + y * 90 / height; argb(v - 10, v, v + 18) }                       // fondo
            }
        }
        return p
    }

    private fun hue(x: Int, width: Int, level: Int): Int {
        val t = x * 6 * 255 / (width - 1)
        val segment = (t / 255).coerceAtMost(5)
        val f = t - segment * 255
        val (r, g, b) = when (segment) {
            0 -> Triple(255, f, 0)
            1 -> Triple(255 - f, 255, 0)
            2 -> Triple(0, 255, f)
            3 -> Triple(0, 255 - f, 255)
            4 -> Triple(f, 0, 255)
            else -> Triple(255, 0, 255 - f)
        }
        return argb(r * level / 255, g * level / 255, b * level / 255)
    }
}
