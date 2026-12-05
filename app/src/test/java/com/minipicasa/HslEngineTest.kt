// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import android.graphics.Bitmap
import com.minipicasa.testutil.Golden
import com.minipicasa.testutil.Pixels
import com.minipicasa.testutil.RecipeFixtures
import com.minipicasa.testutil.TestImages
import com.minipicasa.testutil.maxChannelDiff
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Mezcla HSL en el motor real: posición, neutros, bypass, Wallpaper Studio y exportación. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HslEngineTest {

    companion object {
        fun mix(vararg entries: Pair<HslColor, HslAdjust>) =
            entries.fold(HslMix.Identity) { m, (c, a) -> m.with(c, a) }

        val STRONG = HslColor.values().fold(HslMix.Identity) { m, c -> m.with(c, HslAdjust(100f, 100f, 100f)) }

        /** Recetas con HSL que tienen imagen de referencia. */
        val goldens: Map<String, Recipe> = linkedMapOf(
            "hsl_cielo" to Recipe(hsl = mix(HslColor.BLUE to HslAdjust(hue = -20f, saturation = 30f, luminance = -50f), HslColor.AQUA to HslAdjust(saturation = 20f, luminance = -20f))),
            "hsl_pieles" to Recipe(hsl = mix(HslColor.ORANGE to HslAdjust(hue = 10f, saturation = -20f, luminance = 15f), HslColor.RED to HslAdjust(hue = 15f, saturation = -10f))),
            "hsl_verdes_otono" to Recipe(saturation = 1.1f, warmth = 10f, hsl = mix(HslColor.GREEN to HslAdjust(hue = -100f, saturation = -30f), HslColor.YELLOW to HslAdjust(hue = -40f, saturation = 40f))),
            "hsl_blanco_negro" to Recipe(effect = 2, hsl = mix(HslColor.BLUE to HslAdjust(luminance = -80f), HslColor.RED to HslAdjust(luminance = 40f), HslColor.YELLOW to HslAdjust(luminance = 30f))),
            "hsl_con_curvas_y_geometria" to Recipe(
                turns = 3, flipHorizontal = true, cropT = 0.1f, cropB = 0.85f, contrast = 1.08f, vignette = 15f,
                curves = Curves(master = CurvesEngineTest.S),
                hsl = mix(HslColor.MAGENTA to HslAdjust(hue = 50f, saturation = 60f), HslColor.PURPLE to HslAdjust(luminance = 30f), HslColor.ORANGE to HslAdjust(saturation = 25f))
            )
        )
    }

    private val source = TestImages.synthetic()
    private fun render(r: Recipe, src: Pixels = source) = Pixels.of(applyRecipe(src.toBitmap(), r))

    private fun gray(width: Int = 256, height: Int = 4): Pixels {
        val p = Pixels(width, height)
        for (y in 0 until height) for (x in 0 until width) { val v = x * 255 / (width - 1); p[x, y] = Pixels.argb(v, v, v) }
        return p
    }

    @Test
    fun hslNeutro_identicoBitABit() {
        // Bypass: una mezcla con todo a 0 no cambia ni un píxel en ninguna receta.
        val zeros = HslColor.values().fold(HslMix.Identity) { m, c -> m.with(c, HslAdjust(0f, 0f, 0f)) }
        for (r in RecipeFixtures.presets.values) {
            assertEquals(0, maxChannelDiff(render(r), render(r.copy(hsl = zeros))))
        }
        assertEquals(0, maxChannelDiff(render(Recipe(curves = Curves(master = CurvesEngineTest.S))), render(Recipe(curves = Curves(master = CurvesEngineTest.S), hsl = zeros))))
    }

    @Test
    fun grises_intactos() {
        // Una rampa de grises pasa igual con y sin HSL, incluso con ajustes extremos y otros ajustes.
        val ramp = gray()
        for (base in listOf(Recipe(), Recipe(brightness = 10f, contrast = 1.2f, shadows = 20f), Recipe(curves = Curves(master = CurvesEngineTest.S)))) {
            assertEquals(0, maxChannelDiff(render(base, ramp), render(base.copy(hsl = STRONG), ramp)))
        }
    }

    @Test
    fun soloHsl_eselModeloSobreCadaPixel() {
        val m = mix(HslColor.ORANGE to HslAdjust(20f, 40f, -10f), HslColor.BLUE to HslAdjust(-50f, -60f, 30f))
        val table = m.table()!!
        val out = render(Recipe(hsl = m))
        val o = FloatArray(3)
        for (i in source.data.indices) {
            val p = source.data[i]
            val r = ((p shr 16) and 0xFF).toFloat(); val g = ((p shr 8) and 0xFF).toFloat(); val b = (p and 0xFF).toFloat()
            val expected = if (table.apply(r, g, b, o)) Triple(o[0].toInt(), o[1].toInt(), o[2].toInt()) else Triple(r.toInt(), g.toInt(), b.toInt())
            val q = out.data[i]
            assertEquals(expected, Triple((q shr 16) and 0xFF, (q shr 8) and 0xFF, q and 0xFF))
        }
    }

    @Test
    fun posicion_despuesDeTemperaturaYAntesDeCurvas() {
        // Con temperatura, la pertenencia se calcula del color ya calentado; con curvas, las
        // curvas actúan sobre el resultado de HSL. Se comprueba contra la composición manual.
        val m = mix(HslColor.ORANGE to HslAdjust(hue = 40f, saturation = 50f))
        val curves = Curves(master = CurvesEngineTest.S)
        val luts = curves.luts()!!
        val warmOnly = render(Recipe(warmth = 30f))
        val out = render(Recipe(warmth = 30f, hsl = m, curves = curves))
        val table = m.table()!!
        val o = FloatArray(3)
        var differences = 0
        for (i in source.data.indices) {
            val p = warmOnly.data[i]
            var r = ((p shr 16) and 0xFF).toFloat(); var g = ((p shr 8) and 0xFF).toFloat(); var b = (p and 0xFF).toFloat()
            if (table.apply(r, g, b, o)) { r = o[0]; g = o[1]; b = o[2] }
            val er = luts.red[(r + 0.5f).toInt().coerceIn(0, 255)]
            val eg = luts.green[(g + 0.5f).toInt().coerceIn(0, 255)]
            val eb = luts.blue[(b + 0.5f).toInt().coerceIn(0, 255)]
            val q = out.data[i]
            // ±1: la referencia parte del color ya redondeado a 8 bits tras la temperatura.
            val d = maxOf(kotlin.math.abs(er - ((q shr 16) and 0xFF)), kotlin.math.abs(eg - ((q shr 8) and 0xFF)), kotlin.math.abs(eb - (q and 0xFF)))
            if (d > 3) differences++
        }
        assertEquals(0, differences)
    }

    @Test
    fun blancoYNegro_sigueSiendoNeutroYUsaLaLuminosidadPorColor() {
        val m = mix(HslColor.BLUE to HslAdjust(luminance = -80f))
        val withHsl = render(Recipe(effect = 2, hsl = m))
        val plain = render(Recipe(effect = 2))
        for (q in withHsl.data) {
            val r = (q shr 16) and 0xFF; val g = (q shr 8) and 0xFF; val b = q and 0xFF
            assertEquals(r, g); assertEquals(g, b)
        }
        assertTrue("oscurecer el azul cambia el blanco y negro", maxChannelDiff(withHsl, plain) > 10)
    }

    @Test
    fun exportacionYWallpaperIgualAPrevisualizacion() {
        for ((name, r) in goldens) {
            val expected = render(r)
            val exported = Pixels.of(ExportRenderer.render(object : ExportSource {
                override val width = source.width
                override val height = source.height
                override val exifOrientation = 1
                override val supportsRegions = true
                override fun decodeRegion(rect: PixelRect): Bitmap = source.crop(rect.left, rect.top, rect.right, rect.bottom).toBitmap()
            }, r))
            assertEquals(name, 0, maxChannelDiff(expected, exported))
            // Wallpaper Studio procesa en el mismo bitmap (inPlaceColor): mismo resultado.
            val inPlace = Pixels.of(applyRecipe(source.toBitmap(), r, inPlaceColor = true))
            assertEquals("$name (Wallpaper Studio)", 0, maxChannelDiff(expected, inPlace))
        }
    }

    @Test
    fun referenciasVisuales() {
        Golden.assertAll(goldens.map { (name, r) -> Golden.checkImage(name, applyRecipe(source.toBitmap(), r)) })
    }
}
