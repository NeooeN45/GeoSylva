package com.forestry.counter.data.packs

import android.database.sqlite.SQLiteDatabase
import com.forestry.counter.capsule.DetachedManifestVerifier
import com.forestry.counter.capsule.json.StrictJsonParser
import com.forestry.counter.domain.location.Lambert93Converter
import com.forestry.counter.domain.location.ParcelFootprint
import java.security.MessageDigest
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.hypot
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.locationtech.jts.geom.Coordinate

/** Références publiques en lecture seule. Aucune valeur de tige, qualification commerciale ou offre. */
@Serializable
internal data class FieldReferences(
    val schema: Int, val cog: String, val communes: Map<String, String>,
    val month: String, val stations: List<WeatherPost>,
    val hydroEdition: String, val extent: List<Double>, val rivers: List<River>,
    val surveys: List<LaserSurvey>, val origins: Map<String, String>,
) {
    @Serializable
    data class WeatherPost(
        val code: String, val name: String, val lon: Double, val lat: Double, val altitude: Int,
        val days: Int, val checked: Int, val rainMm: Double, val meanC: Double, val gustKmh: Double,
    )

    @Serializable
    data class River(val id: String, val name: String, val lines: List<List<List<Double>>>)

    @Serializable
    data class LaserSurvey(
        val shapeSha256: String, val flight: String, val terrainM: Double, val coveragePct: Double,
        val p95M: Double?, val highCells: Int,
    )

    fun validate() {
        require(schema == 1 && cog == "2026-01-01" && communes.size == 503)
        // Le code seul ne suffit pas si deux noms ont été intervertis au conditionnement.
        val canonical = communes.toSortedMap().entries.joinToString("") { "${it.key}=${it.value}\n" }
        require(sha(canonical) == "cf85049ea2573a12bfd820fe6290174b7ef399b5f6ceca29d3a6e2ab6fa37da0")
        require(origins.keys == setOf("cog", "topage", "meteo", "lidar") && origins.values.all { hash.matches(it) })
        val period = YearMonth.parse(month)
        require(period.year in 1900..2100 && stations.size in 1..200)
        require(stations.distinctBy { it.code }.size == stations.size)
        stations.forEach {
            require(it.code.matches(Regex("24[0-9]{6}")) && label(it.name))
            require(it.lon in -0.5..1.7 && it.lat in 44.4..45.8 && it.altitude in 0..600)
            require(it.days == period.lengthOfMonth() && it.checked == it.days * 6)
            require(it.rainMm in 0.0..5000.0 && it.meanC in -60.0..60.0 && it.gustKmh in 0.0..500.0)
        }
        require(hydroEdition == "2025" && extent.size == 4 && rivers.size in 1..500)
        val (west, south, east, north) = extent
        require(west >= 400000 && east <= 630000 && south >= 6300000 && north <= 6600000 && east > west && north > south)
        require(rivers.distinctBy { it.id }.size == rivers.size)
        var points = 0
        rivers.forEach { r ->
            require(label(r.id) && (r.name.isEmpty() || label(r.name)) && r.lines.isNotEmpty())
            r.lines.forEach { line ->
                points += line.size
                require(points <= 15000 && line.size >= 2 && line.any { it != line.first() })
                require(line.all { it.size == 2 && it[0] in west..east && it[1] in south..north })
            }
        }
        require(surveys.size <= 500 && surveys.distinctBy { it.shapeSha256 }.size == surveys.size)
        surveys.forEach {
            require(hash.matches(it.shapeSha256) && LocalDate.parse(it.flight).year in 2019..2100)
            require(it.terrainM in -10.0..650.0 && it.coveragePct in 95.0..100.0)
            require(it.highCells >= 0 && (it.p95M == null || it.highCells >= 100 && it.p95M in 0.0..100.0))
        }
    }

    fun forParcel(footprint: ParcelFootprint): FieldContext {
        val parcel = footprint.projectedCopy()
        val center = parcel.centroid.coordinate
        val nearest = stations.map { station ->
            val (x, y) = Lambert93Converter.toL93(station.lon, station.lat)
            station to hypot(center.x - x, center.y - y)
        }.minBy { it.second }
        val e = parcel.envelopeInternal
        val margin = minOf(e.minX - extent[0], e.minY - extent[1], extent[2] - e.maxX, extent[3] - e.maxY)
        // Si un objet hors emprise peut être plus proche, la fenêtre ne permet pas de conclure.
        val water = if (margin <= 0.0) null else rivers.map { river ->
            val distance = river.lines.minOf { line ->
                val geometry = parcel.factory.createLineString(line.map { Coordinate(it[0], it[1]) }.toTypedArray())
                parcel.distance(geometry)
            }
            Proximity(river.name.ifBlank { river.id }, distance)
        }.minBy { it.metres }.takeIf { it.metres < margin }
        // Un même numéro, une même surface ou un centroïde voisin ne suffisent jamais.
        val key = sha(footprint.source.toWkt())
        return FieldContext(communes, month, nearest.first, nearest.second, water,
            surveys.singleOrNull { it.shapeSha256 == key })
    }

    companion object {
        const val KEY = "field_references"
        const val READER = 4
        private val hash = Regex("[0-9a-f]{64}")
        private fun label(s: String) = s.isNotBlank() && s.length <= 120 && s.none { it.isISOControl() }
        fun sha(s: String): String = MessageDigest.getInstance("SHA-256").digest(s.toByteArray())
            .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }

        fun decode(raw: String): FieldReferences {
            require(raw.length in 1..500_000)
            val bytes = raw.toByteArray()
            require(bytes.size <= 500_000)
            DetachedManifestVerifier.requireBoundedJsonDepth(bytes, 16)
            StrictJsonParser.parse(bytes)
            val value = Json.decodeFromString(serializer(), raw)
            value.validate()
            return value
        }

        fun read(db: SQLiteDatabase, footprint: ParcelFootprint): FieldContext =
            db.rawQuery("SELECT value FROM pack_metadata WHERE key=?", arrayOf(KEY)).use {
                require(it.moveToFirst())
                decode(it.getString(0)).forParcel(footprint)
            }
    }
}

internal data class FieldContext(
    val communes: Map<String, String>, val month: String, val station: FieldReferences.WeatherPost,
    val stationDistanceM: Double, val river: Proximity?, val laser: FieldReferences.LaserSurvey?,
) {
    val credits get() = listOfNotNull(
        "Insee · Code officiel géographique au 01/01/2026",
        "Météo-France · données quotidiennes · $month · poste ${station.code}",
        river?.let { "IGN et OFB · BD TOPAGE 2025 · CoursEau · Sandre" },
        laser?.let { "IGN · LiDAR HD · vol du ${it.flight} · altitude IGN69" },
    ).map { "$it · Licence Ouverte 2.0" }
}
