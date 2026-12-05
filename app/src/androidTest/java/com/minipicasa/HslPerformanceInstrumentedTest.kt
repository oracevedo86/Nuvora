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
 * Rendimiento real de la mezcla HSL en un dispositivo o emulador (Logcat: NuvoraPerf).
 *
 * Compara la etapa de color con HSL neutro (bypass), con un color y con los ocho, en los
 * tamaños que usa el editor (borrador de 720 px, previsualización de 1280 px) y en 12 MP, y
 * una exportación completa de 48 MP con HSL activo y neutro (tiempo y pico de memoria).
 * Los tiempos de un emulador x86 no son los de un teléfono; lo útil es la proporción.
 */
@RunWith(AndroidJUnit4::class)
class HslPerformanceInstrumentedTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val created = mutableListOf<Uri>()
    private val tempFiles = mutableListOf<File>()

    private val base = Recipe(contrast = 1.08f, warmth = 12f, shadows = 10f)
    private val oneColor = HslMix.Identity.with(HslColor.ORANGE, HslAdjust(hue = 10f, saturation = -15f, luminance = 10f))
    private val allColors = HslColor.values().fold(HslMix.Identity) { m, c -> m.with(c, HslAdjust(15f, 25f, -10f)) }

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
    fun etapaDeColor_neutroUnColorYOcho() {
        val big = photoLike(4000, 3000)
        val sizes = listOf(
            "720px" to Bitmap.createScaledBitmap(big, 720, 540, true),
            "1280px" to Bitmap.createScaledBitmap(big, 1280, 960, true),
            "12MP" to big
        )
        for ((name, bmp) in sizes) {
            val runs = if (bmp === big) 3 else 7
            val neutral = timeColor(bmp, base, runs)
            val one = timeColor(bmp, base.copy(hsl = oneColor), runs)
            val all = timeColor(bmp, base.copy(hsl = allColors), runs)
            log("color $name: HSL neutro=${neutral} ms, 1 color=${one} ms (${pct(one, neutral)}), 8 colores=${all} ms (${pct(all, neutral)})")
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
    fun exportacion48MP_hslActivoYNeutro() {
        val bmp = photoLike(8000, 6000)
        val file = File(context.cacheDir, "nuvora-hsl-48mp.jpg")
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

        val (neutralMs, neutralPeak) = export(base, "Nuvora_test_hsl_neutro.jpg")
        val (activeMs, activePeak) = export(base.copy(hsl = allColors), "Nuvora_test_hsl_activo.jpg")
        log(
            "exportación 48MP: HSL neutro=${neutralMs} ms pico=${mb(neutralPeak)}, " +
                "8 colores=${activeMs} ms (${pct(activeMs, neutralMs)}) pico=${mb(activePeak)}"
        )
    }

    private fun mb(bytes: Long) = "%.1f MB".format(bytes / 1048576.0)
}
