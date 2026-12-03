// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 oracevedo86
package com.minipicasa

import android.content.Context
import android.net.Uri
import android.util.Log
import org.json.JSONObject

/**
 * Almacén de recetas: única puerta de lectura y escritura.
 *
 * - "recipes_v2": recetas en formato v2 (JSON), con la URI de la foto como clave.
 * - "recipes": formato heredado. Nunca se modifica ni se borra: es la copia de respaldo.
 * - "recipes_unreadable": copia literal de lo que no se pudo leer, para recuperarlo.
 * - "recipes_backup": copia de una receta de una versión futura antes de sobrescribirla.
 *
 * La migración es perezosa (al leer cada foto), idempotente (una receta ya migrada no se
 * vuelve a migrar) y no destructiva (el texto heredado queda en "recipes" y en "meta.legacy").
 */
class RecipeStore(
    private val context: Context,
    /** Orientación EXIF de la foto, o null si ahora no se puede leer (sin permiso, tarjeta retirada…). */
    private val exifOrientationOf: (Uri) -> Int? = { uri ->
        try {
            ExifOrientation.read(context, uri)
        } catch (error: Exception) {
            Log.w(TAG, "No se pudo leer la orientación EXIF de $uri", error)
            null
        }
    }
) {

    companion object {
        const val PREFS_V2 = "recipes_v2"
        const val PREFS_LEGACY = "recipes"
        const val PREFS_UNREADABLE = "recipes_unreadable"
        const val PREFS_BACKUP = "recipes_backup"
        private const val TAG = "Nuvora"
    }

    private val v2 get() = context.getSharedPreferences(PREFS_V2, Context.MODE_PRIVATE)
    private val legacy get() = context.getSharedPreferences(PREFS_LEGACY, Context.MODE_PRIVATE)
    private val unreadable get() = context.getSharedPreferences(PREFS_UNREADABLE, Context.MODE_PRIVATE)
    private val backup get() = context.getSharedPreferences(PREFS_BACKUP, Context.MODE_PRIVATE)

    private class Resolved(val recipe: Recipe, val stored: JSONObject?)

    fun load(uri: Uri): Recipe = resolve(uri).recipe

    fun has(uri: Uri): Boolean = load(uri) != Recipe()

    fun save(uri: Uri, recipe: Recipe) {
        val key = uri.toString()
        var base = resolve(uri).stored
        if (base == null) {
            val raw = legacy.getString(key, null)
            // Nada que conservar y nada que ocultar: no se escribe nada.
            if (raw == null && recipe == Recipe()) {
                v2.edit().remove(key).apply()
                return
            }
            // Receta heredada aún sin migrar (p. ej. foto no disponible): se guarda su texto en meta.
            if (raw != null) base = JSONObject().put("meta", JSONObject().put("origin", "legacy-unmigrated").put("legacy", raw))
        } else if (base.optInt("v", RecipeCodec.VERSION) > RecipeCodec.VERSION) {
            keepCopy(backup, key, base.toString())
        }
        // Una receta neutra se guarda como v2 sin ajustes: así la heredada no "reaparece".
        v2.edit().putString(key, RecipeCodec.encode(recipe, base).toString()).apply()
    }

    private fun resolve(uri: Uri): Resolved {
        val key = uri.toString()
        v2.getString(key, null)?.let { text ->
            val json = RecipeCodec.parse(text)
            val decoded = json?.let { RecipeCodec.decode(it) }
            if (json != null && decoded != null) return Resolved(decoded.recipe, json)
            keepCopy(unreadable, "v2:$key", text)
            Log.w(TAG, "Receta v2 ilegible para $key; se conserva una copia")
        }
        val raw = legacy.getString(key, null) ?: return Resolved(Recipe(), null)
        return migrate(uri, key, raw)
    }

    private fun migrate(uri: Uri, key: String, raw: String): Resolved {
        val parsed = LegacyRecipeFormat.decode(raw)
        if (parsed == null) {
            keepCopy(unreadable, "legacy:$key", raw)
            Log.w(TAG, "Receta heredada ilegible para $key; se conserva una copia")
            return Resolved(Recipe(), null)
        }
        var recipe = parsed.recipe
        val meta = JSONObject().put("origin", "legacy-${parsed.fieldCount}").put("legacy", raw)

        if (LegacyGeometry.hasGeometry(recipe)) {
            // Sin la foto no se puede saber si necesita compensación: no se migra todavía.
            val exif = exifOrientationOf(uri) ?: return Resolved(recipe, null)
            val authoring = LegacyGeometry.authoringFor(parsed.fieldCount)
            LegacyGeometry.oldPreview(exif, authoring)?.let { oldPreview ->
                val compensated = LegacyGeometry.compensate(recipe, oldPreview)
                meta.put(
                    "exifCompensation",
                    JSONObject()
                        .put("orientation", exif)
                        .put("authoring", authoring.id)
                        .put("assumed", parsed.fieldCount > 12)
                        .put("previousTurns", recipe.turns)
                        .put("previousFlipH", recipe.flipHorizontal)
                )
                recipe = compensated
            }
        }
        val json = RecipeCodec.encode(recipe).put("meta", meta)
        v2.edit().putString(key, json.toString()).apply()
        return Resolved(recipe, json)
    }

    /** Guarda una copia sin sobrescribir nunca otra distinta. */
    private fun keepCopy(prefs: android.content.SharedPreferences, key: String, value: String) {
        val existing = prefs.getString(key, null)
        when {
            existing == null -> prefs.edit().putString(key, value).apply()
            existing == value -> Unit
            else -> {
                val alt = "$key#${Integer.toHexString(value.hashCode())}"
                if (prefs.getString(alt, null) != value) prefs.edit().putString(alt, value).apply()
            }
        }
    }
}
