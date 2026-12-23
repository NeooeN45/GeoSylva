package com.forestry.counter.presentation.screens.forestry

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.forestry.counter.data.packs.CouvertureDuPack
import com.forestry.counter.domain.location.ParcelBounds
import com.quintessences.geosylva.cartography.mapbox.MapCameraFitCommand
import com.quintessences.geosylva.cartography.mapbox.MapCameraPadding
import com.quintessences.geosylva.cartography.mapbox.MapCoordinate
import java.util.UUID

/** Une adresse en ligne n’hérite jamais du département d’un pack installé. */
internal fun lieuCarte(repere: String?, adresse: String?, departement: String?, couverture: CouvertureDuPack?): String {
    val pack = departement?.takeIf { repere != null || (adresse == null &&
        (couverture == CouvertureDuPack.COMPLETE || couverture == CouvertureDuPack.PARTIELLE)) }
    return listOfNotNull(repere ?: adresse,pack).joinToString(" · ").ifBlank { "Explorer un lieu" }
}

internal fun panneauLateral(largeur: Dp, hauteur: Dp, clavier: Boolean): Boolean =
    largeur > hauteur && hauteur < 580.dp && largeur >= 580.dp && !clavier

/** Garder l’échelle et les crédits sous le repère sélectionné, y compris en paysage. */
internal fun margesRepere(
    largeur: Dp, hauteur: Dp, haut: Dp, pied: Dp, panneauDroit: Dp, densite: Float,
): MapCameraPadding {
    val marge = (hauteur - 80.dp).coerceAtLeast(0.dp)
    val titre = minOf(haut + 103.dp, marge * .5f)
    val bas = minOf(pied + 60.dp,marge - titre)
    val droite = minOf(panneauDroit + 40.dp,(largeur - 95.dp).coerceAtLeast(0.dp))
    fun px(valeur: Dp) = valeur.value.toDouble() * densite
    return MapCameraPadding(top = px(titre), bottom = px(bas), right = px(droite))
}

/** Le pied n’est pas à soustraire de la hauteur lorsque le volet est sur le côté. */
internal fun cadrageFonds(
    zone: ParcelBounds, largeur: Dp, hauteur: Dp, haut: Dp, pied: Dp, panneauDroit: Dp, navigation: Dp,
    densite: Float,
): MapCameraFitCommand? {
    val carte = largeur - panneauDroit
    if (hauteur <= haut+32.dp || carte <= 48.dp || !densite.isFinite() || densite <= 0f) return null
    val reserve = if (panneauDroit > 0.dp) navigation+26.dp else pied+54.dp
    val gauche = minOf(25.dp,carte*.08f)
    val droite = minOf(76.dp,carte*.22f)+panneauDroit
    val bas = minOf(reserve,(hauteur-haut-60.dp).coerceAtLeast(0.dp))
    fun px(valeur: Dp) = valeur.value.toDouble() * densite
    return MapCameraFitCommand(UUID.randomUUID().toString(),
        listOf(MapCoordinate(zone.west,zone.south),MapCoordinate(zone.east,zone.north)),
        px(haut),px(gauche),px(bas),px(droite))
}
