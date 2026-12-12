// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import android.Manifest
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Debug
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Rendimiento real de la gradación de color (Alpha 6) en un dispositivo o emulador
 * (Logcat: NuvoraPerf, líneas "gradación").
 *
 * En la misma ejecución y con la misma imagen compara la etapa de color de Alpha 5.1 (receta
 * base y receta con HSL de ocho colores) con la misma receta más una gradación de tres rangos,
 * en el borrador de 720 px, la previsualización de 1280 px y 12 MP, y una exportación de
 * 48 MP (tiempo y pico de memoria). Con la gradación neutra la etapa no existe (bypass), así
 * que "neutra" mide lo mismo que Alpha 5.1. Lo útil es la proporción, no el tiempo absoluto.
 */
@RunWith(AndroidJUnit4::class)
class GradingPerformanceInstrumentedTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val created = mutableListOf<Uri>()
    private val tempFiles = mutableListOf<File>()

    private val base = Recipe(contrast = 1.08f, warmth = 12f, shadows = 10f)
    private val allColors = HslColor.values().fold(HslMix.Identity) { m, c -> m.with(c, HslAdjust(15f, 25f, -10f)) }
    private val grading = ColorGrading(
        shadows = GradingTone(210f, 35f, -5f), midtones = GradingTone(30f, 12f, 3f), highlights = GradingTone(45f, 30f, 5f),
        blend = 60f, balance = -10f
    )
    private val withHsl = base.copy(hsl = allColors)

    @Before
    fun grantLegacyStorage() {
        if (Build.VERSION.SDK_INT < 29) {
            InstrumentationRegistry.getInstrumentation().uiAutomation
                .grantRuntimePermission(context.packageName, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    @After
    fun cleanUp() {
        for (u in created) {
            if (u.scheme == "file") File(u.path!!).delete() else context.contentResolver.delete(u, null, null)
        }
        tempFiles.forEach { it.delete() }
    }

    /**
     * Imagen de prueba parecida a una foto: tonos que varían suavemente por todo el círculo,
     * saturación baja-media (como la mayoría de las fotos), zonas grises y tonos de piel.
     */
    private fun photoLike(w: Int, h: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val row = IntArray(w)
        val hsv = FloatArray(3)
        for (y in 0 until h) {
            val fy = y.toFloat() / h
            for (x in 0 until w) {
                val fx = x.toFloat() / w
                when {
                    fx < 0.15f -> { val v = (fy * 255).toInt(); row[x] = Color.rgb(v, v, v) } // grises
                    fy > 0.8f -> { hsv[0] = 18f + 20f * fx; hsv[1] = 0.25f + 0.2f * (fy - 0.8f) * 5f; hsv[2] = 0.5f + 0.45f * fx } // piel
                    else -> {
                        hsv[0] = (360f * fx + 60f * kotlin.math.sin(fy * 9f)) % 360f
                        hsv[1] = 0.1f + 0.6f * (0.5f + 0.5f * kotlin.math.sin(fx * 17f + fy * 5f))
                        hsv[2] = 0.25f + 0.7f * fy
                    }
                }
                if (fx >= 0.15f) row[x] = Color.HSVToColor(hsv)
            }
            bmp.setPixels(row, 0, w, 0, y, w, 1)
        }
        return bmp
    }

    /** Mediana de [runs] tiempos de la etapa de color (ms), sobre una copia nueva cada vez. */
    private fun timeColor(src: Bitmap, recipe: Recipe, runs: Int): Long {
        val times = LongArray(runs)
        applyColor(src, recipe).recycle() // calentamiento (JIT, tablas)
        for (i in 0 until runs) {
            val t0 = SystemClock.elapsedRealtimeNanos()
            val out = applyColor(src, recipe)
            times[i] = (SystemClock.elapsedRealtimeNanos() - t0) / 1_000_000
            out.recycle()
        }
        times.sort()
        return times[runs / 2]
    }

    private fun log(line: String) = Log.i("NuvoraPerf", "API ${Build.VERSION.SDK_INT} $line")

    @Test
    fun etapaDeColor_alpha51YConGradacion() {
        val big = photoLike(4000, 3000)
        val sizes = listOf(
            "720px" to Bitmap.createScaledBitmap(big, 720, 540, true),
            "1280px" to Bitmap.createScaledBitmap(big, 1280, 960, true),
            "12MP" to big
        )
        for ((name, bmp) in sizes) {
            val runs = if (bmp === big) 3 else 7
            val plain = timeColor(bmp, base, runs)
            val plainGraded = timeColor(bmp, base.copy(grading = grading), runs)
            val hsl = timeColor(bmp, withHsl, runs)
            val hslGraded = timeColor(bmp, withHsl.copy(grading = grading), runs)
            log(
                "gradación color $name: base=${plain} ms, base+gradación=${plainGraded} ms (${pct(plainGraded, plain)}); " +
                    "HSL 8 colores (Alpha 5.1)=${hsl} ms, HSL+gradación=${hslGraded} ms (${pct(hslGraded, hsl)})"
            )
        }
        sizes.forEach { it.second.recycle() }
    }

    private fun pct(value: Long, reference: Long): String =
        if (reference <= 0) "n/d" else "%+d %%".format(((value - reference) * 100 / reference).toInt())

    private fun <T> measurePeak(block: () -> T): Pair<T, Long> {
        System.gc(); System.runFinalization(); System.gc()
        Thread.sleep(200)
        val baseline = Debug.getNativeHeapAllocatedSize()
        val peak = AtomicLong(baseline)
        val running = AtomicBoolean(true)
        val sampler = Thread {
            while (running.get()) {
                val now = Debug.getNativeHeapAllocatedSize()
                if (now > peak.get()) peak.set(now)
                Thread.sleep(1)
            }
        }.apply { start() }
        try {
            return block() to (peak.get() - baseline)
        } finally {
            running.set(false)
            sampler.join()
        }
    }

    @Test
    fun exportacion48MP_alpha51YConGradacion() {
        val bmp = photoLike(8000, 6000)
        val file = File(context.cacheDir, "nuvora-grading-48mp.jpg")
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bmp.recycle()
        tempFiles += file
        val uri = Uri.fromFile(file)

        fun export(recipe: Recipe, name: String): Pair<Long, Long> {
            val t0 = SystemClock.elapsedRealtime()
            val (result, peak) = measurePeak {
                runBlocking { Exporter.export(context, uri, recipe, Exporter.Options(quality = 92, displayName = name)) }
            }
            val ms = SystemClock.elapsedRealtime() - t0
            assertTrue("resultado: $result", result is ExportResult.Success)
            created += (result as ExportResult.Success).uri
            return ms to peak
        }

        val (hslMs, hslPeak) = export(withHsl, "Nuvora_test_grading_alpha51.jpg")
        val (gradedMs, gradedPeak) = export(withHsl.copy(grading = grading), "Nuvora_test_grading_activa.jpg")
        log(
            "gradación exportación 48MP: HSL 8 colores (Alpha 5.1)=${hslMs} ms pico=${mb(hslPeak)}, " +
                "HSL+gradación=${gradedMs} ms (${pct(gradedMs, hslMs)}) pico=${mb(gradedPeak)}"
        )
    }

    private fun mb(bytes: Long) = "%.1f MB".format(bytes / 1048576.0)
}
