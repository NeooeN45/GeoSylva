package com.forestry.counter.presentation.screens.forestry.cartes

import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.forestry.counter.domain.location.ParcelCoordinate
import com.forestry.counter.domain.location.ParcelGeometry
import com.mapbox.geojson.Point
import com.quintessences.geosylva.cartography.mapbox.*
import kotlin.math.*

/** Positions en pixels réels de la fenêtre. Un numéro reste toujours ancré dans sa parcelle. */
internal fun parcelLabelPosition(
    center: Offset, badge: Size, controls: Rect, map: Rect, gap: Float,
    inParcel: (Offset) -> Boolean,
): Offset? {
    val dx = badge.width / 2 + gap
    val dy = badge.height / 2 + gap
    val left = controls.left - dx
    val right = controls.right + dx
    val top = controls.top - dy
    val bottom = controls.bottom + dy
    if (center.x <= left || center.x >= right || center.y <= top || center.y >= bottom) return center

    // Tester les côtés puis leurs abords pour les parcelles étroites ou obliques.
    val candidates = buildList {
        for (y in listOf(center.y, top, bottom, center.y - dy, center.y + dy)) {
            add(Offset(left,y))
            add(Offset(right,y))
        }
        for (x in listOf(center.x, center.x - dx, center.x + dx)) {
            add(Offset(x,top))
            add(Offset(x,bottom))
        }
    }
    return candidates.sortedBy { (it - center).getDistanceSquared() }.firstOrNull {
        it.x in (map.left + dx)..(map.right - dx) && it.y in (map.top + dy)..(map.bottom - dy) && inParcel(it)
    }
}

internal data class ZoomClearance(val map: Rect, val controls: Rect, val density: Float, val fontScale: Float)

/** Projette les quatre coins exposés fournis par Mapbox, y compris après rotation ou inclinaison.
 * L’origine locale évite les pertes de précision de la matrice Android à fort zoom. */
private class LabelProjection(footprint: List<MapCoordinate>, map: Rect) {
    private val west = footprint.first().longitude
    private val north = mercator(footprint.first().latitude)
    private fun mercator(lat: Double) = asinh(tan(Math.toRadians(lat)))
    private fun local(lon: Double, lat: Double) = floatArrayOf(
        (Math.toRadians(lon - west) * 6378137.0).toFloat(),
        ((north - mercator(lat)) * 6378137.0).toFloat(),
    )
    private val screen = Matrix()
    private val ground = Matrix()
    val valid: Boolean

    init {
        val corners = FloatArray(8)
        repeat(4) { i -> local(footprint[i].longitude, footprint[i].latitude).copyInto(corners, 2*i) }
        val pixels = floatArrayOf(map.left,map.top, map.right,map.top, map.right,map.bottom, map.left,map.bottom)
        valid = screen.setPolyToPoly(corners,0,pixels,0,4) && screen.invert(ground)
    }

    fun project(anchor: Point): Offset {
        val xy = local(anchor.longitude(), anchor.latitude())
        screen.mapPoints(xy)
        return Offset(xy[0], xy[1])
    }

    fun unproject(pixel: Offset): ParcelCoordinate? {
        val xy = floatArrayOf(pixel.x, pixel.y)
        ground.mapPoints(xy)
        val lon = west + Math.toDegrees(xy[0] / 6378137.0)
        val lat = Math.toDegrees(atan(sinh(north - xy[1] / 6378137.0)))
        return if (lon in -180.0..180.0 && lat in -90.0..90.0) ParcelCoordinate(lon,lat) else null
    }
}

/** Reprend les dimensions des pastilles Mapbox. La marge de 8 dp couvre aussi l’ombre. */
private fun Paint.badgeSize(label: String, style: MapOverlayStyle, zone: ZoomClearance): Size {
    textSize = (style.labelSize * zone.fontScale * zone.density).toFloat()
    val circle = style.labelBadge != MapOverlayLabelBadge.PILL
    val width = ceil(measureText(label) + 14f * zone.density)
    val height = ceil(descent() - ascent() + (if (circle) 10f else 6f) * zone.density)
    if (!circle) return Size(width, height)
    val side = maxOf(width, height, 24f * zone.density)
    return Size(side, side)
}

/** Ne modifie que les points d’affichage, jamais les géométries ni les identifiants métier. */
internal fun AtlasScene.clearZoom(
    viewport: MapViewport?, zone: ZoomClearance?,
): Map<MapFeatureKey,Point?> = positionsEcartees(overlay,viewport,zone) { cle ->
    val cible = targets[cle]
    if (cible?.key == "onf_parcels" || cible?.key == "cadastre") cible.item.geometry else null
}

/** Mêmes marges, projection et contrainte d'appartenance sur les cartes de travail. */
internal fun positionsEcartees(
    scene: MapOverlayScene, viewport: MapViewport?, zone: ZoomClearance?,
    masquerLieuxAuxBords: Boolean = false,
    geometrie: (MapFeatureKey) -> com.mapbox.geojson.Geometry?,
): Map<MapFeatureKey,Point?> {
    if (zone == null || zone.map.isEmpty || (!masquerLieuxAuxBords && zone.controls.isEmpty)) return emptyMap()
    val footprint = viewport?.visibleFootprint?.takeIf { it.size >= 4 } ?: return emptyMap()
    val projection = LabelProjection(footprint, zone.map)
    if (!projection.valid) return emptyMap()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.SANS_SERIF,Typeface.BOLD) }
    val moves = mutableMapOf<MapFeatureKey,Point?>()
    for (feature in scene.features) {
        val text = feature.label ?: continue
        val lieu = masquerLieuxAuxBords && feature.key.layerId == "pack-noms-lieux"
        val forme = if (lieu) null else geometrie(feature.key) ?: continue
        val anchor = feature.geometry as? Point ?: continue
        val center = projection.project(anchor)
        val size = paint.badgeSize(text,feature.style,zone)
        if (lieu) {
            // Les toponymes secondaires ne passent pas sous les boutons, le logo ou la barre d'échelle.
            val demiLargeur = size.width/2 + 4f*zone.density
            val demiHauteur = size.height/2 + 4f*zone.density
            val cadre = Rect(center.x-demiLargeur,center.y-demiHauteur,center.x+demiLargeur,center.y+demiHauteur)
            if (cadre.left < zone.map.left || cadre.right > zone.map.right ||
                cadre.top < zone.map.top || cadre.bottom > zone.map.bottom-48f*zone.density ||
                cadre.overlaps(zone.controls)) moves[feature.key] = null
            continue
        }
        if (forme == null || zone.controls.isEmpty) continue
        val parcel by lazy(LazyThreadSafetyMode.NONE) {
            try { ParcelGeometry.fromGeoJson(forme.toJson()) }
            catch (_: IllegalArgumentException) { null }
        }
        val moved = parcelLabelPosition(center,size,zone.controls,zone.map,8f * zone.density) { pixel ->
            projection.unproject(pixel)?.let { parcel?.contains(it) } == true
        }
        if (moved != center) {
            // Si aucune solution n’est intérieure, retirer seulement ce numéro jusqu’au prochain cadrage.
            moves[feature.key] = moved?.let(projection::unproject)?.let { Point.fromLngLat(it.longitude,it.latitude) }
        }
    }
    return moves
}

internal fun AtlasScene.withLabelPositions(moves: Map<MapFeatureKey,Point?>, revision: Long): AtlasScene {
    val features = if (moves.isEmpty()) overlay.features else overlay.features.mapNotNull { feature ->
        if (feature.key !in moves) feature else moves[feature.key]?.let { feature.copy(geometry = it) }
    }
    val selected = overlay.selectedKey?.takeUnless { it in moves && moves[it] == null }
    return copy(overlay = MapOverlayScene(overlay.scopeId,revision,features,selected))
}
