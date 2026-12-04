// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Editor de curvas RGB (interfaz provisional).
 *
 * - Toca para añadir un punto sobre la curva, arrastra para moverlo (si arrastras fuera de
 *   un punto se crea uno nuevo), toca dos veces un punto para quitarlo.
 * - Arrastrar es un gesto continuo (un paso de deshacer al soltar); añadir, quitar y
 *   restablecer son cambios puntuales.
 */
@Composable
fun CurvesPanel(
    curves: Curves,
    histogram: Array<IntArray>?,
    onAdjust: (Curves) -> Unit,
    onFinished: () -> Unit,
    onCommit: (Curves) -> Unit,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit = {}
) {
    val colors = MaterialTheme.colorScheme
    var channel by remember { mutableStateOf(CurveChannel.MASTER) }
    val curve = curves.get(channel)
    val channelColor = when (channel) {
        CurveChannel.MASTER -> colors.primary
        CurveChannel.RED -> Color(0xFFFF6B6B)
        CurveChannel.GREEN -> Color(0xFF63D68A)
        CurveChannel.BLUE -> Color(0xFF6C9BFF)
    }
    val labels = mapOf(
        CurveChannel.MASTER to stringResource(R.string.curves_master),
        CurveChannel.RED to stringResource(R.string.curves_red),
        CurveChannel.GREEN to stringResource(R.string.curves_green),
        CurveChannel.BLUE to stringResource(R.string.curves_blue)
    )

    val chip: @Composable (CurveChannel, Modifier, androidx.compose.ui.unit.Dp) -> Unit = { c, m, chipHeight ->
        val selected = c == channel
        Box(
            m.height(chipHeight).clip(RoundedCornerShape(9.dp))
                .background(if (selected) colors.primary.copy(alpha = 0.18f) else Color.Transparent)
                .selectable(selected = selected, role = Role.RadioButton) { channel = c },
            contentAlignment = Alignment.Center
        ) {
            val modified = !curves.get(c).isIdentity
            Text(
                labels.getValue(c) + if (modified) " •" else "",
                color = if (selected) colors.primary else colors.onSurfaceVariant,
                fontSize = 12.sp, maxLines = 1
            )
        }
    }
    // Selector de canal: en una fila de cuatro o, junto al gráfico, en una cuadrícula de 2 × 2.
    val selector: @Composable (Int) -> Unit = { perRow ->
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.surfaceVariant).selectableGroup().padding(3.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            for (row in CurveChannel.values().toList().chunked(perRow)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (c in row) chip(c, Modifier.weight(1f), if (perRow < 4) 36.dp else 40.dp)
                }
            }
        }
    }
    val graph: @Composable (Modifier) -> Unit = { m ->
        CurveGraph(
            curves = curves, channel = channel, channelColor = channelColor, histogram = histogram,
            description = stringResource(R.string.curves_graph_description, labels.getValue(channel)),
            onAdjust = onAdjust, onFinished = onFinished, onCommit = onCommit, modifier = m
        )
    }
    val compactText = 13.sp
    val resetChannel: @Composable (Modifier, Boolean) -> Unit = { m, compact ->
        TextButton(onClick = { onCommit(curves.with(channel, ToneCurve.Identity)) }, enabled = !curve.isIdentity, modifier = m) {
            Text(stringResource(R.string.curves_reset_channel), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = if (compact) compactText else TextUnit.Unspecified)
        }
    }
    val resetAll: @Composable (Modifier, Boolean) -> Unit = { m, compact ->
        TextButton(onClick = { onCommit(Curves.Identity) }, enabled = !curves.isIdentity, modifier = m) {
            Text(stringResource(R.string.curves_reset_all), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = if (compact) compactText else TextUnit.Unspecified)
        }
    }

    // El panel nunca debería desplazarse (un arrastre vertical debe mover la curva, no el
    // panel), así que la distribución se elige según el espacio disponible:
    // - vertical: selector, gráfico, instrucciones y botones, si hay alto suficiente;
    // - lateral: gráfico a la izquierda y canales y botones a la derecha, cuando el alto es
    //   poco (teléfono en vertical con la foto arriba) pero sobra ancho;
    // - con desplazamiento, sólo si no cabe un gráfico utilizable de ninguna de las dos formas.
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val bounded = constraints.hasBoundedHeight
        val verticalSide = if (bounded) minOf(maxWidth, maxHeight - CURVES_VERTICAL_CHROME, CURVES_GRAPH_MAX_SIDE) else 0.dp
        val sideBySide = if (bounded) minOf(maxHeight, maxWidth - CURVES_SIDE_COLUMN, CURVES_GRAPH_MAX_SIDE) else 0.dp
        when {
            bounded && verticalSide >= CURVES_GRAPH_MIN_SIDE -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                header()
                selector(4)
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    graph(Modifier.size(minOf(maxWidth, maxHeight, CURVES_GRAPH_MAX_SIDE)))
                }
                Text(stringResource(R.string.curves_hint), color = colors.onSurfaceVariant, fontSize = 11.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    resetChannel(Modifier.weight(1f), false); resetAll(Modifier.weight(1f), false)
                }
            }
            bounded && sideBySide >= CURVES_GRAPH_SIDE_MIN -> Column(Modifier.fillMaxSize()) {
                header()
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    BoxWithConstraints(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        graph(Modifier.size(minOf(maxWidth, maxHeight, CURVES_GRAPH_MAX_SIDE)))
                    }
                    Column(Modifier.width(CURVES_SIDE_COLUMN - 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        selector(2)
                        // Junto al gráfico: a todo el ancho de la columna y con texto algo menor.
                        resetChannel(Modifier.fillMaxWidth(), true)
                        resetAll(Modifier.fillMaxWidth(), true)
                    }
                }
            }
            else -> {
                val side = minOf(maxWidth, CURVES_GRAPH_MAX_SIDE, CURVES_GRAPH_FALLBACK_SIDE)
                Column(
                    Modifier.fillMaxWidth().then(if (bounded) Modifier.verticalScroll(rememberScrollState()) else Modifier),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    header()
                    selector(4)
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { graph(Modifier.size(side)) }
                    Text(stringResource(R.string.curves_hint), color = colors.onSurfaceVariant, fontSize = 11.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        resetChannel(Modifier.weight(1f), false); resetAll(Modifier.weight(1f), false)
                    }
                }
            }
        }
    }
}

private val CURVES_GRAPH_MAX_SIDE = 360.dp
private val CURVES_GRAPH_FALLBACK_SIDE = 240.dp
/** Lado mínimo del gráfico en la distribución vertical. */
private val CURVES_GRAPH_MIN_SIDE = 200.dp
/** Lado mínimo del gráfico junto a la columna de controles (por debajo, se desplaza). */
private val CURVES_GRAPH_SIDE_MIN = 140.dp
/** Alto que ocupan selector, instrucciones y botones en la distribución vertical. */
private val CURVES_VERTICAL_CHROME = 170.dp
/** Ancho de la columna de canales y botones en la distribución lateral (incluye el espacio). */
private val CURVES_SIDE_COLUMN = 164.dp
/** Margen interior: los puntos de los extremos (0,0) y (1,1) se dibujan y se tocan completos. */
private val CURVES_GRAPH_INSET = 14.dp

@Composable
private fun CurveGraph(
    curves: Curves,
    channel: CurveChannel,
    channelColor: Color,
    histogram: Array<IntArray>?,
    description: String,
    onAdjust: (Curves) -> Unit,
    onFinished: () -> Unit,
    onCommit: (Curves) -> Unit,
    modifier: Modifier
) {
    val colors = MaterialTheme.colorScheme
    val latestCurves by rememberUpdatedState(curves)
    val curve = curves.get(channel)
    var dragIndex by remember(channel) { mutableStateOf<Int?>(null) }
    Canvas(
        modifier
            .clip(RoundedCornerShape(12.dp)).background(colors.surfaceVariant)
            .semantics { contentDescription = description }
            .pointerInput(channel) {
                val inset = CURVES_GRAPH_INSET.toPx()
                fun norm(o: Offset) = curveCoordinates(o, size.width.toFloat(), size.height.toFloat(), inset)
                detectTapGestures(
                    onTap = { pos ->
                        val (x, y) = norm(pos)
                        val c = latestCurves.get(channel)
                        if (CurveEditing.nearest(c, x, y, 0.06f) == null) {
                            CurveEditing.add(c, x)?.let { (added, _) -> onCommit(latestCurves.with(channel, added)) }
                        }
                    },
                    onDoubleTap = { pos ->
                        val (x, y) = norm(pos)
                        val c = latestCurves.get(channel)
                        CurveEditing.nearest(c, x, y, 0.06f)?.let { i ->
                            onCommit(latestCurves.with(channel, CurveEditing.remove(c, i)))
                        }
                    }
                )
            }
            .pointerInput(channel) {
                val inset = CURVES_GRAPH_INSET.toPx()
                fun norm(o: Offset) = curveCoordinates(o, size.width.toFloat(), size.height.toFloat(), inset)
                // El gesto trabaja sobre su propia copia: el estado de la pantalla tarda un
                // fotograma en actualizarse y no debe mover otro punto entretanto.
                var base: Curves? = null
                var working: ToneCurve? = null
                detectDragGestures(
                    onDragStart = { pos ->
                        val (x, y) = norm(pos)
                        val start = latestCurves
                        val c = start.get(channel)
                        val near = CurveEditing.nearest(c, x, y, 0.08f)
                        if (near != null) {
                            base = start; working = c; dragIndex = near
                        } else {
                            CurveEditing.add(c, x)?.let { (added, i) ->
                                base = start; working = added; dragIndex = i
                                onAdjust(start.with(channel, added))
                            }
                        }
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val i = dragIndex ?: return@detectDragGestures
                        val c = working ?: return@detectDragGestures
                        val b = base ?: return@detectDragGestures
                        val (x, y) = norm(change.position)
                        val moved = CurveEditing.move(c, i, x, y)
                        working = moved
                        onAdjust(b.with(channel, moved))
                    },
                    onDragEnd = { dragIndex = null; base = null; working = null; onFinished() },
                    onDragCancel = { dragIndex = null; base = null; working = null; onFinished() }
                )
            }
    ) {
        val inset = CURVES_GRAPH_INSET.toPx()
        val left = inset
        val top = inset
        val w = size.width - 2 * inset
        val h = size.height - 2 * inset
        val bottom = top + h
        fun px(x: Float) = left + x * w
        fun py(y: Float) = bottom - y * h
        val grid = colors.onSurfaceVariant.copy(alpha = 0.18f)
        for (k in 0..4) {
            drawLine(grid, Offset(px(k / 4f), top), Offset(px(k / 4f), bottom), 1.dp.toPx())
            drawLine(grid, Offset(left, py(k / 4f)), Offset(left + w, py(k / 4f)), 1.dp.toPx())
        }
        // Histograma del canal (maestro: promedio de los tres), de la imagen antes de las curvas.
        histogram?.let { hist ->
            val bins = IntArray(256) { i ->
                when (channel) {
                    CurveChannel.MASTER -> (hist[0][i] + hist[1][i] + hist[2][i]) / 3
                    CurveChannel.RED -> hist[0][i]
                    CurveChannel.GREEN -> hist[1][i]
                    CurveChannel.BLUE -> hist[2][i]
                }
            }
            val peak = (bins.maxOrNull() ?: 0).coerceAtLeast(1).toFloat()
            val path = Path().apply {
                moveTo(left, bottom)
                for (i in 0..255) lineTo(px(i / 255f), bottom - h * 0.9f * bins[i] / peak)
                lineTo(left + w, bottom)
                close()
            }
            drawPath(path, channelColor.copy(alpha = 0.18f))
        }
        drawLine(grid, Offset(px(0f), py(0f)), Offset(px(1f), py(1f)), 1.dp.toPx())
        val path = Path()
        for (i in 0..128) {
            val x = i / 128f
            if (i == 0) path.moveTo(px(x), py(curve.evaluate(x))) else path.lineTo(px(x), py(curve.evaluate(x)))
        }
        drawPath(path, channelColor, style = Stroke(width = 2.5.dp.toPx()))
        curve.points.forEachIndexed { i, p ->
            val center = Offset(px(p.x), py(p.y))
            val r = if (i == dragIndex) 9.dp.toPx() else 6.dp.toPx()
            drawCircle(colors.surface, r + 2.dp.toPx(), center)
            drawCircle(channelColor, r, center)
        }
    }
}

/**
 * Convierte una posición del gráfico (px) a coordenadas de la curva (0..1, y hacia arriba),
 * descontando el margen interior. Fuera del área útil se limita al borde.
 */
internal fun curveCoordinates(o: Offset, width: Float, height: Float, inset: Float): Pair<Float, Float> {
    val w = (width - 2 * inset).coerceAtLeast(1f)
    val h = (height - 2 * inset).coerceAtLeast(1f)
    return ((o.x - inset) / w).coerceIn(0f, 1f) to (1f - (o.y - inset) / h).coerceIn(0f, 1f)
}

/** Receta cuyo resultado es la entrada de la etapa de curvas (las curvas, efecto y viñeta van después). */
fun Recipe.curvesInput(): Recipe = copy(curves = Curves.Identity, effect = 0, vignette = 0f)

/** Histograma RGB (256 valores por canal) muestreando una de cada dos filas y columnas. */
fun computeHistogram(bitmap: android.graphics.Bitmap, check: () -> Unit = {}): Array<IntArray> {
    val bins = Array(3) { IntArray(256) }
    val row = IntArray(bitmap.width)
    for (y in 0 until bitmap.height step 2) {
        check()
        bitmap.getPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
        for (x in 0 until bitmap.width step 2) {
            val p = row[x]
            if ((p ushr 24) == 0) continue
            bins[0][(p ushr 16) and 255]++
            bins[1][(p ushr 8) and 255]++
            bins[2][p and 255]++
        }
    }
    return bins
}
