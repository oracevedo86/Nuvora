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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.toSize
import org.junit.After
import org.junit.Assert.assertEquals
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
import kotlin.math.cos
import kotlin.math.sin

/**
 * Alpha 6: Gradación en el editor completo. Teléfono de 360 y 393 dp (letra 100, 130 y 200 %),
 * Graphite y Adaptive, y tablet 1280 × 800 dp. Comprueba la distribución (una rueda o tres),
 * las áreas táctiles del selector de rangos, que el gesto sobre la rueda no desplace el panel y
 * que los controles inferiores se alcancen desplazando. Guarda una captura de cada caso
 * (build/ui-screens, prefijo "gradacion-").
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GradingPanelLayoutTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private var controller: ActivityController<ComponentActivity>? = null
    private var pending: Pair<ComponentActivity, String>? = null
    private val ranges = listOf("Sombras", "Tonos medios", "Altas luces")

    @After
    fun close() {
        pending?.let { (activity, name) -> saveScreenshot(activity, name) }
        // Quita la vista de Compose antes de destruir la actividad: así su composición se libera
        // y no puede dejar trabajo pendiente para la prueba siguiente.
        controller?.get()?.findViewById<android.view.ViewGroup>(android.R.id.content)?.removeAllViews()
        controller?.pause()?.stop()?.destroy()
    }

    private fun samplePhoto(activity: ComponentActivity): Uri {
        val bmp = Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888)
        val hsv = FloatArray(3)
        for (y in 0 until 900) for (x in 0 until 1200) {
            hsv[0] = (360f * x / 1200f + 40f * sin(y / 90f)) % 360f
            hsv[1] = 0.15f + 0.45f * y / 900f
            hsv[2] = 0.15f + 0.8f * (1f - y / 900f)
            bmp.setPixel(x, y, Color.HSVToColor(hsv))
        }
        val file = File(activity.cacheDir, "grading-layout.jpg")
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return Uri.fromFile(file)
    }

    private fun bounds(node: SemanticsNodeInteraction): Rect {
        val n = node.fetchSemanticsNode()
        return Rect(n.positionInWindow, n.size.toSize())
    }
    private fun wheel(range: String) = compose.onNodeWithContentDescription("Rueda de color de $range")
    private fun rangeCell(range: String) = compose.onNode(hasContentDescription(range, substring = false) or hasContentDescription("$range, modificado"))

    /** Toca la rueda en el ángulo (grados) y la fracción del radio dados. */
    private fun touchWheel(range: String, degrees: Float, fraction: Float) {
        // Primero a la vista: un toque fuera de la zona visible caería en la barra inferior.
        wheel(range).performScrollTo()
        settle()
        assertTrue("la rueda de $range se ve entera", wheelFullyVisible(range))
        wheel(range).performTouchInput {
            val c = center
            val r = (width / 2f) - 6f * density   // radio útil (la rueda deja 6 dp para el anillo)
            val a = Math.toRadians(degrees.toDouble())
            val p = Offset(c.x + (r * fraction * cos(a)).toFloat(), c.y - (r * fraction * sin(a)).toFloat())
            down(p); moveBy(Offset(1f, 0f)); up()
        }
        settle()
    }

    /** La rueda está entera dentro de la zona visible (sin recortes por el desplazamiento). */
    private fun wheelFullyVisible(range: String): Boolean {
        val n = wheel(range).fetchSemanticsNode()
        val full = Rect(n.positionInWindow, n.size.toSize())
        val visible = n.boundsInWindow
        return visible.height >= full.height - 1f && visible.width >= full.width - 1f
    }

    private fun open(name: String, appearance: Int, fontScale: Float = 1f): ComponentActivity {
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
        val colorTabs = compose.onAllNodesWithText("Color")
        val found = colorTabs.fetchSemanticsNodes()
        colorTabs[found.indices.maxByOrNull { found[it].boundsInWindow.top }!!].performClick()
        settle()
        compose.onNode(hasText("Gradación", substring = true)).performClick()
        settle()
        pending = activity to "gradacion-$name"
        return activity
    }

    private fun summary(name: String, text: String) {
        val line = "gradacion-$name: $text"
        println("GRADING_LAYOUT $line")
        File(screensDir(), "resumen.txt").appendText(line + "\n")
    }

    /** Teléfono: una rueda, selector de 48 dp sin solapes, gesto sin desplazar, controles alcanzables. */
    private fun phone(name: String, appearance: Int, fontScale: Float = 1f) {
        val activity = open(name, appearance, fontScale)
        val density = activity.resources.displayMetrics.density
        val cells = ranges.map { bounds(rangeCell(it)) }
        for ((i, r) in cells.withIndex()) assertTrue("$name: ${ranges[i]} mide ${r.width / density} × ${r.height / density} dp", r.width / density >= 47.5f && r.height / density >= 47.5f)
        for (i in cells.indices) for (j in i + 1 until cells.size) {
            val o = cells[i].intersect(cells[j]); assertFalse("$name: selectores solapados", o.width > 0.5f && o.height > 0.5f)
        }
        // Una sola rueda a la vez.
        assertEquals(1, compose.onAllNodes(hasContentDescription("Rueda de color", substring = true)).fetchSemanticsNodes().size)
        // Sombras frías y luces cálidas con la rueda; el gesto no mueve el panel.
        val before = bounds(wheel("Sombras"))
        touchWheel("Sombras", 210f, 0.5f)
        assertEquals("el gesto sobre la rueda no desplaza el panel", before.top, bounds(wheel("Sombras")).top, 0.5f)
        rangeCell("Altas luces").performClick().assertIsSelected()
        settle()
        touchWheel("Altas luces", 40f, 0.45f)
        rangeCell("Altas luces").assertIsSelected()
        compose.onNode(hasContentDescription("Sombras, modificado")).assertExists()
        // Los controles inferiores se alcanzan desplazando.
        compose.onNodeWithText("Restablecer gradación").performScrollTo()
        compose.onNodeWithText("Balance").performScrollTo()
        // Para la captura, se vuelve arriba del todo.
        rangeCell("Sombras").performScrollTo()
        settle()
        val wheelVisible = wheelFullyVisible("Altas luces")
        summary(name, "una rueda; selector de 48 dp; rueda ${if (wheelVisible) "entera a la vista sin desplazar" else "requiere desplazar"}")
    }

    @Test
    @Config(sdk = [34], qualifiers = "es-w393dp-h873dp-xxhdpi")
    fun telefono393_graphite() = phone("telefono-393dp-graphite", 0)

    @Test
    @Config(sdk = [34], qualifiers = "es-w393dp-h873dp-xxhdpi")
    fun telefono393_adaptive() = phone("telefono-393dp-adaptive", 1)

    @Test
    @Config(sdk = [34], qualifiers = "es-w393dp-h873dp-xxhdpi")
    fun telefono393_letraGrande() = phone("telefono-393dp-graphite-letra130", 0, 1.3f)

    @Test
    @Config(sdk = [34], qualifiers = "es-w360dp-h800dp-xxhdpi")
    fun telefono360_graphite() = phone("telefono-360dp-graphite", 0)

    @Test
    @Config(sdk = [34], qualifiers = "es-w360dp-h800dp-xxhdpi")
    fun telefono360_letraMaxima() = phone("telefono-360dp-adaptive-letra200", 1, 2f)

    private fun tablet(name: String, appearance: Int) {
        open(name, appearance)
        // Tres ruedas a la vez, sin solaparse.
        val wheels = ranges.map { bounds(wheel(it)) }
        for (i in wheels.indices) for (j in i + 1 until wheels.size) {
            val o = wheels[i].intersect(wheels[j]); assertFalse("$name: ruedas solapadas", o.width > 0.5f && o.height > 0.5f)
        }
        assertTrue("medios arriba", wheels[1].bottom <= wheels[0].top && wheels[1].bottom <= wheels[2].top)
        // Tocar una rueda la elige y la modifica.
        touchWheel("Sombras", 205f, 0.45f)
        touchWheel("Altas luces", 42f, 0.4f)
        touchWheel("Tonos medios", 30f, 0.15f)
        assertTrue(compose.onAllNodesWithText("Tonos medios").fetchSemanticsNodes().size >= 2) // etiqueta y encabezado del rango elegido
        compose.onNodeWithText("Restablecer gradación").performScrollTo()
        compose.onNode(hasContentDescription("Rueda de color", substring = true)).performScrollTo()
        settle()
        summary(name, "tres ruedas en triángulo (medios arriba)")
    }

    @Test
    @Config(sdk = [34], qualifiers = "es-w1280dp-h800dp-land-hdpi")
    fun tablet_graphite() = tablet("tablet-1280dp-graphite", 0)

    @Test
    @Config(sdk = [34], qualifiers = "es-w1280dp-h800dp-land-hdpi")
    fun tablet_adaptive() = tablet("tablet-1280dp-adaptive", 1)

    private fun settle() {
        repeat(30) { compose.waitForIdle(); Thread.sleep(40) }
        compose.waitForIdle()
    }

    private fun screensDir() = File(System.getProperty("nuvora.uiScreens") ?: "build/ui-screens").apply { mkdirs() }

    private fun saveScreenshot(activity: ComponentActivity, name: String) {
        val view = activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        File(screensDir(), "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val small = Bitmap.createScaledBitmap(bmp, (bmp.width * 720 / bmp.height.coerceAtLeast(1)).coerceAtLeast(1), 720, true)
        val previews = File(screensDir(), "previews").apply { mkdirs() }
        File(previews, "$name.jpg").outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 80, it) }
    }
}
