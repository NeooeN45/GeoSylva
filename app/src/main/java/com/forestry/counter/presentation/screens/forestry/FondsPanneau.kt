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

@Composable
internal fun AlerteCarte(texte: String, action: String? = null, clic: () -> Unit = {}) {
    val n = couleursCarte
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).background(n.sable,RoundedCornerShape(16.dp))
        .padding(horizontal = 10.dp, vertical = if (action == null) 10.dp else 3.dp).semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Icon(Icons.Default.Info,null,Modifier.size(18.dp),tint = n.ocre)
        Text(texte,Modifier.weight(1f),fontSize = 13.sp,lineHeight = 17.sp,color = n.encre)
        if (action != null) TextButton(clic,contentPadding = PaddingValues(horizontal = 5.dp)) {
            Text(action,fontWeight = FontWeight.SemiBold,fontSize = 13.sp,color = n.vert)
        }
    }
}

@Composable
internal fun MessagePack(carte: DonneesFonds) {
    val cache = carte.donnees
    when {
        carte.pack == null -> AlerteCarte("Aucun pack compatible installé. Les couches départementales sont suspendues.")
        cache.tropLoin -> AlerteCarte("Zoomez sur la zone du pack pour afficher les couches.")
        cache.couverture == CouvertureDuPack.HORS_ZONE -> AlerteCarte("Centre de la carte hors du pack " + carte.departement + ".")
        cache.erreur || cache.couches.values.any { it.failed } ->
            AlerteCarte("Lecture du pack incomplète.", "Réessayer") { carte.session.relance++ }
        cache.couverture == CouvertureDuPack.PARTIELLE -> AlerteCarte("Le pack ne couvre qu’une partie de la vue.")
        cache.dessinPartiel || carte.visibles.any { carte.couches[it]?.limited == true } ->
            AlerteCarte("Extrait partiel. Zoomez pour voir plus de détails.")
    }
}

@Composable
internal fun MessageFond(carte: DonneesFonds) {
    val s = carte.session
    val nom = carte.titreFond
    when {
        !carte.enLigne -> AlerteCarte("Hors ligne · $nom sur cet appareil")
        s.incident && !s.historique -> AlerteCarte(s.choix.fond.titre + " indisponible · $nom", "Réessayer") {
            s.choisir(s.choix.fond)
        }
        carte.repli -> AlerteCarte("Terrain indisponible ici · $nom")
    }
}

private fun LazyListScope.raccourcis(carte: DonneesFonds, parcelle: SearchParcel?) {
    val s = carte.session
    val choix = carte.choix
    // Ancrer les raccourcis sur les choix autorisés. Le cache se vide au recentrage et
    // sa lecture ne doit pas ajouter un bouton sous le doigt pendant le choix du fond.
    val selection = choix.couches.active
    item {
        val n = couleursCarte
        VignettesFonds(carte,parcelle)
        MessageFond(carte)
        if (s.signet != null && s.signet != choix.pourSignet()) {
            TextButton({ s.rappeler(carte.autorisees) },modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.BookmarkBorder,null,Modifier.size(19.dp),tint = n.vert)
                Text(" Rappeler ma vue",color = n.vert)
            }
        }
        HorizontalDivider(Modifier.padding(top = 9.dp),color = n.trait)
        Row(Modifier.fillMaxWidth().heightIn(min = 49.dp),verticalAlignment = Alignment.CenterVertically) {
            Text("Couches",color = n.encre,fontWeight = FontWeight.Bold,fontSize = 16.sp,modifier = Modifier.padding(end = 7.dp))
            if (selection.isNotEmpty()) PastilleCarte(selection.size)
            Spacer(Modifier.weight(1f))
            TextButton({ s.afficher(PanneauFonds.COUCHES) }, contentPadding = PaddingValues(horizontal = 3.dp)) {
                Text("Tout voir",color = n.vert,fontSize = 14.sp)
                Icon(Icons.Default.ChevronRight,null,Modifier.size(18.dp),tint = n.vert)
            }
        }
        MessagePack(carte)
    }
    itemsIndexed(choix.raccourcis) { i, cle ->
        if (i > 0) HorizontalDivider(color = couleursCarte.trait)
        LigneCouche(carte,cle,courte = true)
    }
    if (selection.any { it !in choix.raccourcis }) item {
        TextButton({
            s.filtre = FiltreFonds.ACTIVES
            s.afficher(PanneauFonds.COUCHES)
        },modifier = Modifier.fillMaxWidth()) {
            Text(if (selection.size == 1) "Voir la couche choisie" else "Voir les " + selection.size + " couches choisies",
                color = couleursCarte.vert)
        }
    }
}

private fun LazyListScope.lieuxDuPack(carte: DonneesFonds, selectionner: (LieuDuPack) -> Unit, adresse: (() -> Unit)?) {
    val s = carte.session
    val cache = carte.donnees
    val requete = termesCarte(s.lieuRecherche)
    val liste = if (requete.length >= 2) cache.lieux else carte.couches["lieux"]?.items.orEmpty()
        .mapIndexedNotNull { i,item -> item.anchor?.let { LieuDuPack("visible-$i",item.name,it) } }.sortedBy { it.nom }
    item {
        val n = couleursCarte
        val attente = cache.indexation || cache.rechercheEnCours
        val indice = when {
            carte.pack == null -> "Aucun pack compatible installé."
            requete.length < 2 && liste.isEmpty() -> "Tapez au moins deux lettres pour chercher dans le pack."
            requete.length < 2 -> liste.size.toString() + " lieux-dits autour de la carte"
            attente -> "Recherche dans le pack…"
            liste.isEmpty() -> "Aucun résultat dans le pack."
            liste.size == 1 -> "1 résultat · " + carte.departement
            liste.size >= 24 -> "Premiers résultats · " + carte.departement
            else -> liste.size.toString() + " résultats · " + carte.departement
        }
        if (attente) LinearProgressIndicator(Modifier.fillMaxWidth(),color = n.actif)
        Text(indice,Modifier.padding(vertical = 10.dp),color = n.secondaire,fontSize = 13.sp,lineHeight = 17.sp)
        if (cache.rechercheEnErreur) AlerteCarte("Recherche locale incomplète.", "Réessayer") { s.relance++ }
        if (cache.index?.partiel == true) AlerteCarte("Index partiel des lieux-dits.")
        if (liste.isNotEmpty()) Text("Le point situe la zone et ne désigne pas un accès.",color = n.secondaire,
            fontSize = 13.sp,lineHeight = 17.sp,modifier = Modifier.padding(bottom = 5.dp))
    }
    itemsIndexed(liste) { i,lieu ->
        val n = couleursCarte
        val focus = LocalFocusManager.current
        HorizontalDivider(color = n.trait)
        Row(Modifier.fillMaxWidth().testTag("lieu_$i").clickable {
            focus.clearFocus()
            selectionner(lieu)
        }.heightIn(min = 51.dp).padding(vertical = 5.dp),verticalAlignment = Alignment.CenterVertically) {
            Icon(if (lieu.foret) Icons.Default.Forest else Icons.Default.LocationOn,
                if (lieu.foret) "Forêt publique" else "Lieu-dit",Modifier.size(21.dp),tint = n.vert)
            val doublon = liste.count { it.nom == lieu.nom } > 1
            TitreCarte(lieu.nom.titreDuLieu(),when {
                doublon -> String.format(Locale.FRANCE, "%.4f° N · %.4f° %s", lieu.point.latitude(),
                    kotlin.math.abs(lieu.point.longitude()), if (lieu.point.longitude() < 0) "O" else "E")
                lieu.foret -> "Forêt publique"
                else -> null
            },Modifier.weight(1f).padding(horizontal = 9.dp))
            Icon(Icons.Default.ChevronRight,null,Modifier.size(20.dp),tint = n.vert)
        }
    }
    if (adresse != null) item {
        TextButton(adresse,modifier = Modifier.fillMaxWidth()) {
            Text("Rechercher une adresse en ligne",color = couleursCarte.vert)
        }
    }
}

@Composable
internal fun PanneauDeCarte(
    carte: DonneesFonds, parcelle: SearchParcel?, modifier: Modifier,
    outils: (() -> Unit)?, selectionner: (LieuDuPack) -> Unit, adresse: (() -> Unit)?,
) {
    val s = carte.session
    val page = s.panneau ?: return
    val n = couleursCarte
    val focus = LocalFocusManager.current
    val fermer = { focus.clearFocus(); s.afficher(null) }
    val retour = { focus.clearFocus(); s.retour() }
    val legende = { focus.clearFocus(); s.afficher(PanneauFonds.LEGENDE) }
    BackHandler(onBack = retour)
    Surface(modifier.testTag("panneau_" + page.name),color = n.papier,contentColor = n.encre,shadowElevation = 9.dp,
        shape = RoundedCornerShape(topStart = 27.dp,topEnd = 27.dp)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            PoigneeCarte()
            EnteteCarte(when(page) {
                PanneauFonds.FONDS -> "Fonds et couches"
                PanneauFonds.COUCHES -> "Couches"
                PanneauFonds.DETAIL -> "Réglages"
                PanneauFonds.LEGENDE -> "Légende et sources"
                PanneauFonds.LIEUX -> "Explorer un lieu"
            },retour.takeUnless { page == PanneauFonds.FONDS },legende.takeIf { page == PanneauFonds.COUCHES },fermer)
            val compact = WindowInsets.ime.getBottom(LocalDensity.current) > 0
            val defilement = key(page, s.filtre, s.cle) { rememberLazyListState() }
            LaunchedEffect(s.requete,s.lieuRecherche,defilement) { defilement.scrollToItem(0) }
            LazyColumn(Modifier.fillMaxWidth().weight(1f,fill = false).testTag("liste_fonds"),
                state = defilement,contentPadding = PaddingValues(start = 16.dp,end = 16.dp,top = 6.dp,bottom = 4.dp)) {
                when (page) {
                    PanneauFonds.FONDS -> raccourcis(carte,parcelle)
                    PanneauFonds.COUCHES -> {
                        item { FiltresCouches(carte) }
                        catalogueCouches(carte,outils)
                    }
                    PanneauFonds.DETAIL -> detailCouche(carte)
                    PanneauFonds.LEGENDE -> legendeFonds(carte,parcelle)
                    PanneauFonds.LIEUX -> {
                        item { ChampCarte(s.lieuRecherche,"Rechercher un lieu-dit") { s.lieuRecherche = it } }
                        lieuxDuPack(carte,selectionner,adresse)
                    }
                }
            }
            if (!compact || page !in setOf(PanneauFonds.LIEUX,PanneauFonds.COUCHES)) {
                if (page != PanneauFonds.FONDS) HorizontalDivider(color = n.trait)
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp,vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    if (page == PanneauFonds.FONDS) {
                        if (LocalDensity.current.fontScale > 1.15f)
                            RondCarte(Icons.AutoMirrored.Filled.List,"Légende et sources",n.doux,clic = legende)
                        else BoutonCarte("Légende",Icons.AutoMirrored.Filled.List,Modifier.weight(.88f),clic = legende)
                    }
                    if (page == PanneauFonds.DETAIL && s.cle in carte.autorisees) {
                        RondCarte(Icons.Default.RestartAlt,"Rétablir l’opacité",n.doux) {
                            s.choix = s.choix.opacite(s.cle,opaciteInitiale(s.cle),carte.autorisees)
                        }
                    }
                    BoutonCarte("Voir la carte",Icons.AutoMirrored.Filled.ArrowForward,Modifier.weight(1.7f),
                        principal = true,fin = true,clic = fermer)
                }
            }
        }
    }
}
