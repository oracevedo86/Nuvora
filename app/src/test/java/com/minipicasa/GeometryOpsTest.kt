// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import com.minipicasa.testutil.Pixels
import com.minipicasa.testutil.Transforms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * Geometría pura (GeometryOps.kt), sin Android.
 *
 * Idea central: un punto de la foto original tiene una posición en la imagen visible.
 * Cada botón debe mover esa posición como promete (girar a la derecha, a la izquierda
 * o reflejar), y el recuadro de recorte debe seguir cubriendo los mismos puntos de la foto.
 */
class GeometryOpsTest {

    private val eps = 1e-5f

    /** Las 8 combinaciones de giro y espejo. */
    private val allStates = (0..3).flatMap { t -> listOf(false, true).map { f -> t to f } }

    private val crop = CropRect(0.125f, 0.25f, 0.75f, 0.875f)

    /** Puntos de la foto original: rejilla que evita los bordes del recorte. */
    private val samples = (0..16).flatMap { i -> (0..16).map { j -> (i + 0.37f) / 17.4f to (j + 0.61f) / 17.4f } }

    private fun inside(c: CropRect, p: Pair<Float, Float>) =
        p.first > c.l && p.first < c.r && p.second > c.t && p.second < c.b

    private fun assertPoint(expected: Pair<Float, Float>, actual: Pair<Float, Float>, what: String) {
        assertEquals("$what (x)", expected.first, actual.first, eps)
        assertEquals("$what (y)", expected.second, actual.second, eps)
    }

    private fun checkOp(
        name: String,
        op: (GeometryState) -> GeometryState,
        visible: (Pair<Float, Float>) -> Pair<Float, Float>
    ) {
        for ((turns, flip) in allStates) {
            val before = GeometryState(turns, flip, crop)
            val after = op(before)
            assertTrue("$name: giros normalizados", after.turns in 0..3)
            for ((x, y) in samples) {
                val shownBefore = before.orientation.mapPoint(x, y)
                val shownAfter = after.orientation.mapPoint(x, y)
                val what = "$name desde giros=$turns espejo=$flip, punto ($x, $y)"
                assertPoint(visible(shownBefore), shownAfter, what)
                assertEquals(
                    "$what: el recorte debe seguir sobre la misma zona de la foto",
                    inside(before.crop, shownBefore),
                    inside(after.crop, shownAfter)
                )
            }
        }
    }

    @Test
    fun girarALaDerecha_lasOchoCombinaciones() =
        checkOp("girar a la derecha", GeometryOps::rotateRight) { (x, y) -> (1f - y) to x }

    @Test
    fun girarALaIzquierda_lasOchoCombinaciones() =
        checkOp("girar a la izquierda", GeometryOps::rotateLeft) { (x, y) -> y to (1f - x) }

    @Test
    fun espejo_lasOchoCombinaciones() =
        checkOp("espejo", GeometryOps::flipHorizontal) { (x, y) -> (1f - x) to y }

    @Test
    fun operacionesInversas() {
        for ((turns, flip) in allStates) {
            val s = GeometryState(turns, flip, crop)
            fun same(a: GeometryState, what: String) {
                assertEquals("$what: giros", s.turns, a.turns)
                assertEquals("$what: espejo", s.flipHorizontal, a.flipHorizontal)
                assertEquals("$what: l", s.crop.l, a.crop.l, eps)
                assertEquals("$what: t", s.crop.t, a.crop.t, eps)
                assertEquals("$what: r", s.crop.r, a.crop.r, eps)
                assertEquals("$what: b", s.crop.b, a.crop.b, eps)
            }
            same(GeometryOps.rotateLeft(GeometryOps.rotateRight(s)), "derecha + izquierda")
            same(GeometryOps.flipHorizontal(GeometryOps.flipHorizontal(s)), "espejo dos veces")
            var r = s
            repeat(4) { r = GeometryOps.rotateRight(r) }
            same(r, "cuatro giros")
        }
    }

    @Test
    fun secuenciasAleatoriasConservanLaZonaRecortada() {
        val ops = listOf(GeometryOps::rotateRight, GeometryOps::rotateLeft, GeometryOps::flipHorizontal)
        val random = Random(2026)
        var s = GeometryState(0, false, crop)
        val selected = samples.filter { (x, y) -> inside(s.crop, s.orientation.mapPoint(x, y)) }.toSet()
        repeat(300) { step ->
            s = ops[random.nextInt(ops.size)](s)
            val now = samples.filter { (x, y) -> inside(s.crop, s.orientation.mapPoint(x, y)) }.toSet()
            assertEquals("paso $step: misma zona de la foto", selected, now)
            assertTrue("recorte dentro de la imagen: ${s.crop}", s.crop.l >= -eps && s.crop.r <= 1f + eps && s.crop.t >= -eps && s.crop.b <= 1f + eps)
        }
    }

    @Test
    fun recetaYEstadoGeometricoSonEquivalentes() {
        val recipe = Recipe(brightness = 7f, turns = 3, flipHorizontal = true, cropL = 0.1f, cropT = 0.2f, cropR = 0.6f, cropB = 0.9f)
        assertEquals(recipe, recipe.withGeometry(recipe.geometryState()))
        val rotated = recipe.withGeometry(GeometryOps.rotateRight(recipe.geometryState()))
        assertEquals("los ajustes de color no cambian", 7f, rotated.brightness, 0f)
    }

    // ---- Orientación EXIF, con transformaciones de referencia escritas a mano ----

    private fun applyOrientation(o: Orientation, p: Pixels): Pixels {
        var out = p
        repeat(o.turns) { out = Transforms.rot90cw(out) }
        if (o.flipHorizontal) out = Transforms.flipH(out)
        return out
    }

    /** Lo que debe verse para cada etiqueta, aplicado a los píxeles guardados. */
    private val exifReference: Map<Int, (Pixels) -> Pixels> = mapOf(
        1 to { p -> p },
        2 to Transforms::flipH,
        3 to Transforms::rot180,
        4 to Transforms::flipV,
        5 to Transforms::transpose,
        6 to Transforms::rot90cw,
        7 to Transforms::transverse,
        8 to Transforms::rot90ccw
    )

    private val sample = Pixels(3, 2, intArrayOf(1, 2, 3, 4, 5, 6))

    @Test
    fun orientacionesExif_lasOcho() {
        for ((tag, reference) in exifReference) {
            val expected = reference(sample)
            val actual = applyOrientation(Orientation.fromExif(tag), sample)
            assertEquals("EXIF $tag: ancho", expected.width, actual.width)
            assertEquals("EXIF $tag: píxeles", expected.data.toList(), actual.data.toList())
        }
    }

    @Test
    fun orientacionDesconocidaNoTransforma() {
        for (tag in listOf(0, 9, -1, 99)) assertEquals(Orientation.Normal, Orientation.fromExif(tag))
    }

    @Test
    fun mapPointCoincideConLosPixeles() {
        // Un punto en el centro de cada píxel debe caer en el píxel transformado correspondiente.
        for ((turns, flip) in allStates) {
            val o = Orientation(turns, flip)
            val out = applyOrientation(o, sample)
            for (y in 0 until sample.height) for (x in 0 until sample.width) {
                val (px, py) = o.mapPoint((x + 0.5f) / sample.width, (y + 0.5f) / sample.height)
                val ox = (px * out.width).toInt()
                val oy = (py * out.height).toInt()
                assertEquals("giros=$turns espejo=$flip píxel ($x, $y)", sample[x, y], out[ox, oy])
            }
        }
    }

    // ---- Evidencia del comportamiento de alpha 3.9 (errores corregidos en esta entrega) ----

    @Test
    fun alpha39_exif5y7_quedabanGiradas180() {
        // Alpha 3.9 aplicaba el espejo antes del giro (postRotate + preScale).
        val raw5 = Transforms.transpose(sample)   // píxeles guardados que deben verse como `sample`
        val raw7 = Transforms.transverse(sample)
        assertEquals(Transforms.rot180(sample).data.toList(), Transforms.rot90cw(Transforms.flipH(raw5)).data.toList())
        assertEquals(Transforms.rot180(sample).data.toList(), Transforms.rot90ccw(Transforms.flipH(raw7)).data.toList())
        // La versión corregida devuelve la imagen derecha.
        assertEquals(sample.data.toList(), applyOrientation(Orientation.fromExif(5), raw5).data.toList())
        assertEquals(sample.data.toList(), applyOrientation(Orientation.fromExif(7), raw7).data.toList())
    }

    @Test
    fun alpha39_conEspejoGirarALaDerechaGirabaAlaIzquierda() {
        val before = Orientation(0, true)
        val alpha39 = Orientation(1, true) // alpha 3.9 sumaba siempre un giro
        val p = 0.2f to 0.1f
        val shown = before.mapPoint(p.first, p.second)
        val counterClockwise = shown.second to (1f - shown.first)
        assertPoint(counterClockwise, alpha39.mapPoint(p.first, p.second), "alpha 3.9 giraba a la izquierda")
        val fixed = GeometryOps.rotateRight(GeometryState(0, true)).orientation
        assertPoint((1f - shown.second) to shown.first, fixed.mapPoint(p.first, p.second), "corregido: gira a la derecha")
    }

    @Test
    fun alpha39_espejoNoReflejabaElRecorte() {
        val s = GeometryState(0, false, CropRect(0f, 0f, 0.4f, 1f)) // mitad izquierda de la foto
        val point = 0.1f to 0.5f // dentro del recorte
        // Alpha 3.9: espejo sin tocar el recuadro → el punto queda fuera.
        val alpha39 = s.copy(flipHorizontal = true)
        assertEquals(false, inside(alpha39.crop, alpha39.orientation.mapPoint(point.first, point.second)))
        // Corregido: el recuadro se refleja con la imagen.
        val fixed = GeometryOps.flipHorizontal(s)
        assertEquals(true, inside(fixed.crop, fixed.orientation.mapPoint(point.first, point.second)))
    }
}
