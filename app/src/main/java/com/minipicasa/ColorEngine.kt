// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import android.graphics.Bitmap
import kotlin.math.sqrt

// Motor de color: se aplica después de la geometría (ver applyRecipe en CropGeometry.kt).

private fun clamp255(v: Float): Int =
    if (v < 0f) 0 else if (v > 255f) 255 else v.toInt()

// Aplica la receta a un bitmap y devuelve uno nuevo.
fun applyColor(
    src: Bitmap,
    recipe: Recipe,
    inPlace: Boolean = false,
    cancellationCheck: (() -> Unit)? = null
): Bitmap {
    // Procesa una fila a la vez: evita reservar un IntArray del tamaño completo
    // de la fotografía, algo especialmente costoso en imágenes de alta resolución.
    val bmp = if (inPlace && src.isMutable && src.config == Bitmap.Config.ARGB_8888) src
              else src.copy(Bitmap.Config.ARGB_8888, true)

    try {
        val width = bmp.width
        val height = bmp.height
        val row = IntArray(width)
        val m = recipe.toColorMatrix().values
        val sh = recipe.shadows / 100f
        val effect = recipe.effect
        val v = recipe.vignette / 100f
        val cx = (width - 1) / 2f
        val cy = (height - 1) / 2f
        val maxD = sqrt(cx * cx + cy * cy).let { if (it == 0f) 1f else it }
        // Curvas RGB (Alpha 4): tablas de 256 valores; null si son neutras (sin coste).
        val curves = recipe.curves.luts()
        // Mezcla HSL (Alpha 5): tabla por tono; null si es neutra (sin coste).
        val hsl = recipe.hsl.table()
        val hslOut = FloatArray(3)
        // Gradación de color (Alpha 6): tabla por luminancia; null si es neutra (sin coste).
        val grading = recipe.grading.table()

        for (y in 0 until height) {
            cancellationCheck?.invoke()
            bmp.getPixels(row, 0, width, 0, y, width, 1)
            for (x in 0 until width) {
                val p = row[x]
                var r = ((p shr 16) and 0xFF).toFloat()
                var g = ((p shr 8) and 0xFF).toFloat()
                var b = (p and 0xFF).toFloat()
                if (sh != 0f) {
                    val lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
                    val d = sh * (1f - lum) * (1f - lum) * 70f
                    r += d; g += d; b += d
                }
                var nr = (m[0] * r + m[1] * g + m[2] * b + m[4]).coerceIn(0f, 255f)
                var ng = (m[5] * r + m[6] * g + m[7] * b + m[9]).coerceIn(0f, 255f)
                var nb = (m[10] * r + m[11] * g + m[12] * b + m[14]).coerceIn(0f, 255f)
                if (recipe.warmth != 0f) {
                    val w = recipe.warmth / 100f
                    nr = (nr + 38f * w).coerceIn(0f, 255f)
                    ng = (ng + 7f * w).coerceIn(0f, 255f)
                    nb = (nb - 30f * w).coerceIn(0f, 255f)
                }
                // HSL: después de la temperatura y antes de las curvas. La pertenencia a los
                // rangos se calcula del color que llega aquí; grises y tonos sin ajuste no cambian.
                if (hsl != null && hsl.apply(nr, ng, nb, hslOut)) {
                    nr = hslOut[0]; ng = hslOut[1]; nb = hslOut[2]
                }
                if (curves != null) {
                    nr = curves.red[(nr + 0.5f).toInt().coerceIn(0, 255)].toFloat()
                    ng = curves.green[(ng + 0.5f).toInt().coerceIn(0, 255)].toFloat()
                    nb = curves.blue[(nb + 0.5f).toInt().coerceIn(0, 255)].toFloat()
                }
                // Apply warmth before monochrome conversion so B/N always stays neutral.
                when (effect) {
                    1 -> {
                        val rr = 0.393f * nr + 0.769f * ng + 0.189f * nb
                        val gg = 0.349f * nr + 0.686f * ng + 0.168f * nb
                        val bb = 0.272f * nr + 0.534f * ng + 0.131f * nb
                        nr = rr.coerceAtMost(255f); ng = gg.coerceAtMost(255f); nb = bb.coerceAtMost(255f)
                    }
                    2 -> {
                        val gray = 0.299f * nr + 0.587f * ng + 0.114f * nb
                        nr = gray; ng = gray; nb = gray
                    }
                }
                // Gradación: después de los efectos (tiñe también el B/N y se suma al sepia) y
                // antes de la viñeta, que sólo oscurece y conserva el tono.
                if (grading != null) {
                    grading.apply(nr, ng, nb, hslOut)
                    nr = hslOut[0]; ng = hslOut[1]; nb = hslOut[2]
                }
                if (v > 0f) {
                    val dx = x - cx
                    val dy = y - cy
                    val dist = sqrt(dx * dx + dy * dy) / maxD
                    val t = ((dist - 0.35f) / 0.65f).coerceIn(0f, 1f)
                    val f = 1f - v * t * t
                    nr *= f; ng *= f; nb *= f
                }
                row[x] = (p and 0xFF000000.toInt()) or
                    (clamp255(nr) shl 16) or (clamp255(ng) shl 8) or clamp255(nb)
            }
            bmp.setPixels(row, 0, width, 0, y, width, 1)
        }
        return bmp
    } catch (error: Throwable) {
        if (bmp !== src && !bmp.isRecycled) bmp.recycle()
        throw error
    }
}

// "Retoque de un toque": calcula una receta a partir de la propia foto.
// Lee una fila a la vez para no reservar un IntArray del tamaño completo de la foto.
fun autoRecipe(src: Bitmap): Recipe {
    val width = src.width
    val height = src.height
    val row = IntArray(width)
    val hist = IntArray(256)
    var sum = 0L
    for (y in 0 until height) {
        src.getPixels(row, 0, width, 0, y, width, 1)
        for (p in row) {
            val lum = (0.299f * ((p shr 16) and 0xFF) +
                0.587f * ((p shr 8) and 0xFF) +
                0.114f * (p and 0xFF)).toInt().coerceIn(0, 255)
            hist[lum]++
            sum += lum
        }
    }
    val total = width.toLong() * height.toLong()
    val mean = sum.toFloat() / total

    val cut = total * 0.01f
    var acc = 0L
    var lo = 0
    var hi = 255
    for (i in 0..255) {
        acc += hist[i].toLong()
        if (acc >= cut) { lo = i; break }
    }
    acc = 0L
    for (i in 255 downTo 0) {
        acc += hist[i].toLong()
        if (acc >= cut) { hi = i; break }
    }
    if (hi - lo < 30) { lo = 0; hi = 255 }

    val c = (255f / (hi - lo)).coerceIn(0.8f, 1.5f)
    val b = (-c * lo - 128f * (1f - c)).coerceIn(-100f, 100f)
    val shadows = ((110f - mean) / 110f * 100f).coerceIn(0f, 60f)
    return Recipe(brightness = b, contrast = c, saturation = 1.15f, shadows = shadows)
}
