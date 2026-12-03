// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Resolución de previsualización según pantalla y memoria. Sin Android. */
class PreviewResolutionTest {

    @Test
    fun telefonoFullHdVertical() {
        // 1080 × 2400: el panel ocupa el ancho; lado mayor útil ≈ 60 % del alto.
        assertEquals(1440, PreviewResolution.editorLongSide(1080, 2400, 256, false))
        assertEquals("girar no cambia el resultado", 1440, PreviewResolution.editorLongSide(2400, 1080, 256, false))
    }

    @Test
    fun tabletYPantallasGrandesTienenTope() {
        assertEquals(1600, PreviewResolution.editorLongSide(2560, 1600, 512, false))
        assertEquals(PreviewResolution.MAX, PreviewResolution.editorLongSide(3840, 2160, 512, false))
    }

    @Test
    fun pantallasPequenasTienenMinimo() {
        assertEquals(PreviewResolution.MIN, PreviewResolution.editorLongSide(480, 800, 128, false))
    }

    @Test
    fun pocaMemoriaLimitaLaResolucion() {
        assertEquals(PreviewResolution.LOW_MEMORY_MAX, PreviewResolution.editorLongSide(1440, 3200, 512, lowRamDevice = true))
        assertEquals(PreviewResolution.LOW_MEMORY_MAX, PreviewResolution.editorLongSide(1440, 3200, 96, false))
        assertEquals("memoria desconocida: sin límite extra", 1920, PreviewResolution.editorLongSide(1440, 3200, 0, false))
    }

    @Test
    fun versionReducidaSoloSiCompensa() {
        assertEquals(PreviewResolution.DRAFT, PreviewResolution.draftLongSide(1440))
        assertNull(PreviewResolution.draftLongSide(900))
        assertNull(PreviewResolution.draftLongSide(720))
    }
}
