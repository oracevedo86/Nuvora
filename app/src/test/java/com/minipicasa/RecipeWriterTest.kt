// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import android.content.Context
import android.net.Uri
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Cola de escritura de recetas: sin pérdidas, en orden y visible antes de escribirse. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecipeWriterTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val uri = Uri.parse("content://media/external/images/media/9")

    @After
    fun drain() = RecipeWriter.flushNow(context)

    @Test
    fun flushNowEscribeLoUltimoAlMomento() {
        for (i in 1..20) RecipeWriter.enqueue(context, uri, Recipe(brightness = i.toFloat()))
        RecipeWriter.flushNow(context)
        assertNull("nada pendiente", RecipeWriter.pending(uri))
        assertEquals(Recipe(brightness = 20f), RecipeStore(context).load(uri))
    }

    @Test
    fun loPendienteSeVeAntesDeEscribirse() {
        RecipeWriter.enqueue(context, uri, Recipe(warmth = 30f))
        val seen = RecipeWriter.pending(uri)
        // Puede haberse escrito ya en segundo plano; en ambos casos el valor visible es el nuevo.
        assertEquals(Recipe(warmth = 30f), seen ?: RecipeStore(context).load(uri))
    }

    @Test
    fun variasFotosNoSeMezclan() {
        val other = Uri.parse("content://media/external/images/media/10")
        RecipeWriter.enqueue(context, uri, Recipe(effect = 1))
        RecipeWriter.enqueue(context, other, Recipe(effect = 2))
        RecipeWriter.flushNow(context)
        assertEquals(1, RecipeStore(context).load(uri).effect)
        assertEquals(2, RecipeStore(context).load(other).effect)
    }

    @Test
    fun escriturasConcurrentesTerminanConLaUltima() {
        val pool = Executors.newFixedThreadPool(4)
        val done = CountDownLatch(200)
        for (i in 1..200) pool.execute {
            if (i % 25 == 0) RecipeWriter.flushNow(context)
            done.countDown()
        }
        for (i in 1..200) RecipeWriter.enqueue(context, uri, Recipe(brightness = i.toFloat()))
        done.await(10, TimeUnit.SECONDS)
        pool.shutdown()
        RecipeWriter.flushNow(context)
        assertEquals(Recipe(brightness = 200f), RecipeStore(context).load(uri))
    }
}
