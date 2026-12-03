// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Punto de una curva, en fracciones: entrada [x] y salida [y], ambas de 0 a 1. */
data class CurvePoint(val x: Float, val y: Float)

/**
 * Curva tonal: puntos ordenados por x, unidos con interpolación cúbica monótona
 * (Fritsch–Carlson). Entre dos puntos la curva nunca sale del rango de sus valores, así que
 * no hay sobreoscilaciones. Fuera del primer y del último punto la curva es plana.
 */
data class ToneCurve(val points: List<CurvePoint>) {

    val isIdentity: Boolean
        get() = points.size == 2 &&
            points[0].x == 0f && points[0].y == 0f && points[1].x == 1f && points[1].y == 1f

    /** Valor de la curva en [x] (0 a 1). */
    fun evaluate(x: Float): Float {
        val p = points
        if (x <= p.first().x) return p.first().y
        if (x >= p.last().x) return p.last().y
        var k = 0
        while (k < p.size - 2 && x > p[k + 1].x) k++
        val x0 = p[k].x
        val x1 = p[k + 1].x
        val h = x1 - x0
        if (h <= 0f) return p[k + 1].y
        val t = (x - x0) / h
        val t2 = t * t
        val t3 = t2 * t
        val m = tangents
        return (2 * t3 - 3 * t2 + 1) * p[k].y + (t3 - 2 * t2 + t) * h * m[k] +
            (-2 * t3 + 3 * t2) * p[k + 1].y + (t3 - t2) * h * m[k + 1]
    }

    /** Tabla de 256 valores: lut[i] = curva(i / 255) en 0..255. */
    fun lut(): IntArray = IntArray(256) { i -> (evaluate(i / 255f) * 255f).roundToInt().coerceIn(0, 255) }

    /** Pendientes de Fritsch–Carlson: monótonas entre puntos, sin sobreoscilaciones. */
    private val tangents: FloatArray by lazy {
        val p = points
        val n = p.size
        val d = FloatArray(n - 1) { k -> (p[k + 1].y - p[k].y) / (p[k + 1].x - p[k].x) }
        val m = FloatArray(n)
        m[0] = d[0]
        m[n - 1] = d[n - 2]
        for (k in 1 until n - 1) m[k] = if (d[k - 1] * d[k] <= 0f) 0f else (d[k - 1] + d[k]) / 2f
        for (k in 0 until n - 1) {
            if (d[k] == 0f) {
                m[k] = 0f
                m[k + 1] = 0f
                continue
            }
            val a = m[k] / d[k]
            val b = m[k + 1] / d[k]
            if (a < 0f) m[k] = 0f
            if (b < 0f) m[k + 1] = 0f
            val s = a * a + b * b
            if (s > 9f) {
                val tau = 3f / sqrt(s)
                m[k] = tau * a * d[k]
                m[k + 1] = tau * b * d[k]
            }
        }
        m
    }

    companion object {
        val Identity = ToneCurve(listOf(CurvePoint(0f, 0f), CurvePoint(1f, 1f)))
        const val MAX_POINTS = 16
        /** Distancia mínima en x entre dos puntos. */
        const val MIN_GAP = 0.02f

        /**
         * Curva válida a partir de puntos cualesquiera: descarta valores no finitos, limita a
         * 0..1, ordena, une puntos con la misma x (gana el último) y exige al menos dos puntos.
         * Devuelve la curva y si hubo que corregir algo.
         */
        fun sanitized(raw: List<CurvePoint>): Pair<ToneCurve, Boolean> {
            var changed = false
            val finite = raw.filter { it.x.isFinite() && it.y.isFinite() }
            if (finite.size != raw.size) changed = true
            val clamped = finite.map { CurvePoint(it.x.coerceIn(0f, 1f), it.y.coerceIn(0f, 1f)) }
            if (clamped != finite) changed = true
            val sorted = clamped.sortedBy { it.x }
            if (sorted != clamped) changed = true
            val unique = ArrayList<CurvePoint>()
            for (pt in sorted) {
                if (unique.isNotEmpty() && pt.x - unique.last().x < MIN_GAP / 2) {
                    unique[unique.lastIndex] = pt
                    changed = true
                } else {
                    unique += pt
                }
            }
            var result = unique.take(MAX_POINTS)
            if (result.size != unique.size) changed = true
            if (result.size < 2) return Identity to true
            return ToneCurve(result) to changed
        }
    }
}

/**
 * Curvas RGB: maestra (afecta a los tres canales) y una por canal.
 * Orden: primero la maestra y después la del canal.
 */
data class Curves(
    val master: ToneCurve = ToneCurve.Identity,
    val red: ToneCurve = ToneCurve.Identity,
    val green: ToneCurve = ToneCurve.Identity,
    val blue: ToneCurve = ToneCurve.Identity
) {
    val isIdentity: Boolean get() = master.isIdentity && red.isIdentity && green.isIdentity && blue.isIdentity

    fun get(channel: CurveChannel): ToneCurve = when (channel) {
        CurveChannel.MASTER -> master
        CurveChannel.RED -> red
        CurveChannel.GREEN -> green
        CurveChannel.BLUE -> blue
    }

    fun with(channel: CurveChannel, curve: ToneCurve): Curves = when (channel) {
        CurveChannel.MASTER -> copy(master = curve)
        CurveChannel.RED -> copy(red = curve)
        CurveChannel.GREEN -> copy(green = curve)
        CurveChannel.BLUE -> copy(blue = curve)
    }

    /** Tablas combinadas por canal (maestra + canal), o null si las curvas son neutras (bypass). */
    fun luts(): CurveLuts? {
        if (isIdentity) return null
        val m = if (master.isIdentity) null else master.lut()
        fun channel(c: ToneCurve): IntArray {
            val own = if (c.isIdentity) null else c.lut()
            return IntArray(256) { i ->
                val afterMaster = m?.get(i) ?: i
                own?.get(afterMaster) ?: afterMaster
            }
        }
        return CurveLuts(channel(red), channel(green), channel(blue))
    }

    companion object {
        val Identity = Curves()
    }
}

class CurveLuts(val red: IntArray, val green: IntArray, val blue: IntArray)

enum class CurveChannel(val id: String) { MASTER("master"), RED("r"), GREEN("g"), BLUE("b") }

/** Edición de puntos de una curva, sin interfaz. */
object CurveEditing {

    /** Índice del punto más cercano a (x, y) dentro de [radius], o null. */
    fun nearest(curve: ToneCurve, x: Float, y: Float, radius: Float): Int? {
        var best: Int? = null
        var bestD = radius
        curve.points.forEachIndexed { i, p ->
            val d = sqrt((p.x - x) * (p.x - x) + (p.y - y) * (p.y - y))
            if (d <= bestD) { bestD = d; best = i }
        }
        return best
    }

    /** Añade un punto sobre la curva en [x]; null si no cabe (muy cerca de otro o máximo alcanzado). */
    fun add(curve: ToneCurve, x: Float): Pair<ToneCurve, Int>? {
        val cx = x.coerceIn(0f, 1f)
        if (curve.points.size >= ToneCurve.MAX_POINTS) return null
        if (curve.points.any { abs(it.x - cx) < ToneCurve.MIN_GAP }) return null
        val point = CurvePoint(cx, curve.evaluate(cx).coerceIn(0f, 1f))
        val list = (curve.points + point).sortedBy { it.x }
        return ToneCurve(list) to list.indexOf(point)
    }

    /** Mueve el punto [index] sin cruzar a sus vecinos ni salir de 0..1. */
    fun move(curve: ToneCurve, index: Int, x: Float, y: Float): ToneCurve {
        val p = curve.points
        val minX = if (index == 0) 0f else p[index - 1].x + ToneCurve.MIN_GAP
        val maxX = if (index == p.lastIndex) 1f else p[index + 1].x - ToneCurve.MIN_GAP
        val nx = if (minX <= maxX) x.coerceIn(minX, maxX) else p[index].x
        val list = p.toMutableList()
        list[index] = CurvePoint(nx, y.coerceIn(0f, 1f))
        return ToneCurve(list)
    }

    /** Quita el punto [index] si quedan al menos dos. */
    fun remove(curve: ToneCurve, index: Int): ToneCurve =
        if (curve.points.size <= 2) curve else ToneCurve(curve.points.filterIndexed { i, _ -> i != index })
}
