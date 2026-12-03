// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import android.content.Context
import android.net.Uri

// Acceso síncrono a recetas (pruebas y código que ya está fuera del hilo principal).
// Las pantallas usan las variantes en segundo plano de RecipeAutosave.kt.

// Formato, migración y copias de seguridad: RecipeStore.kt.

fun loadRecipe(context: Context, uri: Uri): Recipe = RecipeStore(context).load(uri)

fun saveRecipe(context: Context, uri: Uri, recipe: Recipe) = RecipeStore(context).save(uri, recipe)

fun hasRecipe(context: Context, uri: Uri): Boolean = RecipeStore(context).has(uri)
