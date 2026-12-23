package com.forestry.counter.presentation.screens.forestry.cartes

import com.forestry.counter.data.packs.*
import com.quintessences.geosylva.cartography.mapbox.*
import com.mapbox.geojson.LineString
import com.mapbox.geojson.Point
import kotlin.math.*

internal data class AtlasTheme(val name: String, val keys: List<String>)
internal val themes = listOf(
    AtlasTheme("Raccourcis", listOf("onf_parcels","cadastre","routes","vegetation","relief")),
    AtlasTheme("Foncier", listOf("onf_parcels","cadastre","public_forests","lieux")),
    AtlasTheme("Forêt", listOf("vegetation","anciennete","ser","zonages")),
    AtlasTheme("Terrain", listOf("routes","relief","eau","plans_eau","porteur","skidder")),
)

internal data class LayerDefinition(
    val label: String, val colors: List<String>, val legends: List<String>, val opacity: Float,
)
private fun layer(name: String, opacity: Float, vararg colors: Pair<String, String>) =
    LayerDefinition(name, colors.map { "#" + it.first }, colors.map { it.second }, opacity)

private fun access(name: String) = layer(name,.48f, "8B4260" to "Inaccessible selon le modèle",
    "A16543" to "Pente trop forte", "53AA7B" to "0 à 250 m", "9BC55C" to "250 à 500 m",
    "DFD360" to "500 à 1 000 m", "ECAF55" to "1 000 à 1 500 m", "DF7F48" to "1 500 à 2 000 m",
    "BB4741" to "Plus de 2 000 m")

/** L’ordre de dessin conserve les limites au-dessus des surfaces thématiques. */
internal val definitions = linkedMapOf(
    "ser" to layer("Sylvoécorégions",.29f,"61AA83" to "Région écologique"),
    "public_forests" to layer("Forêts publiques",.72f,"87DCAD" to "Périmètre de la forêt publique"),
    "anciennete" to layer("Ancienneté du couvert",.45f,"208061" to "Forêt ancienne",
        "91C969" to "Forêt récente", "D89A4E" to "Forêt disparue"),
    "vegetation" to layer("Formations forestières",.48f,"4CAA52" to "Feuillus", "18877D" to "Résineux",
        "95B45E" to "Mélange de feuillus et résineux", "9ED498" to "Forêt ouverte", "E0C388" to "Lande ou absence de couvert"),
    "relief" to layer("Pentes",.46f, "439775" to "Moins de 10 %", "B8D77D" to "10 à moins de 20 %",
        "F2CA63" to "20 à moins de 30 %", "E4914F" to "30 à moins de 40 %", "B25042" to "40 % et plus"),
    "porteur" to access("Débardage · porteur"),
    "skidder" to access("Débardage · débusqueur"),
    "zonages" to layer("Milieux naturels",.45f,"BA8DE3" to "Zonage environnemental"),
    "lieux" to layer("Lieux-dits",1f,"E8C898" to "Nom et contour du lieu-dit"),
    "onf_parcels" to layer("Parcelles ONF",1f, "2CA776" to "Contour sélectionné et numéros forestiers"),
    "cadastre" to layer("Cadastre",.85f,"8CDDFF" to "Limites cadastrales et numéros à fort zoom"),
    "routes" to layer("Routes et chemins",.9f,"FFD17B" to "Route ou piste empierrée",
        "FFE192" to "Chemin", "FFECAA" to "Sentier"),
    "eau" to layer("Cours d’eau",.9f,"48B9EF" to "Tronçon hydrographique"),
    "plans_eau" to layer("Plans d’eau",.88f,"30B4EB" to "Bassin, mare ou retenue"),
)
internal data class LayerChoices(
    val active: Set<String> = linkedSetOf("onf_parcels","routes"),
    val opacities: Map<String, Float> = emptyMap(),
    val preview: Boolean = false,
    val labels: Boolean = true,
) {
    val visible get() = if (preview) emptySet() else active
    fun toggle(key: String) = if (key !in definitions) this else copy(
        active = if (key in active) active - key else active + key, preview = false)
    fun opacity(key: String, amount: Float) = if (key !in definitions || !amount.isFinite()) this
        else copy(opacities = opacities + (key to amount.coerceIn(.05f,1f)))
    fun alpha(key: String) = opacities[key] ?: definitions.getValue(key).opacity
}

internal data class AtlasTarget(val key: String, val item: AtlasItem, val owner: String? = null) {
    val title get() = when (key) {
        "onf_parcels" -> "Parcelle " + item.name
        "cadastre" -> "Cadastre " + item.name.takeLast(6)
        else -> item.name
    }
}
internal data class AtlasScene(val overlay: MapOverlayScene, val targets: Map<MapFeatureKey,AtlasTarget>)

internal fun distanceMetres(points: List<MapCoordinate>): Double = points.zipWithNext { a,b ->
    val p = Math.toRadians(a.latitude)
    val q = Math.toRadians(b.latitude)
    val d = sin((q-p)/2).pow(2) + cos(p)*cos(q)*sin(Math.toRadians(b.longitude-a.longitude)/2).pow(2)
    12_742_017.6 * asin(sqrt(d.coerceIn(0.0,1.0)))
}.sum()

internal fun atlasStyle(key: String, band: Int, alpha: Double, satellite: Boolean): MapOverlayStyle {
    val color = definitions.getValue(key).colors[band]
    fun outline(hex: String, width: Double, dash: List<Double> = emptyList(), fill: Double = 0.0) =
        MapOverlayStyle(hex, lineWidth = width, lineDashArray = dash, fillOpacity = fill, opacity = alpha)
    return when (key) {
        "onf_parcels" -> outline(if (satellite) "#E2F3E4" else "#365946", 1.0).copy(opacity = alpha*.7)
        "cadastre" -> outline(if (satellite) color else "#156FA3", 1.1)
        "routes" -> outline(if (satellite) color else "#A86819", listOf(2.35,1.8,1.3)[band],
            if (band == 0) emptyList() else listOf(2.4,2.1)).copy(strokeColorHex = "#635129",strokeWidth = .45)
        "lieux" -> outline(color,1.3,listOf(4.0,2.5))
        "public_forests" -> outline(color,2.4,listOf(4.0,2.0),.19)
        "zonages" -> outline(color,1.6,listOf(4.0,2.0),.8).copy(fillPattern = MapOverlayFillPattern.HATCH)
        "eau" -> outline(color,2.3)
        "plans_eau" -> outline(color,1.8,fill = .94)
        else -> outline(color,0.0,fill = 1.0)
    }
}

internal fun atlasScene(scope: String, revision: Long, choices: LayerChoices, selection: AtlasTarget?,
                        layers: Map<String, AtlasLayer>, people: List<AtlasTarget>, satellite: Boolean,
                        detail: Boolean, measure: List<MapCoordinate>): AtlasScene {
    val items = mutableListOf<MapOverlayFeature>()
    val targets = mutableMapOf<MapFeatureKey,AtlasTarget>()
    var priority: MapFeatureKey? = null
    fun add(key: String, shape: com.mapbox.geojson.Geometry, style: MapOverlayStyle,
            target: AtlasTarget? = null, label: String? = null): MapFeatureKey {
        val feature = MapFeatureKey(key, items.size.toString())
        items += MapOverlayFeature(feature, shape, style, label, selectable = target != null)
        if (target != null) targets[feature] = target
        return feature
    }
    fun label(target: AtlasTarget, text: String, main: Boolean, alpha: Double) {
        val anchor = target.item.anchor ?: return
        val style = MapOverlayStyle(colorHex = "#165038", pointRadius = 0.0, lineWidth = 0.0, opacity = alpha,
            labelColorHex = if (main) "#FFFFFF" else if (target.key == "cadastre") "#155875" else "#254A39",
            labelSize = if (main) 16.0 else 12.5,
            labelBadge = if (main) MapOverlayLabelBadge.FILLED_CIRCLE else MapOverlayLabelBadge.PILL)
        val feature = add("labels", anchor, style, target, text)
        if (main) priority = feature
    }
    val chosen = selection?.takeIf { it.key in choices.visible && measure.isEmpty() }
    val labels = mutableListOf<AtlasTarget>()
    for (key in definitions.keys) {
        if (key !in choices.visible) continue
        val opacity = choices.alpha(key).toDouble()
        val rows = layers[key]?.items.orEmpty()
        val local = if (key == "onf_parcels") people else emptyList()
        val values = rows.map { AtlasTarget(key,it) } + local
        for (t in values) {
            val item = t.item
            if (chosen != null && chosen.key == key && (chosen.item.id == item.id ||
                    (item.name == chosen.item.name && item.bounds == chosen.item.bounds))) continue
            val selectable = key in setOf("cadastre","onf_parcels","lieux","public_forests")
            add(key, item.geometry, atlasStyle(key, item.band, opacity, satellite), t.takeIf { selectable })
            if (key == "plans_eau" && item.anchor != null) add(key,item.anchor,
                MapOverlayStyle("#086B9C",pointRadius = 6.0, opacity = opacity, strokeWidth = 1.7), t)
            if (choices.labels && (key == "onf_parcels" || key == "lieux" || key == "cadastre" && detail))
                labels += t
        }
    }
    chosen?.let { t ->
        val alpha = choices.alpha(t.key).toDouble()
        add("selection",t.item.geometry,MapOverlayStyle("#0B986D",lineWidth=2.7,
            fillOpacity=.25,strokeWidth=1.35,opacity=alpha),t)
        if (choices.labels && t.key == "onf_parcels") label(t,t.item.name,true,alpha)
    }
    if (measure.isEmpty()) labels.sortedBy { if (it.key == "onf_parcels") 0 else 1 }.take(160).forEach {
        val text = if (it.key == "cadastre") it.item.name.takeLast(6) else it.item.name
        label(it,text,false,choices.alpha(it.key).toDouble())
    }
    val vertices = measure.map { Point.fromLngLat(it.longitude, it.latitude) }
    val line = MapOverlayStyle("#FCD074",lineWidth=3.0,pointRadius=5.0,strokeWidth=1.2,strokeColorHex="#173A24")
    if (vertices.size > 1) add("measure", LineString.fromLngLats(vertices),line)
    vertices.forEach { add("measure",it,line) }
    return AtlasScene(MapOverlayScene(scope,revision,items,priority),targets)
}
