// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import android.graphics.Bitmap
import android.graphics.Matrix
import kotlin.math.abs

// Geometría de la receta (giro, espejo y recorte) y matemática del recuadro de recorte.
// applyRecipe es la función que usan previsualización, Wallpaper Studio y miniaturas.

// Recuadro de recorte, en fracciones (0 a 1) de la foto ya girada.
data class CropRect(val l: Float, val t: Float, val r: Float, val b: Float)

fun rotateOnly(src: Bitmap, turns: Int): Bitmap {
    val k = ((turns % 4) + 4) % 4
    if (k == 0) return src
    val m = Matrix().apply { postRotate(90f * k) }
    return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
}

// Refleja la imagen horizontalmente (efecto espejo).
fun flipHorizontal(src: Bitmap): Bitmap {
    val matrix = Matrix().apply { preScale(-1f, 1f) }
    return Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
}

// Primero gira, luego refleja y finalmente recorta.
fun applyGeometry(src: Bitmap, recipe: Recipe): Bitmap {
    var bmp = rotateOnly(src, recipe.turns)
    try {
        if (recipe.flipHorizontal) {
            val flipped = flipHorizontal(bmp)
            if (bmp !== src && !bmp.isRecycled) bmp.recycle()
            bmp = flipped
        }
        val full = recipe.cropL <= 0.001f && recipe.cropT <= 0.001f &&
            recipe.cropR >= 0.999f && recipe.cropB >= 0.999f
        if (!full) {
            val l = (recipe.cropL * bmp.width).toInt().coerceIn(0, bmp.width - 1)
            val t = (recipe.cropT * bmp.height).toInt().coerceIn(0, bmp.height - 1)
            val r = (recipe.cropR * bmp.width).toInt().coerceIn(l + 1, bmp.width)
            val b = (recipe.cropB * bmp.height).toInt().coerceIn(t + 1, bmp.height)
            val cropped = Bitmap.createBitmap(bmp, l, t, r - l, b - t)
            if (bmp !== src && cropped !== bmp && !bmp.isRecycled) bmp.recycle()
            bmp = cropped
        }
        return bmp
    } catch (error: Throwable) {
        if (bmp !== src && !bmp.isRecycled) bmp.recycle()
        throw error
    }
}

// La receta completa: geometría primero, colores y efectos después.
// inPlaceColor permite que la exportación modifique el bitmap geométrico
// directamente, evitando una copia adicional de una foto de alta resolución.
fun applyRecipe(
    src: Bitmap,
    recipe: Recipe,
    inPlaceColor: Boolean = false,
    cancellationCheck: (() -> Unit)? = null
): Bitmap {
    val geometric = applyGeometry(src, recipe)
    return try {
        val colored = applyColor(
            geometric,
            recipe,
            inPlace = inPlaceColor,
            cancellationCheck = cancellationCheck
        )
        // When color processing copied the geometric result, release the intermediate.
        if (geometric !== src && colored !== geometric && !geometric.isRecycled) {
            geometric.recycle()
        }
        colored
    } catch (error: Throwable) {
        if (geometric !== src && !geometric.isRecycled) geometric.recycle()
        throw error
    }
}

// corner: 0 = sup. izq., 1 = sup. der., 2 = inf. izq., 3 = inf. der.
fun dragCorner(
    c: CropRect,
    corner: Int,
    dx: Float,
    dy: Float,
    ratio: Float?,
    bw: Float,
    bh: Float
): CropRect {
    val left = corner == 0 || corner == 2
    val top = corner == 0 || corner == 1
    val ax = if (left) c.r else c.l
    val ay = if (top) c.b else c.t
    var mx = (if (left) c.l else c.r) + dx
    var my = (if (top) c.t else c.b) + dy
    val minF = 0.08f

    if (ratio == null) {
        mx = if (left) mx.coerceIn(0f, ax - minF) else mx.coerceIn(ax + minF, 1f)
        my = if (top) my.coerceIn(0f, ay - minF) else my.coerceIn(ay + minF, 1f)
    } else {
        val k = ratio * bh / bw
        val availW = if (left) ax else 1f - ax
        val availH = if (top) ay else 1f - ay
        var w = maxOf(abs(mx - ax), abs(my - ay) * k)
        w = minOf(w, availW, availH * k)
        w = maxOf(w, minF)
        val h = w / k
        mx = if (left) ax - w else ax + w
        my = if (top) ay - h else ay + h
    }
    return CropRect(
        minOf(ax, mx).coerceIn(0f, 1f),
        minOf(ay, my).coerceIn(0f, 1f),
        maxOf(ax, mx).coerceIn(0f, 1f),
        maxOf(ay, my).coerceIn(0f, 1f)
    )
}

fun moveRect(c: CropRect, dx: Float, dy: Float): CropRect {
    val w = c.r - c.l
    val h = c.b - c.t
    val l = (c.l + dx).coerceIn(0f, 1f - w)
    val t = (c.t + dy).coerceIn(0f, 1f - h)
    return CropRect(l, t, l + w, t + h)
}

// Recuadro centrado y lo más grande posible con esa proporción (ancho/alto).
fun rectForRatio(ratio: Float, bw: Float, bh: Float): CropRect {
    val ia = bw / bh
    val wf: Float
    val hf: Float
    if (ratio >= ia) {
        wf = 1f
        hf = ia / ratio
    } else {
        hf = 1f
        wf = ratio / ia
    }
    val l = (1f - wf) / 2f
    val t = (1f - hf) / 2f
    return CropRect(l, t, l + wf, t + hf)
}
