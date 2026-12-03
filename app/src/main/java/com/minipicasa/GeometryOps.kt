// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

/**
 * Orientación de una imagen: primero [turns] giros de 90° a la derecha y después,
 * si [flipHorizontal] es verdadero, un espejo horizontal.
 *
 * Es el mismo orden que usan [applyGeometry] y [Recipe], y con él se representan
 * las 8 orientaciones EXIF. Este archivo no depende de Android: se prueba en la JVM.
 */
data class Orientation(val turns: Int, val flipHorizontal: Boolean) {

    init {
        require(turns in 0..3) { "turns debe estar entre 0 y 3: $turns" }
    }

    /** Posición, en fracciones (0 a 1), de un punto de la imagen original tras aplicar esta orientación. */
    fun mapPoint(x: Float, y: Float): Pair<Float, Float> {
        var px = x
        var py = y
        repeat(turns) {
            val nx = 1f - py // giro a la derecha: (x, y) → (1 − y, x)
            py = px
            px = nx
        }
        if (flipHorizontal) px = 1f - px
        return px to py
    }

    /** Orientación equivalente a aplicar esta y después [next]. */
    fun then(next: Orientation): Orientation {
        // giro·espejo = espejo·giro⁻¹: con espejo previo, los giros siguientes cambian de sentido.
        val nextTurns = if (flipHorizontal) -next.turns else next.turns
        return Orientation(normalizeTurns(turns + nextTurns), flipHorizontal xor next.flipHorizontal)
    }

    /** Orientación que deshace esta. */
    fun inverse(): Orientation = if (flipHorizontal) this else Orientation(normalizeTurns(-turns), false)

    companion object {
        val Normal = Orientation(0, false)

        /**
         * Orientación que hay que aplicar a los píxeles guardados para ver la foto derecha,
         * según la etiqueta EXIF Orientation (1 a 8). Valores desconocidos: sin cambios.
         *
         * 5 (TRANSPOSE) y 7 (TRANSVERSE) llevan el giro antes del espejo. En alpha 3.9 el
         * espejo se aplicaba primero y esas fotos quedaban giradas 180°.
         */
        fun fromExif(orientation: Int): Orientation = when (orientation) {
            2 -> Orientation(0, true)   // FLIP_HORIZONTAL
            3 -> Orientation(2, false)  // ROTATE_180
            4 -> Orientation(2, true)   // FLIP_VERTICAL = giro de 180° + espejo
            5 -> Orientation(1, true)   // TRANSPOSE = giro a la derecha + espejo
            6 -> Orientation(1, false)  // ROTATE_90
            7 -> Orientation(3, true)   // TRANSVERSE = giro a la izquierda + espejo
            8 -> Orientation(3, false)  // ROTATE_270
            else -> Normal              // NORMAL o UNDEFINED
        }
    }
}

/**
 * Geometría editable en la pantalla de recorte. El recorte está en fracciones de la
 * imagen ya girada y reflejada, igual que en [Recipe].
 */
data class GeometryState(
    val turns: Int = 0,
    val flipHorizontal: Boolean = false,
    val crop: CropRect = CropRect(0f, 0f, 1f, 1f)
) {
    val orientation: Orientation get() = Orientation(normalizeTurns(turns), flipHorizontal)
}

fun Recipe.geometryState(): GeometryState =
    GeometryState(turns, flipHorizontal, CropRect(cropL, cropT, cropR, cropB))

fun Recipe.withGeometry(state: GeometryState): Recipe = copy(
    turns = normalizeTurns(state.turns),
    flipHorizontal = state.flipHorizontal,
    cropL = state.crop.l, cropT = state.crop.t, cropR = state.crop.r, cropB = state.crop.b
)

internal fun normalizeTurns(turns: Int): Int = ((turns % 4) + 4) % 4

/**
 * Operaciones de los botones de la pantalla de recorte. Actúan sobre la imagen que
 * se ve, y el recuadro se transforma con ella para que siga sobre la misma zona.
 */
object GeometryOps {

    /**
     * Gira la imagen visible 90° a la derecha.
     * Con el espejo activo, espejo·giro·espejo = giro⁻¹, así que hay que restar un giro.
     * En alpha 3.9 se sumaba siempre uno y la imagen giraba al revés.
     */
    fun rotateRight(s: GeometryState): GeometryState = s.copy(
        turns = normalizeTurns(s.turns + if (s.flipHorizontal) 3 else 1),
        crop = CropRect(1f - s.crop.b, s.crop.l, 1f - s.crop.t, s.crop.r)
    )

    /** Gira la imagen visible 90° a la izquierda. */
    fun rotateLeft(s: GeometryState): GeometryState = s.copy(
        turns = normalizeTurns(s.turns + if (s.flipHorizontal) 1 else 3),
        crop = CropRect(s.crop.t, 1f - s.crop.r, s.crop.b, 1f - s.crop.l)
    )

    /**
     * Refleja horizontalmente la imagen visible y el recuadro con ella.
     * En alpha 3.9 el recuadro no se reflejaba y pasaba a recortar la zona simétrica.
     */
    fun flipHorizontal(s: GeometryState): GeometryState = s.copy(
        flipHorizontal = !s.flipHorizontal,
        crop = CropRect(1f - s.crop.r, s.crop.t, 1f - s.crop.l, s.crop.b)
    )
}
