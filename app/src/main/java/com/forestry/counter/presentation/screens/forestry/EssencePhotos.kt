package com.forestry.counter.presentation.screens.forestry

import android.content.res.AssetManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import java.io.IOException

internal data class EssencePhoto(
    val fichier: String,
    val taxon: String,
    val auteur: String,
    val licence: String,
    val licenceUrl: String,
    val source: String,
    val note: String,
) {
    val uri: String get() = "file:///android_asset/photos-essences/$fichier"
}

internal suspend fun chargerPhotosEssences(assets: AssetManager): Map<String, EssencePhoto> =
    withContext(Dispatchers.IO) {
        try {
            val catalog = assets.open("photos-essences/index.json").bufferedReader().use { JSONArray(it.readText()) }
            buildMap {
                for (i in 0 until catalog.length()) {
                    val entry = catalog.getJSONObject(i)
                    put(entry.getString("code"), EssencePhoto(
                        fichier = entry.getString("fichier"),
                        taxon = entry.getString("taxon"),
                        auteur = entry.getString("auteur"),
                        licence = entry.getString("licence"),
                        licenceUrl = entry.optString("licenceUrl"),
                        source = entry.optString("source"),
                        note = entry.optString("note"),
                    ))
                }
            }
        } catch (_: IOException) {
            emptyMap()
        } catch (_: JSONException) {
            emptyMap()
        }
    }
