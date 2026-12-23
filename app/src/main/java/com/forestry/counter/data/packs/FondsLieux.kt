package com.forestry.counter.data.packs

import android.database.sqlite.SQLiteDatabase
import com.forestry.counter.domain.location.Lambert93Converter
import com.mapbox.geojson.Point
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonPrimitive
import org.locationtech.jts.io.WKBReader

/** Le même toponyme peut figurer sur plusieurs communes et plusieurs géométries. */
internal data class NomDuPack(val bloc: Long, val rang: Int, val nom: String, val recherche: String)
internal data class LieuDuPack(val id: String, val nom: String, val point: Point, val foret: Boolean = false)

internal class IndexDesLieux(
    val noms: List<NomDuPack>, val partiel: Boolean,
    val packId: String, val version: String, val empreinte: String?,
) {
    fun chercher(texte: String, limite: Int = 24): List<NomDuPack> {
        val mots = motsDuLieu(texte)
        if (mots.length < 2) return emptyList()
        val termes = mots.split(' ')
        return noms.asSequence().filter { entree -> termes.all { it in entree.recherche } }
            .sortedWith(compareBy<NomDuPack> { it.recherche != mots }
                .thenBy { !it.recherche.startsWith(mots) }.thenBy { it.recherche.length }.thenBy { it.recherche })
            .take(limite.coerceIn(0, 40)).toList()
    }
}

private val separateurLieu = Regex("[^a-z0-9]+")
private fun motsDuLieu(texte: String) = OfflineForestryLayerStore.searchKey(texte)
    .replace("œ", "oe").replace(separateurLieu, " ").trim()

/**
 * Index temporaire de libellés, sans copie des géométries. Une page de 24 blocs reste sous
 * 24 Mo décompressés et chaque bloc est libéré avant le suivant. L'index ne quitte pas la carte.
 */
internal fun indexDesLieux(
    db: SQLiteDatabase, id: String, version: String, empreinte: String?, verifier: () -> Unit,
): IndexDesLieux {
    val noms = ArrayList<NomDuPack>()
    var dernier = Long.MIN_VALUE
    var octets = 0L
    var incomplet = false
    val sql = """SELECT b.id,b.n,b.sz,c.data FROM blocks b JOIN contents c ON b.id=c.id
        WHERE b.layer='lieux' AND b.id>? ORDER BY b.id LIMIT 24"""
    // Le nombre de blocs varie avec la complexité des géométries, même à nombre de noms égal.
    // Les limites de mémoire et de lignes bornent le parcours, sans couper les 2 436 blocs du 24.
    var lignesLues = 0L
    while (true) {
        verifier()
        var lus = 0
        db.rawQuery(sql, arrayOf(dernier.toString())).use { lignes ->
            while (lignes.moveToNext()) {
                verifier()
                dernier = lignes.getLong(0)
                val taille = lignes.getInt(2)
                val compte = lignes.getInt(1)
                require(compte in 1..256 && taille > 0)
                lignesLues += compte
                octets += taille
                if (octets > 128L * 1024 * 1024 || lignesLues > 100_000) {
                    return IndexDesLieux(noms, true, id, version, empreinte)
                }
                val brut = CompactPack.inflate(lignes.getBlob(3), taille)
                var rang = 0
                CompactPack.read(brut, compte, null, 100) { donnees, _ ->
                    val nom = Json.parseToJsonElement(donnees.decodeToString()).jsonPrimitive.content.trim()
                    if (nom.isNotEmpty() && nom.length <= 180) noms.add(NomDuPack(dernier, rang, nom, motsDuLieu(nom)))
                    else incomplet = true
                    rang++
                    true
                }
                lus++
            }
        }
        if (lus < 24) break
    }
    return IndexDesLieux(noms, incomplet, id, version, empreinte)
}

/** Relecture dans le pack actif. Le point intérieur n’est pas assimilé à un accès routier. */
internal fun positionsDesLieux(db: SQLiteDatabase, liste: List<NomDuPack>, verifier: () -> Unit): List<LieuDuPack> {
    require(liste.size <= 40)
    val resultat = mutableMapOf<NomDuPack,LieuDuPack>()
    val lecteur = WKBReader()
    val sql = """SELECT b.n,b.sz,c.data FROM blocks b JOIN contents c ON b.id=c.id
        WHERE b.layer='lieux' AND b.id=?"""
    for ((id, lieux) in liste.groupBy { it.bloc }) {
        verifier()
        val cibles = lieux.associateBy { it.rang }
        db.rawQuery(sql, arrayOf(id.toString())).use { lignes ->
            if (!lignes.moveToFirst()) return@use
            val brut = CompactPack.inflate(lignes.getBlob(2), lignes.getInt(1))
            var rang = 0
            CompactPack.read(brut, lignes.getInt(0), null, 100) { donnees, forme ->
                val cible = cibles[rang++] ?: return@read true
                verifier()
                if (Json.parseToJsonElement(donnees.decodeToString()).jsonPrimitive.content.trim() != cible.nom)
                    return@read true
                val point = lecteur.read(forme).interiorPoint
                if (!point.isEmpty) {
                    val (x,y) = Lambert93Converter.toWGS84(point.x,point.y)
                    if (Lambert93Converter.isInFranceMetro(x,y))
                        resultat[cible] = LieuDuPack("$id-" + cible.rang, cible.nom, Point.fromLngLat(x,y))
                }
                true
            }
        }
    }
    return liste.mapNotNull(resultat::get)
}
