// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

/** Rueda cromática: gestos (tono por ángulo, saturación por distancia, un final por gesto) y TalkBack. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es-w800dp-h1280dp-mdpi")
@org.junit.FixMethodOrder(org.junit.runners.MethodSorters.NAME_ASCENDING)
class GradingWheelTest {

    @get:Rule
    val compose = createEmptyComposeRule()
    private var controller: ActivityController<ComponentActivity>? = null

    private var tone by mutableStateOf(GradingTone.Neutral)
    private var changes = 0
    private var finishes = 0

    @After
    fun close() {
        controller?.get()?.findViewById<android.view.ViewGroup>(android.R.id.content)?.removeAllViews()
        controller?.pause()?.stop()?.destroy()
    }

    private fun show() {
        val c = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        controller = c
        c.get().setContent {
            NuvoraTheme(0) {
                GradingWheel(GradingRange.SHADOWS, tone, 160.dp, selected = false,
                    onChange = { h, s -> tone = tone.copy(hue = h, saturation = s); changes++ },
                    onFinished = { finishes++ })
            }
        }
        compose.waitForIdle()
    }

    private val node get() = compose.onNodeWithContentDescription("Rueda de color de Sombras")

    /** Punto de la rueda en grados y fracción del radio (la rueda deja 4 dp de anillo). */
    private fun point(width: Float, density: Float, degrees: Double, fraction: Float): Offset {
        val r = width / 2f - 4f * density
        val a = Math.toRadians(degrees)
        return Offset(width / 2f + (r * fraction * Math.cos(a)).toFloat(), width / 2f - (r * fraction * Math.sin(a)).toFloat())
    }

    /** El panel completo dentro de una columna desplazable, como en el editor (sin el editor). */
    private var grading by mutableStateOf(ColorGrading.Default)
    private var wide by mutableStateOf(false)
    private val scroll = androidx.compose.foundation.ScrollState(0)

    private fun showPanel() {
        val c = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        controller = c
        c.get().setContent {
            NuvoraTheme(0) {
                androidx.compose.foundation.layout.Column(
                    androidx.compose.ui.Modifier.width(if (wide) 420.dp else 393.dp).height(if (wide) 760.dp else 320.dp)
                        .verticalScroll(scroll).padding(16.dp)
                ) {
                    GradingPanel(grading, onAdjust = { grading = it; changes++ }, onFinished = { finishes++ }, onCommit = { grading = it }, wide = wide)
                }
            }
        }
        compose.waitForIdle()
    }

    /**
     * Toque, arrastre y TalkBack sobre una misma rueda (una sola actividad: el orden y el estado
     * de pruebas anteriores no influyen).
     */
    @Test
    fun a_rueda_toqueArrastreYTalkBack() {
        show()
        // Toque: ángulo = tono, distancia = saturación, un final.
        node.performTouchInput { val p = point(width.toFloat(), density, 90.0, 0.5f); down(p); up() }
        compose.waitForIdle()
        assertEquals(90f, tone.hue, 1f)
        assertEquals(50f, tone.saturation, 1f)
        assertEquals(1, finishes)

        // Arrastre: muchos cambios, un solo final; fuera del círculo, saturación máxima.
        changes = 0
        node.performTouchInput {
            val w = width.toFloat()
            down(point(w, density, 200.0, 0.2f))
            for (i in 1..20) moveTo(point(w, density, 200.0 + i * 8.0, 0.2f + i * 0.06f))
            up()
        }
        compose.waitForIdle()
        assertEquals(2, finishes)
        assertEquals(true, changes > 10)
        assertEquals(0f, tone.hue, 1f)           // 200 + 160 = 360 ≡ 0
        assertEquals(100f, tone.saturation, 0f)

        // TalkBack: estado legible y acciones de ±5 que dan la vuelta en 0°/360°.
        compose.runOnIdle { tone = GradingTone(355f, 40f) }
        compose.waitForIdle()
        val config = node.fetchSemanticsNode().config
        assertEquals("Tono 355 grados, saturación 40", config[SemanticsProperties.StateDescription])
        val actions = config[SemanticsActions.CustomActions].associateBy { it.label }
        compose.runOnIdle { actions.getValue("Aumentar tono").action() }
        assertEquals(0f, tone.hue, 0f)
        compose.runOnIdle { actions.getValue("Disminuir saturación").action() }
        assertEquals(35f, tone.saturation, 0f)
        compose.runOnIdle { actions.getValue("Aumentar saturación").action() }
        compose.runOnIdle { actions.getValue("Disminuir tono").action() }
        assertEquals(40f, tone.saturation, 0f)
        assertEquals(355f, tone.hue, 0f)
        assertEquals(6, finishes)                // cada acción es un paso de deshacer
    }

    /** El panel dentro de una columna desplazable: teléfono (gesto sin desplazar) y tablet (tres ruedas). */
    @Test
    fun b_panel_gestoSinDesplazarYTablet() {
        showPanel()
        compose.runOnIdle { kotlinx.coroutines.runBlocking { scroll.scrollTo(40) } }
        compose.waitForIdle()
        val before = scroll.value
        assertEquals(true, before > 0)
        // Arrastre vertical largo sobre la rueda: cambia el tinte de las sombras, no el desplazamiento.
        node.performTouchInput {
            val w = width.toFloat()
            val start = point(w, density, 270.0, 0.1f)
            down(start)
            for (i in 1..12) moveTo(start.copy(y = start.y - i * 12f * density))
            up()
        }
        compose.waitForIdle()
        assertEquals(before, scroll.value)
        assertEquals(1, finishes)
        assertEquals(true, grading.shadows.saturation > 50f)
        assertEquals(GradingTone.Neutral, grading.highlights)

        // Tablet: tres ruedas; tocar una elige su rango y la modifica.
        compose.runOnIdle { wide = true; grading = ColorGrading.Default }
        compose.runOnIdle { kotlinx.coroutines.runBlocking { scroll.scrollTo(0) } }
        compose.waitForIdle()
        for (r in listOf("Sombras", "Tonos medios", "Altas luces")) compose.onNodeWithContentDescription("Rueda de color de $r").assertExists()
        compose.onNodeWithContentDescription("Rueda de color de Altas luces").performTouchInput {
            val p = point(width.toFloat(), density, 45.0, 0.4f); down(p); up()
        }
        compose.waitForIdle()
        assertEquals(45f, grading.highlights.hue, 1f)
        assertEquals(40f, grading.highlights.saturation, 1f)
        assertEquals(GradingTone.Neutral, grading.shadows)
        assertEquals(2, compose.onAllNodes(androidx.compose.ui.test.hasText("Altas luces")).fetchSemanticsNodes().size)
    }
}
