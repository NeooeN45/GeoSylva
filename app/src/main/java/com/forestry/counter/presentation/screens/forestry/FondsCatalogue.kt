package com.forestry.counter.presentation.screens.forestry

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.forestry.counter.data.packs.*
import com.forestry.counter.presentation.screens.forestry.cartes.definitions
import com.quintessences.geosylva.cartography.mapbox.*
import java.util.Locale
import kotlin.math.roundToInt
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalUriHandler

internal fun DonneesFonds.etatCouche(cle: String): String? = when {
    pack == null -> "Pack absent"
    cle !in autorisees -> "Couche indisponible"
    donnees.tropLoin -> "Zoomez sur la carte"
    donnees.couverture == CouvertureDuPack.HORS_ZONE -> "Hors du pack"
    donnees.erreur || couches[cle]?.failed == true -> "Lecture impossible"
    cle !in couches -> if (donnees.lecture) "Chargement…" else "À charger"
    couches[cle]?.items.isNullOrEmpty() -> "Aucune donnée ici"
    couches[cle]?.limited == true -> "Extrait partiel · Zoomez"
    else -> null
}

private fun sourceCourte(cle: String, couche: AtlasLayer?): String? {
    val source = when (cle) {
        "cadastre", "lieux" -> "DGFiP"
        "onf_parcels", "public_forests" -> "ONF"
        "zonages" -> "INPN"
        "relief", COURBES_TERRAIN -> "Skadi"
        else -> "IGN"
    }
    val date = couche?.credit?.split(" · ")?.dropLast(1)?.lastOrNull()
        ?.takeIf { it.matches(Regex("""\d{4}(-\d{2}){0,2}""")) } ?: return null
    val mois = date.split('-').getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..12 }
    val edition = if (mois == null) date else java.time.Month.of(mois)
        .getDisplayName(java.time.format.TextStyle.SHORT,Locale.FRENCH) + " " + date.take(4)
    return "$source · $edition"
}

@Composable
private fun InterrupteurCarte(nom: String, coche: Boolean, disponible: Boolean, clic: () -> Unit) {
    val n = couleursCarte
    val teinte = if (coche) n.actif else Color(0xFF809186)
    Box(Modifier.size(48.dp).toggleable(value = coche, enabled = disponible, role = Role.Switch) { clic() }
        .semantics { contentDescription = nom }, contentAlignment = Alignment.CenterEnd) {
        Box(Modifier.size(44.dp,26.dp)
            .background(if (disponible) teinte else n.trait,CircleShape).padding(3.dp)) {
            Box(Modifier.align(if (coche) Alignment.CenterEnd else Alignment.CenterStart)
                .size(20.dp).background(if (coche) n.papier else Color.White,CircleShape)) {
                if (coche) Icon(Icons.Default.Check,null,Modifier.padding(2.dp).fillMaxSize(),tint = n.vert)
            }
        }
    }
}

@Composable
internal fun LigneCouche(carte: DonneesFonds, cle: String, courte: Boolean = false, detail: Boolean = false) {
    val n = couleursCarte
    val s = carte.session
    val nom = definitions.getValue(cle).label
    val actif = cle in carte.choix.couches.active
    val dispo = cle in carte.disponibles
    val masque = actif && s.choix.couches.preview
    val probleme = carte.etatCouche(cle)
    val sousTitre = when {
        probleme != null -> probleme
        masque -> "Temporairement masquée"
        courte -> null
        detail -> if (actif) "Affichée sur la carte" else "Masquée"
        else -> sourceCourte(cle,carte.couches[cle])
    }
    Row(Modifier.fillMaxWidth().heightIn(min = if (courte) 54.dp else 61.dp).testTag("couche_$cle"),
        verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).heightIn(min = 48.dp)
            .then(if (detail) Modifier else Modifier.clip(RoundedCornerShape(12.dp))
                .clickable(onClickLabel = "Régler $nom") { s.afficher(PanneauFonds.DETAIL,cle) })
            .padding(vertical = 5.dp),verticalAlignment = Alignment.CenterVertically) {
            TuileCarte(cle)
            TitreCarte(nom,sousTitre,Modifier.weight(1f).padding(horizontal = 10.dp))
            if (!detail) {
                if (actif && dispo) Text((carte.choix.couches.alpha(cle)*100).roundToInt().toString()+" %",
                    color = n.secondaire,fontSize = 13.sp,fontWeight = FontWeight.Medium)
                Icon(Icons.Default.ChevronRight,null,Modifier.size(20.dp),tint = n.secondaire)
            }
        }
        // Une sélection suspendue par le zoom reste cochée. La seconde ligne en explique la cause.
        InterrupteurCarte(nom,actif,dispo || (actif && cle in carte.autorisees)) {
            s.choix = s.choix.basculer(cle,carte.autorisees)
        }
    }
}

@Composable
private fun Symboles(carte: DonneesFonds, cle: String) {
    val n = couleursCarte
    for (symbole in symbolesFonds(cle,carte.contrasteFort || n.nuit)) {
        val style = symbole.style
        val teinte = Color(android.graphics.Color.parseColor(style.colorHex))
        val trait = style.lineWidth > 0 && style.fillOpacity == 0.0
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp),verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            if (trait) Canvas(Modifier.size(40.dp,18.dp).background(
                if (carte.contrasteFort || n.nuit) Color(0xFF263F34) else n.fond,RoundedCornerShape(6.dp))) {
                val ep = style.lineWidth.toFloat().dp.toPx().coerceAtLeast(1.dp.toPx())
                val tirets = style.lineDashArray.map { it.toFloat()*ep }.toFloatArray()
                drawLine(teinte,Offset(4.dp.toPx(),center.y),Offset(size.width-4.dp.toPx(),center.y),
                    strokeWidth = ep,pathEffect = if (tirets.isEmpty()) null else PathEffect.dashPathEffect(tirets))
            } else Canvas(Modifier.size(18.dp,13.dp).clip(RoundedCornerShape(4.dp)).background(teinte)) {
                if (style.fillPattern == MapOverlayFillPattern.HATCH) {
                    for (i in -2..4) {
                        val x = i * 6.dp.toPx()
                        drawLine(n.papier,Offset(x,size.height),Offset(x+size.height,0f),1.dp.toPx())
                    }
                }
            }
            Text(symbole.nom,color = n.encre,fontSize = 14.sp,lineHeight = 18.sp)
        }
    }
}

@Composable
private fun Provenance(carte: DonneesFonds, cle: String) {
    val n = couleursCarte
    val couche = carte.couches[cle]
    val date = sourceCourte(cle,couche)
    if (date != null) Text(date,color = n.encre,fontSize = 14.sp,fontWeight = FontWeight.Bold)
    val credit = couche?.credit?.takeIf { it.isNotBlank() }
    if (credit != null) Text(credit,Modifier.padding(vertical = 4.dp),color = n.secondaire,fontSize = 13.sp,lineHeight = 18.sp)
}

internal fun LazyListScope.detailCouche(carte: DonneesFonds) {
    val s = carte.session
    val cle = s.cle
    if (cle !in carte.autorisees) {
        item { Text("Cette couche n’est plus disponible.",color = couleursCarte.secondaire) }
        return
    }
    val choix = carte.choix.couches
    val actif = cle in carte.visibles
    val disponible = cle in carte.disponibles
    item {
        val n = couleursCarte
        LigneCouche(carte,cle,detail = true)
        if (choix.preview) TextButton({ s.choix = s.choix.masquer() }) { Text("Réafficher les couches",color = n.vert) }
        HorizontalDivider(color = n.trait)
        if (disponible) {
            val valeur = choix.alpha(cle)
            val pourcentage = (valeur*100).roundToInt().toString() + " %"
            Row(Modifier.fillMaxWidth().padding(top = 12.dp),verticalAlignment = Alignment.CenterVertically) {
                Text("Opacité",Modifier.weight(1f),fontSize = 15.sp,fontWeight = FontWeight.Medium,color = n.encre)
                Text(pourcentage, Modifier.background(n.doux,RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 5.dp),
                    color = n.vert,fontSize = 14.sp,fontWeight = FontWeight.Bold)
            }
            Slider(value = valeur,onValueChange = { s.choix = s.choix.opacite(cle,(it*100).roundToInt()/100f, carte.autorisees) },
                enabled = actif, valueRange = .05f..1f,
                modifier = Modifier.fillMaxWidth().testTag("opacite_$cle").semantics {
                    contentDescription = "Opacité de la couche"; stateDescription = pourcentage
                },colors = SliderDefaults.colors(thumbColor = n.actif,activeTrackColor = n.actif,inactiveTrackColor = n.trait))
        }
        if (cle == "cadastre") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Numéros au fort zoom",Modifier.weight(1f),fontSize = 14.sp,color = n.encre)
                InterrupteurCarte("Numéros au fort zoom",choix.labels,true) {
                    s.choix = s.choix.copy(couches = s.choix.couches.copy(labels = !choix.labels))
                }
            }
        }
        HorizontalDivider(color = n.trait)
        Text("Légende",Modifier.padding(top = 12.dp,bottom = 4.dp),color = n.encre,fontWeight = FontWeight.Bold,fontSize = 16.sp)
        Symboles(carte,cle)
        HorizontalDivider(Modifier.padding(vertical = 12.dp),color = n.trait)
        Provenance(carte,cle)
        val note = when (cle) {
            "cadastre" -> "Les limites cadastrales et le contour forestier peuvent différer."
            "routes" -> "Un chemin peut être privé, fermé ou impraticable. Vérifiez les accès avant de vous engager."
            "relief" -> "Pente indicative calculée sur la grille d’altitude du pack. Une pente de 10 % correspond à 10 m de dénivelé pour 100 m horizontaux."
            "porteur","skidder" -> "Distance modélisée de débardage. Vérifiez la desserte et les conditions du chantier sur place."
            "lieux" -> "Le repère situe le lieu-dit. Son emplacement ne désigne pas un accès."
            "vegetation" -> "La composition du peuplement peut avoir changé depuis la prise de vue."
            "zonages" -> "Un périmètre peut en recouvrir un autre. Consultez les règles applicables à la zone."
            else -> null
        }
        if (note != null) Text(note,Modifier.padding(vertical = 6.dp),color = n.secondaire,fontSize = 14.sp,lineHeight = 19.sp)
    }
}

private fun categorie(cle: String) = when (cle) {
    "cadastre", "public_forests", "lieux", "onf_parcels" -> FiltreFonds.FONCIER
    "vegetation", "anciennete", "ser", "zonages" -> FiltreFonds.FORET
    else -> FiltreFonds.TERRAIN
}

@Composable
internal fun FiltresCouches(carte: DonneesFonds) {
    val s = carte.session
    val n = couleursCarte
    ChampCarte(s.requete, "Rechercher une couche") { s.requete = it }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (filtre in FiltreFonds.entries) {
            val choisi = filtre == s.filtre
            Box(Modifier.heightIn(min = 46.dp).clip(CircleShape).background(if (choisi) n.doux else Color.Transparent)
                .clickable { s.filtre = filtre }.semantics { selected = choisi }
                .padding(horizontal = 11.dp,vertical = 6.dp),contentAlignment = Alignment.Center) {
                Text(filtre.nom,color = if (choisi) n.vert else n.secondaire,
                    fontWeight = FontWeight.SemiBold,fontSize = 13.sp,maxLines = 1)
            }
        }
    }
}

internal fun LazyListScope.catalogueCouches(carte: DonneesFonds, outils: (() -> Unit)?) {
    val s = carte.session
    val termes = termesCarte(s.requete)
    val selection = carte.choix.couches.active
    val resultat = ordreCouches.filter { cle ->
        cle in carte.autorisees && when (s.filtre) {
            FiltreFonds.TOUT -> true
            FiltreFonds.ACTIVES -> cle in selection
            else -> s.filtre == categorie(cle)
        } && correspondCarte(definitions.getValue(cle).label,termes)
    }
    item {
        val n = couleursCarte
        HorizontalDivider(color = n.trait)
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp),verticalAlignment = Alignment.CenterVertically) {
            Text(carte.pack?.let { carte.departement + " · " + it.version } ?: "Aucun pack compatible",Modifier.weight(1f),
                color = n.secondaire,fontSize = 13.sp,fontWeight = FontWeight.Bold)
            Text(resultat.size.toString() + if (resultat.size > 1) " couches" else " couche",fontSize = 12.sp,color = n.secondaire)
        }
        if (resultat.isEmpty()) Text(if (s.filtre == FiltreFonds.ACTIVES) "Aucune couche sélectionnée pour cette recherche."
            else "Aucune couche trouvée.",color = n.secondaire,fontSize = 14.sp)
        MessagePack(carte)
    }
    items(resultat, key = { it }) { cle ->
        LigneCouche(carte,cle)
        HorizontalDivider(color = couleursCarte.trait)
    }
    if (outils != null) item {
        TextButton(onClick = outils,modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Tune,null,tint = couleursCarte.vert)
            Text(" Mes données, imports et relief 3D",color = couleursCarte.vert)
        }
    }
}

internal fun LazyListScope.legendeFonds(carte: DonneesFonds, parcelle: SearchParcel?) {
    val s = carte.session
    item {
        val n = couleursCarte
        val nom = when {
            s.historique -> "Fond local"
            carte.fond == FondCarte.SATELLITE -> "Mapbox Satellite"
            carte.fond == FondCarte.ORTHO -> "IGN · BD ORTHO®"
            carte.fond == FondCarte.TERRAIN -> "Terrain · " + carte.departement
            else -> carte.fond.titre(s.libre)
        }
        val texte = when {
            s.historique -> "Données locales de l’appareil."
            carte.fond == FondCarte.SATELLITE -> "Mosaïque Satellite v9. La date de prise de vue dépend de la zone. Crédits détaillés sous le bouton d’information de la carte."
            carte.fond == FondCarte.ORTHO -> "© IGN · Géoplateforme · Licence Ouverte 2.0. La date de prise de vue varie selon la zone."
            carte.fond == FondCarte.TERRAIN -> "Formations forestières, voies et plans d’eau du pack. Courbes indicatives tracées tous les 10 m."
            else -> "Fond uni de GeoSylva. Aucune image distante."
        }
        TitreCarte(nom, null)
        Text(texte,Modifier.padding(vertical = 6.dp),color = n.secondaire,fontSize = 14.sp,lineHeight = 19.sp)
        if (!s.historique && carte.fond == FondCarte.SATELLITE) {
            val uri = LocalUriHandler.current
            val liens = listOf("© Mapbox" to "https://www.mapbox.com/", "© OpenStreetMap" to "https://www.openstreetmap.org/copyright",
                "© Maxar" to "https://www.maxar.com/", "Améliorer la carte" to "https://apps.mapbox.com/feedback/")
            for (paire in liens.chunked(2)) Row(Modifier.fillMaxWidth()) {
                for ((titre,lien) in paire) TextButton({ uri.openUri(lien) },contentPadding = PaddingValues(horizontal = 5.dp)) {
                    Text(titre,fontSize = 13.sp,color = n.vert)
                }
            }
        }
        if (!s.historique && carte.fond == FondCarte.TERRAIN) {
            Symboles(carte,COURBES_TERRAIN)
            for (cle in listOf(COURBES_TERRAIN,"vegetation","plans_eau","routes")) Provenance(carte,cle)
        }
        if (parcelle != null) {
            HorizontalDivider(Modifier.padding(vertical = 10.dp),color = n.trait)
            TitreCarte("Dossier",null)
            Row(Modifier.fillMaxWidth().padding(top = 6.dp),verticalAlignment = Alignment.CenterVertically) {
                if (parcelle.shape != null) Box(Modifier.size(18.dp,13.dp).background(Color(0xFF54C89C),RoundedCornerShape(4.dp)))
                Text(listOfNotNull("Parcelle " + parcelle.parcel.name,parcelle.hectaresText(),
                    "Contour absent".takeIf { parcelle.shape == null }).joinToString(" · "),Modifier.padding(start = 7.dp),
                    color = n.encre,fontSize = 14.sp)
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 12.dp),color = n.trait)
        TitreCarte(if (s.choix.couches.preview) "Couches masquées" else "Couches affichées",null)
        if (carte.visibles.isEmpty()) {
            if (s.choix.couches.preview) TextButton({ s.choix = s.choix.masquer() }) { Text("Réafficher les couches",color = n.vert) }
            else Text("Aucune couche affichée.",color = n.secondaire,fontSize = 14.sp)
        }
    }
    items(ordreCouches.filter { it in carte.visibles }) { cle ->
        LigneCouche(carte,cle,courte = true)
        Symboles(carte,cle)
        Provenance(carte,cle)
        HorizontalDivider(Modifier.padding(vertical = 10.dp),color = couleursCarte.trait)
    }
}
