// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RotateLeft
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Done
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun CropScreen(uri: Uri, onDone: () -> Unit) {
    val context = LocalContext.current
    BackHandler(onBack = onDone)

    // La receta se carga fuera del hilo principal; hasta entonces los botones no hacen nada.
    var recipe by remember(uri) { mutableStateOf(Recipe()) }
    var loaded by remember(uri) { mutableStateOf(false) }
    var base by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var crop by remember(uri) { mutableStateOf(CropRect(0f, 0f, 1f, 1f)) }
    var ratio by remember(uri) { mutableStateOf<Float?>(null) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(uri) {
        try {
            val stored = loadRecipeInBackground(context, uri)
            recipe = stored
            crop = CropRect(stored.cropL, stored.cropT, stored.cropR, stored.cropB)
            loaded = true
            base = withContext(Dispatchers.IO) { loadScaledBitmap(context, uri, 1200) }
                ?: throw ExportException(ExportError.UNSUPPORTED_FORMAT, "$uri")
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (error: Exception) {
            android.widget.Toast.makeText(context, context.getString(imageLoadErrorMessage(error)), android.widget.Toast.LENGTH_LONG).show()
            onDone()
        }
    }
    val shown = remember(base, recipe.turns, recipe.flipHorizontal) {
        base?.let { source ->
            val rotated = rotateOnly(source, recipe.turns)
            if (recipe.flipHorizontal) flipHorizontal(rotated) else rotated
        }
    }

    // Giro y espejo actúan sobre la imagen visible; el recuadro se transforma con ella.
    fun applyGeometryOp(op: (GeometryState) -> GeometryState) {
        if (!loaded) return
        val next = op(GeometryState(recipe.turns, recipe.flipHorizontal, crop))
        recipe = recipe.copy(turns = next.turns, flipHorizontal = next.flipHorizontal)
        crop = next.crop
    }

    fun pickRatio(v: Float) {
        val s = shown ?: return
        val rr = if (s.height > s.width && v > 1f) 1f / v else v
        ratio = rr
        crop = rectForRatio(rr, s.width.toFloat(), s.height.toFloat())
    }

    val cropControls: @Composable (Modifier) -> Unit = { panelModifier ->
        Column(
            panelModifier.background(MaterialTheme.colorScheme.surface).verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                HelpButton(HelpRegistry.Ids.CROP_RATIO, HelpRegistry.Ids.CROP_ROTATE_FLIP)
            }
            val r = ratio
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).selectableGroup().padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                CropRatio(stringResource(R.string.crop_free), r == null, Modifier.weight(1f)) { ratio = null }
                listOf(
                    "1:1" to 1f,
                    "4:3" to 4f / 3f,
                    "3:2" to 3f / 2f,
                    "16:9" to 16f / 9f
                ).forEach { (name, v) ->
                    val active = r != null && (abs(r - v) < 0.01f || abs(r - 1f / v) < 0.01f)
                    CropRatio(name, active, Modifier.weight(1f)) { pickRatio(v) }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CropAction(stringResource(R.string.rotate_left), Icons.Rounded.RotateLeft, Modifier.weight(1f)) {
                    applyGeometryOp(GeometryOps::rotateLeft)
                    ratio = ratio?.let { 1f / it }
                }
                CropAction(stringResource(R.string.rotate_right), Icons.Rounded.RotateRight, Modifier.weight(1f)) {
                    applyGeometryOp(GeometryOps::rotateRight)
                    ratio = ratio?.let { 1f / it }
                }
                CropAction(stringResource(R.string.flip), Icons.Rounded.Flip, Modifier.weight(1f)) {
                    applyGeometryOp(GeometryOps::flipHorizontal)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CropAction(stringResource(R.string.reset), Icons.Rounded.Refresh, Modifier.weight(1f)) {
                    if (!loaded) return@CropAction
                    recipe = recipe.copy(turns = 0, flipHorizontal = false)
                    crop = CropRect(0f, 0f, 1f, 1f)
                    ratio = null
                }
                CropAction(stringResource(R.string.cancel), Icons.Rounded.Close, Modifier.weight(1f)) { onDone() }
                CropAction(stringResource(R.string.done), Icons.Rounded.Done, Modifier.weight(1f), emphasized = true) {
                    // Sin cargar no hay nada que guardar. Si no, se guarda en segundo plano; como las
                    // recetas usan un solo hilo, el editor que se abra después leerá esta versión.
                    if (loaded) saveRecipeInBackground(
                        context, uri,
                        recipe.copy(
                            cropL = crop.l, cropT = crop.t,
                            cropR = crop.r, cropB = crop.b
                        )
                    )
                    onDone()
                }
            }
        }
    }

    val cropPhoto: @Composable (Modifier) -> Unit = { photoModifier ->
        Box(
            photoModifier
                .onSizeChanged { boxSize = it }
        ) {
            val bmp = shown
            if (bmp != null && boxSize.width > 0) {
                val bw = bmp.width.toFloat()
                val bh = bmp.height.toFloat()
                val boxW = boxSize.width.toFloat()
                val boxH = boxSize.height.toFloat()
                val scale = minOf(boxW / bw, boxH / bh)
                val dw = bw * scale
                val dh = bh * scale
                val ox = (boxW - dw) / 2f
                val oy = (boxH - dh) / 2f

                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
                Canvas(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(bmp, boxSize) {
                            var mode = -1
                            detectDragGestures(
                                onDragStart = { p ->
                                    val c = crop
                                    val corners = listOf(
                                        Offset(ox + c.l * dw, oy + c.t * dh),
                                        Offset(ox + c.r * dw, oy + c.t * dh),
                                        Offset(ox + c.l * dw, oy + c.b * dh),
                                        Offset(ox + c.r * dw, oy + c.b * dh)
                                    )
                                    val reach = 56.dp.toPx()
                                    var best = -1
                                    var bestD = Float.MAX_VALUE
                                    corners.forEachIndexed { i, o ->
                                        val d = (o - p).getDistance()
                                        if (d < bestD) {
                                            bestD = d
                                            best = i
                                        }
                                    }
                                    val inside = p.x >= ox + c.l * dw && p.x <= ox + c.r * dw &&
                                        p.y >= oy + c.t * dh && p.y <= oy + c.b * dh
                                    mode = if (bestD <= reach) best else if (inside) 4 else -1
                                },
                                onDrag = { change, drag ->
                                    change.consume()
                                    val fx = drag.x / dw
                                    val fy = drag.y / dh
                                    crop = when (mode) {
                                        0, 1, 2, 3 -> dragCorner(crop, mode, fx, fy, ratio, bw, bh)
                                        4 -> moveRect(crop, fx, fy)
                                        else -> crop
                                    }
                                }
                            )
                        }
                ) {
                    val c = crop
                    val l = ox + c.l * dw
                    val t = oy + c.t * dh
                    val r = ox + c.r * dw
                    val b = oy + c.b * dh
                    val shade = Color(0xAA000000)
                    drawRect(shade, Offset(ox, oy), Size(dw, t - oy))
                    drawRect(shade, Offset(ox, b), Size(dw, oy + dh - b))
                    drawRect(shade, Offset(ox, t), Size(l - ox, b - t))
                    drawRect(shade, Offset(r, t), Size(ox + dw - r, b - t))
                    drawRect(
                        Color.White, Offset(l, t), Size(r - l, b - t),
                        style = Stroke(width = 2.dp.toPx())
                    )
                    for (i in 1..2) {
                        val x = l + (r - l) * i / 3f
                        val y = t + (b - t) * i / 3f
                        drawLine(Color(0x88FFFFFF), Offset(x, t), Offset(x, b), 1.dp.toPx())
                        drawLine(Color(0x88FFFFFF), Offset(l, y), Offset(r, y), 1.dp.toPx())
                    }
                    listOf(Offset(l, t), Offset(r, t), Offset(l, b), Offset(r, b)).forEach {
                        drawCircle(Color.White, 8.dp.toPx(), it)
                    }
                }
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        if (maxWidth >= 720.dp && maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize()) {
                cropPhoto(Modifier.weight(1f).fillMaxHeight())
                cropControls(Modifier.width(360.dp).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                cropPhoto(Modifier.weight(1f).fillMaxWidth())
                cropControls(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun CropRatio(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.height(44.dp).clip(RoundedCornerShape(9.dp)).background(if (selected) colors.primary.copy(alpha = 0.18f) else Color.Transparent)
        .selectable(selected = selected, role = Role.RadioButton, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, color = if (selected) colors.primary else colors.onSurfaceVariant, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CropAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, emphasized: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val tint = if (emphasized) colors.primary else colors.onSurfaceVariant
    Column(modifier.height(54.dp).clip(RoundedCornerShape(12.dp)).background(if (emphasized) colors.primary.copy(alpha = 0.16f) else Color.Transparent)
        .clickable(role = Role.Button, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
        Text(label, color = tint, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
