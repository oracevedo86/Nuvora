// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.toSize
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.sin

/**
 * Alpha 5.1: distribución de la Mezcla HSL en el editor completo, en teléfonos de 360 y 393 dp,
 * con letra normal y ampliada, en Graphite y Adaptive, y en tablet (1280 × 800 dp, como la
 * Redmi Pad SE). Comprueba las áreas táctiles de los colores (≥ 48 dp, sin solapes) y guarda
 * una captura de cada caso en build/ui-screens (artefacto "ui-screens" del CI).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HslPanelLayoutTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private var controller: ActivityController<ComponentActivity>? = null

    private val colorNames = listOf("Rojo", "Naranja", "Amarillo", "Verde", "Aguamarina", "Azul", "Púrpura", "Magenta")
    private val sliderNames = listOf("Tono", "Saturación", "Luminosidad")

    @After
    fun close() {
        pending?.let { (activity, name) -> saveScreenshot(activity, name) }
        controller?.pause()?.stop()?.destroy()
    }

    /** Foto de prueba con tonos variados (no hace falta que sea grande). */
    private fun samplePhoto(activity: ComponentActivity): Uri {
        val bmp = Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888)
        val hsv = FloatArray(3)
        for (y in 0 until 900) for (x in 0 until 1200) {
            hsv[0] = (360f * x / 1200f + 40f * sin(y / 90f)) % 360f
            hsv[1] = 0.2f + 0.5f * y / 900f
            hsv[2] = 0.35f + 0.6f * (1f - y / 900f)
            bmp.setPixel(x, y, Color.HSVToColor(hsv))
        }
        val file = File(activity.cacheDir, "hsl-layout.jpg")
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return Uri.fromFile(file)
    }

    private class Result(val inline: Boolean, val slidersVisible: Boolean)

    private var pending: Pair<ComponentActivity, String>? = null

    /** Rectángulo completo del nodo en la ventana (boundsInWindow se recorta en la zona desplazable). */
    private fun fullBounds(description: String): Rect {
        val n = compose.onNodeWithContentDescription(description).fetchSemanticsNode()
        return Rect(n.positionInWindow, n.size.toSize())
    }

    /** Abre el editor en Color → Mezcla HSL, comprueba los selectores y guarda la captura. */
    private fun openHsl(name: String, appearance: Int, fontScale: Float = 1f): Result {
        // Mismo tema que la app tras el arranque (postSplashScreenTheme): sin barra de acción.
        val c = Robolectric.buildActivity(ComponentActivity::class.java)
        c.get().setTheme(android.R.style.Theme_Material_NoActionBar)
        c.setup()
        controller = c
        val activity = c.get()
        val uri = samplePhoto(activity)
        activity.setContent {
            NuvoraTheme(appearance) {
                val d = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) {
                    Editor(uri = uri, onClose = {}, onWallpaper = {})
                }
            }
        }
        settle()
        // Pestaña Color de la barra inferior (la más baja de las que dicen "Color").
        val colorTabs = compose.onAllNodesWithText("Color")
        val found = colorTabs.fetchSemanticsNodes()
        colorTabs[found.indices.maxByOrNull { found[it].boundsInWindow.top }!!].performClick()
        settle()
        compose.onNodeWithText("Mezcla HSL").performClick()
        settle()

        val density = activity.resources.displayMetrics.density
        val cells = colorNames.map { fullBounds(it) }
        for ((i, r) in cells.withIndex()) {
            assertTrue("$name: ${colorNames[i]} mide ${r.width / density} × ${r.height / density} dp",
                r.width / density >= 47.5f && r.height / density >= 47.5f)
        }
        for (i in cells.indices) for (j in i + 1 until cells.size) {
            val o = cells[i].intersect(cells[j])
            assertFalse("$name: ${colorNames[i]} y ${colorNames[j]} se solapan", o.width > 0.5f && o.height > 0.5f)
        }

        // Una línea por slider (compacto) si los sliders tienen descripción propia.
        val inline = compose.onAllNodesWithContentDescription("Luminosidad").fetchSemanticsNodes().isNotEmpty()
        val bottomBar = compose.onAllNodesWithText("Recetas").fetchSemanticsNodes().maxOf { it.boundsInWindow.top }
        val lastSlider: Rect? = if (inline) fullBounds("Luminosidad")
            else compose.onAllNodesWithText("Luminosidad").fetchSemanticsNodes().firstOrNull()?.let { Rect(it.positionInWindow, it.size.toSize()) }
        // El último slider (en modo apilado, unos 48 dp bajo su etiqueta) debe verse entero: la zona
        // desplazable termina 13 dp sobre la barra inferior (relleno de 8, separador y relleno de 4).
        val sliderBottom = lastSlider?.let { if (inline) it.bottom else it.bottom + 48f * density } ?: Float.MAX_VALUE
        val visible = sliderBottom <= bottomBar - 13f * density
        // La captura se toma al final de la prueba (después de los toques).
        pending = activity to name
        val line = "$name: sliders ${if (inline) "en una línea" else "apilados"}; tono, saturación y luminosidad " +
            "${if (visible) "a la vista a la vez" else "no caben a la vez (se desplaza)"}; colores en ${if (cells[0].top == cells[7].top) "una fila" else "dos filas"}"
        println("HSL_LAYOUT $line")
        File(screensDir(), "resumen.txt").appendText(line + "\n")
        return Result(inline, visible)
    }

    private fun settle() {
        repeat(30) {
            compose.waitForIdle()
            Thread.sleep(40)
        }
        compose.waitForIdle()
    }

    private fun screensDir() = File(System.getProperty("nuvora.uiScreens") ?: "build/ui-screens").apply { mkdirs() }

    private fun saveScreenshot(activity: ComponentActivity, name: String) {
        val view = activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        File(screensDir(), "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // Copia reducida para el registro del CI (los artefactos pueden no estar al alcance).
        val small = Bitmap.createScaledBitmap(bmp, (bmp.width * 720 / bmp.height.coerceAtLeast(1)).coerceAtLeast(1), 720, true)
        val previews = File(screensDir(), "previews").apply { mkdirs() }
        File(previews, "$name.jpg").outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 80, it) }
    }

    @Test
    @Config(sdk = [34], qualifiers = "es-w393dp-h873dp-xxhdpi")
    fun telefono393_graphite() {
        val r = openHsl("telefono-393dp-graphite", 0)
        assertTrue("393 dp: sliders en una línea", r.inline)
        assertTrue("393 dp: tono, saturación y luminosidad a la vista", r.slidersVisible)
        // La primera celda llega al borde del panel (aprovecha el relleno) y responde al toque.
        compose.onNodeWithContentDescription("Magenta").performClick().assertIsSelected()
        compose.onNodeWithContentDescription("Rojo").performClick().assertIsSelected()
    }

    @Test
    @Config(sdk = [34], qualifiers = "es-w393dp-h873dp-xxhdpi")
    fun telefono393_adaptive() {
        val r = openHsl("telefono-393dp-adaptive", 1)
        assertTrue(r.inline && r.slidersVisible)
    }

    @Test
    @Config(sdk = [34], qualifiers = "es-w393dp-h873dp-xxhdpi")
    fun telefono393_letraGrande() {
        openHsl("telefono-393dp-graphite-letra130", 0, 1.3f)
    }

    @Test
    @Config(sdk = [34], qualifiers = "es-w360dp-h800dp-xxhdpi")
    fun telefono360_graphite() {
        openHsl("telefono-360dp-graphite", 0)
        // En 360 dp los colores van en dos filas de cuatro.
        val rojo = fullBounds("Rojo")
        val verde = fullBounds("Verde")
        val aguamarina = fullBounds("Aguamarina")
        assertTrue(rojo.top == verde.top && aguamarina.top > rojo.top)
        compose.onNodeWithContentDescription("Aguamarina").performClick().assertIsSelected()
    }

    @Test
    @Config(sdk = [34], qualifiers = "es-w360dp-h800dp-xxhdpi")
    fun telefono360_adaptive() {
        openHsl("telefono-360dp-adaptive", 1)
    }

    @Test
    @Config(sdk = [34], qualifiers = "es-w360dp-h800dp-xxhdpi")
    fun telefono360_letraGrande() {
        openHsl("telefono-360dp-adaptive-letra130", 1, 1.3f)
    }

    @Test
    @Config(sdk = [34], qualifiers = "es-w360dp-h800dp-xxhdpi")
    fun telefono360_letraMaxima_apila() {
        val r = openHsl("telefono-360dp-graphite-letra200", 0, 2f)
        assertFalse("con letra al 200 % se prioriza el recorrido: sliders apilados", r.inline)
    }

    @Test
    @Config(sdk = [34], qualifiers = "es-w1280dp-h800dp-land-hdpi")
    fun tablet_graphite() {
        val r = openHsl("tablet-1280dp-graphite", 0)
        assertFalse("tablet: distribución de Alpha 5 (sliders apilados)", r.inline)
    }

    @Test
    @Config(sdk = [34], qualifiers = "es-w1280dp-h800dp-land-hdpi")
    fun tablet_adaptive() {
        openHsl("tablet-1280dp-adaptive", 1)
    }
}
