package com.forestry.counter.domain.location

import java.io.File
import java.io.RandomAccessFile
import java.util.Locale
import kotlin.coroutines.coroutineContext
import kotlin.math.*
import kotlinx.coroutines.ensureActive

internal data class TerrainSample(val height: Int, val slope: Double, val direction: Int, val azimuth: Double? = null)

internal data class ParcelRelief(
    val samples: Int, val min: Int, val max: Int, val mean: Double, val slope: Double, val p90: Double,
    val directions: List<Int>, val partial: Boolean, val intervals: Int,
) {
    val flat get() = samples - directions.sum()
    val dominant: Int? get() {
        val maximum = directions.maxOrNull() ?: return null
        return directions.indices.singleOrNull { directions[it] == maximum && maximum > 0 }
    }
}

/** Voisinage de Horn sur une grille nord en haut. Direction de descente, depuis le nord, sens horaire. */
internal inline fun terrainSample(
    latitude: Double, intervals: Int, read: (Int, Int) -> Int,
): TerrainSample? {
    val values = IntArray(9)
    for (i in values.indices) {
        val z = read(i % 3 - 1, i / 3 - 1)
        if (z !in -500..9000) return null
        values[i] = z
    }
    val northStep = 111320.0 / intervals
    val eastStep = northStep * cos(Math.toRadians(latitude))
    if (eastStep < 0.01) return null
    val eastRise = (values[2] + 2 * values[5] + values[8] - values[0] - 2 * values[3] - values[6]) / (8 * eastStep)
    val southRise = (values[6] + 2 * values[7] + values[8] - values[0] - 2 * values[1] - values[2]) / (8 * northStep)
    val degrees = Math.toDegrees(atan2(-eastRise, southRise))
    return TerrainSample(values[4], 100 * hypot(eastRise, southRise), ((degrees + 382.5) / 45).toInt() % 8,
        ((degrees + 360.0) % 360.0).takeIf { eastRise != 0.0 || southRise != 0.0 })
}

/** Échantillons natifs des tuiles HGT locales. Aucun repli GPS, réseau ou valeur zéro de substitution. */
internal class ParcelReliefReader(private val directories: List<File>) {
    suspend fun read(parcel: ParcelFootprint): ParcelRelief? {
        val bounds = parcel.bounds
        if (bounds.east - bounds.west > 1 || bounds.north - bounds.south > 1) return null
        val samples = mutableListOf<TerrainSample>()
        var partial = false
        var intervals = 0
        for (lat in floor(bounds.south).toInt() until ceil(bounds.north).toInt()) {
            for (lon in floor(bounds.west).toInt() until ceil(bounds.east).toInt()) {
                val file = tile(lat, lon)
                if (file == null) {
                    partial = true
                    continue
                }
                val step = if (file.length() == 1201L * 1201 * 2) 1200 else 3600
                if (intervals != 0 && step != intervals) return null
                intervals = step
                RandomAccessFile(file, "r").use { input ->
                    if (input.length() != (step + 1L) * (step + 1) * 2) return null
                    val xs = span(bounds.west - lon, bounds.east - lon, step)
                    val ys = span(lat + 1 - bounds.north, lat + 1 - bounds.south, step)
                    if (xs.count().toLong() * ys.count() > 250_000) return null
                    val width = xs.count() + 2
                    val rows = Array(3) { ByteArray(width * 2) }
                    if (xs.isEmpty() || ys.isEmpty()) return@use
                    for (y in ys.first - 1..ys.last + 1) {
                        coroutineContext.ensureActive()
                        input.seek(2L * (y * (step + 1) + xs.first - 1))
                        input.readFully(rows[y % 3])
                        if (y <= ys.first) continue
                        val latitude = lat + 1 - (y - 1).toDouble() / step
                        for (x in xs) {
                            if (!parcel.contains(lon + x.toDouble() / step, latitude)) continue
                            val sample = terrainSample(latitude, step) { dx, dy ->
                                val row = rows[(y - 1 + dy) % 3]
                                val pos = 2 * (x - xs.first + 1 + dx)
                                (row[pos].toInt() shl 8) or (row[pos + 1].toInt() and 255)
                            }
                            if (sample == null) partial = true else samples.add(sample)
                        }
                    }
                }
            }
        }
        // Une bordure partagée sans voisinage complet ne sert pas au calcul.
        if (floor(bounds.west) != floor(bounds.east) || floor(bounds.south) != floor(bounds.north)) partial = true
        return summarizeRelief(samples, partial, intervals)
    }

    private fun span(min: Double, max: Double, step: Int) =
        maxOf(1, ceil(min * step).toInt())..minOf(step - 1, floor(max * step).toInt())

    private fun tile(lat: Int, lon: Int): File? {
        val name = String.format(Locale.ROOT, "%s%02d%s%03d.hgt",
            if (lat < 0) "S" else "N", abs(lat), if (lon < 0) "W" else "E", abs(lon))
        for (dir in directories) for (filename in listOf(name, name.lowercase(Locale.ROOT))) {
            val file = File(dir, filename)
            if (file.isFile && file.canonicalFile.parentFile == dir.canonicalFile &&
                file.length() in listOf(1201L * 1201 * 2, 3601L * 3601 * 2)) return file
        }
        return null
    }
}

internal fun summarizeRelief(samples: List<TerrainSample>, partial: Boolean, intervals: Int): ParcelRelief? {
    if (samples.isEmpty()) return null
    val slopes = samples.map { it.slope }.sorted()
    val p = (slopes.size - 1) * 0.9
    val low = p.toInt()
    val pct90 = slopes[low] + (p - low) * (slopes[ceil(p).toInt()] - slopes[low])
    val directions = IntArray(8)
    samples.filter { it.slope >= 2.0 }.forEach { directions[it.direction]++ }
    return ParcelRelief(samples.size, samples.minOf { it.height }, samples.maxOf { it.height },
        samples.map { it.height }.average(), slopes.average(), pct90, directions.toList(), partial, intervals)
}
