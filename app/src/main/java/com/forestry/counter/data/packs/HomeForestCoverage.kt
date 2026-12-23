package com.forestry.counter.data.packs

import android.database.sqlite.SQLiteDatabase
import com.forestry.counter.domain.location.ParcelFootprint
import com.forestry.counter.domain.location.ParcelGeometry
import com.forestry.counter.domain.model.Foret
import com.forestry.counter.domain.model.Parcelle
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonPrimitive
import org.locationtech.jts.geom.Geometry
import org.locationtech.jts.geom.Polygon
import org.locationtech.jts.geom.prep.PreparedGeometry
import org.locationtech.jts.geom.prep.PreparedGeometryFactory
import org.locationtech.jts.io.WKBReader
import org.locationtech.jts.operation.overlayng.OverlayNG
import org.locationtech.jts.operation.overlayng.OverlayNGRobust

/** Le libellé vient exclusivement de la formation cartographiée, jamais du nom du dossier. */
internal enum class HomeForestType {
    FEUILLUS, RESINEUX, MIXTE;

    companion object {
        private val hardwood = Regex("""\b(feuillus?|chenes?|hetres?|chataigniers?|robiniers?|peupleraies?|peupliers?|bouleaux?|frenes?)\b""")
        private val softwood = Regex("""\b(coniferes?|resineux|pins?|sapins?|epiceas?|douglas|melezes?|cedres?)\b""")

        fun classify(label: String): HomeForestType? {
            val text = OfflineForestryLayerStore.searchKey(label)
            if ("sans couvert" in text || "lande" in text || "indetermine" in text) return null
            val broad = hardwood.containsMatchIn(text)
            val conifer = softwood.containsMatchIn(text)
            return when {
                broad && conifer -> MIXTE
                broad -> FEUILLUS
                conifer -> RESINEUX
                else -> null
            }
        }
    }
}

internal data class HomeForestCoverage(val squareMetres: Map<HomeForestType, Double> = emptyMap()) {
    // Une différence inférieure au centimètre carré relève de la précision du calcul.
    val dominant: HomeForestType? get() {
        val max = squareMetres.values.maxOrNull() ?: return null
        return squareMetres.entries.singleOrNull { it.value > 0 && max - it.value < .0001 }?.key
    }
}

internal data class HomeForestDossier(val id: String, val contour: String?, val parcels: Map<String, List<String>>) {
    private fun project(raw: String): Geometry? = try {
        val source = if (raw.trimStart().startsWith("{")) ParcelGeometry.fromGeoJson(raw) else ParcelGeometry.fromWkt(raw)
        ParcelFootprint.lambertGeometry(source)
    } catch (_: IllegalArgumentException) {
        null
    }

    /** Le contour du dossier est prioritaire. À défaut, prendre ses seules parcelles lisibles. */
    fun projected(): List<Geometry> {
        contour?.let(::project)?.let { return listOf(it) }
        return parcels.values.mapNotNull { candidates -> candidates.firstNotNullOfOrNull(::project) }
    }
}

internal fun homeForestDossiers(forests: List<Foret>, parcels: List<Parcelle>): List<HomeForestDossier> {
    val byForest = parcels.filter { it.deletedAt == null && it.srid == 4326 }.groupBy { it.foretId ?: it.forestId }
    return forests.filter { it.deletedAt == null }.map { forest ->
        HomeForestDossier(forest.foretId, forest.shape, byForest[forest.foretId].orEmpty().associate {
            it.id to listOfNotNull(it.geometrieIgnWkt, it.shape).filter(String::isNotBlank).distinct()
        })
    }
}

/** Intersections en Lambert-93. Les fenêtres locales évitent de scanner tout le territoire
 * entre deux dossiers éloignés. L'union finale élimine aussi les doublons entre fenêtres. */
internal class HomeForestAreas(shapes: List<Geometry>, private val check: () -> Unit = {}) {
    private val windows = shapes.groupBy {
        val centre = it.envelopeInternal.centre()
        (centre.x / 10000).toInt() to (centre.y / 10000).toInt()
    }.values.map {
        check()
        PreparedGeometryFactory.prepare(if (it.size == 1) it.single() else OverlayNGRobust.union(it))
    }
    private val fragments = mutableMapOf<HomeForestType, MutableList<Geometry>>()
    private var points = 0L

    fun scan(db: SQLiteDatabase) {
        val reader = WKBReader()
        for (window in windows) {
            check()
            val e = window.geometry.envelopeInternal
            val bounds = doubleArrayOf(e.minX, e.minY, e.maxX, e.maxY)
            val complete = CompactPack.scan(db, "vegetation", bounds, 100, check) { data, geometry ->
                check()
                val label = Json.parseToJsonElement(data.decodeToString()).jsonPrimitive.content
                require(label.length <= 512)
                add(label, reader.read(geometry), window)
                true
            }
            require(complete)
        }
    }

    fun add(label: String, geometry: Geometry) {
        for (window in windows) add(label, geometry, window)
    }

    private fun add(label: String, geometry: Geometry, window: PreparedGeometry) {
        val type = HomeForestType.classify(label) ?: return
        points += geometry.numPoints
        require(points <= 500_000)
        if (!window.intersects(geometry)) return
        val cut = if (window.covers(geometry)) geometry
            else OverlayNGRobust.overlay(window.geometry, geometry, OverlayNG.INTERSECTION)
        for (index in 0 until cut.numGeometries) {
            val part = cut.getGeometryN(index)
            if (part is Polygon && part.area > 0.0) fragments.getOrPut(type) { mutableListOf() }.add(part)
        }
    }

    fun result() = HomeForestCoverage(fragments.mapValues { (_, parts) ->
        check()
        OverlayNGRobust.union(parts).area.also { require(it.isFinite()) }
    })
}
