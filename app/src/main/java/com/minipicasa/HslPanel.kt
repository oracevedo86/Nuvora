// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Modo de la pestaña Color. */
enum class ColorMode { GLOBAL, HSL, GRADING }

/**
 * Selector segmentado (interfaz provisional, mismo estilo que el selector de canales de
 * Curvas): una opción por segmento. Alpha 6: cada segmento tiene un área táctil de 48 dp de
 * alto; el aspecto (banda de 42 dp con la opción elegida resaltada) no cambia.
 */
@Composable
fun SegmentedSelector(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val band = colors.surfaceVariant
    Row(
        modifier.fillMaxWidth().height(48.dp)
            .drawBehind {
                val inset = 3.dp.toPx()
                drawRoundRect(band, topLeft = Offset(0f, inset), size = Size(size.width, size.height - 2 * inset), cornerRadius = CornerRadius(12.dp.toPx()))
            }
            .selectableGroup().padding(horizontal = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        options.forEachIndexed { i, label ->
            val isSelected = i == selected
            Box(
                Modifier.weight(1f).fillMaxHeight().selectable(selected = isSelected, role = Role.RadioButton) { onSelect(i) },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(9.dp))
                        .background(if (isSelected) colors.primary.copy(alpha = 0.18f) else Color.Transparent),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, color = if (isSelected) colors.primary else colors.onSurfaceVariant, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Color de muestra de cada rango (sólo para el selector; no interviene en el cálculo). */
private fun HslColor.swatch(): Color = when (this) {
    HslColor.RED -> Color(0xFFE53935)
    HslColor.ORANGE -> Color(0xFFFB8C00)
    HslColor.YELLOW -> Color(0xFFFDD835)
    HslColor.GREEN -> Color(0xFF43A047)
    HslColor.AQUA -> Color(0xFF00ACC1)
    HslColor.BLUE -> Color(0xFF1E88E5)
    HslColor.PURPLE -> Color(0xFF8E24AA)
    HslColor.MAGENTA -> Color(0xFFD81B60)
}

private fun HslColor.label(): Int = when (this) {
    HslColor.RED -> R.string.hsl_red
    HslColor.ORANGE -> R.string.hsl_orange
    HslColor.YELLOW -> R.string.hsl_yellow
    HslColor.GREEN -> R.string.hsl_green
    HslColor.AQUA -> R.string.hsl_aqua
    HslColor.BLUE -> R.string.hsl_blue
    HslColor.PURPLE -> R.string.hsl_purple
    HslColor.MAGENTA -> R.string.hsl_magenta
}

/** Alto mínimo de un área táctil (pautas de accesibilidad de Android). */
private val TouchTarget = 48.dp

/** Recorrido horizontal mínimo de un slider en una sola línea; si no cabe, se apila. */
private val MinInlineSliderWidth = 200.dp

/**
 * Mezcla HSL (interfaz provisional): ocho selectores circulares, tres sliders del color
 * elegido y restablecimiento por color y global.
 *
 * Los sliders son gestos continuos (un paso de deshacer al soltar); restablecer es un cambio
 * puntual.
 *
 * @param compact teléfono (no tablet): si el ancho y el tamaño de letra lo permiten, cada
 *   slider va en una sola línea (etiqueta, slider, valor) para que tono, saturación y
 *   luminosidad se vean a la vez; si no, se apilan como en tablet.
 * @param edgeBleed relleno lateral del panel: la fila de colores lo aprovecha para que cada
 *   área táctil llegue a 48 dp de ancho.
 */
@Composable
fun HslPanel(
    mix: HslMix,
    onAdjust: (HslMix) -> Unit,
    onFinished: () -> Unit,
    onCommit: (HslMix) -> Unit,
    compact: Boolean = false,
    edgeBleed: Dp = 0.dp
) {
    val colors = MaterialTheme.colorScheme
    var selectedIndex by rememberSaveable { mutableStateOf(0) }
    val selected = HslColor.values()[selectedIndex]
    val adj = mix[selected]

    val hueLabel = stringResource(R.string.hsl_hue)
    val saturationLabel = stringResource(R.string.hsl_saturation)
    val luminanceLabel = stringResource(R.string.hsl_luminance)
    val onHue: (Float) -> Unit = { onAdjust(mix.with(selected, adj.copy(hue = it))) }
    val onSaturation: (Float) -> Unit = { onAdjust(mix.with(selected, adj.copy(saturation = it))) }
    val onLuminance: (Float) -> Unit = { onAdjust(mix.with(selected, adj.copy(luminance = it))) }

    // Nombre del color elegido con su ayuda. En la versión compacta la ayuda reúne también la de
    // los tres sliders, que no llevan botón propio.
    val nameRow: @Composable (Boolean) -> Unit = { withSliderHelp ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(selected.label()), color = colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            if (withSliderHelp) {
                HelpButton(HelpRegistry.Ids.HSL, HelpRegistry.Ids.HSL_HUE, HelpRegistry.Ids.HSL_SATURATION, HelpRegistry.Ids.HSL_LUMINANCE)
            } else {
                HelpButton(HelpRegistry.Ids.HSL)
            }
        }
    }
    val stackedSliders: @Composable () -> Unit = {
        SliderRow(hueLabel, adj.hue, -100f..100f, onFinished = onFinished, helpId = HelpRegistry.Ids.HSL_HUE, onChange = onHue)
        SliderRow(saturationLabel, adj.saturation, -100f..100f, onFinished = onFinished, helpId = HelpRegistry.Ids.HSL_SATURATION, onChange = onSaturation)
        SliderRow(luminanceLabel, adj.luminance, -100f..100f, onFinished = onFinished, helpId = HelpRegistry.Ids.HSL_LUMINANCE, onChange = onLuminance)
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 6.dp)) {
        HslColorSelector(mix, selected, edgeBleed) { selectedIndex = it.ordinal }
        if (!compact) {
            nameRow(false)
            stackedSliders()
        } else {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                // Ancho real de las etiquetas (idioma y tamaño de letra del sistema).
                val measurer = rememberTextMeasurer()
                val labelStyle = TextStyle(fontSize = 13.sp)
                val density = LocalDensity.current
                val labelWidth = with(density) {
                    listOf(hueLabel, saturationLabel, luminanceLabel).maxOf { measurer.measure(it, labelStyle).size.width }.toDp()
                } + 8.dp
                val valueWidth = with(density) { measurer.measure("−100", TextStyle(fontSize = 12.sp)).size.width.toDp() } + 8.dp
                val inline = maxWidth - labelWidth - valueWidth >= MinInlineSliderWidth
                Column(verticalArrangement = Arrangement.spacedBy(if (inline) 0.dp else 6.dp)) {
                    if (inline) {
                        InlineSlider(hueLabel, adj.hue, labelWidth, valueWidth, onFinished, onHue)
                        InlineSlider(saturationLabel, adj.saturation, labelWidth, valueWidth, onFinished, onSaturation)
                        InlineSlider(luminanceLabel, adj.luminance, labelWidth, valueWidth, onFinished, onLuminance)
                        nameRow(true)
                    } else {
                        // Pantalla estrecha o letra grande: se prioriza el recorrido del slider.
                        nameRow(false)
                        stackedSliders()
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { onCommit(mix.with(selected, HslAdjust.Neutral)) }, enabled = !adj.isNeutral, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.hsl_reset_color), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TextButton(onClick = { onCommit(HslMix.Identity) }, enabled = !mix.isIdentity, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.hsl_reset_all), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Slider en una sola línea de 48 dp: etiqueta, slider y valor (doble toque: a 0). */
@Composable
private fun InlineSlider(
    label: String,
    value: Float,
    labelWidth: Dp,
    valueWidth: Dp,
    onFinished: () -> Unit,
    onChange: (Float) -> Unit
) {
    Row(Modifier.fillMaxWidth().heightIn(min = TouchTarget), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp, maxLines = 1, modifier = Modifier.width(labelWidth))
        EditorSlider(value, -100f..100f, onFinished, onChange, Modifier.weight(1f).semantics { contentDescription = label })
        Box(Modifier.width(valueWidth), contentAlignment = Alignment.CenterEnd) {
            SliderValue(value, -100f..100f, onFinished, onChange)
        }
    }
}

/**
 * Los ocho colores. Cada uno tiene un área táctil de al menos 48 × 48 dp, sin huecos ni
 * solapamientos (las celdas se reparten el ancho); el círculo se sigue viendo de 36 dp. Si en
 * una fila no caben ocho celdas de 48 dp (contando el relleno del panel), van en dos filas de cuatro.
 */
@Composable
private fun HslColorSelector(mix: HslMix, selected: HslColor, edgeBleed: Dp, onSelect: (HslColor) -> Unit) {
    val all = HslColor.values()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if ((maxWidth + edgeBleed * 2) / all.size >= TouchTarget) {
            Row(Modifier.bleed(edgeBleed).selectableGroup()) {
                for (c in all) ColorCell(c, c == selected, !mix[c].isNeutral, Modifier.weight(1f)) { onSelect(c) }
            }
        } else {
            Column(Modifier.fillMaxWidth().selectableGroup()) {
                for (rowColors in all.toList().chunked(4)) Row(Modifier.fillMaxWidth()) {
                    for (c in rowColors) ColorCell(c, c == selected, !mix[c].isNeutral, Modifier.weight(1f)) { onSelect(c) }
                }
            }
        }
    }
}

@Composable
private fun ColorCell(color: HslColor, isSelected: Boolean, modified: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val name = stringResource(color.label())
    val modifiedLabel = stringResource(R.string.hsl_modified)
    Box(
        modifier.height(TouchTarget)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = if (modified) "$name, $modifiedLabel" else name },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Box(
                Modifier.size(36.dp)
                    .border(2.dp, if (isSelected) colors.primary else Color.Transparent, CircleShape)
                    .padding(4.dp).clip(CircleShape).background(color.swatch())
            )
            // Punto bajo los colores modificados.
            Box(Modifier.size(4.dp).clip(CircleShape).background(if (modified) colors.primary else Color.Transparent))
        }
    }
}

/** Ocupa también [h] a cada lado (el relleno del contenedor), sin cambiar el tamaño que declara. */
private fun Modifier.bleed(h: Dp): Modifier = layout { measurable, constraints ->
    val extra = h.roundToPx() * 2
    if (extra == 0 || !constraints.hasBoundedWidth) {
        val p = measurable.measure(constraints)
        return@layout layout(p.width, p.height) { p.place(0, 0) }
    }
    val width = constraints.maxWidth + extra
    val p = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, p.height) { p.place(-extra / 2, 0) }
}
