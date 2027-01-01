package com.forestry.counter.data.packs

import android.content.res.AssetManager
import com.forestry.counter.domain.calculation.WoodDelivery
import com.forestry.counter.domain.calculation.WoodSettlement
import com.forestry.counter.domain.calculation.WoodUnit
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.*

/** Indice documentaire uniquement. Un repère de marché ne constitue jamais une offre de vente. */
@Serializable
internal data class HistoricalWoodRange(
    val id: String,
    val species: String, val product: String, val condition: String, val unit: WoodUnit,
    val low: Int, val high: Int, val delivery: WoodDelivery,
    val settlement: WoodSettlement? = null,
) {
    // Périmètres des libellés de ce bulletin. Le tri du technicien reste indépendant.
    fun concerns(code: String): Boolean = when (id.substringBefore('_')) {
        "oak" -> code in setOf("CHENE", "CH_SESSILE", "CH_PEDONCULE")
        "pine" -> code in setOf("PIN", "PIN_MARITIME", "PIN_SYLVESTRE", "PIN_NOIR_AUTR", "PIN_LARICIO")
        "douglas" -> code == "DOUGLAS_VERT" || code == "DOUGLAS"
        "chestnut" -> code == "CHATAIGNIER"
        // La trituration de résineux ne possède aucun prix propre à une essence.
        else -> false
    }
}

internal enum class MunicipalStatus { ACCEPTED, RECEIVED }

/** Décision ou recette publiée. Le montant ne donne ni position de vente ni prix unitaire. */
@Serializable
internal data class MunicipalSale(
    val place: String, val date: String, val status: MunicipalStatus,
    val totalEur: Int, val detail: String, val source: String,
)

@Serializable
internal data class DepartmentBulletin(
    val territoryId: String, val edition: String, val publisher: String, val source: String,
    val ranges: List<HistoricalWoodRange>, val sales: List<MunicipalSale>,
    val cogEdition: String, val communeCodes: List<String>,
) {
    fun benchmarks(code: String?, delivery: WoodDelivery): List<HistoricalWoodRange> =
        ranges.filter { it.delivery == delivery && (code == null || it.concerns(code)) }
}

@Serializable
private data class BulletinCatalog(
    val schema: Int, val boundariesSha256: String, val edition: String,
    val bulletins: List<DepartmentBulletin>,
)

/** Assemblage local par territoire. Les fichiers signés de cartes GSIE ne sont jamais réécrits. */
internal data class DepartmentTimberPack(
    val territoryId: String,
    val name: String,
    val mapEdition: String,
    val geometry: JsonObject,
    val bulletin: DepartmentBulletin?,
) {
    companion object {
        const val ATTRIBUTION = "© IGN · ADMIN EXPRESS COG CARTO PE 2026 · Licence Ouverte 2.0"
        private const val SHA = "3f25bf4c7b21d62b49ed6368b50f25ddbc6aa04fb4f62220f12d48e988860687"
        private const val MAP_EDITION = "2026"
        // Extraits datés de Fibois, deux pièces municipales et codes Insee du 24, revus le 30/12/2026.
        private const val REVIEWED_BULLETIN = "d3d7b6c1d4306e99d3a04b8db5e2793d36e54228289a9237ba3fa80ed9678b9f"
        private fun sha(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

        /** Le catalogue ne peut être chargé que depuis les ressources de l'application. */
        suspend fun load(assets: AssetManager, commune: String?, department: String?): DepartmentTimberPack? =
            withContext(Dispatchers.IO) {
                val regions = assets.open(AdministrativeTerritoryCoverage.ASSET_PATH).use(AdministrativeTerritoryCoverage::read)
                val bytes = assets.open("packs/departments.geojson").use { it.readBytes() }
                val economics = try {
                    assets.open("packs/wood-market-v1.json").bufferedReader().use { it.readText() }
                } catch (_: java.io.IOException) { "" }
                select(bytes, regions, economics, commune, department)
            }

        internal fun select(
            bytes: ByteArray, regions: Map<String, Set<String>>, economics: String, commune: String?, department: String?,
        ): DepartmentTimberPack? {
            require(sha(bytes) == SHA)
            val localities = Json.parseToJsonElement(bytes.toString(Charsets.UTF_8)).jsonObject
                .getValue("features").jsonArray.map { it.jsonObject }
            val ids = localities.map { it.getValue("id").jsonPrimitive.content }
            require(ids.size == 101 && ids.toSet() == regions.values.flatten().toSet())
            val insee = commune?.trim()?.uppercase()?.takeIf { it.matches(Regex("([0-9]{2}|2[AB])[0-9]{3}")) }
            val fromCode = insee?.take(if (insee.startsWith("97")) 3 else 2)
            val label = department?.trim()?.takeIf { it.isNotBlank() }
            val fromForest = label?.let { text ->
                localities.singleOrNull { f ->
                    val p = f.getValue("properties").jsonObject
                    val code = p.getValue("code").jsonPrimitive.content
                    val name = p.getValue("name").jsonPrimitive.content
                    text.equals(name, true) || text.equals(code, true) ||
                        text.equals("$code - $name", true) || text.equals("$name ($code)", true)
                }?.getValue("id")?.jsonPrimitive?.content
            }
            if (fromCode != null && fromForest != null && fromForest != "department:$fromCode") return null
            val id = fromCode?.let { "department:$it" } ?: fromForest ?: return null
            val area = localities.singleOrNull { it.getValue("id").jsonPrimitive.content == id } ?: return null
            val properties = area.getValue("properties").jsonObject
            require(properties.getValue("territory_id").jsonPrimitive.content == id)
            // Le département déclaré est requis. Si la commune est renseignée, contrôler aussi le COG.
            val locationConsistent = fromForest == id && (commune.isNullOrBlank() || fromCode != null)
            val bulletin = if (locationConsistent) reviewedBulletin(economics, id, ids)?.takeIf {
                insee == null || insee in it.communeCodes
            } else null
            return DepartmentTimberPack(id, properties.getValue("name").jsonPrimitive.content, MAP_EDITION,
                area.getValue("geometry").jsonObject, bulletin)
        }

        private fun reviewedBulletin(economics: String, id: String, ids: List<String>): DepartmentBulletin? {
            if (sha(economics.replace("\r\n", "\n").trim().toByteArray()) != REVIEWED_BULLETIN) return null
            val index = Json.decodeFromString<BulletinCatalog>(economics)
            if (index.schema != 1 || index.boundariesSha256 != SHA || index.edition != MAP_EDITION) return null
            if (index.bulletins.distinctBy { it.territoryId }.size != index.bulletins.size) return null
            return index.bulletins.singleOrNull { it.territoryId == id }?.takeIf { b ->
                b.territoryId in ids && b.edition.isNotBlank() && b.publisher.isNotBlank() &&
                    b.source.startsWith("https://") && b.ranges.isNotEmpty() &&
                    b.cogEdition == "2026-01-01" && b.communeCodes.toSet().size == 503 &&
                    b.ranges.distinctBy { it.id }.size == b.ranges.size &&
                    b.sales.all { it.totalEur > 0 && it.source.startsWith("https://www.saint-aulaye.com/") } &&
                    b.ranges.all { it.low >= 0 && it.high >= it.low && it.settlement == null &&
                        it.species.isNotBlank() && it.product.isNotBlank() && it.condition.isNotBlank() }
            }
        }
    }
}
