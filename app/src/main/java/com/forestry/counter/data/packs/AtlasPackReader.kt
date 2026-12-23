package com.forestry.counter.data.packs

import android.database.sqlite.SQLiteDatabase
import com.forestry.counter.domain.location.Lambert93Converter
import com.forestry.counter.domain.location.ParcelBounds
import com.forestry.counter.domain.location.ParcelGeometry
import com.forestry.counter.domain.location.terrainSample
import com.mapbox.geojson.Feature
import com.mapbox.geojson.MultiLineString
import com.mapbox.geojson.MultiPolygon
import com.mapbox.geojson.Point
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.*
import org.locationtech.jts.geom.Coordinate
import org.locationtech.jts.geom.Envelope
import org.locationtech.jts.geom.Geometry
import org.locationtech.jts.geom.GeometryFactory
import org.locationtech.jts.geom.LineString
import org.locationtech.jts.geom.Polygon
import org.locationtech.jts.io.WKBReader
import org.locationtech.jts.simplify.DouglasPeuckerSimplifier
import kotlin.math.*

internal val atlasKeys = setOf("onf_parcels", "cadastre", "public_forests", "lieux", "routes",
    "eau", "plans_eau", "ser", "vegetation", "anciennete", "zonages", "relief", "porteur", "skidder")

internal fun canReadAtlasLayer(key: String, onf: Boolean) =
    key in atlasKeys && (key != "onf_parcels" || onf)

internal data class AtlasItem(
    val geometry: com.mapbox.geojson.Geometry,
    val name: String = "",
    val band: Int = 0,
    val anchor: Point? = null,
    val hectares: Double? = null,
    val bounds: ParcelBounds? = null,
    val id: String = name,
)

internal data class AtlasLayer(
    val items: List<AtlasItem> = emptyList(),
    val limited: Boolean = false,
    val failed: Boolean = false,
    val credit: String = "",
)

internal fun slopeBand(slope: Double?): Int? =
    slope?.takeIf { it.isFinite() && it >= 0 }?.let { min(4, (it / 10).toInt()) }

internal fun vegetationBand(label: String): Int {
    val name = label.lowercase()
    return when {
        "lande" in name || "sans couvert" in name -> 4
        "ouverte" in name -> 3
        "feuillu" in name && "conifère" in name -> 2
        listOf("pin ", "pins ", "conifère", "sapin", "douglas", "épicéa").any(name::contains) -> 1
        else -> 0
    }
}

internal fun projectedWindow(bounds: ParcelBounds): DoubleArray {
    val corners = listOf(bounds.west, bounds.east).flatMap { x ->
        listOf(bounds.south, bounds.north).map { y -> Lambert93Converter.toL93(x, y) }
    }
    return doubleArrayOf(corners.minOf { it.first } - 1, corners.minOf { it.second } - 1,
        corners.maxOf { it.first } + 1, corners.maxOf { it.second } + 1)
}

internal fun atlasParcel(shape: ParcelGeometry, name: String, id: String, ha: Double? = null): AtlasItem {
    val geometry = requireNotNull(Feature.fromJson(
        """{"type":"Feature","properties":{},"geometry":${shape.toGeoJson()}}""").geometry())
    val label = org.locationtech.jts.io.WKTReader().read(shape.toWkt()).interiorPoint
    return AtlasItem(geometry, name, anchor = Point.fromLngLat(label.x, label.y),
        hectares = ha ?: shape.areaSquareMetres / 10000, bounds = shape.bounds, id = id)
}

/** Requêtes d’affichage dans une fenêtre bornée. Aucun enregistrement de terrain n’est modifié. */
internal class AtlasPackReader(
    private val db: SQLiteDatabase,
    private val manifest: AdministrativeManifest,
    private val bounds: ParcelBounds,
    private val check: () -> Unit,
) {
    private val box = projectedWindow(bounds)
    private val window = Envelope(box[0], box[2], box[1], box[3])
    private val clip = GeometryFactory().toGeometry(window)
    private val raw = doubleArrayOf(bounds.west, bounds.south, bounds.east, bounds.north)
    private val tolerance = max(0.25, window.width / 1800)
    private val wkb = WKBReader()

    fun read(keys: Set<String>): Map<String, AtlasLayer> =
        manifest.layers.filter { it.layer in keys }.associate { source ->
            check()
            val layer = try {
                when (source.layer) {
                    "onf_parcels", "cadastre", "public_forests" -> parcels(source.layer)
                    "relief", "porteur", "skidder" -> raster(source.layer)
                    else -> vector(source.layer)
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { AtlasLayer(failed = true) }
            source.layer to layer.copy(credit = source.attribution + " · " + source.sourceEdition + " · " + source.licence)
        }

    private fun parcels(key: String): AtlasLayer {
        val result = mutableListOf<AtlasItem>()
        var count = 0
        val complete = CompactPack.scan(db, key, raw, 10_000_000, check) { data, geom ->
            check()
            if (result.size >= 1600 || count > 110_000) return@scan false
            val props = Json.parseToJsonElement(data.decodeToString()).jsonObject
            fun field(k: String) = props[k]?.jsonPrimitive?.content.orEmpty()
            if (field("repare") == "true" || field("quarantaine") == "true" || field("ccod_prf") == "INFRA")
                return@scan true
            val name = when (key) {
                "cadastre" -> field("idu")
                "onf_parcels" -> field("ccod_prf")
                else -> field("llib_frt")
            }
            val json = if (key == "cadastre") CompactPack.geometry(geom) else geom.decodeToString()
            val item = try {
                val shape = ParcelGeometry.fromGeoJson(json)
                atlasParcel(shape, name, field("reference").ifEmpty { name })
            } catch (_: IllegalArgumentException) { return@scan true }
            count += json.length / 20
            result.add(item)
            true
        }
        return AtlasLayer(result, limited = !complete)
    }

    private fun vector(key: String): AtlasLayer {
        val items = mutableListOf<AtlasItem>()
        var points = 0
        val complete = CompactPack.scan(db, key, box, 100, check) { data, geom ->
            check()
            if (points > 120_000 || items.size > 2000) return@scan false
            val label = Json.parseToJsonElement(data.decodeToString()).jsonPrimitive.content
            val shape = wkb.read(geom)
            if (!shape.envelopeInternal.intersects(window)) return@scan true
            val cut = if (window.contains(shape.envelopeInternal)) shape else clip.intersection(shape)
            if (cut.isEmpty) return@scan true
            val small = DouglasPeuckerSimplifier.simplify(cut, tolerance)
            if (small.isEmpty) return@scan true
            points += small.numPoints
            val lines = key == "routes" || key == "eau"
            val g = mapGeometry(small, lines) ?: return@scan true
            val band = when (key) {
                "vegetation" -> vegetationBand(label)
                "anciennete" -> when { "ancienne" in label -> 0; "récente" in label || "recente" in label -> 1; else -> 2 }
                "routes" -> when { label.startsWith("Route") -> 0; label.startsWith("Sentier") -> 2; else -> 1 }
                else -> 0
            }
            val center = if (key == "lieux" || key == "plans_eau") point(small.interiorPoint.coordinate) else null
            items.add(AtlasItem(g, label, band, center))
            true
        }
        return AtlasLayer(items, limited = !complete)
    }

    private fun point(c: Coordinate): Point = Lambert93Converter.toWGS84(c.x, c.y).let { Point.fromLngLat(it.first, it.second) }

    private fun mapGeometry(shape: Geometry, linear: Boolean): com.mapbox.geojson.Geometry? {
        val lines = mutableListOf<List<Point>>()
        val polygons = mutableListOf<List<List<Point>>>()
        fun collect(g: Geometry) {
            when {
                g.isEmpty -> Unit
                g is LineString && linear -> lines += g.coordinates.map(::point)
                g is Polygon && !linear -> polygons += listOf(g.exteriorRing.coordinates.map(::point)) +
                    List(g.numInteriorRing) { g.getInteriorRingN(it).coordinates.map(::point) }
                g is org.locationtech.jts.geom.GeometryCollection -> repeat(g.numGeometries) { collect(g.getGeometryN(it)) }
            }
        }
        collect(shape)
        return when {
            lines.isNotEmpty() -> MultiLineString.fromLngLats(lines)
            polygons.isNotEmpty() -> MultiPolygon.fromLngLats(polygons)
            else -> null
        }
    }

    /** Les aplats contigus d’une même ligne partagent un rectangle. Le pas de visualisation est
     * adapté au zoom, sans jamais changer la grille source des calculs d’Infos parcelle. */
    private fun raster(key: String): AtlasLayer {
        val slope = key == "relief"
        val grid = PackGrid(db, key, if (slope) 2 else 1)
        val cells = if (slope) raw.map { it * 3600 } else box.map { it / 5 }
        val step = ceil(max(cells[2] - cells[0], cells[3] - cells[1]) / 144).toInt().coerceAtLeast(1)
        fun start(v: Double) = floor(v / step).toInt() * step
        fun end(v: Double) = ceil(v / step).toInt() * step
        fun value(x: Int, y: Int): Int? {
            if (!slope) return grid.get(x,y).takeIf { it in 1..8 }?.minus(1)
            val sample = terrainSample(y / 3600.0, 3600) { dx, dy ->
                grid.get(x + dx, y - dy).takeIf { it > 0 } ?: Int.MIN_VALUE
            }
            return slopeBand(sample?.slope)
        }
        fun corner(x: Int, y: Int): Point {
            val a = x - step / 2.0
            val b = y - step / 2.0
            return if (slope) Point.fromLngLat(a / 3600, b / 3600) else point(Coordinate(a * 5, b * 5))
        }
        val byClass = mutableMapOf<Int, MutableList<List<List<Point>>>>()
        val left = start(cells[0])
        val right = end(cells[2])
        for (y in start(cells[1])..end(cells[3]) step step) {
            check()
            var from = left
            var previous = value(from, y)
            for (x in left + step..right + step step step) {
                val next = if (x > right) null else value(x, y)
                if (previous == next) continue
                if (previous != null) {
                    val first = corner(from, y)
                    val ring = listOf(first, corner(x, y), corner(x, y + step), corner(from, y + step), first)
                    byClass.getOrPut(previous) { mutableListOf() }.add(listOf(ring))
                }
                previous = next
                from = x
            }
        }
        return AtlasLayer(byClass.map { (band, polygons) ->
            AtlasItem(MultiPolygon.fromLngLats(polygons), band = band)
        })
    }
}
