package com.forestry.counter.presentation.screens.forestry

import androidx.compose.runtime.*
import com.forestry.counter.data.packs.*
import com.forestry.counter.presentation.screens.forestry.cartes.*
import com.mapbox.geojson.Geometry
import com.quintessences.geosylva.cartography.mapbox.*
import kotlinx.coroutines.*
import java.util.Locale

/** Le même symbole sert au tracé Mapbox et à la légende de la couche. */
internal data class SymboleFond(val nom: String, val style: MapOverlayStyle)

internal fun symbolesFonds(cle: String, contraste: Boolean): List<SymboleFond> {
    fun ligne(nom: String, clair: String, fonce: String, epaisseur: Double, tirets: List<Double> = emptyList()) =
        SymboleFond(nom, MapOverlayStyle(if (contraste) fonce else clair, lineWidth = epaisseur, lineDashArray = tirets,
            fillOpacity = 0.0, strokeWidth = if (cle == "routes") .45 else 0.0,
            strokeColorHex = if (contraste) "#4B3927" else "#FFF9EC"))
    return when (cle) {
        "routes" -> listOf(
            ligne("Route", "#D68114", "#FFD17B", 2.6),
            ligne("Piste empierrée", "#D68114", "#FFD17B", 2.1, listOf(4.0, 1.0)),
            ligne("Chemin", "#D68114", "#FFE192", 1.9, listOf(2.6, 2.1)),
            ligne("Sentier", "#D68114", "#FFECCA", 1.5, listOf(.8, 2.7)),
        )
        "cadastre" -> listOf(ligne("Limite cadastrale", "#186F9E", "#9AE2FF", 1.2))
        "lieux" -> listOf(ligne("Limite de lieu-dit", "#73528A", "#E1C9FA", 1.3, listOf(4.6, 2.3)))
        "public_forests" -> listOf(ligne("Périmètre de la forêt publique", "#236946", "#87DCAD", 2.4))
        COURBES_TERRAIN -> listOf(ligne("Courbe de niveau · 10 m", "#A58459", "#B4A583", .85),
            ligne("Courbe maîtresse · 50 m", "#8A6238", "#D1BC93", 1.3))
        else -> definitions.getValue(cle).legends.mapIndexed { i, nom ->
            SymboleFond(nom, atlasStyle(cle, i, 1.0, contraste))
        }
    }
}

private fun categorieRoute(nom: String) = when {
    nom.startsWith("Sentier", true) -> 3
    nom.startsWith("Chemin", true) -> 2
    nom.startsWith("Route empierrée", true) -> 1
    else -> 0
}

private val termesDuToponyme = Regex("[\\p{L}\\p{M}]+")
private val liaisonsDuLieu = setOf("de","du","des","en","et","au","aux","le","la","les","sous","sur","l","d","à")
private val qualificatifs = setOf("domaniale","communale","départementale","syndicale")

/** Présentation uniquement. L’index et le libellé original du pack restent intacts. */
internal fun String.titreDuLieu(): String {
    val nom = trim().lowercase(Locale.FRENCH)
    return termesDuToponyme.replace(nom) { mot ->
        when {
            mot.range.first == 0 && mot.value == "foret" && nom.startsWith("foret de ") -> "Forêt"
            mot.range.first == 0 && mot.value == "chateau" && nom.startsWith("chateau de ") -> "Château"
            mot.range.first != 0 && mot.value in liaisonsDuLieu -> mot.value
            mot.value in qualificatifs && nom.startsWith("forêt ") -> mot.value
            else -> mot.value.replaceFirstChar { it.titlecase(Locale.FRENCH) }
        }
    }
}

private val boisJour = listOf("#C2DAB8", "#95BFA9", "#ABCCB0", "#D3DFBC", "#E4DFB9")
private val boisNuit = listOf("#294C3D", "#224337", "#2A4639", "#394E40", "#3F4939")

internal data class DessinFonds(
    val formes: List<MapOverlayFeature> = emptyList(),
    val incomplet: Boolean = false,
    val parcelles: Map<MapFeatureKey,Geometry> = emptyMap(),
)

internal fun dessinerFonds(
    couches: Map<String, AtlasLayer>, choix: LayerChoices, terrain: Boolean, nuit: Boolean,
    contraste: Boolean, detail: Boolean, repere: LieuDuPack?, verifier: () -> Unit = {},
): DessinFonds {
    val formes = ArrayList<MapOverlayFeature>()
    var incomplet = false
    val parcelles = mutableMapOf<MapFeatureKey,Geometry>()
    fun ajouter(cle: String, geometrie: Geometry, style: MapOverlayStyle, texte: String? = null, parcelle: Geometry? = null) {
        // Un polygone simplifié dégénéré ne doit pas faire disparaître les parcelles du dossier.
        try {
            val identifiant = MapFeatureKey("pack-$cle", formes.size.toString())
            formes.add(MapOverlayFeature(identifiant,geometrie,style,texte,selectable = false))
            if (parcelle != null) parcelles[identifiant] = parcelle
        } catch (_: IllegalArgumentException) { incomplet = true }
    }
    fun tracer(cle: String, fond: Boolean) {
        val contenu = couches[cle] ?: return
        val alpha = if (fond) 1.0 else choix.alpha(cle).toDouble()
        val styles = symbolesFonds(cle, contraste).map { it.style.copy(opacity = alpha) }
        val foret = if (nuit) boisNuit else boisJour
        for ((i,objet) in contenu.items.withIndex()) {
            if (i % 40 == 0) verifier()
            val classe = if (cle == "routes") categorieRoute(objet.name) else objet.band
            val symbole = styles.getOrNull(classe)
            if (symbole == null) { incomplet = true; continue }
            val style = when {
                !fond -> symbole
                cle == "vegetation" -> symbole.copy(colorHex = foret[classe])
                cle == "routes" -> symbole.copy(colorHex = if (nuit) "#B1BD9F" else "#FFFFFA",
                    strokeColorHex = if (nuit) "#364D3C" else "#B8A88D", strokeWidth = .65)
                cle == COURBES_TERRAIN -> symbole.copy(opacity = .8)
                else -> symbole
            }
            ajouter(if (fond) "terrain-$cle" else cle, objet.geometry, style)
            if (!fond && cle == "plans_eau") objet.anchor?.let { ajouter(cle,it,
                MapOverlayStyle("#086B9C",pointRadius = 5.0, opacity = alpha, strokeWidth = 1.6)) }
        }
    }
    if (terrain) for (cle in listOf("vegetation", COURBES_TERRAIN, "plans_eau", "routes")) tracer(cle,true)
    for (cle in definitions.keys) if (cle in choix.visible) tracer(cle, false)

    var reste = 120
    for (cle in listOf("onf_parcels", "lieux", "cadastre")) {
        if (cle !in choix.visible || (cle == "cadastre" && (!detail || !choix.labels))) continue
        val style = MapOverlayStyle(pointRadius = 0.0, lineWidth = 0.0, opacity = choix.alpha(cle).toDouble(),
            labelColorHex = when (cle) { "cadastre" -> "#155875"; "lieux" -> "#57366F"; else -> "#254A39" },
            labelSize = 12.0, labelBadge = MapOverlayLabelBadge.PILL)
        for (objet in couches[cle]?.items.orEmpty()) {
            val point = objet.anchor ?: continue
            if (reste <= 0) break
            if (cle == "lieux" && objet.name == repere?.nom) continue
            val texte = when (cle) {
                "cadastre" -> objet.name.takeLast(6)
                "lieux" -> objet.name.titreDuLieu()
                else -> objet.name
            }
            if (texte.isBlank()) continue
            ajouter("noms-$cle", point, style, texte.take(46), objet.geometry.takeUnless { cle == "lieux" })
            reste--
        }
    }
    repere?.let {
        ajouter("destination", it.point, MapOverlayStyle("#15573F", pointSymbol = MapOverlayPointSymbol.PIN,
            pointRadius = 9.0, strokeWidth = 2.0, labelColorHex = "#15573F", labelSize = 14.0),
            it.nom.titreDuLieu().take(46))
    }
    return DessinFonds(formes, incomplet, parcelles)
}

internal fun prioriteCarte(formes: List<MapOverlayFeature>): MapFeatureKey? =
    formes.firstOrNull { it.key.layerId == "pack-destination" }?.key ?:
        formes.singleOrNull { it.key.layerId == SEARCH_LABEL }?.key

@Composable
internal fun couchesDuFond(carte: DonneesFonds, nuit: Boolean, zoom: Double): DessinFonds {
    val couches = carte.couches
    val choix = carte.choix.couches.copy(active = carte.visibles)
    val contraste = nuit || carte.contrasteFort
    val terrain = !carte.session.historique && carte.fond == FondCarte.TERRAIN
    val repere = carte.donnees.repere?.takeIf { carte.pack != null }
    val detail = zoom >= 15.5
    // Le cache est lié à une identité de pack et à un profil. Aucun ancien dessin ne traverse ce changement.
    return key(carte.donnees) {
        val dessin by produceState(DessinFonds(emptyList(),false), couches, choix, terrain, nuit, contraste, detail, repere) {
            val resultat = withContext(Dispatchers.Default) {
                dessinerFonds(couches, choix, terrain, nuit, contraste, detail, repere) { ensureActive() }
            }
            ensureActive()
            value = resultat
        }
        SideEffect { carte.donnees.dessinPartiel = dessin.incomplet }
        dessin
    }
}
