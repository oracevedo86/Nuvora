// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

/** Rectángulo en píxeles enteros: [left, right) × [top, bottom). */
data class PixelRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val area: Long get() = width.toLong() * height.toLong()
}

/**
 * Plan de exportación:
 * - [orientation]: EXIF y geometría de la receta combinadas en una sola transformación;
 * - [outputRect]: recorte en la imagen ya orientada (igual que en alpha 3.9);
 * - [sourceRect]: la misma zona en los píxeles guardados, la única que hay que decodificar.
 */
data class ExportPlan(
    val orientation: Orientation,
    val orientedWidth: Int,
    val orientedHeight: Int,
    val outputRect: PixelRect,
    val sourceRect: PixelRect
)

/**
 * Cálculo puro (sin Android) de la exportación por regiones.
 *
 * Alpha 3.9 decodificaba la foto entera, la orientaba, la giraba, la reflejaba y la
 * recortaba, con una copia completa en cada paso. Como giros y espejos de 90° sólo
 * cambian píxeles de sitio, recortar primero en el espacio original y orientar después
 * da exactamente el mismo resultado con mucha menos memoria.
 */
object ExportPlanner {

    fun orientedSize(width: Int, height: Int, o: Orientation): Pair<Int, Int> =
        if (o.turns % 2 == 1) height to width else width to height

    /** Posición del píxel (x, y) de una imagen width × height tras aplicar [o]. */
    fun mapPixel(x: Int, y: Int, width: Int, height: Int, o: Orientation): Pair<Int, Int> {
        var px = x
        var py = y
        var w = width
        var h = height
        repeat(o.turns) {
            val nx = h - 1 - py // giro a la derecha
            py = px
            px = nx
            val t = w; w = h; h = t
        }
        if (o.flipHorizontal) px = w - 1 - px
        return px to py
    }

    /** Recorte en píxeles con exactamente las mismas reglas que applyGeometry (Crop.kt). */
    fun cropRect(width: Int, height: Int, recipe: Recipe): PixelRect {
        val full = recipe.cropL <= 0.001f && recipe.cropT <= 0.001f &&
            recipe.cropR >= 0.999f && recipe.cropB >= 0.999f
        if (full) return PixelRect(0, 0, width, height)
        val l = (recipe.cropL * width).toInt().coerceIn(0, width - 1)
        val t = (recipe.cropT * height).toInt().coerceIn(0, height - 1)
        val r = (recipe.cropR * width).toInt().coerceIn(l + 1, width)
        val b = (recipe.cropB * height).toInt().coerceIn(t + 1, height)
        return PixelRect(l, t, r, b)
    }

    fun plan(sourceWidth: Int, sourceHeight: Int, exifOrientation: Int, recipe: Recipe): ExportPlan {
        require(sourceWidth > 0 && sourceHeight > 0) { "tamaño inválido: $sourceWidth x $sourceHeight" }
        val o = Orientation.fromExif(exifOrientation)
            .then(Orientation(normalizeTurns(recipe.turns), recipe.flipHorizontal))
        val (w, h) = orientedSize(sourceWidth, sourceHeight, o)
        val out = cropRect(w, h, recipe)
        val back = o.inverse()
        val (x1, y1) = mapPixel(out.left, out.top, w, h, back)
        val (x2, y2) = mapPixel(out.right - 1, out.bottom - 1, w, h, back)
        val source = PixelRect(minOf(x1, x2), minOf(y1, y2), maxOf(x1, x2) + 1, maxOf(y1, y2) + 1)
        return ExportPlan(o, w, h, out, source)
    }

    /**
     * Bytes de mapas de bits que necesita la exportación en su punto de mayor consumo:
     * la región decodificada y, si hay que orientarla, su copia orientada.
     * Si el formato no admite decodificar por regiones, además la foto completa.
     */
    fun peakBytes(plan: ExportPlan, sourceWidth: Int, sourceHeight: Int, regionSupported: Boolean): Long {
        val region = plan.sourceRect.area * 4
        val oriented = if (plan.orientation == Orientation.Normal) 0L else region
        val full = if (regionSupported) 0L else sourceWidth.toLong() * sourceHeight.toLong() * 4
        return full + region + oriented
    }
}
