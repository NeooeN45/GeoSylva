package com.forestry.counter.data.packs

import android.content.Context
import com.forestry.counter.domain.location.*
import com.forestry.counter.domain.model.Parcelle
import java.io.File
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import org.locationtech.jts.geom.Geometry

internal enum class ParcelLayer(val id: String) {
    CADASTRE("cadastre"), FORESTS("public_forests"), ONF("onf_parcels")
}

internal data class ParcelOverlap(
    val id: String, val label: String, val area: Double,
    val municipality: String?, val insee: String?, val department: String?,
    val sheet: String?, val registeredArea: Double?, val forest: String?,
)

internal data class ParcelLayerInfo(
    val available: Boolean = false, val failed: Boolean = false, val limited: Boolean = false,
    val excluded: Int = 0, val coverage: Double? = null,
    val items: List<ParcelOverlap> = emptyList(), val sources: List<String> = emptyList(),
)

internal data class ParcelMapInfo(
    val footprint: ParcelFootprint? = null, val relief: ParcelRelief? = null,
    val layers: Map<ParcelLayer, ParcelLayerInfo> = emptyMap(),
    val departments: Map<String, String> = emptyMap(),
    val territorialMatch: String? = null, val failed: Boolean = false,
    val context: ParcelContext? = null,
) {
    val cadastre get() = layers[ParcelLayer.CADASTRE] ?: ParcelLayerInfo()
    // Ne jamais affecter une commune unique à un contour partagé ou à une lecture partielle.
    val locality: ParcelOverlap? get() {
        val records = cadastre.items
        if (cadastre.limited || cadastre.failed || records.isEmpty() || (cadastre.coverage ?: 0.0) !in 95.0..100.0) return null
        val code = records.first().insee ?: return null
        if (!records.all { it.insee == code }) return null
        val cog = context?.field?.communes
        if (cog != null) return records.first().copy(municipality = cog[code] ?: return null)
        return records.firstOrNull { !it.municipality.isNullOrBlank() }
    }
}

/** La fenêtre SQLite présélectionne des candidats. Seuls les recouvrements surfaciques restent. */
internal suspend fun ParcelFootprint.overlaps(result: OfflineForestryResult): ParcelLayerInfo {
    val fragments = mutableListOf<Geometry>()
    val items = mutableListOf<ParcelOverlap>()
    var limited = result.truncated || !result.fullyCovered || result.unavailableSourceIds.isNotEmpty()
    var points = 0
    val sources = linkedSetOf<String>()
    for (feature in result.features) {
        coroutineContext.ensureActive()
        sources += listOf(feature.packId + " · " + feature.packVersion, feature.sourceEdition, feature.attribution)
            .joinToString(" · ")
        try {
            val part = intersect(ParcelGeometry.fromGeoJson(feature.geometryGeoJson)) ?: continue
            points += part.numPoints
            if (points > 100_000) {
                limited = true
                break
            }
            val props = Json.parseToJsonElement(feature.propertiesJson).jsonObject
            fun field(key: String) = (props[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty)
            val label = listOfNotNull(field("section"), field("numero")).joinToString(" · ")
                .ifBlank { feature.name ?: feature.sourceFeatureId }
            val registered = (field("contenance") ?: field("Shape__Area"))?.toDoubleOrNull()
                ?.takeIf { it.isFinite() && it > 0.0 }
            items += ParcelOverlap(
                feature.sourceFeatureId, label, part.area, field("nom_com"), field("code_insee"),
                field("code_dep") ?: field("cinse_dep"), field("feuille"), registered, field("llib_frt"),
            )
            fragments += part
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            limited = true
        }
    }
    val ratio = try { coverage(fragments) } catch (_: RuntimeException) { limited = true; null }
    return ParcelLayerInfo(
        available = result.layerAvailable, limited = limited && result.layerAvailable,
        excluded = result.unavailableSourceIds.size, coverage = ratio.takeIf { result.layerAvailable },
        items = items.sortedWith(compareByDescending<ParcelOverlap> { it.area }.thenBy { it.id }),
        sources = sources.toList(),
    )
}

/** Lecture locale uniquement. Les données de la fiche ne sortent pas de l’appareil. */
internal class ParcelInfoSource(context: Context) {
    private val app = context.applicationContext

    suspend fun load(parcel: Parcelle, allowOnf: Boolean): ParcelMapInfo = withContext(Dispatchers.IO) {
        var failure = false
        suspend fun <T> optional(block: suspend () -> T): T? = try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failure = true
            null
        }
        val names = optional {
            app.assets.open(AdministrativeTerritoryCoverage.ASSET_PATH).use(AdministrativeTerritoryCoverage::departmentNames)
        }.orEmpty()
        val footprint = optional { ParcelFootprint.read(parcel) }
            ?: return@withContext ParcelMapInfo(departments = names, failed = failure)
        val store = optional { OfflineForestryLayerStore(app) }
        val layers = mutableMapOf<ParcelLayer, ParcelLayerInfo>()
        for (layer in ParcelLayer.entries) {
            ensureActive()
            if (layer == ParcelLayer.ONF && !allowOnf) continue
            layers[layer] = optional {
                val reader = requireNotNull(store)
                val result = when (layer) {
                    ParcelLayer.FORESTS -> reader.loadForests(footprint.bounds, 500)
                    else -> reader.loadParcels(footprint.bounds, layer.id, 500)
                }
                footprint.overlaps(result)
            } ?: ParcelLayerInfo(failed = true)
        }
        val code = optional {
            val (lon, lat) = footprint.inside
            AdministrativeTerritoryCoverage.departmentAt(app.assets, lon, lat)
        }
        val context = optional { store?.contextFor(footprint, code) }
        val relief = if (context == null) optional {
            val dirs = listOfNotNull(File(app.filesDir, "dem"), app.getExternalFilesDir(null)?.let { File(it, "dem") })
            ParcelReliefReader(dirs).read(footprint)
        } else context.relief
        ParcelMapInfo(footprint, relief, layers, names, code, failure, context)
    }
}
