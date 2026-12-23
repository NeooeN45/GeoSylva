package com.forestry.counter.data.packs

import com.forestry.counter.domain.location.ParcelBounds
import com.mapbox.geojson.MultiLineString
import com.mapbox.geojson.Point
import kotlin.math.ceil
import kotlin.math.floor

internal const val COURBES_TERRAIN = "courbes-10m"
internal enum class CouvertureDuPack { COMPLETE, PARTIELLE, HORS_ZONE }
internal data class ExtraitDuPack(val couches: Map<String,AtlasLayer>, val couverture: CouvertureDuPack)
internal val sourcesTerrain = setOf("routes", "vegetation", "relief", "plans_eau")

/**
 * Isolignes à pas fixe sur la grille d'altitude à une seconde d'arc.
 * Les pentes classées de la surcouche relief ne sont jamais interprétées comme des hauteurs.
 * Les bords sans altitude ne sont pas extrapolés. Le déterminant de l'interpolant
 * bilinéaire tranche les selles même lorsque le col est décalé par rapport au centre.
 */
internal fun lignesNiveau(
    zone: ParcelBounds,
    verifier: () -> Unit,
    altitude: (Int, Int) -> Int,
): Map<Int, List<List<Point>>> {
    val ouest = floor(zone.west * 3600).toInt()
    val est = ceil(zone.east * 3600).toInt()
    val sud = floor(zone.south * 3600).toInt()
    val nord = ceil(zone.north * 3600).toInt()
    require(est - ouest in 1..384 && nord - sud in 1..384)
    val lignes = sortedMapOf<Int, MutableList<List<Point>>>()
    val dx = intArrayOf(0, 1, 1, 0)
    val dy = intArrayOf(0, 0, 1, 1)
    var total = 0
    fun rang(y: Int) = IntArray(est - ouest + 1) { altitude(ouest + it, y) }
    var bas = rang(sud)
    for (y in sud until nord) {
        verifier()
        val haut = rang(y + 1)
        for (i in 0 until bas.lastIndex) {
            val z = intArrayOf(bas[i], bas[i + 1], haut[i + 1], haut[i])
            val mini = z.min()
            if (mini <= 0) continue
            for (niveau in (mini / 10 + 1) * 10..z.max() step 10) {
                val points = ArrayList<Point>(4)
                for (a in 0..3) {
                    val b = (a + 1) % 4
                    if ((z[a] >= niveau) == (z[b] >= niveau)) continue
                    val f = (niveau - z[a]).toDouble() / (z[b] - z[a])
                    points += Point.fromLngLat((ouest + i + dx[a] + f * (dx[b] - dx[a])) / 3600,
                        (y + dy[a] + f * (dy[b] - dy[a])) / 3600)
                }
                if (points.size == 4) {
                    // Ordre des bords S, E, N, O. Si le col est exactement au niveau
                    // demandé, les deux branches relient les bords opposés.
                    val determinant = (z[0] - niveau).toLong() * (z[2] - niveau) -
                        (z[1] - niveau).toLong() * (z[3] - niveau)
                    if (determinant < 0L) points.add(0, points.removeAt(3))
                    else if (determinant == 0L) points.add(1, points.removeAt(2))
                }
                for (p in points.indices step 2) {
                    if (points[p] == points[p + 1]) continue
                    require(++total <= 60_000) { "Relief trop dense à cette échelle" }
                    lignes.getOrPut(niveau) { mutableListOf() }.add(listOf(points[p], points[p + 1]))
                }
            }
        }
        bas = haut
    }
    return lignes
}

internal fun courbesTerrain(zone: ParcelBounds, grille: PackGrid, verifier: () -> Unit): AtlasLayer {
    val items = lignesNiveau(zone, verifier, grille::get).map { (niveau, lignes) ->
        AtlasItem(MultiLineString.fromLngLats(lignes), name = niveau.toString(), band = if (niveau % 50 == 0) 1 else 0)
    }
    return AtlasLayer(items)
}
