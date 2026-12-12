// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SliderDefaults
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Redo
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.material3.ExperimentalMaterial3Api
import kotlin.math.roundToInt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Controles reutilizables del editor.

@Composable
fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onFinished: (() -> Unit)? = null,
    helpId: String? = null,
    neutral: Float? = null,
    format: ((Float) -> String)? = null,
    trackBrush: Brush? = null,
    onChange: (Float) -> Unit
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                if (helpId != null) HelpButton(helpId)
            }
            SliderValue(value, range, onFinished, onChange, neutral = neutral, format = format)
        }
        EditorSlider(value, range, onFinished, onChange, Modifier.fillMaxWidth(), trackBrush = trackBrush)
    }
}

/** Valor del slider; doble toque lo vuelve al neutro. */
@Composable
fun SliderValue(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onFinished: (() -> Unit)?,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    neutral: Float? = null,
    format: ((Float) -> String)? = null
) {
    val neutralValue = neutral ?: if (range.start <= 0f && range.endInclusive >= 0f) 0f else range.endInclusive
    val latestChange by rememberUpdatedState(onChange)
    val latestFinished by rememberUpdatedState(onFinished)
    val displayValue = if (format != null) format(value) else if (range.start % 1f == 0f && range.endInclusive % 1f == 0f) {
        value.roundToInt().toString()
    } else {
        String.format(java.util.Locale.getDefault(), "%.2f", value)
    }
    Text(displayValue, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp,
        modifier = modifier.pointerInput(neutralValue) {
            detectTapGestures(onDoubleTap = {
                latestChange(neutralValue)
                latestFinished?.invoke()
            })
        })
}

/** Slider del editor: imán en el neutro (con vibración), pulgar y pista propios. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorSlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onFinished: (() -> Unit)?,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    trackBrush: Brush? = null
) {
    val haptic = LocalHapticFeedback.current
    var lastValue by remember(value) { mutableStateOf(value) }
    val accent = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    Slider(
        value = value.coerceIn(range.start, range.endInclusive),
        onValueChange = { next ->
            val adjusted = if (range.start < 0f && range.endInclusive > 0f && kotlin.math.abs(next) <= 1f) 0f else next
            if (range.start < 0f && range.endInclusive > 0f && adjusted == 0f && lastValue != 0f) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            lastValue = adjusted
            onChange(adjusted)
        },
        onValueChangeFinished = onFinished,
        valueRange = range,
        modifier = modifier,
        thumb = {
            Box(Modifier.size(16.dp).background(accent, androidx.compose.foundation.shape.CircleShape))
        },
        track = { state ->
            Canvas(Modifier.fillMaxWidth().height(12.dp)) {
                val fraction = ((state.value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
                val neutral = if (range.start < 0f && range.endInclusive > 0f) (-range.start / (range.endInclusive - range.start)) else 0f
                val y = size.height / 2f
                if (trackBrush != null) {
                    // Pista de color (p. ej. el tono): sin tramo activo, el pulgar indica el valor.
                    drawLine(trackBrush, Offset(0f, y), Offset(size.width, y), 6.dp.toPx(), StrokeCap.Round)
                    return@Canvas
                }
                drawLine(trackColor, Offset(0f, y), Offset(size.width, y), 3.dp.toPx(), StrokeCap.Round)
                drawLine(accent, Offset(size.width * neutral, y), Offset(size.width * fraction, y), 3.dp.toPx(), StrokeCap.Round)
                if (neutral > 0f) drawCircle(accent.copy(alpha = 0.65f), 2.dp.toPx(), Offset(size.width * neutral, y))
            }
        }
    )
}
