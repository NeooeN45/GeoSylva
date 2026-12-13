package com.forestry.counter.presentation.screens.forestry

import android.content.res.AssetManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import java.io.IOException
import java.util.Locale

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

    // L’index fournit le taxon avec la citation des auteurs. La carte ne garde
    // que le binôme (ou l’hybride) et les crédits conservent le libellé complet.
    val nomLatin: String = taxon.trim().split(Regex("\\s+")).let { mots ->
        mots.take(if (mots.getOrNull(1) in listOf("×", "x")) 3 else 2).joinToString(" ")
    }
}

internal suspend fun chargerPhotosEssences(assets: AssetManager): Map<String, EssencePhoto> =
    withContext(Dispatchers.IO) {
        try {
            val catalog = assets.open("photos-essences/index.json").bufferedReader().use { JSONArray(it.readText()) }
            buildMap {
                for (i in 0 until catalog.length()) {
                    // Si une fiche est incomplète, ne pas priver les autres de leur visuel.
                    val entry = catalog.optJSONObject(i) ?: continue
                    val code = entry.optString("code").trim().uppercase(Locale.ROOT)
                    val fichier = entry.optString("fichier").trim()
                    val taxon = entry.optString("taxon").trim()
                    val auteur = entry.optString("auteur").trim()
                    val licence = entry.optString("licence").trim()
                    if (code.isBlank() || fichier.isBlank() || '/' in fichier || '\\' in fichier ||
                        taxon.isBlank() || auteur.isBlank() || licence.isBlank()) continue
                    put(code, EssencePhoto(
                        fichier = fichier,
                        taxon = taxon,
                        auteur = auteur,
                        licence = licence,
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
