package com.forestry.counter.presentation.screens.packs

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import com.mapbox.geojson.FeatureCollection
import com.mapbox.geojson.MultiPolygon
import com.mapbox.geojson.Point
import kotlin.math.PI
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.tan

/** Coordonnées Mercator d’affichage, distinctes des données utilisées pour Infos parcelle. */
internal fun projectDepartmentPoint(longitude: Double, latitude: Double): Offset {
    require(longitude in -180.0..180.0 && latitude in -85.0..85.0)
    return Offset(longitude.toFloat(), (-ln(tan(PI / 4 + latitude * PI / 360)) * 180 / PI).toFloat())
}

private fun Point.projected() = projectDepartmentPoint(longitude(), latitude())

/** Même règle pair-impair pour le dessin et la sélection, y compris les îles et les enclaves. */
internal data class DepartmentOutline(
    val code: String,
    val name: String,
    val anchor: Offset,
    val bounds: Rect,
    val colorIndex: Int,
    private val rings: List<FloatArray>,
) {
    val path: Path by lazy {
        Path().apply {
            fillType = PathFillType.EvenOdd
            for (ring in rings) {
                moveTo(ring[0], ring[1])
                for (i in 2 until ring.size step 2) lineTo(ring[i], ring[i + 1])
                close()
            }
        }
    }

    operator fun contains(point: Offset): Boolean {
        if (point !in bounds) return false
        var inside = false
        for (ring in rings) {
            for (i in 2 until ring.size step 2) {
                val y1 = ring[i - 1]
                val y2 = ring[i + 1]
                if ((y1 > point.y) == (y2 > point.y)) continue
                val x1 = ring[i - 2]
                if (point.x < x1 + (ring[i] - x1) * (point.y - y1) / (y2 - y1)) inside = !inside
            }
        }
        return inside
    }
}

private fun projectRings(geometry: MultiPolygon): List<FloatArray> =
    geometry.coordinates().flatten().map { points ->
        require(points.size >= 4 && points.first() == points.last())
        val ring = FloatArray(points.size * 2)
        points.forEachIndexed { index, point ->
            val position = point.projected()
            ring[index * 2] = position.x
            ring[index * 2 + 1] = position.y
        }
        ring
    }

private fun bounds(rings: List<FloatArray>): Rect {
    var left = Float.POSITIVE_INFINITY
    var top = Float.POSITIVE_INFINITY
    var right = Float.NEGATIVE_INFINITY
    var bottom = Float.NEGATIVE_INFINITY
    for (ring in rings) {
        for (i in ring.indices step 2) {
            left = minOf(left, ring[i])
            top = minOf(top, ring[i + 1])
            right = maxOf(right, ring[i])
            bottom = maxOf(bottom, ring[i + 1])
        }
    }
    require(left < right && top < bottom)
    return Rect(left, top, right, bottom)
}

/** Ne conserve en mémoire ni les chaînes GeoJSON ni les objets Mapbox après décodage. */
internal fun readDepartmentOutlines(contours: String, labels: String): List<DepartmentOutline> {
    val points = FeatureCollection.fromJson(labels).features().orEmpty()
    val anchors = points.associateBy { it.id() }
    val areas = FeatureCollection.fromJson(contours).features().orEmpty()
    require(anchors.size == 101 && points.size == anchors.size && areas.size == anchors.size)
    val seen = mutableSetOf<String>()
    return areas.mapIndexed { index, feature ->
        val code = feature.getStringProperty("code")
        val name = feature.getStringProperty("name")
        require(feature.id() == "department:$code" && seen.add(code) && name.isNotBlank())
        val label = requireNotNull(anchors[feature.id()])
        require(label.getStringProperty("name") == name && label.getStringProperty("code") == code)
        val anchor = requireNotNull(label.geometry() as? Point).projected()
        val rings = projectRings(requireNotNull(feature.geometry() as? MultiPolygon))
        DepartmentOutline(code, name, anchor, bounds(rings), index % 3, rings).also {
            require(anchor in it) { "Étiquette hors du département $code" }
        }
    }
}

/** Échelle relative au cadre de 376 × 294 de la maquette. L’axe court limite le zoom en paysage. */
internal data class DepartmentView(val center: Offset, val zoom: Float) {
    fun scale(frame: Size) = zoom * min(frame.width / 376f, frame.height / 294f)
    fun screen(point: Offset, frame: Size) = frame.midpoint() + (point - center) * scale(frame)
    fun world(pixel: Offset, frame: Size) = center + (pixel - frame.midpoint()) / scale(frame)
    fun bounds(frame: Size) = Rect(world(Offset.Zero, frame), world(Offset(frame.width, frame.height), frame))

    fun transform(frame: Size, pivot: Offset, pan: Offset, factor: Float): DepartmentView {
        val next = (zoom * factor).coerceIn(Overview.zoom, MAX_ZOOM)
        if (next == Overview.zoom) return Overview
        val origin = world(pivot, frame)
        val shifted = origin - (pivot + pan - frame.midpoint()) / copy(zoom = next).scale(frame)
        return DepartmentView(shifted, next)
    }

    companion object {
        const val MAX_ZOOM = 1050f
        // La métropole et la Corse au centre, la colonne des cinq DROM à gauche.
        val Overview = DepartmentView(Offset(2.21f, -52.57f), 17.8f)
        val SouthWest = DepartmentView(projectDepartmentPoint(0.246, 45.015), 90f)
    }
}

private fun Size.midpoint() = Offset(width / 2f, height / 2f)

internal fun departmentTarget(selected: Set<String>, focusCode: String?): String? {
    val pair = "24" in selected && selected.all { it == "24" || it == "33" }
    return if (pair && (focusCode == null || focusCode == "33")) "24" else focusCode
}

internal fun departmentView(
    departments: List<DepartmentOutline>,
    selected: Set<String>,
    focusCode: String?,
): DepartmentView {
    val code = departmentTarget(selected, focusCode) ?: selected.singleOrNull()
    if (code == "24") return DepartmentView.SouthWest
    val box = departments.firstOrNull { it.code == code }?.bounds ?: return DepartmentView.Overview
    return DepartmentView(box.center, min(208f / box.width, 200f / box.height).coerceIn(28f, 700f))
}
