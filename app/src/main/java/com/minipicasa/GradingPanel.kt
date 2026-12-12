// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Nombre completo (accesibilidad, tablet) y corto (selector del teléfono) de cada rango. */
private val GradingRange.fullName: Int get() = when (this) {
    GradingRange.SHADOWS -> R.string.grading_shadows
    GradingRange.MIDTONES -> R.string.grading_midtones
    GradingRange.HIGHLIGHTS -> R.string.grading_highlights
}
private val GradingRange.shortName: Int get() = when (this) {
    GradingRange.SHADOWS -> R.string.grading_shadows_short
    GradingRange.MIDTONES -> R.string.grading_midtones_short
    GradingRange.HIGHLIGHTS -> R.string.grading_highlights_short
}

/** Color con que se muestra el tinte de un rango (punto del selector y pulgar de la rueda). */
fun GradingTone.displayColor(): Color =
    if (saturation <= 0f) Color.Transparent
    else Color.hsv(((hue % 360f) + 360f) % 360f, (0.25f + 0.75f * saturation / 100f).coerceIn(0f, 1f), 0.95f)

/** Pista del slider de tono: el círculo cromático desplegado (0° a 360°). */
private val HueTrack = Brush.horizontalGradient((0..12).map { Color.hsv((it * 30f) % 360f, 0.85f, 0.95f) })

/**
 * Gradación de color: rueda (tono y saturación) por rango, sliders exactos, luminosidad,
 * Mezcla y Balance, y restablecimiento por rango y global.
 *
 * Teléfono (o panel estrecho): una rueda a la vez, elegida con el selector Sombras / Medios /
 * Luces, con los sliders de tono y saturación al lado. Tablet: tres ruedas en triángulo
 * (medios arriba) si cada una tiene al menos 128 dp; tocar una la elige.
 *
 * Arrastres de rueda y sliders son gestos continuos: un paso de deshacer al soltar.
 */
@Composable
fun GradingPanel(
    grading: ColorGrading,
    onAdjust: (ColorGrading) -> Unit,
    onFinished: () -> Unit,
    onCommit: (ColorGrading) -> Unit,
    wide: Boolean = false
) {
    var selectedIndex by rememberSaveable { mutableStateOf(0) }
    val selected = GradingRange.values()[selectedIndex]
    val tone = grading[selected]
    val setTone: (GradingTone) -> Unit = { onAdjust(grading.with(selected, it)) }

    val hueLabel = stringResource(R.string.grading_hue)
    val satLabel = stringResource(R.string.grading_saturation)
    val hueSlider: @Composable () -> Unit = {
        SliderRow(hueLabel, tone.hue, 0f..360f, onFinished = onFinished, helpId = HelpRegistry.Ids.GRADING_HUE,
            format = { "${it.roundToInt()}°" }, trackBrush = HueTrack) { setTone(tone.copy(hue = it.roundToInt().toFloat())) }
    }
    val satSlider: @Composable () -> Unit = {
        SliderRow(satLabel, tone.saturation, 0f..100f, onFinished = onFinished, helpId = HelpRegistry.Ids.GRADING_SATURATION) {
            setTone(tone.copy(saturation = it.roundToInt().toFloat()))
        }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val inner = maxWidth
            val bottomWheel = minOf(150.dp, (inner - 16.dp) / 2)
            if (wide && bottomWheel >= 128.dp) {
                // Tablet: tres ruedas en triángulo, medios arriba.
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    val wheelFor: @Composable (GradingRange, Dp) -> Unit = { range, size ->
                        LabeledWheel(range, grading[range], size, range == selected,
                            onSelect = { selectedIndex = range.ordinal },
                            onChange = { h, s -> onAdjust(grading.with(range, grading[range].copy(hue = h, saturation = s))) },
                            onFinished = onFinished)
                    }
                    wheelFor(GradingRange.MIDTONES, minOf(168.dp, inner * 0.45f))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        wheelFor(GradingRange.SHADOWS, bottomWheel)
                        wheelFor(GradingRange.HIGHLIGHTS, bottomWheel)
                    }
                    // Sliders exactos del rango elegido.
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(selected.fullName), color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            HelpButton(HelpRegistry.Ids.GRADING, HelpRegistry.Ids.GRADING_SHADOWS, HelpRegistry.Ids.GRADING_MIDTONES, HelpRegistry.Ids.GRADING_HIGHLIGHTS)
                        }
                        hueSlider(); satSlider()
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    RangeSelector(grading, selected) { selectedIndex = it.ordinal }
                    // Rueda de 120 a 150 dp: en un teléfono de 393 dp cabe entera sin desplazar.
                    val wheel = (inner * 0.38f).coerceIn(120.dp, 150.dp)
                    if (inner - wheel - 12.dp >= 150.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            GradingWheel(selected, tone, wheel, selected = false,
                                onChange = { h, s -> setTone(tone.copy(hue = h, saturation = s)) }, onFinished = onFinished)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                hueSlider(); satSlider()
                            }
                        }
                    } else {
                        // Muy estrecho o letra muy grande: rueda centrada y sliders a lo ancho.
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            GradingWheel(selected, tone, wheel, selected = false,
                                onChange = { h, s -> setTone(tone.copy(hue = h, saturation = s)) }, onFinished = onFinished)
                        }
                        hueSlider(); satSlider()
                    }
                }
            }
        }
        SliderRow(stringResource(R.string.grading_luminance), tone.luminance, -100f..100f, onFinished = onFinished, helpId = HelpRegistry.Ids.GRADING_LUMINANCE) {
            setTone(tone.copy(luminance = it.roundToInt().toFloat()))
        }
        HorizontalDivider(Modifier.padding(vertical = 2.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
        SliderRow(stringResource(R.string.grading_blend), grading.blend, 0f..100f, onFinished = onFinished, helpId = HelpRegistry.Ids.GRADING_BLEND,
            neutral = ColorGrading.DEFAULT_BLEND) { onAdjust(grading.copy(blend = it.roundToInt().toFloat())) }
        SliderRow(stringResource(R.string.grading_balance), grading.balance, -100f..100f, onFinished = onFinished, helpId = HelpRegistry.Ids.GRADING_BALANCE) {
            onAdjust(grading.copy(balance = it.roundToInt().toFloat()))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { onCommit(grading.with(selected, GradingTone.Neutral)) }, enabled = tone != GradingTone.Neutral, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Text(stringResource(R.string.grading_reset_range), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TextButton(onClick = { onCommit(ColorGrading.Default) }, enabled = !grading.isDefault, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Text(stringResource(R.string.grading_reset_all), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Selector Sombras / Medios / Luces del teléfono: 48 dp de alto, punto del tinte y de modificado. */
@Composable
private fun RangeSelector(grading: ColorGrading, selected: GradingRange, onSelect: (GradingRange) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val modifiedLabel = stringResource(R.string.hsl_modified)
    val groupLabel = stringResource(R.string.grading_range_selector)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).selectableGroup().semantics { contentDescription = groupLabel }) {
            for (range in GradingRange.values()) {
                val t = grading[range]
                val isSelected = range == selected
                val name = stringResource(range.fullName)
                Column(
                    Modifier.weight(1f).height(48.dp)
                        .selectable(selected = isSelected, role = Role.RadioButton) { onSelect(range) }
                        .semantics { contentDescription = if (t.isNeutral) name else "$name, $modifiedLabel" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(12.dp).clip(CircleShape).background(if (t.saturation > 0f) t.displayColor() else colors.outline.copy(alpha = 0.35f)))
                        Text(stringResource(range.shortName), color = if (isSelected) colors.onSurface else colors.onSurfaceVariant,
                            fontSize = 13.sp, fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Box(Modifier.size(5.dp).clip(CircleShape).background(if (!t.isNeutral) colors.primary else Color.Transparent))
                    }
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.fillMaxWidth(0.8f).height(2.dp).background(if (isSelected) colors.primary else Color.Transparent))
                }
            }
        }
        HelpButton(HelpRegistry.Ids.GRADING, HelpRegistry.Ids.GRADING_SHADOWS, HelpRegistry.Ids.GRADING_MIDTONES, HelpRegistry.Ids.GRADING_HIGHLIGHTS)
    }
}

/** Rueda de la tablet con su nombre debajo (área de 48 dp que también la elige). */
@Composable
private fun LabeledWheel(
    range: GradingRange,
    tone: GradingTone,
    size: Dp,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onChange: (Float, Float) -> Unit,
    onFinished: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        GradingWheel(range, tone, size, selected = isSelected, onStart = onSelect, onChange = onChange, onFinished = onFinished)
        Row(
            Modifier.heightIn(min = 48.dp).clickable(role = Role.RadioButton, onClick = onSelect).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(stringResource(range.fullName), color = if (isSelected) colors.primary else colors.onSurfaceVariant,
                fontSize = 13.sp, fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
            Box(Modifier.size(5.dp).clip(CircleShape).background(if (!tone.isNeutral) colors.primary else Color.Transparent))
        }
    }
}

/**
 * Rueda cromática: el ángulo es el tono (0° a la derecha, en sentido antihorario: rojo,
 * amarillo, verde, cian, azul, magenta) y la distancia al centro, la saturación (0..100).
 * Tocar o arrastrar fija el valor bajo el dedo; el gesto no desplaza el panel. Con TalkBack
 * ofrece acciones para subir y bajar tono (5°) y saturación (5).
 */
@Composable
fun GradingWheel(
    range: GradingRange,
    tone: GradingTone,
    size: Dp,
    selected: Boolean,
    onChange: (Float, Float) -> Unit,
    onFinished: () -> Unit,
    onStart: (() -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val change by rememberUpdatedState(onChange)
    val finish by rememberUpdatedState(onFinished)
    val start by rememberUpdatedState(onStart)
    val current by rememberUpdatedState(tone)
    val ring = 4.dp
    val name = stringResource(range.fullName)
    val description = stringResource(R.string.grading_wheel, name)
    val state = stringResource(R.string.grading_wheel_state, tone.hue.roundToInt(), tone.saturation.roundToInt())
    val hueUp = stringResource(R.string.grading_hue_up)
    val hueDown = stringResource(R.string.grading_hue_down)
    val satUp = stringResource(R.string.grading_saturation_up)
    val satDown = stringResource(R.string.grading_saturation_down)
    val sweep = remember { (0..12).map { Color.hsv(((360 - it * 30) % 360).toFloat(), 1f, 0.92f) } }
    val primary = colors.primary
    val outline = colors.outline

    fun step(dh: Float, ds: Float): Boolean {
        val t = current
        change((((t.hue + dh) % 360f) + 360f) % 360f, (t.saturation + ds).coerceIn(0f, 100f))
        finish()
        return true
    }

    Canvas(
        Modifier.size(size + ring * 2)
            .semantics {
                contentDescription = description
                stateDescription = state
                customActions = listOf(
                    CustomAccessibilityAction(hueUp) { step(5f, 0f) },
                    CustomAccessibilityAction(hueDown) { step(-5f, 0f) },
                    CustomAccessibilityAction(satUp) { step(0f, 5f) },
                    CustomAccessibilityAction(satDown) { step(0f, -5f) }
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    start?.invoke()
                    val radius = this.size.width / 2f - ring.toPx()
                    fun apply(p: Offset) {
                        val dx = p.x - this.size.width / 2f
                        val dy = this.size.height / 2f - p.y
                        val hue = ((Math.toDegrees(atan2(dy, dx).toDouble()).toFloat() + 360f) % 360f).roundToInt() % 360
                        val sat = (min(1f, hypot(dx, dy) / radius) * 100f).roundToInt()
                        change(hue.toFloat(), sat.toFloat())
                    }
                    apply(down.position)
                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent()
                        val c = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) { c.consume(); break }
                        apply(c.position)
                        c.consume()
                    }
                    finish()
                }
            }
    ) {
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val radius = this.size.width / 2f - ring.toPx()
        if (selected) drawCircle(primary, radius + 4.dp.toPx(), center, style = Stroke(2.5.dp.toPx()))
        drawCircle(Brush.sweepGradient(sweep, center), radius, center)
        drawCircle(Brush.radialGradient(listOf(Color.White, Color.White.copy(alpha = 0f)), center, radius), radius, center)
        drawCircle(outline.copy(alpha = 0.4f), radius, center, style = Stroke(1.dp.toPx()))
        // Pulgar: tono y saturación actuales.
        val t = current
        val a = Math.toRadians(t.hue.toDouble())
        val r = radius * t.saturation / 100f
        val knob = Offset(center.x + r * cos(a).toFloat(), center.y - r * sin(a).toFloat())
        val knobRadius = 11.dp.toPx()
        drawCircle(if (t.saturation > 0f) t.displayColor() else Color(0x88888888), knobRadius, knob)
        drawCircle(Color.Black.copy(alpha = 0.55f), knobRadius + 1.5.dp.toPx(), knob, style = Stroke(1.5.dp.toPx()))
        drawCircle(Color.White, knobRadius, knob, style = Stroke(2.5.dp.toPx()))
    }
}
