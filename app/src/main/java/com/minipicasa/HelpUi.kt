// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Ayuda contextual (interfaz provisional): botón de información, ficha de un tema e índice.
// Usa los colores del tema activo, así que funciona igual con Graphite y Adaptive.

/**
 * Botón de información. Con un tema abre su ficha; con varios, una lista para elegir.
 */
@Composable
fun HelpButton(vararg topicIds: String, modifier: Modifier = Modifier, tint: Color = Color.Unspecified) {
    var open by remember { mutableStateOf(false) }
    val topics = topicIds.mapNotNull { HelpRegistry.get(it) }
    if (topics.isEmpty()) return
    IconButton(onClick = { open = true }, modifier = modifier.size(36.dp)) {
        Icon(
            Icons.Rounded.HelpOutline,
            contentDescription = stringResource(R.string.help_button, stringResource(topics.first().title)),
            tint = if (tint == Color.Unspecified) MaterialTheme.colorScheme.onSurfaceVariant else tint,
            modifier = Modifier.size(18.dp)
        )
    }
    if (open) {
        if (topics.size == 1) HelpDialog(topics.first()) { open = false }
        else HelpIndexDialog(topics) { open = false }
    }
}

/** Ficha de un tema: nombre, explicación sencilla, consejo práctico y ejemplo opcional. */
@Composable
fun HelpDialog(topic: HelpTopic, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(topic.title)) },
        text = {
            Column(
                Modifier.widthIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(stringResource(topic.explanation), color = colors.onSurface)
                topic.example?.let {
                    Image(
                        painterResource(it), contentDescription = null,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp).clip(RoundedCornerShape(12.dp))
                    )
                }
                Text(stringResource(R.string.help_tip_label), color = colors.primary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(stringResource(topic.tip), color = colors.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } }
    )
}

/** Índice de temas; al elegir uno se muestra su ficha. */
@Composable
fun HelpIndexDialog(topics: List<HelpTopic> = HelpRegistry.topics, onDismiss: () -> Unit) {
    var selected by remember { mutableStateOf<HelpTopic?>(null) }
    selected?.let { topic ->
        HelpDialog(topic) { selected = null }
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.help_index_title)) },
        text = {
            Column(Modifier.widthIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                topics.forEachIndexed { i, topic ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    Text(
                        stringResource(topic.title),
                        modifier = Modifier.fillMaxWidth().clickable { selected = topic }.padding(vertical = 12.dp),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } }
    )
}
