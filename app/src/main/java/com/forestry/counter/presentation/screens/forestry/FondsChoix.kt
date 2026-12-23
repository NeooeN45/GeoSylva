package com.forestry.counter.presentation.screens.forestry

import com.forestry.counter.domain.calculation.cartography.CartographicCoordinate
import com.forestry.counter.domain.location.ParcelBounds
import com.forestry.counter.presentation.screens.forestry.cartes.LayerChoices
import com.forestry.counter.presentation.screens.forestry.cartes.definitions
import com.quintessences.geosylva.cartography.mapbox.MapFailureReason
import com.quintessences.geosylva.cartography.mapbox.MapRenderStatus
import java.text.Normalizer
import java.util.Locale

/** Dans un dossier sans géométrie, le tracé en cours peut servir de cible au recentrage. */
internal fun limitesDuTrace(points: List<CartographicCoordinate>): ParcelBounds? {
    if (points.isEmpty()) return null
    val marge = 0.00025
    return ParcelBounds(
        (points.minOf { it.longitude } - marge).coerceAtLeast(-180.0),
        (points.minOf { it.latitude } - marge).coerceAtLeast(-90.0),
        (points.maxOf { it.longitude } + marge).coerceAtMost(180.0),
        (points.maxOf { it.latitude } + marge).coerceAtMost(90.0)
    )
}

internal enum class FondCarte(val titre: String, val distant: Boolean = false) {
    SATELLITE("Satellite", true), ORTHO("Ortho IGN", true), TERRAIN("Terrain"), NEUTRE("Neutre");

    fun titre(libre: Boolean) = if (this == NEUTRE && !libre) "Contours" else titre
}

/** Un incident de tuile ne change pas la préférence. Seul un choix explicite relance cette source. */
internal data class EtatFond(val demande: FondCarte = FondCarte.SATELLITE, val echec: Boolean = false) {
    fun choisir(fond: FondCarte) = EtatFond(fond)
    fun echouer(source: FondCarte) = if (source == demande && source.distant) copy(echec = true) else this
    fun affiche(enLigne: Boolean, terrainDisponible: Boolean): FondCarte = when {
        demande == FondCarte.NEUTRE -> demande
        demande.distant && enLigne && !echec -> demande
        terrainDisponible -> FondCarte.TERRAIN
        else -> FondCarte.NEUTRE
    }
}

internal fun MapRenderStatus.panneDeFond(erreurCouches: Boolean) =
    this is MapRenderStatus.Failed && !erreurCouches &&
        reason in setOf(MapFailureReason.STYLE, MapFailureReason.SOURCE, MapFailureReason.TILE)

internal val ordreCouches = listOf("cadastre", "routes", "vegetation", "relief", "lieux", "public_forests",
    "onf_parcels", "anciennete", "zonages", "ser", "plans_eau", "eau", "porteur", "skidder")

internal fun opaciteInitiale(cle: String): Float = when (cle) {
    "cadastre" -> .60f
    "lieux" -> .85f
    else -> definitions.getValue(cle).opacity
}

internal data class ChoixFonds(
    val fond: FondCarte = FondCarte.SATELLITE,
    val couches: LayerChoices,
    val raccourcis: List<String>,
    val tuilesLocales: Boolean = false,
) {
    companion object {
        fun initial(libre: Boolean): ChoixFonds {
            val liste = if (libre) listOf("routes", "lieux") else listOf("cadastre", "routes")
            return ChoixFonds(couches = LayerChoices(active = liste.toSet(),
                opacities = listOf("cadastre", "lieux").associateWith(::opaciteInitiale)), raccourcis = liste)
        }
    }

    fun filtrer(autorisees: Set<String>): ChoixFonds {
        val admises = autorisees.intersect(definitions.keys)
        return copy(couches = couches.copy(active = couches.active.intersect(admises),
            opacities = couches.opacities.filterKeys { it in admises }.filterValues { it.isFinite() }
                .mapValues { it.value.coerceIn(.05f, 1f) }),
            raccourcis = raccourcis.filter { it in admises }.distinct().take(2))
    }

    fun basculer(cle: String, autorisees: Set<String>): ChoixFonds {
        if (cle !in autorisees || cle !in definitions) return this
        val nouvelle = couches.toggle(cle)
        val liste = if (cle in couches.active || cle in raccourcis) raccourcis
            else (listOf(cle) + raccourcis.sortedByDescending { it in nouvelle.active }).take(2)
        return copy(couches = nouvelle, raccourcis = liste)
    }

    fun opacite(cle: String, valeur: Float, autorisees: Set<String>): ChoixFonds =
        if (cle !in autorisees || cle !in definitions || !valeur.isFinite()) this
        else copy(couches = couches.opacity(cle, valeur))

    fun masquer() = copy(couches = couches.copy(preview = !couches.preview))
    fun pourSignet() = copy(couches = couches.copy(preview = false))
}

private val termesFonds = Regex("[^a-z0-9]+")
private val accentsFonds = Regex("\\p{M}+")
internal fun termesCarte(texte: String): String =
    Normalizer.normalize(texte.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(accentsFonds, "").replace("œ", "oe").replace(termesFonds, " ").trim()

internal fun correspondCarte(titre: String, termes: String): Boolean {
    val texte = termesCarte(titre)
    return termes.split(' ').all { it in texte }
}
