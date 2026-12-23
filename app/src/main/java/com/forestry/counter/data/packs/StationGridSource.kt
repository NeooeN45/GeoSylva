package com.forestry.counter.data.packs

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.forestry.counter.domain.location.*
import com.forestry.counter.domain.model.Parcelle
import com.forestry.counter.domain.model.station.StationPoint
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import org.locationtech.jts.algorithm.locate.IndexedPointInAreaLocator
import org.locationtech.jts.geom.*
import org.locationtech.jts.io.WKBReader
import org.locationtech.jts.io.WKTReader
import kotlin.math.*

internal data class StationGrid(val parcel: ParcelFootprint, val points: List<StationPoint>, val department: String)

internal class StationGridSource(context: Context) {
    private val app = context.applicationContext

    suspend fun load(parcel: Parcelle): StationGrid? = withContext(Dispatchers.IO) {
        val footprint = ParcelFootprint.read(parcel) ?: return@withContext null
        val (lon,lat) = footprint.inside
        val department = AdministrativeTerritoryCoverage.departmentAt(app.assets,lon,lat) ?: return@withContext null
        val review = app.assets.open("station/guide-reviews.json").bufferedReader().use {
            Json.parseToJsonElement(it.readText()).jsonArray
        }
        OfflineForestryLayerStore(app).readFootprint(footprint,department) { db,m,check ->
            val reader = StationGridReader(db,m,footprint,check)
            StationGrid(footprint,reader.read(reader.reviewed(review)),department)
        }
    }
}

private data class Zone(val label: String, val envelope: Envelope, val locator: IndexedPointInAreaLocator) {
    fun contains(p: Coordinate) = envelope.contains(p) && locator.locate(p) == Location.INTERIOR
}

private class StationGridReader(
    private val db: SQLiteDatabase, private val manifest: AdministrativeManifest,
    private val parcel: ParcelFootprint, private val check: () -> Unit
) {
    private val metric = parcel.projectedCopy()
    private val box = metric.envelopeInternal
    private val layers = manifest.layers.associateBy { it.layer }
    private val factory = GeometryFactory()
    private val relief = PackGrid(db,"relief",2)
    private val credits = manifest.layers.filter { it.layer in setOf("relief","routes","vegetation","cadastre","ser") }
        .map { "${it.attribution} · ${it.sourceEdition} · ${it.licence}" }

    // Une zone d'absence prouvée ne vaut que pour la publication citée. Contrôler tout le contour.
    fun reviewed(entries: JsonArray): Boolean = entries.any {
        val row = it.jsonObject
        fun value(key: String) = row.getValue(key).jsonPrimitive.double
        val center = Coordinate(value("x"),value("y"))
        val radius = value("radius")
        radius > 0 && radius < value("nearest") && metric.coordinates.all { p -> p.distance(center) < radius }
    }

    private fun scan(key: String, margin: Double = 0.0): List<Pair<String, Geometry>>? {
        if (key !in layers) return null
        val window = doubleArrayOf(box.minX-margin,box.minY-margin,box.maxX+margin,box.maxY+margin)
        val rows = mutableListOf<Pair<String,Geometry>>()
        val reader = WKBReader()
        val complete = CompactPack.scan(db,key,window,100,check) item@{ data,raw ->
            check()
            if (rows.size >= 4000) return@item false
            rows += Json.parseToJsonElement(data.decodeToString()).jsonPrimitive.content to reader.read(raw)
            true
        }
        return rows.takeIf { complete }
    }

    private fun zones(key: String) = scan(key).orEmpty().map { (label,g) ->
        Zone(label,g.envelopeInternal,IndexedPointInAreaLocator(g))
    }

    private fun cadastre(): List<Zone> {
        val layer = layers["cadastre"] ?: return emptyList()
        val result = CompactPack.features(db,manifest,layer,parcel.bounds,null,1000,check)
        if (result.truncated) return emptyList()
        val reader = WKTReader()
        return result.features.mapNotNull { item ->
            check()
            val p = Json.parseToJsonElement(item.propertiesJson).jsonObject
            val commune = p["nom_com"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val code = p["code_insee"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val geom = reader.read(ParcelGeometry.fromGeoJson(item.geometryGeoJson).toWkt())
            Zone("$code|$commune",geom.envelopeInternal,IndexedPointInAreaLocator(geom))
        }
    }

    private fun List<Zone>.label(p: Coordinate) = asSequence().filter { it.contains(p) }.map { it.label }.distinct().singleOrNull()

    fun read(review: Boolean): List<StationPoint> {
        val b = parcel.bounds
        val xs = ceil(b.west*3600).toInt()..floor(b.east*3600).toInt()
        val ys = ceil(b.south*3600).toInt()..floor(b.north*3600).toInt()
        if ("relief" !in layers || xs.count().toLong()*ys.count() > 25_000) return emptyList()
        val communes = cadastre()
        val ser = zones("ser")
        val cover = zones("vegetation")
        val roads = scan("routes",100.0)
        val index = org.locationtech.jts.index.strtree.STRtree()
        roads?.forEach { index.insert(it.second.envelopeInternal,it) }
        val candidates = mutableListOf<Node>()
        for (x in xs) for (y in ys) {
            check()
            val lon = x/3600.0
            val lat = y/3600.0
            if (!parcel.contains(lon,lat)) continue
            val sample = terrainSample(lat,3600) { dx,dy ->
                relief.get(x+dx,y-dy).takeIf { it > 0 } ?: Int.MIN_VALUE
            } ?: continue
            val (east,north) = Lambert93Converter.toL93(lon,lat)
            val p = Coordinate(east,north)
            val point = factory.createPoint(p)
            val area = Envelope(p).apply { expandBy(100.0) }
            @Suppress("UNCHECKED_CAST")
            val ways = index.query(area) as List<Pair<String,Geometry>>
            val road = ways.map { (name,line) -> line.distance(point) to name }.filter { it.first <= 100 }
                .minWithOrNull(compareBy({ it.first },{ it.second }))
            val commune = communes.label(Coordinate(lon,lat))
            val node = StationPoint(lon,lat,"",manifest.packId,manifest.version,manifest.sha256,
                sample.height,sample.slope,sample.azimuth?.takeIf { sample.slope >= 5 },
                commune?.substringAfter('|'),commune?.substringBefore('|'),ser.label(p),cover.label(p),
                road?.first,road?.second,credits,roadChecked = roads != null,guideReview = review)
            candidates += Node(node,point)
        }
        return order(candidates)
    }

    private data class Node(val data: StationPoint,val point: Point)

    /** Trois accès rapides contrastés. Aucun n'est présenté comme un emplacement de visite imposé. */
    private fun order(all: List<Node>): List<StationPoint> {
        val complete = all.filter { it.data.run { commune != null && ser != null && cover != null && road != null } }
        val boundary = metric.boundary
        val first = complete.filter { (it.data.road ?: 0.0) >= 25 && (it.data.slope ?: 0.0) > 6 }
            .maxByOrNull { check(); boundary.distance(it.point) } ?: all.firstOrNull() ?: return emptyList()
        val second = complete.filter { (it.data.road ?: 100.0) < 15 && it.data.altitude != first.data.altitude }
            .maxByOrNull { it.point.distance(first.point) } ?: all.firstOrNull { it !== first }
        val third = second?.let { b -> complete.filter {
            it.data.altitude !in listOf(first.data.altitude,b.data.altitude) && (it.data.slope ?: 100.0) < 3 &&
                (it.data.road ?: 0.0) >= 20
        }.maxByOrNull { min(it.point.distance(first.point),it.point.distance(b.point)) } }
        val choices = listOfNotNull(first,second,third)
        return (choices + all.filter { n -> choices.none { it === n } }).mapIndexed { i,n ->
            n.data.copy(name = "ABC".getOrNull(i)?.toString() ?: (i+1).toString())
        }
    }
}
