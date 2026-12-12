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
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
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

private data class RecipePreset(
    val icon: String,
    val title: String,
    val description: String,
    val recipe: Recipe
)

@Composable
fun Editor(uri: Uri, onClose: () -> Unit, onWallpaper: (Recipe) -> Unit, initialRecipe: Recipe? = null) {
    val context = LocalContext.current
    var original by remember { mutableStateOf<Bitmap?>(null) }
    // Versión reducida para procesar mientras se arrastra un slider (null si no hace falta).
    var draft by remember { mutableStateOf<Bitmap?>(null) }
    val previewSide = rememberEditorPreviewSide()
    var preview by remember { mutableStateOf<ImageBitmap?>(null) }
    // Estado de la sesión (receta, deshacer/rehacer, gestos y guardado): EditorSession.kt.
    val session = remember(uri, initialRecipe) {
        EditorSession(initialRecipe, RecipeAutosave { saveRecipeInBackground(context, uri, it) })
    }
    val recipe by session::recipe
    fun finishAdjustment() = session.finishAdjustment()
    fun adjust(next: Recipe) = session.adjust(next)
    fun commitRecipe(next: Recipe) = session.commit(next)
    // Se guarda al terminar cada gesto o cambio puntual, no en cada paso del slider.
    LaunchedEffect(session.recipe, session.gestureStart, session.loaded) { session.persistIfIdle() }
    // Al salir del editor o pasar a segundo plano se guarda lo pendiente, incluso a mitad de un gesto.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(session, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                session.flush()
                flushRecipesNow(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            session.flush()
            flushRecipesNow(context)
        }
    }
    var jpegQuality by remember(uri) { mutableFloatStateOf(95f) }
    var saving by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf(0) }
    // Pestaña Color: Global (temperatura y saturación) o Mezcla HSL.
    var colorMode by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(ColorMode.GLOBAL) }
    var comparing by remember(uri) { mutableStateOf(false) }
    var recipePreview by remember { mutableStateOf<Recipe?>(null) }
    var recipePreviewName by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uri) {
        try {
            if (!session.loaded) session.onLoaded(loadRecipeInBackground(context, uri))
            val loaded = withContext(Dispatchers.IO) { loadScaledBitmap(context, uri, previewSide) }
                ?: throw ExportException(ExportError.UNSUPPORTED_FORMAT, "$uri")
            draft = PreviewResolution.draftLongSide(maxOf(loaded.width, loaded.height))?.let { side ->
                withContext(Dispatchers.Default) {
                    val scale = side.toFloat() / maxOf(loaded.width, loaded.height)
                    Bitmap.createScaledBitmap(loaded, (loaded.width * scale).roundToInt().coerceAtLeast(1), (loaded.height * scale).roundToInt().coerceAtLeast(1), true)
                }
            }
            original = loaded
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (error: Exception) {
            Toast.makeText(context, context.getString(imageLoadErrorMessage(error)), Toast.LENGTH_LONG).show()
            onClose()
        }
    }
    val gestureActive = session.gestureActive
    // Durante un gesto se procesa la versión reducida; al soltar, la completa.
    LaunchedEffect(original, draft, recipe, recipePreview, gestureActive) {
        val full = original ?: return@LaunchedEffect
        val src = if (gestureActive) draft ?: full else full
        val activeRecipe = recipePreview ?: recipe
        val previewJob = coroutineContext[Job]
        preview = withContext(Dispatchers.Default) {
            applyRecipe(src, activeRecipe, cancellationCheck = { previewJob?.ensureActive() })
                .asImageBitmap()
        }
    }

    var histogramVisible by remember { mutableStateOf(false) }
    // Un solo ImageBitmap por bitmap original: antes se creaba uno nuevo en cada recomposición
    // y el histograma se recalculaba sin necesidad mientras se comparaba con el original.
    val originalImage = remember(original) { original?.asImageBitmap() }
    val histogramSource = if (comparing) originalImage else preview
    var histogram by remember { mutableStateOf<Array<IntArray>?>(null) }
    LaunchedEffect(histogramVisible, histogramSource, gestureActive) {
        if (!histogramVisible) { histogram = null; return@LaunchedEffect }
        if (gestureActive) return@LaunchedEffect // se actualiza al soltar el slider
        val image = histogramSource ?: return@LaunchedEffect
        val job = coroutineContext[Job]
        histogram = withContext(Dispatchers.Default) { computeHistogram(image.asAndroidBitmap()) { job?.ensureActive() } }
    }
    var exportDialog by remember { mutableStateOf(false) }
    // La exportación no depende de esta pantalla: si se cierra el editor, termina igual.
    fun startExport(snapshot: Recipe, quality: Int) {
        saving = true
        val app = context.applicationContext
        Exporter.start(context, uri, snapshot, Exporter.Options(quality = quality)) { result ->
            saving = false
            val message = when (result) {
                is ExportResult.Success -> R.string.copy_saved
                is ExportResult.Failure -> result.error.messageRes
                ExportResult.Cancelled -> R.string.export_cancelled
            }
            Toast.makeText(app, app.getString(message), Toast.LENGTH_LONG).show()
        }
    }
    var pendingExport by remember { mutableStateOf<(() -> Unit)?>(null) }
    val storagePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) pendingExport?.invoke()
        else Toast.makeText(context, context.getString(R.string.export_error_storage_permission), Toast.LENGTH_LONG).show()
        pendingExport = null
    }
    val colors = MaterialTheme.colorScheme
    var categoryReady by remember { mutableStateOf(true) }
    LaunchedEffect(tab) {
        categoryReady = false
        kotlinx.coroutines.delay(20)
        categoryReady = true
    }
    val categoryAlpha by animateFloatAsState(if (categoryReady) 1f else 0.65f, animationSpec = tween(if (categoryReady) 180 else 0), label = "categoryFade")
    val categories = listOf(R.string.studio_light, R.string.studio_color, R.string.studio_curves, R.string.menu_effects, R.string.menu_recipes)
    val categoryIcons = listOf(Icons.Rounded.WbSunny, Icons.Rounded.Palette, Icons.Rounded.ShowChart, Icons.Rounded.AutoAwesome, Icons.Rounded.Collections)
    val curvesTab = 2
    // Histograma para el editor de curvas: el de la entrada de la etapa de curvas (la imagen
    // con el resto de ajustes, pero sin curvas, efecto ni viñeta). Así coincide con el eje
    // horizontal del gráfico y no se deforma mientras se edita la curva. Se calcula sobre la
    // versión reducida y sólo cambia cuando cambian los ajustes que van antes de las curvas.
    var curvesHistogram by remember { mutableStateOf<Array<IntArray>?>(null) }
    val curvesInput = (recipePreview ?: recipe).curvesInput()
    LaunchedEffect(tab == curvesTab, original, draft, curvesInput) {
        if (tab != curvesTab) return@LaunchedEffect
        val src = draft ?: original ?: return@LaunchedEffect
        val job = coroutineContext[Job]
        curvesHistogram = withContext(Dispatchers.Default) {
            val rendered = applyRecipe(src, curvesInput, cancellationCheck = { job?.ensureActive() })
            try {
                computeHistogram(rendered) { job?.ensureActive() }
            } finally {
                if (rendered !== src && !rendered.isRecycled) rendered.recycle()
            }
        }
    }
    if (exportDialog) {
        AlertDialog(
            onDismissRequest = { exportDialog = false },
            title = { Text(stringResource(R.string.studio_export)) },
            text = { SliderRow(stringResource(R.string.jpeg_quality), jpegQuality, 50f..100f, helpId = HelpRegistry.Ids.EXPORT_QUALITY) { jpegQuality = it } },
            confirmButton = {
                Button(onClick = {
                    exportDialog = false
                    val snapshot = recipe
                    val quality = jpegQuality.toInt()
                    val start = { startExport(snapshot, quality) }
                    if (Exporter.needsStoragePermission(context)) {
                        pendingExport = start
                        storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    } else {
                        start()
                    }
                }) { Text(stringResource(R.string.studio_export)) }
            },
            dismissButton = { TextButton(onClick = { exportDialog = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
    Column(Modifier.fillMaxSize().background(colors.background)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.close_editor), tint = colors.onBackground) }
            Text(stringResource(R.string.studio_title), modifier = Modifier.weight(1f), color = colors.onBackground, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            IconButton(onClick = {
                if (session.undo()) {
                    recipePreview = null; recipePreviewName = null; comparing = false
                }
            }, enabled = session.canUndo) {
                Icon(Icons.Rounded.Undo, stringResource(R.string.studio_undo))
            }
            IconButton(onClick = {
                if (session.redo()) {
                    recipePreview = null; recipePreviewName = null; comparing = false
                }
            }, enabled = session.canRedo) {
                Icon(Icons.Rounded.Redo, stringResource(R.string.studio_redo))
            }
            // Índice de ayuda: todas las herramientas, también las que no tienen botón propio
            // (retoque automático, histograma, comparar, deshacer).
            var helpIndex by remember { mutableStateOf(false) }
            IconButton(onClick = { helpIndex = true }) {
                Icon(Icons.Rounded.HelpOutline, stringResource(R.string.help_index_title))
            }
            if (helpIndex) HelpIndexDialog { helpIndex = false }
            Button(onClick = { exportDialog = true }, enabled = !saving && original != null && recipePreview == null) {
                Text(stringResource(if (saving) R.string.saving else R.string.studio_export))
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val wide = maxWidth >= 720.dp && maxWidth > maxHeight
            val panelWidth = (maxWidth * 0.42f).coerceIn(300.dp, 420.dp)
            val photoWeight = if (maxHeight < 600.dp) 0.43f else 0.52f
            val photoPane: @Composable (Modifier) -> Unit = { m ->
                Box(m.background(Color(0xFF101013))) {
                    (if (comparing) originalImage else preview)?.let {
                        Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    }
                    Column(Modifier.align(Alignment.TopStart).padding(8.dp)) {
                        IconButton(onClick = { histogramVisible = !histogramVisible }, modifier = Modifier.background(Color(0xCC202026), RoundedCornerShape(12.dp))) {
                            Icon(Icons.Rounded.BarChart, stringResource(R.string.studio_histogram), tint = if (histogramVisible) Color(0xFFBFA6FF) else Color.White)
                        }
                        AnimatedVisibility(visible = histogramVisible, enter = fadeIn(tween(180)), exit = fadeOut(tween(180))) {
                            Column(Modifier.width(180.dp).background(Color(0xE6202026), RoundedCornerShape(12.dp)).padding(8.dp)) {
                                Text(stringResource(R.string.studio_histogram), color = Color.White, fontSize = 11.sp)
                                Canvas(Modifier.fillMaxWidth().height(64.dp)) {
                                    val data = histogram ?: return@Canvas
                                    val peak = data.maxOf { it.maxOrNull() ?: 0 }.coerceAtLeast(1).toFloat()
                                    val channelColors = listOf(Color(0xFFFF6262), Color(0xFF65E58B), Color(0xFF6699FF))
                                    data.forEachIndexed { channel, bins ->
                                        for (bin in 0 until 255) {
                                            val x1 = size.width * bin / 255f
                                            val x2 = size.width * (bin + 1) / 255f
                                            val y1 = size.height * (1f - bins[bin] / peak)
                                            val y2 = size.height * (1f - bins[bin + 1] / peak)
                                            drawLine(channelColors[channel].copy(alpha = 0.85f), Offset(x1, y1), Offset(x2, y2), strokeWidth = 1.5.dp.toPx())
                                        }
                                    }
                                }
                            }
                        }
                    }
                    TextButton(onClick = { comparing = !comparing }, enabled = original != null, modifier = Modifier.align(Alignment.BottomEnd)) {
                        Text(stringResource(if (comparing) R.string.edited else R.string.original), color = Color.White, modifier = Modifier.background(Color(0xCC202026), RoundedCornerShape(20.dp)).padding(horizontal = 12.dp, vertical = 6.dp))
                    }
                }
            }
            val controls: @Composable (Modifier) -> Unit = { m ->
                Column(m.clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(colors.surface)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(categories[tab]), color = colors.onSurface, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        // Ayuda de la pestaña cuando la herramienta no tiene un control propio con ayuda.
                        when (tab) {
                            curvesTab -> HelpButton(HelpRegistry.Ids.CURVES)
                            4 -> HelpButton(HelpRegistry.Ids.PRESETS)
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = {
                            original?.let {
                                commitRecipe(autoRecipe(it).asAutoEnhanceFor(recipe))
                            }
                            recipePreview = null
                        }) { Icon(Icons.Rounded.AutoFixHigh, stringResource(R.string.one_tap_enhance), tint = colors.primary) }
                        IconButton(onClick = { commitRecipe(Recipe()); recipePreview = null }) { Icon(Icons.Rounded.Refresh, stringResource(R.string.reset), tint = colors.onSurfaceVariant) }
                        IconButton(onClick = { onWallpaper(recipe) }, enabled = recipePreview == null) { Icon(Icons.Rounded.Wallpaper, stringResource(R.string.wallpaper), tint = colors.onSurfaceVariant) }
                    }
                    HorizontalDivider(color = colors.outline.copy(alpha = 0.2f))
                    // Curvas no se desplaza: su panel se ajusta al alto disponible y así un arrastre
                    // vertical sobre el gráfico nunca mueve el panel.
                    val controlsScroll = rememberScrollState()
                    Column(Modifier.weight(1f).fillMaxWidth().then(if (tab == curvesTab) Modifier else Modifier.verticalScroll(controlsScroll)).alpha(categoryAlpha).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        when (tab) {
                            0 -> {
                                SliderRow(stringResource(R.string.brightness), recipe.brightness, -100f..100f, onFinished = { finishAdjustment() }, helpId = HelpRegistry.Ids.BRIGHTNESS) { adjust(recipe.copy(brightness = it)); comparing = false }
                                SliderRow(stringResource(R.string.contrast), ((recipe.contrast - 1f) * 200f).coerceIn(-100f, 100f), -100f..100f, onFinished = { finishAdjustment() }, helpId = HelpRegistry.Ids.CONTRAST) { adjust(recipe.copy(contrast = 1f + it / 200f)); comparing = false }
                                SliderRow(stringResource(R.string.shadows), recipe.shadows, -100f..100f, onFinished = { finishAdjustment() }, helpId = HelpRegistry.Ids.SHADOWS) { adjust(recipe.copy(shadows = it)); comparing = false }
                            }
                            1 -> {
                                val hslLabel = stringResource(R.string.color_mode_hsl) + if (recipe.hsl.isIdentity) "" else " •"
                                val gradingLabel = stringResource(R.string.color_mode_grading) + if (recipe.grading.isDefault) "" else " •"
                                SegmentedSelector(
                                    options = listOf(stringResource(R.string.color_mode_global), hslLabel, gradingLabel),
                                    selected = colorMode.ordinal,
                                    onSelect = { colorMode = ColorMode.values()[it] },
                                    modifier = Modifier.padding(bottom = 4.dp)
                                )
                                when (colorMode) {
                                    ColorMode.GLOBAL -> {
                                        SliderRow(stringResource(R.string.temperature), recipe.warmth, -100f..100f, onFinished = { finishAdjustment() }, helpId = HelpRegistry.Ids.TEMPERATURE) { adjust(recipe.copy(warmth = it)); comparing = false }
                                        SliderRow(stringResource(R.string.saturation), ((recipe.saturation - 1f) * 100f).coerceIn(-100f, 100f), -100f..100f, onFinished = { finishAdjustment() }, helpId = HelpRegistry.Ids.SATURATION) { adjust(recipe.copy(saturation = 1f + it / 100f)); comparing = false }
                                    }
                                    ColorMode.HSL -> HslPanel(
                                        mix = recipe.hsl,
                                        onAdjust = { adjust(recipe.copy(hsl = it)); comparing = false },
                                        onFinished = { finishAdjustment() },
                                        onCommit = { commitRecipe(recipe.copy(hsl = it)); comparing = false },
                                        // Teléfono: controles compactos. Tablet: distribución de Alpha 5.
                                        compact = !wide,
                                        edgeBleed = 16.dp
                                    )
                                    ColorMode.GRADING -> GradingPanel(
                                        grading = recipe.grading,
                                        onAdjust = { adjust(recipe.copy(grading = it)); comparing = false },
                                        onFinished = { finishAdjustment() },
                                        onCommit = { commitRecipe(recipe.copy(grading = it)); comparing = false },
                                        wide = wide
                                    )
                                }
                            }
                            curvesTab -> {
                                CurvesPanel(
                                    curves = recipe.curves,
                                    histogram = curvesHistogram,
                                    onAdjust = { adjust(recipe.copy(curves = it)); comparing = false },
                                    onFinished = { finishAdjustment() },
                                    onCommit = { commitRecipe(recipe.copy(curves = it)); comparing = false },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            3 -> {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(stringResource(R.string.color_effect), color = colors.onSurface)
                                    HelpButton(HelpRegistry.Ids.EFFECTS)
                                }
                                val currentEffectBase = recipe.copy(effect = 0)
                                // Las miniaturas no se regeneran en cada paso del slider de viñeta, sólo al soltarlo.
                                var effectBase by remember { mutableStateOf(currentEffectBase) }
                                LaunchedEffect(currentEffectBase, gestureActive) { if (!gestureActive) effectBase = currentEffectBase }
                                val effectThumbs = remember(original, effectBase) { mutableStateMapOf<Int, ImageBitmap>() }
                                LaunchedEffect(original, effectBase) {
                                    val source = original ?: return@LaunchedEffect
                                    val job = coroutineContext[Job]
                                    val small = withContext(Dispatchers.Default) {
                                        val scale = minOf(1f, 240f / maxOf(source.width, source.height))
                                        Bitmap.createScaledBitmap(source, (source.width * scale).roundToInt().coerceAtLeast(1), (source.height * scale).roundToInt().coerceAtLeast(1), true)
                                    }
                                    for (index in 0..2) {
                                        effectThumbs[index] = withContext(Dispatchers.Default) {
                                            applyRecipe(small, effectBase.copy(effect = index), cancellationCheck = { job?.ensureActive() }).asImageBitmap()
                                        }
                                    }
                                }
                                val effectLabels = listOf(R.string.original, R.string.sepia, R.string.black_white_short)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    effectLabels.forEachIndexed { index, label ->
                                        val selected = recipe.effect == index
                                        Surface(
                                            modifier = Modifier.weight(1f).clickable { commitRecipe(recipe.copy(effect = index)); comparing = false },
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (selected) colors.primaryContainer else colors.surfaceVariant,
                                            border = if (selected) androidx.compose.foundation.BorderStroke(2.dp, colors.primary) else null
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Box(Modifier.fillMaxWidth().aspectRatio(1f).background(Color(0xFF101013)), contentAlignment = Alignment.Center) {
                                                    effectThumbs[index]?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                                                        ?: androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                                }
                                                Text(stringResource(label), modifier = Modifier.padding(8.dp), color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant, fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }
                                SliderRow(stringResource(R.string.vignette), recipe.vignette, 0f..100f, onFinished = { finishAdjustment() }, helpId = HelpRegistry.Ids.VIGNETTE) { adjust(recipe.copy(vignette = it)); comparing = false }
                            }
                            4 -> {
                        val presets = RecipePresets.all.map {
                            RecipePreset(it.icon, stringResource(it.title), stringResource(it.description), it.recipe)
                        }
                        // Geometría y curvas actuales: se conservan al aplicar un preset.
                        val geometry = recipe.preservedAdvanced()
                        val thumbnails = remember(original, geometry) { mutableStateMapOf<Int, ImageBitmap>() }
                        LaunchedEffect(original, geometry) {
                            val source = original ?: return@LaunchedEffect
                            val job = coroutineContext[Job]
                            val small = withContext(Dispatchers.Default) {
                                val scale = minOf(1f, 240f / maxOf(source.width, source.height))
                                Bitmap.createScaledBitmap(source, (source.width * scale).roundToInt().coerceAtLeast(1), (source.height * scale).roundToInt().coerceAtLeast(1), true)
                            }
                            presets.forEachIndexed { index, item ->
                                val preset = item.component4().asPresetFor(geometry)
                                val thumb = withContext(Dispatchers.Default) {
                                    applyRecipe(small, preset, cancellationCheck = { job?.ensureActive() }).asImageBitmap()
                                }
                                thumbnails[index] = thumb
                            }
                        }
                        presets.chunked(2).forEachIndexed { rowIndex, pair ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pair.forEachIndexed { columnIndex, item ->
                                    val (_, title, description, preset) = item
                                    val index = rowIndex * 2 + columnIndex
                                    val selected = recipePreviewName == title && recipePreview != null
                                    Surface(
                                        modifier = Modifier.weight(1f).clickable {
                                            recipePreview = preset.asPresetFor(geometry)
                                            recipePreviewName = title
                                            comparing = false
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (selected) colors.primaryContainer else colors.surfaceVariant
                                    ) {
                                        Column {
                                            Box(Modifier.fillMaxWidth().aspectRatio(1.5f).background(Color(0xFF101013)), contentAlignment = Alignment.Center) {
                                                thumbnails[index]?.let { bitmap ->
                                                    Image(bitmap, description, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                                                } ?: androidx.compose.material3.CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                            }
                                            Text(title, modifier = Modifier.padding(8.dp), color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                        if (recipePreview != null) {
                            Text(stringResource(R.string.recipe_preview, recipePreviewName ?: stringResource(R.string.menu_recipes)), color = MaterialTheme.colorScheme.primary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        commitRecipe(recipePreview ?: recipe)
                                        recipePreview = null
                                        recipePreviewName = null
                                        tab = 0
                                    },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors()
                                ) { Text(stringResource(R.string.apply_recipe)) }
                                TextButton(onClick = {
                                    recipePreview = null
                                    recipePreviewName = null
                                }, modifier = Modifier.weight(1f)) {
                                    Text(stringResource(R.string.cancel), color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }

                            }
                        }
                    }
                    HorizontalDivider(color = colors.outline.copy(alpha = 0.2f))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        categories.forEachIndexed { index, label ->
                            Surface(
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).clickable { tab = index; recipePreview = null; recipePreviewName = null },
                                color = if (tab == index) colors.primaryContainer else colors.surface,
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(Modifier.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                    val tint = if (tab == index) colors.onPrimaryContainer else colors.onSurfaceVariant
                                    Icon(categoryIcons[index], contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.height(3.dp))
                                    Text(stringResource(label), color = tint, fontSize = 11.sp, fontWeight = if (tab == index) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    photoPane(Modifier.weight(1f).fillMaxHeight())
                    controls(Modifier.width(panelWidth).fillMaxHeight())
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    photoPane(Modifier.weight(photoWeight).fillMaxWidth())
                    controls(Modifier.weight(1f - photoWeight).fillMaxWidth())
                }
            }
        }
    }
}
