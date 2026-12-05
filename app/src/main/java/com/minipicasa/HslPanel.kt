// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
enum class ColorMode { GLOBAL, HSL }

/**
 * Selector segmentado (interfaz provisional, mismo estilo que el selector de canales de
 * Curvas): una opción por segmento.
 */
@Composable
fun SegmentedSelector(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.surfaceVariant).selectableGroup().padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        options.forEachIndexed { i, label ->
            val isSelected = i == selected
            Box(
                Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(9.dp))
                    .background(if (isSelected) colors.primary.copy(alpha = 0.18f) else Color.Transparent)
                    .selectable(selected = isSelected, role = Role.RadioButton) { onSelect(i) },
                contentAlignment = Alignment.Center
            ) {
                Text(label, color = if (isSelected) colors.primary else colors.onSurfaceVariant, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

/**
 * Mezcla HSL (interfaz provisional): ocho selectores circulares, tres sliders del color
 * elegido y restablecimiento por color y global.
 *
 * Los sliders son gestos continuos (un paso de deshacer al soltar); restablecer es un cambio
 * puntual.
 */
@Composable
fun HslPanel(
    mix: HslMix,
    onAdjust: (HslMix) -> Unit,
    onFinished: () -> Unit,
    onCommit: (HslMix) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var selectedIndex by rememberSaveable { mutableStateOf(0) }
    val selected = HslColor.values()[selectedIndex]
    val adj = mix[selected]
    val modifiedLabel = stringResource(R.string.hsl_modified)

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth().selectableGroup().padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            for (c in HslColor.values()) {
                val isSelected = c == selected
                val modified = !mix[c].isNeutral
                val name = stringResource(c.label())
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(
                        Modifier.size(36.dp).clip(CircleShape)
                            .selectable(selected = isSelected, role = Role.RadioButton) { selectedIndex = c.ordinal }
                            .semantics { contentDescription = if (modified) "$name, $modifiedLabel" else name }
                            .border(2.dp, if (isSelected) colors.primary else Color.Transparent, CircleShape)
                            .padding(4.dp).clip(CircleShape).background(c.swatch())
                    )
                    // Punto bajo los colores modificados.
                    Box(Modifier.size(4.dp).clip(CircleShape).background(if (modified) colors.primary else Color.Transparent))
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(selected.label()), color = colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            HelpButton(HelpRegistry.Ids.HSL)
        }
        SliderRow(stringResource(R.string.hsl_hue), adj.hue, -100f..100f, onFinished = onFinished, helpId = HelpRegistry.Ids.HSL_HUE) {
            onAdjust(mix.with(selected, adj.copy(hue = it)))
        }
        SliderRow(stringResource(R.string.hsl_saturation), adj.saturation, -100f..100f, onFinished = onFinished, helpId = HelpRegistry.Ids.HSL_SATURATION) {
            onAdjust(mix.with(selected, adj.copy(saturation = it)))
        }
        SliderRow(stringResource(R.string.hsl_luminance), adj.luminance, -100f..100f, onFinished = onFinished, helpId = HelpRegistry.Ids.HSL_LUMINANCE) {
            onAdjust(mix.with(selected, adj.copy(luminance = it)))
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
