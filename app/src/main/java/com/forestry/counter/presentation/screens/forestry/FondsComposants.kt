package com.forestry.counter.presentation.screens.forestry

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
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
import android.widget.Toast
import com.forestry.counter.presentation.components.maps.MapCatalogThumbnail
import com.quintessences.geosylva.cartography.ui.MapPreviewKey

@Immutable
internal class NuancesCarte(val nuit: Boolean) {
    val papier = Color(if (nuit) 0xFF172820 else 0xFFFDFEFA)
    val fond = Color(if (nuit) 0xFF1F332A else 0xFFF1F5EF)
    val encre = Color(if (nuit) 0xFFF2F7F1 else 0xFF152E23)
    val secondaire = Color(if (nuit) 0xFFBED0C4 else 0xFF52665A)
    val vert = Color(if (nuit) 0xFFA0DFBC else 0xFF135E41)
    val action = Color(if (nuit) 0xFFA2E3BF else 0xFF15583E)
    val surAction = Color(if (nuit) 0xFF0C3120 else 0xFFFFFFFF)
    val doux = Color(if (nuit) 0xFF294738 else 0xFFE1F0E5)
    val trait = Color(if (nuit) 0xFF354B41 else 0xFFDAE4DA)
    val actif = Color(if (nuit) 0xFF89D4AC else 0xFF23704F)
    val bleu = Color(if (nuit) 0xFFABD4EF else 0xFF225E80)
    val ciel = Color(if (nuit) 0xFF253F4B else 0xFFE2F1F9)
    val ocre = Color(if (nuit) 0xFFF1C483 else 0xFF915919)
    val sable = Color(if (nuit) 0xFF473928 else 0xFFFBECD6)
    val violet = Color(if (nuit) 0xFFD2C0F1 else 0xFF684D92)
    val lilas = Color(if (nuit) 0xFF3E3550 else 0xFFEEE9F9)
}

internal val couleursCarte: NuancesCarte
    @Composable get() {
        val nuit = MaterialTheme.colorScheme.background.luminance() < .4f
        return remember(nuit) { NuancesCarte(nuit) }
    }

@Composable
internal fun RondCarte(icone: ImageVector, libelle: String, fond: Color = Color.Transparent,
                      couleur: Color = couleursCarte.vert, actif: Boolean = true, clic: () -> Unit) {
    IconButton(onClick = clic, enabled = actif, modifier = Modifier.size(48.dp)) {
        Box(Modifier.size(44.dp).background(fond,CircleShape), contentAlignment = Alignment.Center) {
            Icon(icone,libelle,Modifier.size(22.dp),tint = couleur.copy(alpha = if (actif) 1f else .40f))
        }
    }
}

@Composable
internal fun BoutonCarte(texte: String, icone: ImageVector?, modifier: Modifier = Modifier,
                         principal: Boolean = false, fin: Boolean = false, clic: () -> Unit) {
    val n = couleursCarte
    Surface(onClick = clic, modifier = modifier, shape = CircleShape,
        color = if (principal) n.action else n.doux, contentColor = if (principal) n.surAction else n.vert) {
        Row(Modifier.heightIn(min = 50.dp).padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (!fin && icone != null) Icon(icone,null,Modifier.padding(end = 6.dp).size(19.dp))
            Text(texte,fontSize = 15.sp,lineHeight = 18.sp,fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f, fill = false))
            if (fin && icone != null) Icon(icone,null,Modifier.padding(start = 7.dp).size(19.dp))
        }
    }
}

@Composable
internal fun EnteteCarte(titre: String, retour: (() -> Unit)? = null, info: (() -> Unit)? = null, fermer: () -> Unit) {
    val n = couleursCarte
    Row(Modifier.fillMaxWidth().padding(start = if (retour == null) 18.dp else 8.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (retour != null) RondCarte(Icons.AutoMirrored.Filled.ArrowBack, "Retour", couleur = n.encre, clic = retour)
        Text(titre,Modifier.weight(1f).semantics { heading() },color = n.encre,fontWeight = FontWeight.Bold,
            fontSize = 20.sp,lineHeight = 24.sp,letterSpacing = (-.35).sp)
        if (info != null) RondCarte(Icons.Default.Info,"Légende et sources", clic = info)
        RondCarte(Icons.Default.Close, "Fermer le panneau", n.fond,n.encre,clic = fermer)
    }
}

@Composable
internal fun PoigneeCarte() {
    Box(Modifier.fillMaxWidth().padding(top = 7.dp, bottom = 5.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(44.dp,4.dp).background(couleursCarte.trait,CircleShape))
    }
}

@Composable
internal fun TitreCarte(titre: String, sousTitre: String?, modifier: Modifier = Modifier, grand: Boolean = false) {
    val n = couleursCarte
    Column(modifier,verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(titre, color = n.encre, fontSize = if (grand) 16.sp else 15.sp, lineHeight = 19.sp,
            fontWeight = FontWeight.Bold, maxLines = if (grand) 1 else 3,overflow = TextOverflow.Ellipsis)
        if (!sousTitre.isNullOrBlank()) Text(sousTitre,color = n.secondaire,fontSize = 13.sp,lineHeight = 17.sp,
            maxLines = if (grand) 1 else 3,overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun ChampCarte(texte: String, indice: String, changer: (String) -> Unit) {
    val n = couleursCarte
    val clavier = LocalFocusManager.current
    // Garder le tampon de frappe indépendant de l’indexation du pack et du rendu Mapbox.
    val saisie = remember(indice) { TextFieldState(texte) }
    val notifier by rememberUpdatedState(changer)
    LaunchedEffect(saisie) {
        snapshotFlow { saisie.text.toString() }.collect { notifier(it) }
    }
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(n.fond).border(1.dp,n.trait,CircleShape)
        .padding(start = 14.dp,end = 5.dp).heightIn(min = 48.dp),verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Search,null,Modifier.size(19.dp),tint = n.secondaire)
        BasicTextField(state = saisie, modifier = Modifier.padding(horizontal = 8.dp).weight(1f)
            .semantics { contentDescription = indice },lineLimits = TextFieldLineLimits.SingleLine,
            inputTransformation = InputTransformation { if (length > 100) revertAllChanges() },
            textStyle = TextStyle(color = n.encre,fontSize = 15.sp,lineHeight = 19.sp),cursorBrush = SolidColor(n.vert),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            onKeyboardAction = { clavier.clearFocus() },
            decorator = { contenu ->
                if (saisie.text.isEmpty()) Text(indice,color = n.secondaire,fontSize = 15.sp,maxLines = 1,overflow = TextOverflow.Ellipsis)
                contenu()
            })
        if (saisie.text.isNotEmpty()) RondCarte(Icons.Default.Close,"Effacer la recherche") { saisie.clearText() }
    }
}

@Composable
internal fun PastilleCarte(nombre: Int) {
    val n = couleursCarte
    Box(Modifier.heightIn(min = 24.dp).widthIn(min = 24.dp).background(n.doux,CircleShape).padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center) {
        Text(nombre.toString(),color = n.vert,fontSize = 13.sp,fontWeight = FontWeight.Bold,lineHeight = 16.sp)
    }
}

@Composable
internal fun OeilCarte(carte: DonneesFonds) {
    val session = carte.session
    val masque = session.choix.couches.preview
    RondCarte(if (masque) Icons.Default.VisibilityOff else Icons.Default.Visibility,
        if (masque) "Réafficher les couches" else "Masquer les couches") {
        session.choix = session.choix.masquer()
    }
}

@Composable
internal fun SignetCarte(carte: DonneesFonds) {
    val session = carte.session
    val ici = carte.choix.pourSignet()
    val marque = session.signet == ici
    val contexte = LocalContext.current
    RondCarte(if (marque) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, when {
        marque -> "Retirer la vue mémorisée"
        session.signet != null -> "Remplacer la vue mémorisée"
        else -> "Mémoriser cette vue"
    }) {
        session.signet = if (marque) null else ici
        Toast.makeText(contexte, if (marque) "Signet retiré" else "Vue mémorisée pour cette session",
            Toast.LENGTH_SHORT).show()
    }
}

@Composable
internal fun TuileCarte(cle: String) {
    val n = couleursCarte
    val (teinte,trait) = when (cle) {
        "cadastre", "eau", "plans_eau" -> n.ciel to n.bleu
        "routes","porteur","skidder" -> n.sable to n.ocre
        "lieux","relief","zonages" -> n.lilas to n.violet
        else -> n.doux to n.vert
    }
    val icone = when (cle) {
        "cadastre" -> Icons.Default.Polyline
        "routes" -> Icons.Default.AddRoad
        "eau" -> Icons.Default.Water
        "plans_eau" -> Icons.Default.WaterDrop
        "relief" -> Icons.Default.Landscape
        "zonages" -> Icons.Default.Eco
        "lieux" -> Icons.Default.LocationOn
        "anciennete" -> Icons.Default.History
        "ser","onf_parcels" -> Icons.Default.Map
        "skidder","porteur" -> Icons.Default.LocalShipping
        else -> Icons.Default.Forest
    }
    Icon(icone,null,Modifier.size(38.dp).background(teinte,RoundedCornerShape(13.dp)).padding(8.dp),tint = trait)
}

@Composable
private fun ApercuFond(fond: FondCarte, parcelle: SearchParcel?, libre: Boolean) {
    val n = couleursCarte
    when (fond) {
        FondCarte.SATELLITE -> MapCatalogThumbnail(MapPreviewKey("MAPBOX_SATELLITE"),Modifier.fillMaxSize())
        FondCarte.ORTHO -> MapCatalogThumbnail(MapPreviewKey("ORTHO_IGN"),Modifier.fillMaxSize())
        FondCarte.TERRAIN -> MapCatalogThumbnail(MapPreviewKey("MAPBOX_TOPO"),Modifier.fillMaxSize())
        FondCarte.NEUTRE -> {
            val anneaux = parcelle?.outline
            Canvas(Modifier.fillMaxSize().background(n.fond).padding(7.dp)) {
                if (libre || anneaux.isNullOrEmpty()) {
                    val l = size.minDimension * .18f
                    val p = androidx.compose.ui.geometry.Offset(l,0f)
                    val q = androidx.compose.ui.geometry.Offset(0f,l)
                    drawLine(n.trait,center-p,center+p,1.dp.toPx())
                    drawLine(n.trait,center-q,center+q,1.dp.toPx())
                } else {
                    val forme = Path().apply {
                        fillType = PathFillType.EvenOdd
                        for (anneau in anneaux) {
                            anneau.forEachIndexed { i, point ->
                                val x = point.x.toFloat() * size.width
                                val y = point.y.toFloat() * size.height
                                if (i == 0) moveTo(x,y) else lineTo(x,y)
                            }
                            close()
                        }
                    }
                    drawPath(forme,n.actif.copy(alpha = .23f))
                    drawPath(forme,n.actif,style = Stroke(1.7.dp.toPx(),join = StrokeJoin.Round))
                }
            }
        }
    }
}

@Composable
internal fun VignettesFonds(carte: DonneesFonds, parcelle: SearchParcel?) {
    val n = couleursCarte
    val session = carte.session
    val petit = LocalDensity.current.fontScale > 1.15f
    Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        for (fond in FondCarte.entries) {
            val choisi = !session.historique && carte.fond == fond
            val disponible = when (fond) {
                FondCarte.TERRAIN -> carte.terrainPossible
                FondCarte.ORTHO -> carte.enLigne && MAP_LAYERS.any { it.key == "ORTHO_IGN" }
                else -> !fond.distant || carte.enLigne
            }
            val titre = fond.titre(session.libre)
            Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).testTag("fond_" + fond.name)
                .clickable(enabled = disponible) { session.choisir(fond) }
                .semantics(mergeDescendants = true) { selected = choisi },
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(62.dp)
                    .then(if (choisi) Modifier.border(2.6.dp,n.actif,RoundedCornerShape(16.dp)) else Modifier)
                    .padding(3.dp).clip(RoundedCornerShape(13.dp)).border(1.dp,n.trait,RoundedCornerShape(13.dp))) {
                    ApercuFond(fond,parcelle,session.libre)
                    if (choisi) Icon(Icons.Default.Check,"Sélectionné",Modifier.align(Alignment.BottomEnd)
                        .padding(4.dp).size(24.dp).background(n.action,CircleShape)
                        .border(1.dp,n.papier,CircleShape).padding(4.dp),tint = n.surAction)
                    if (!disponible) Box(Modifier.fillMaxSize().background(n.fond.copy(alpha = .72f)),contentAlignment = Alignment.Center) {
                        Icon(if (fond.distant) Icons.Default.CloudOff else Icons.Default.Inventory2,
                            if (fond.distant) "Connexion ou source indisponible" else "Pack et zoom local requis",
                            Modifier.size(21.dp),tint = n.encre)
                    }
                }
                Text(titre,Modifier.padding(top = 3.dp,bottom = 4.dp),fontSize = if (petit) 12.sp else 13.sp,
                    lineHeight = 16.sp,fontWeight = if (choisi) FontWeight.Bold else FontWeight.Medium,
                    color = if (choisi) n.vert else n.secondaire,textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}
