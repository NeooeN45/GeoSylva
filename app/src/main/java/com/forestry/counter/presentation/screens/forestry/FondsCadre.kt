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
import com.quintessences.geosylva.cartography.ui.MapTask

@Composable
internal fun CommandeFonds(carte: DonneesFonds, compact: Boolean) {
    val n = couleursCarte
    val s = carte.session
    val focus = LocalFocusManager.current
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Surface(onClick = { focus.clearFocus(); s.afficher(PanneauFonds.FONDS) },
            shape = CircleShape, color = n.papier, shadowElevation = 5.dp,modifier = Modifier.testTag("ouvrir_fonds")) {
            Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 13.dp),verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.Layers,"Fonds et couches",Modifier.size(20.dp),tint = n.vert)
                if (!compact) {
                    Text(if (s.historique) "Local" else carte.fond.titre(s.libre),color = n.vert,
                        fontWeight = FontWeight.SemiBold,fontSize = 14.sp,maxLines = 1)
                    if (carte.actives.isNotEmpty()) PastilleCarte(carte.visibles.size)
                    Icon(Icons.Default.ExpandMore,null,Modifier.size(17.dp),tint = n.vert)
                }
            }
        }
        if (carte.afficherOeil) Surface(color = n.papier,shape = CircleShape,shadowElevation = 5.dp) {
            OeilCarte(carte)
        }
    }
}

@Composable
private fun BarreDeCarte(carte: DonneesFonds, recherche: SearchSession?, mesure: Boolean, lieu: String?) {
    val n = couleursCarte
    val s = carte.session
    val choix = recherche?.selected
    val parcelle = recherche?.parcels?.singleOrNull()
    val nom = when {
        mesure && choix?.parcel != null -> "Mesure · " + choix.parcel.name
        mesure -> "Mesurer"
        s.libre -> "Carte libre"
        choix?.plot != null -> choix.plot.searchTitle()
        choix?.parcel != null -> "Parcelle " + choix.parcel.name
        else -> choix?.forest?.name ?: "Recherche sur carte"
    }
    val precision = if (s.libre) {
        val repere = carte.donnees.repere?.nom?.titreDuLieu()
        val departement = carte.departement?.takeIf { repere == null || repere.length <= 16 }
        lieuCarte(repere,lieu,departement,carte.donnees.couverture)
    } else listOfNotNull(choix?.forest?.name?.substringAfterLast(" de "), parcelle?.hectaresText())
        .joinToString(" · ").ifBlank { recherche?.query?.ifBlank { "Mes forêts" } ?: "Mes forêts" }
    Surface(shape = CircleShape,color = n.papier,shadowElevation = 6.dp) {
        Row(Modifier.fillMaxWidth().padding(4.dp),verticalAlignment = Alignment.CenterVertically) {
            when {
                s.libre && s.panneau != PanneauFonds.LIEUX && !mesure ->
                    RondCarte(Icons.Default.Search,"Rechercher un lieu-dit",couleur = n.encre) {
                        s.afficher(PanneauFonds.LIEUX)
                    }
                s.panneau != null -> RondCarte(Icons.AutoMirrored.Filled.ArrowBack,"Retour à la carte",couleur = n.encre) {
                    s.afficher(null)
                }
                else -> RondCarte(Icons.Default.Info,"Légende et sources de la carte",couleur = n.encre) {
                    s.afficher(PanneauFonds.LEGENDE)
                }
            }
            TitreCarte(nom,precision,Modifier.weight(1f).padding(start = 3.dp),grand = true)
            if (s.panneau != null && carte.afficherOeil) OeilCarte(carte)
            SignetCarte(carte)
        }
    }
}

@Composable
private fun ZoomCarte(carte: DonneesFonds, serre: Boolean, zoom: (Double) -> Unit, recentrer: (() -> Unit)?) {
    val n = couleursCarte
    Surface(modifier = Modifier.empriseZoom(carte),color = n.papier,shape = CircleShape,shadowElevation = 5.dp) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (!serre) {
                RondCarte(Icons.Default.Add,"Zoomer",couleur = n.encre) { zoom(1.0) }
                HorizontalDivider(Modifier.width(20.dp),color = n.trait)
                RondCarte(Icons.Default.Remove,"Dézoomer",couleur = n.encre) { zoom(-1.0) }
                HorizontalDivider(Modifier.width(20.dp),color = n.trait)
            }
            RondCarte(Icons.Default.CenterFocusStrong,"Recentrer",couleur = n.encre,
                actif = recentrer != null) { recentrer?.invoke() }
        }
    }
}

@Composable
private fun ActionsLibres(
    carte: DonneesFonds, modifier: Modifier, tache: (MapTask) -> Unit, quitter: () -> Unit,
) {
    val n = couleursCarte
    Surface(modifier,color = n.papier,shape = RoundedCornerShape(topStart = 25.dp,topEnd = 25.dp),shadowElevation = 7.dp) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 10.dp,vertical = 10.dp)) {
            MessageFond(carte)
            Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically) {
                RondCarte(Icons.AutoMirrored.Filled.ArrowBack,"Quitter la carte libre",n.fond,clic = quitter)
                val etroit = LocalDensity.current.fontScale > 1.15f
                BoutonCarte("Couches",if (etroit) null else Icons.Default.Layers,Modifier.weight(1f)) {
                    carte.session.afficher(PanneauFonds.FONDS)
                }
                BoutonCarte("Mesurer",if (etroit) null else Icons.Default.Straighten,Modifier.weight(1f),principal = true) {
                    tache(MapTask.MEASURE)
                }
                RondCarte(Icons.Default.Tune,"Outils",n.fond) { tache(MapTask.TOOLS) }
            }
        }
    }
}

/** La carte native ne quitte jamais la composition lors d’un changement de panneau. */
@Composable
internal fun BoxWithConstraintsScope.CadreDeCarte(
    carte: DonneesFonds, recherche: SearchSession?, zoom: (Double) -> Unit, recentrer: (() -> Unit)?,
    reserver: (Dp) -> Unit, outils: (() -> Unit)? = null, lieu: String? = null,
    selectionner: (LieuDuPack) -> Unit = {}, adresse: (() -> Unit)? = null,
    localiser: (() -> Unit)? = null, tache: (MapTask) -> Unit = {}, quitter: () -> Unit = {},
    mesure: Boolean = false, hauteurMesure: Dp = 0.dp,
) {
    val s = carte.session
    val n = couleursCarte
    val densite = LocalDensity.current
    val clavier = WindowInsets.ime.getBottom(densite) > 0
    val haut = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val ouvert = s.panneau != null
    val lateral = ouvert && panneauLateral(maxWidth,maxHeight,clavier)
    val largeur = if (lateral) minOf(maxWidth * .48f,390.dp) else maxWidth
    val largeurCarte = maxWidth - if (lateral) largeur else 0.dp
    var pied by remember { mutableStateOf(0.dp) }
    val hauteur = if (mesure && !ouvert) hauteurMesure else pied
    val zone = maxHeight - haut - if (lateral) 0.dp else hauteur
    val etroit = largeurCarte < 351.dp || densite.fontScale > 1.15f
    val plafond = when {
        lateral -> (maxHeight - haut).coerceAtLeast(1.dp)
        clavier -> maxHeight * .97f
        s.panneau == PanneauFonds.COUCHES -> maxHeight * .65f
        s.panneau == PanneauFonds.LIEUX -> maxHeight * .60f
        s.panneau == PanneauFonds.FONDS -> maxHeight * .58f
        else -> maxHeight * .55f
    }
    if (!clavier) {
        Box(Modifier.width(largeurCarte).height(haut+92.dp)
            .background(Brush.verticalGradient(listOf(Color(0xBE061912),Color.Transparent))))
        Column(Modifier.width(largeurCarte).statusBarsPadding().padding(horizontal = 12.dp,vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)) {
            BarreDeCarte(carte,recherche,mesure,lieu)
            if (zone > 128.dp || pied == 0.dp) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceBetween) {
                    if (ouvert) Spacer(Modifier.size(1.dp))
                    else CommandeFonds(carte,etroit)
                    ZoomCarte(carte,zone < 259.dp,zoom,recentrer)
                }
            }
        }
        if (!ouvert && localiser != null && zone > 305.dp) {
            Surface(modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp,bottom = hauteur+57.dp),
                color = n.papier,shape = CircleShape,shadowElevation = 5.dp) {
                RondCarte(Icons.Default.MyLocation,"Ma position",clic = localiser)
            }
        }
    }
    val mod = Modifier.align(if (lateral) Alignment.BottomEnd else Alignment.BottomCenter).width(largeur)
        .heightIn(max = plafond).onSizeChanged {
            val taille = with(densite) { it.height.toDp() }
            pied = taille
            reserver(taille)
        }
    if (ouvert) PanneauDeCarte(carte,recherche?.parcels?.singleOrNull(),mod,outils,selectionner,adresse)
    else if (!mesure) ActionsLibres(carte,mod,tache,quitter)
}
