package com.forestry.counter.data.packs

import android.database.sqlite.SQLiteDatabase
import com.forestry.counter.domain.location.*
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonPrimitive
import org.locationtech.jts.algorithm.locate.IndexedPointInAreaLocator
import org.locationtech.jts.geom.Coordinate
import org.locationtech.jts.geom.Location
import org.locationtech.jts.io.WKBReader
import org.locationtech.jts.operation.overlayng.OverlayNG
import org.locationtech.jts.operation.overlayng.OverlayNGRobust
import kotlin.math.*

internal data class Proximity(val label: String, val metres: Double)

/** La carte donne des indications. Les données de terrain restent dans le dossier du technicien. */
internal data class ParcelContext(
    val layers: Map<String, Map<String, Double>>,
    val nearest: Map<String, Proximity>,
    val machines: Map<String, Map<Int, Double>>,
    val relief: ParcelRelief?,
    val sources: List<String>,
    val incomplete: Set<String>,
    val version: String,
    val field: FieldContext? = null,
)

internal class ParcelContextReader(
    private val db: SQLiteDatabase,
    private val manifest: AdministrativeManifest,
    private val footprint: ParcelFootprint,
    private val check: () -> Unit,
) {
    private val parcel = footprint.projectedCopy()
    private val bounds = parcel.envelopeInternal
    private val locator = IndexedPointInAreaLocator(parcel)
    private val missing = mutableSetOf<String>()
    private val enabled = manifest.layers.map { it.layer }.toSet()

    private fun <T> readLayer(key: String, read: () -> T): T? {
        check()
        if (key !in enabled) return null
        return try { read() }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { missing += key; null }
    }

    fun read(): ParcelContext {
        val areas = mutableMapOf<String, Map<String, Double>>()
        val distances = mutableMapOf<String, Proximity>()
        val machines = mutableMapOf<String, Map<Int, Double>>()
        for (key in listOf("vegetation", "anciennete", "ser", "zonages", "lieux")) {
            readLayer(key) { surfaces(key) }?.let { areas[key] = it }
        }
        for (key in listOf("routes", "eau", "plans_eau")) {
            readLayer(key) { nearest(key) }?.let { distances[key] = it }
        }
        for (key in listOf("porteur", "skidder")) {
            readLayer(key) { classes(key) }?.let { machines[key] = it }
        }
        val heights = readLayer("relief") { terrain() }
        val credits = manifest.layers.filterNot { it.layer in setOf("cadastre", "public_forests", "onf_parcels") }
            .map { it.attribution + " · " + it.sourceEdition + " · " + it.licence }.distinct()
        val field = if (manifest.minReaderVersion == FieldReferences.READER)
            FieldReferences.read(db, footprint) else null
        return ParcelContext(areas, distances, machines, heights, credits + field?.credits.orEmpty(),
            missing, manifest.version, field)
    }

    private fun window(r: Double) = doubleArrayOf(bounds.minX-r, bounds.minY-r, bounds.maxX+r, bounds.maxY+r)

    private fun surfaces(key: String): Map<String, Double> {
        val areas = mutableMapOf<String, Double>()
        val reader = WKBReader()
        var points = 0
        val complete = CompactPack.scan(db, key, window(0.0), 100, check) { data, geometry ->
            check()
            val g = reader.read(geometry)
            points += g.numPoints
            if (points > 500_000) return@scan false
            val area = OverlayNGRobust.overlay(parcel, g, OverlayNG.INTERSECTION).area
            if (area.isFinite() && area > 0) {
                val label = Json.parseToJsonElement(data.decodeToString()).jsonPrimitive.content
                require(label.length <= 512)
                areas[label] = (areas[label] ?: 0.0) + area
            }
            true
        }
        require(complete)
        return areas.toList().sortedByDescending { it.second }.associate { (name, area) ->
            name to (100.0 * area / footprint.area).coerceIn(0.0, 100.0)
        }
    }

    /** Distance horizontale depuis le contour. Elle ne modélise ni un itinéraire ni un droit de passage. */
    private fun nearest(key: String): Proximity? {
        var best: Proximity? = null
        val reader = WKBReader()
        var total = 0
        val complete = CompactPack.scan(db, key, window(500.0), 100, check) { data, geom ->
            check()
            if (++total > 8000) return@scan false
            val shape = reader.read(geom)
            val limit = best?.metres ?: 500.0
            if (shape.envelopeInternal.distance(bounds) <= limit) {
                val distance = shape.distance(parcel)
                if (distance <= limit) {
                    val name = Json.parseToJsonElement(data.decodeToString()).jsonPrimitive.content
                    if (distance < limit || name < (best?.label ?: "\uFFFF")) best = Proximity(name, distance)
                }
            }
            true
        }
        require(complete)
        return best
    }


    private fun classes(key: String): Map<Int, Double> {
        val grid = PackGrid(db, key, 1)
        val xs = ceil(bounds.minX / 5).toInt()..floor(bounds.maxX / 5).toInt()
        val ys = ceil(bounds.minY / 5).toInt()..floor(bounds.maxY / 5).toInt()
        require(xs.count().toLong() * ys.count() <= 400_000)
        val counts = IntArray(9)
        for (y in ys) {
            check()
            for (x in xs) {
                if (locator.locate(Coordinate(5.0*x,5.0*y)) != Location.INTERIOR) continue
                val value = grid.get(x,y)
                require(value in counts.indices)
                counts[value]++
            }
        }
        val total = counts.sum()
        return (0..8).filter { counts[it] > 0 }.sortedByDescending { counts[it] }
            .associateWith { 100.0 * counts[it] / total }
    }

    private fun terrain(): ParcelRelief? {
        val grid = PackGrid(db, "relief", 2)
        val box = footprint.bounds
        val xs = ceil(box.west*3600).toInt()..floor(box.east*3600).toInt()
        val ys = ceil(box.south*3600).toInt()..floor(box.north*3600).toInt()
        require(xs.count().toLong() * ys.count() <= 250_000)
        val samples = mutableListOf<TerrainSample>()
        var partial = false
        for (y in ys) {
            check()
            val lat = y / 3600.0
            for (x in xs) {
                if (!footprint.contains(x / 3600.0, lat)) continue
                // En Dordogne les nœuds non positifs ont été contredits par le contrôle RGE ALTI.
                val sample = terrainSample(lat, 3600) { dx, dy ->
                    grid.get(x+dx, y-dy).takeIf { it > 0 } ?: Int.MIN_VALUE
                }
                if (sample == null) partial = true else samples.add(sample)
            }
        }
        if (partial) missing += "relief"
        return summarizeRelief(samples, partial, 3600)
    }
}
