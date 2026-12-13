package com.forestry.counter.data.packs

import android.content.res.AssetManager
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
    val species: String, val product: String, val condition: String, val unit: WoodUnit,
    val low: Int, val high: Int,
)

@Serializable
internal data class DepartmentBulletin(
    val territoryId: String, val edition: String, val publisher: String, val source: String,
    val ranges: List<HistoricalWoodRange>,
)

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
        private fun sha(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

        /** Le catalogue ne peut être chargé que depuis les ressources de l'application. */
        suspend fun load(assets: AssetManager, commune: String?, department: String?): DepartmentTimberPack? =
            withContext(Dispatchers.IO) {
                val regions = assets.open(AdministrativeTerritoryCoverage.ASSET_PATH).use(AdministrativeTerritoryCoverage::read)
                val bytes = assets.open("packs/departments.geojson").use { it.readBytes() }
                val economics = assets.open("packs/wood-market-v1.json").bufferedReader().use { it.readText() }
                select(bytes, regions, economics, commune, department)
            }

        internal fun select(
            bytes: ByteArray, regions: Map<String, Set<String>>, economics: String, commune: String?, department: String?,
        ): DepartmentTimberPack? {
            require(sha(bytes) == SHA)
            val index = Json.decodeFromString<BulletinCatalog>(economics)
            require(index.schema == 1 && index.boundariesSha256 == SHA && index.edition == "2026")
            val localities = Json.parseToJsonElement(bytes.toString(Charsets.UTF_8)).jsonObject
                .getValue("features").jsonArray.map { it.jsonObject }
            val ids = localities.map { it.getValue("id").jsonPrimitive.content }
            require(ids.size == 101 && ids.toSet() == regions.values.flatten().toSet())
            require(index.bulletins.map { it.territoryId }.distinct().size == index.bulletins.size)
            for (b in index.bulletins) {
                require(b.territoryId in ids && b.edition.isNotBlank() && b.publisher.isNotBlank() &&
                    b.source.startsWith("https://") && b.ranges.isNotEmpty())
                require(b.ranges.all { it.low >= 0 && it.high >= it.low &&
                    it.species.isNotBlank() && it.product.isNotBlank() && it.condition.isNotBlank() })
            }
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
            return DepartmentTimberPack(id, properties.getValue("name").jsonPrimitive.content, index.edition,
                area.getValue("geometry").jsonObject, index.bulletins.singleOrNull { it.territoryId == id })
        }
    }
}
