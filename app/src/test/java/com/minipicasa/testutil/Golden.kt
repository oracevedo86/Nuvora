// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa.testutil

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File

/**
 * Comparación con las referencias de alpha 3.9 guardadas en
 * src/test/resources/golden/alpha-3.9/.
 *
 * Con -Pnuvora.updateGoldens=true no se compara: se escriben los resultados
 * en build/golden-out para revisarlos y copiarlos al repositorio.
 * Si algo no coincide, el resultado obtenido se guarda en build/golden-diff.
 */
object Golden {
    const val SET = "alpha-3.9"
    private const val MAX_CHANGED_FRACTION = 0.005

    private val update = System.getProperty("nuvora.updateGoldens") == "true"
    private val outDir = File(System.getProperty("nuvora.goldenOut") ?: "build/golden-out", SET)
    private val diffDir = File(System.getProperty("nuvora.goldenDiff") ?: "build/golden-diff", SET)

    /** Devuelve null si coincide, o una descripción del problema. */
    fun checkImage(name: String, actual: Bitmap, tolerance: Int = 1): String? {
        if (update) {
            writePng(File(outDir, "$name.png"), actual)
            return null
        }
        val resource = "golden/$SET/$name.png"
        val expectedBitmap = javaClass.classLoader!!.getResourceAsStream(resource)?.use {
            BitmapFactory.decodeStream(it)
        } ?: return "$name: falta $resource (generar con -Pnuvora.updateGoldens=true)"

        val expected = Pixels.of(expectedBitmap)
        val got = Pixels.of(actual)
        if (expected.width != got.width || expected.height != got.height) {
            writePng(File(diffDir, "$name-obtenido.png"), actual)
            return "$name: tamaño ${got.width}x${got.height}, se esperaba ${expected.width}x${expected.height}"
        }
        var outOfTolerance = 0
        var changed = 0
        var maxDiff = 0
        for (i in expected.data.indices) {
            val p = expected.data[i]
            val q = got.data[i]
            var pixelMax = 0
            for (shift in intArrayOf(24, 16, 8, 0)) {
                val d = kotlin.math.abs(((p ushr shift) and 0xFF) - ((q ushr shift) and 0xFF))
                if (d > pixelMax) pixelMax = d
            }
            if (pixelMax > 0) changed++
            if (pixelMax > tolerance) outOfTolerance++
            if (pixelMax > maxDiff) maxDiff = pixelMax
        }
        // La tolerancia cubre ruido de redondeo aislado, no un desplazamiento sistemático:
        // si cambia más del 0,5 % de los píxeles, aunque sea en 1 nivel, es una regresión.
        val maxChanged = expected.data.size * MAX_CHANGED_FRACTION
        if (outOfTolerance > 0 || changed > maxChanged) {
            writePng(File(diffDir, "$name-obtenido.png"), actual)
            return "$name: $changed píxeles cambiados (máx. permitido ${maxChanged.toInt()}), " +
                "$outOfTolerance fuera de tolerancia (diferencia máx. $maxDiff, tolerancia $tolerance)"
        }
        return null
    }

    fun checkText(name: String, actual: String): String? {
        if (update) {
            File(outDir, "$name.txt").apply { parentFile?.mkdirs() }.writeText(actual)
            return null
        }
        val resource = "golden/$SET/$name.txt"
        val expected = javaClass.classLoader!!.getResourceAsStream(resource)?.use {
            it.readBytes().toString(Charsets.UTF_8)
        } ?: return "$name: falta $resource (generar con -Pnuvora.updateGoldens=true)"
        if (expected.trim() != actual.trim()) {
            File(diffDir, "$name-obtenido.txt").apply { parentFile?.mkdirs() }.writeText(actual)
            return "$name: el texto no coincide.\nEsperado:\n$expected\nObtenido:\n$actual"
        }
        return null
    }

    /** Falla con todas las diferencias juntas, para ver el alcance completo de un cambio. */
    fun assertAll(results: List<String?>) {
        val problems = results.filterNotNull()
        if (problems.isNotEmpty()) {
            throw AssertionError(
                "${problems.size} referencia(s) de $SET no coinciden:\n" + problems.joinToString("\n")
            )
        }
    }

    private fun writePng(file: File, bitmap: Bitmap) {
        file.parentFile?.mkdirs()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
