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
import kotlin.math.abs

/** Gradación en el motor real: bypass, posición, B/N, HSL y curvas, exportación y referencias. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GradingEngineTest {

    companion object {
        private fun tone(h: Float, s: Float, l: Float = 0f) = GradingTone(h, s, l)

        val SPLIT = ColorGrading(shadows = tone(210f, 45f), highlights = tone(42f, 40f))

        /** Recetas con gradación que tienen imagen de referencia (imagen sintética salvo el retrato). */
        val goldens: Map<String, Recipe> = linkedMapOf(
            "grad_sombras_frias" to Recipe(grading = ColorGrading(shadows = tone(210f, 45f, -5f))),
            "grad_luces_calidas" to Recipe(grading = ColorGrading(highlights = tone(40f, 40f, 5f))),
            "grad_combinada" to Recipe(grading = ColorGrading(shadows = tone(200f, 35f), midtones = tone(30f, 10f), highlights = tone(45f, 30f), blend = 65f, balance = -15f)),
            "grad_monocromo" to Recipe(effect = 2, contrast = 1.1f, grading = ColorGrading(shadows = tone(220f, 40f), highlights = tone(45f, 35f), balance = 10f)),
            "grad_con_hsl_y_curvas" to Recipe(
                contrast = 1.05f, vignette = 10f,
                curves = Curves(master = CurvesEngineTest.S),
                hsl = HslEngineTest.mix(HslColor.ORANGE to HslAdjust(hue = 8f, saturation = -15f), HslColor.BLUE to HslAdjust(saturation = 30f, luminance = -20f)),
                grading = ColorGrading(shadows = tone(190f, 30f, -4f), midtones = tone(25f, 8f), highlights = tone(48f, 25f), blend = 55f)
            )
        )
        const val PORTRAIT = "grad_retrato"
        val portraitRecipe = Recipe(warmth = 4f, grading = ColorGrading(shadows = tone(195f, 15f), midtones = tone(28f, 8f, 3f), highlights = tone(38f, 20f), blend = 60f))
    }

    private val source = TestImages.synthetic()
    private val portrait = TestImages.portrait()
    private fun render(r: Recipe, src: Pixels = source) = Pixels.of(applyRecipe(src.toBitmap(), r))
    private fun rgb(p: Int) = Triple((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF)

    /** Aplica la tabla a cada píxel de [base] (ya renderizado sin gradación), como el motor. */
    private fun manual(base: Pixels, g: ColorGrading): Pixels {
        val t = g.table()!!
        val o = FloatArray(3)
        val out = Pixels(base.width, base.height)
        for (i in base.data.indices) {
            val (r, gg, b) = rgb(base.data[i])
            t.apply(r.toFloat(), gg.toFloat(), b.toFloat(), o)
            out.data[i] = Pixels.argb(o[0].toInt(), o[1].toInt(), o[2].toInt())
        }
        return out
    }

    @Test
    fun gradacionNeutra_identicaBitABit() {
        // Tono sin saturación, Mezcla y Balance: nada cambia en ninguna receta.
        val idle = ColorGrading(shadows = tone(200f, 0f), midtones = tone(30f, 0f), highlights = tone(50f, 0f), blend = 90f, balance = -40f)
        for (r in RecipeFixtures.presets.values + HslEngineTest.goldens.values) {
            assertEquals(0, maxChannelDiff(render(r), render(r.copy(grading = idle))))
        }
    }

    @Test
    fun soloGradacion_eselModeloSobreCadaPixel() {
        val g = ColorGrading(shadows = tone(210f, 50f, -10f), midtones = tone(300f, 20f), highlights = tone(45f, 60f, 10f), blend = 70f, balance = 20f)
        assertEquals(0, maxChannelDiff(manual(source, g), render(Recipe(grading = g))))
    }

    @Test
    fun posicion_despuesDeEfectosYCurvasYAntesDeLaVinieta() {
        // Con HSL, curvas y B/N: gradación aplicada al resultado de todo lo anterior.
        val hsl = HslEngineTest.mix(HslColor.ORANGE to HslAdjust(hue = 30f, saturation = 40f))
        val curves = Curves(master = CurvesEngineTest.S)
        for (base in listOf(Recipe(warmth = 20f, hsl = hsl, curves = curves), Recipe(effect = 1, curves = curves), Recipe(effect = 2, hsl = hsl))) {
            val expected = manual(render(base), SPLIT)
            val out = render(base.copy(grading = SPLIT))
            // La referencia parte del color ya redondeado a 8 bits antes de la gradación (el
            // sepia da valores fraccionarios); cerca del blanco la compresión de gama amplifica
            // esa diferencia de redondeo hasta unos pocos niveles.
            assertTrue("$base: ${maxChannelDiff(expected, out)}", maxChannelDiff(expected, out) <= 3)
        }
        // La viñeta va después: en el centro no actúa, y en las esquinas sólo oscurece (mismo tono).
        val plain = render(Recipe(grading = SPLIT))
        val vignetted = render(Recipe(grading = SPLIT, vignette = 60f))
        val cx = source.width / 2; val cy = source.height / 2
        assertEquals(rgb(plain[cx, cy]), rgb(vignetted[cx, cy]))
    }

    @Test
    fun blancoYNegro_seVira() {
        val bw = render(Recipe(effect = 2))
        val toned = render(Recipe(effect = 2, grading = SPLIT))
        var tinted = 0
        for (i in bw.data.indices) {
            val (r, g, b) = rgb(toned.data[i])
            val (y0, _, _) = rgb(bw.data[i])
            if (maxOf(abs(r - g), abs(g - b), abs(r - b)) > 3) tinted++
            // La luminancia del B/N se conserva (±1 por redondeo).
            val y = 0.299f * r + 0.587f * g + 0.114f * b
            assertTrue("luma $y vs $y0", abs(y - y0) <= 1.5f)
        }
        assertTrue("el B/N toma color: $tinted píxeles", tinted > bw.data.size / 4)
    }

    @Test
    fun exportacionYWallpaperIgualAPrevisualizacion() {
        val all = goldens.map { Triple(it.key, it.value, source) } + Triple(PORTRAIT, portraitRecipe, portrait)
        for ((name, r, src) in all) {
            val expected = render(r, src)
            val exported = Pixels.of(ExportRenderer.render(object : ExportSource {
                override val width = src.width
                override val height = src.height
                override val exifOrientation = 1
                override val supportsRegions = true
                override fun decodeRegion(rect: PixelRect): Bitmap = src.crop(rect.left, rect.top, rect.right, rect.bottom).toBitmap()
            }, r))
            assertEquals(name, 0, maxChannelDiff(expected, exported))
            val inPlace = Pixels.of(applyRecipe(src.toBitmap(), r, inPlaceColor = true))
            assertEquals("$name (Wallpaper Studio)", 0, maxChannelDiff(expected, inPlace))
        }
    }

    @Test
    fun referenciasVisuales() {
        Golden.assertAll(
            goldens.map { (name, r) -> Golden.checkImage(name, applyRecipe(source.toBitmap(), r)) } +
                Golden.checkImage(PORTRAIT, applyRecipe(portrait.toBitmap(), portraitRecipe))
        )
    }
}
