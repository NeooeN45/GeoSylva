package com.forestry.counter.domain.location

import com.forestry.counter.domain.model.Parcelle
import org.locationtech.jts.algorithm.locate.IndexedPointInAreaLocator
import org.locationtech.jts.geom.Coordinate
import org.locationtech.jts.geom.CoordinateFilter
import org.locationtech.jts.geom.Geometry
import org.locationtech.jts.geom.Location
import org.locationtech.jts.geom.Polygon
import org.locationtech.jts.io.WKTReader
import org.locationtech.jts.operation.overlayng.OverlayNG
import org.locationtech.jts.operation.overlayng.OverlayNGRobust
import kotlin.math.cos

/** Mesures à la demande. Les copies projetées ne remplacent jamais le contour du dossier. */
internal class ParcelFootprint private constructor(val source: ParcelGeometry) {
    val bounds = source.bounds
    private val anchor = bounds.center
    val lambert = Lambert93Converter.isInFranceMetro(bounds.west, bounds.south) &&
        Lambert93Converter.isInFranceMetro(bounds.east, bounds.north)
    private val dy = Math.PI * 6371008.8 / 180.0
    private val dx = dy * cos(Math.toRadians(anchor.latitude))
    private val geographic = WKTReader().read(source.toWkt())
    private val locator = IndexedPointInAreaLocator(geographic)
    private val metric = project(geographic.copy())
    val area = metric.area
    val perimeter = metric.length
    val parts = metric.numGeometries
    val holes = (0 until parts).sumOf { (metric.getGeometryN(it) as Polygon).numInteriorRing }
    val inside = metric.interiorPoint.coordinate.let {
        if (lambert) Lambert93Converter.toWGS84(it.x, it.y)
        else Pair(anchor.longitude + it.x / dx, anchor.latitude + it.y / dy)
    }

    private fun project(g: Geometry): Geometry {
        g.apply(CoordinateFilter { p ->
            val xy = if (lambert) Lambert93Converter.toL93(p.x, p.y)
            else (p.x - anchor.longitude) * dx to (p.y - anchor.latitude) * dy
            p.x = xy.first
            p.y = xy.second
        })
        g.geometryChanged()
        require(g.isValid && g.area.isFinite() && g.area > 0.0)
        return g
    }

    // Les couches de contexte sont livrées en Lambert-93. Exposer uniquement une copie de travail.
    internal fun projectedCopy(): Geometry {
        require(lambert)
        return metric.copy()
    }

    fun contains(lon: Double, lat: Double) =
        locator.locate(Coordinate(lon, lat)) == Location.INTERIOR

    fun intersect(other: ParcelGeometry): Geometry? {
        val candidate = project(WKTReader().read(other.toWkt()))
        if (!metric.envelopeInternal.intersects(candidate.envelopeInternal)) return null
        val cut = OverlayNGRobust.overlay(metric, candidate, OverlayNG.INTERSECTION)
        if (cut.isEmpty || cut.area <= 0.0) return null
        // Une intersection de plusieurs îlots peut aussi contenir un segment commun.
        val areas = (0 until cut.numGeometries).map { cut.getGeometryN(it) }.filterIsInstance<Polygon>()
        return cut.factory.buildGeometry(areas).takeIf { it.area > 0.0 }
    }

    fun coverage(fragments: List<Geometry>): Double {
        if (fragments.isEmpty()) return 0.0
        return (100.0 * OverlayNGRobust.union(fragments).area / area).coerceIn(0.0, 100.0)
    }

    companion object {
        internal fun lambertGeometry(source: ParcelGeometry): Geometry? =
            ParcelFootprint(source).takeIf { it.lambert }?.projectedCopy()

        fun read(parcel: Parcelle): ParcelFootprint? = geometry(parcel)?.let {
            try { ParcelFootprint(it) } catch (_: IllegalArgumentException) { null }
        }

        fun geometry(parcel: Parcelle): ParcelGeometry? {
            if (parcel.srid != 4326 || parcel.deletedAt != null) return null
            for (raw in listOfNotNull(parcel.geometrieIgnWkt, parcel.shape).distinct()) {
                if (raw.isBlank()) continue
                try {
                    return if (raw.trimStart().startsWith("{")) ParcelGeometry.fromGeoJson(raw)
                    else ParcelGeometry.fromWkt(raw)
                } catch (_: IllegalArgumentException) {
                    // Les anciens dossiers peuvent avoir un libellé libre à la place du tracé.
                }
            }
            return null
        }
    }
}
