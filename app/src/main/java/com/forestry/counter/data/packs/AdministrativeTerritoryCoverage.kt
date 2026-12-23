package com.forestry.counter.data.packs

import java.io.InputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import kotlinx.serialization.json.*

/** Relations territoriales du snapshot IGN embarqué, jamais une liste de packs publiés. */
internal object AdministrativeTerritoryCoverage {
    /** Repère indicatif du point intérieur. Ne détermine ni la commune ni une référence cadastrale. */
    fun departmentAt(assets: android.content.res.AssetManager, lon: Double, lat: Double): String? {
        val bytes = assets.open("packs/departments.geojson").use { it.readBytes() }
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        require(digest == "3f25bf4c7b21d62b49ed6368b50f25ddbc6aa04fb4f62220f12d48e988860687")
        val point = com.forestry.counter.domain.location.ParcelBounds(lon, lat, lon, lat)
        val features = Json.parseToJsonElement(bytes.toString(Charsets.UTF_8)).jsonObject.getValue("features").jsonArray
        return features.singleOrNull { feature ->
            OfflineForestryLayerStore.territoryCoversBounds(feature.jsonObject.getValue("geometry").jsonObject, point)
        }?.jsonObject?.getValue("properties")?.jsonObject?.getValue("code")?.jsonPrimitive?.content
    }

    const val ASSET_PATH = "packs/departments-labels.geojson"
    private const val SHA256 = "109a9c4a409d918d5f5faa8c23bd873d94957665276e789087524cfac0e238f2"
    private const val MAX_BYTES = 128 * 1024

    private fun verifiedFeatures(input: InputStream): JsonArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            require(output.size() + count <= MAX_BYTES) { "Référentiel territorial trop volumineux" }
            output.write(buffer, 0, count)
        }
        val bytes = output.toByteArray()
        require(bytes.size <= MAX_BYTES && MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) } == SHA256) { "Référentiel territorial IGN non reconnu" }
        val collection = Json.parseToJsonElement(bytes.toString(Charsets.UTF_8)).jsonObject
        require(collection.getValue("type").jsonPrimitive.content == "FeatureCollection")
        return collection.getValue("features").jsonArray
    }

    fun departmentNames(input: InputStream): Map<String, String> =
        verifiedFeatures(input).associate { feature ->
            val properties = feature.jsonObject.getValue("properties").jsonObject
            properties.getValue("code").jsonPrimitive.content to properties.getValue("name").jsonPrimitive.content
        }.also { require(it.size == 101) }

    fun read(input: InputStream): Map<String, Set<String>> {
        val byRegion = linkedMapOf<String, MutableSet<String>>()
        val seen = mutableSetOf<String>()
        for (value in verifiedFeatures(input)) {
            val feature = value.jsonObject
            val properties = feature.getValue("properties").jsonObject
            val department = properties.getValue("territory_id").jsonPrimitive.content
            val region = "region:${properties.getValue("region_code").jsonPrimitive.content}"
            require(department.startsWith("department:") && feature.getValue("id").jsonPrimitive.content == department && seen.add(department))
            byRegion.getOrPut(region) { linkedSetOf() }.add(department)
        }
        require(seen.size == 101 && byRegion.size == 18)
        return byRegion.mapValues { (_, departments) -> departments.toSet() }
    }
}
