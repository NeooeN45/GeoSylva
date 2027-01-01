package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.forestry.counter.R
import java.text.NumberFormat

enum class CarteMode { MAPS, RECHERCHE, LIBRE }

private class CouleursMenu(val nuit: Boolean) {
    val fond = Color(if (nuit) 0xFF0C1814 else 0xFFF3F6F1)
    val papier = Color(if (nuit) 0xFF182923 else 0xFFFFFFFF)
    val encre = Color(if (nuit) 0xFFF0F7F2 else 0xFF13271E)
    val second = Color(if (nuit) 0xFFB6C8C0 else 0xFF53695F)
    val ligne = Color(if (nuit) 0xFF30453A else 0xFFDDE5DE)
    val vert = Color(if (nuit) 0xFFA0E3C2 else 0xFF135E46)
    val surVert = Color(if (nuit) 0xFF0A3124 else 0xFFFFFFFF)
    val menthe = Color(if (nuit) 0xFF254839 else 0xFFDCEFE4)
    val bleu = Color(if (nuit) 0xFFB6D6EE else 0xFF1E6086)
    val ciel = Color(if (nuit) 0xFF253E4A else 0xFFE2EFFB)
    val ambre = Color(if (nuit) 0xFFEFCB8D else 0xFF925314)
    val sable = Color(if (nuit) 0xFF3B3326 else 0xFFFDEFDA)
}

/** L’écran reste utilisable pendant la lecture du dossier et sans pack installé. */
@Composable
internal fun MenuCartes(
    onSelectMode: (CarteMode) -> Unit, onPacks: () -> Unit, onLocate: () -> Unit, onResume: () -> Unit,
    modifier: Modifier = Modifier, apercu: ApercuMenu? = null, departements: List<String> = emptyList(),
    chargement: Boolean = false, erreur: Boolean = false,
) {
    val nuit = MaterialTheme.colorScheme.background.luminance() < .4f
    val c = remember(nuit) { CouleursMenu(nuit) }
    BoxWithConstraints(modifier.fillMaxSize().background(c.fond).testTag("menu_cartes"),
        contentAlignment = Alignment.TopCenter) {
        val compact = maxHeight < 715.dp
        val hauteur = (maxHeight - if (compact) 467.dp else 523.dp).coerceIn(169.dp, 246.dp)
        Column(Modifier.widthIn(max = 600.dp).fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = if (maxWidth < 365.dp) 12.dp else 18.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = if (compact) 8.dp else 13.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.carte_mode_title), Modifier.weight(1f).semantics { heading() },
                    fontSize = 31.sp, lineHeight = 37.sp, letterSpacing = (-.9).sp,
                    color = c.encre, fontWeight = FontWeight.ExtraBold)
                Surface(onClick = onPacks, modifier = Modifier.testTag("menu_cartes_packs"), shape = CircleShape,
                    color = c.menthe, contentColor = c.vert) {
                    Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 15.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Inventory2, null, Modifier.size(20.dp))
                        Text(stringResource(R.string.carte_mode_packs), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            CarteRecente(apercu, chargement, hauteur, onResume) { onSelectMode(CarteMode.LIBRE) }
            if (erreur) Text(stringResource(R.string.carte_mode_unavailable),
                modifier = Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(12.dp))
            Surface(onClick = onLocate, modifier = Modifier.fillMaxWidth().testTag("menu_cartes_zone"),
                shape = RoundedCornerShape(20.dp), color = c.vert, contentColor = c.surVert, shadowElevation = 2.dp) {
                Row(Modifier.heightIn(min = 66.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Directions, null, Modifier.size(27.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.carte_mode_guide), fontSize = 17.sp,
                            lineHeight = 22.sp, fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.carte_mode_locate), fontSize = 13.sp, lineHeight = 18.sp)
                    }
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null)
                }
            }
            Text(stringResource(R.string.carte_mode_open), Modifier.padding(start = 4.dp,
                top = if (compact) 12.dp else 20.dp, bottom = 10.dp).semantics { heading() },
                fontWeight = FontWeight.Bold, color = c.second, fontSize = 15.sp, lineHeight = 20.sp)
            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = c.papier, shadowElevation = 2.dp) {
                Column {
                    val h = if (compact) 75.dp else 87.dp
                    EntreeCarte(CarteMode.MAPS, Icons.Outlined.Layers, R.string.carte_mode_maps_title,
                        R.string.carte_mode_maps_desc, c.menthe, c.vert, c, h, onSelectMode)
                    HorizontalDivider(Modifier.padding(start = 75.dp, end = 16.dp), color = c.ligne)
                    EntreeCarte(CarteMode.RECHERCHE, Icons.Outlined.TravelExplore, R.string.carte_mode_recherche_title,
                        R.string.carte_mode_recherche_desc, c.ciel, c.bleu, c, h, onSelectMode)
                    HorizontalDivider(Modifier.padding(start = 75.dp, end = 16.dp), color = c.ligne)
                    EntreeCarte(CarteMode.LIBRE, Icons.Outlined.Language, R.string.carte_mode_libre_title,
                        R.string.carte_mode_libre_desc, c.sable, c.ambre, c, h, onSelectMode)
                }
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onPacks).testTag("menu_cartes_disponibilite").padding(8.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(if (departements.isEmpty()) Icons.Outlined.Download else Icons.Outlined.Check, null,
                    Modifier.size(18.dp), tint = c.second)
                Spacer(Modifier.width(6.dp))
                val texte = when (departements.size) {
                    0 -> stringResource(R.string.carte_mode_download)
                    1 -> stringResource(R.string.carte_mode_available, departements.first())
                    else -> stringResource(R.string.carte_mode_multiple, departements.size)
                }
                Text(texte, color = c.second, fontSize = 13.sp, lineHeight = 17.sp)
            }
        }
    }
}

@Composable
private fun EntreeCarte(mode: CarteMode, icone: ImageVector, titre: Int, detail: Int,
    fond: Color, teinte: Color, c: CouleursMenu, hauteur: Dp, ouvrir: (CarteMode) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = hauteur).clickable { ouvrir(mode) }.testTag("menu_cartes_${mode.name}")
        .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(48.dp).background(fond, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
            Icon(icone, null, Modifier.size(25.dp), tint = teinte)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(stringResource(titre), fontSize = 16.sp, lineHeight = 21.sp, color = c.encre, fontWeight = FontWeight.Bold)
            Text(stringResource(detail), fontSize = 14.sp, lineHeight = 19.sp, color = c.second)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(21.dp), tint = c.second)
    }
}

@Composable
private fun CarteRecente(apercu: ApercuMenu?, chargement: Boolean, hauteur: Dp,
    reprendre: () -> Unit, explorer: () -> Unit) {
    val cible = apercu?.parcelle
    Surface(onClick = if (cible == null) explorer else reprendre, enabled = !chargement,
        modifier = Modifier.fillMaxWidth().testTag(if (cible == null) "menu_cartes_explorer" else "menu_cartes_reprise"),
        shape = RoundedCornerShape(25.dp), color = Color(0xFF193A2D), contentColor = Color.White, shadowElevation = 5.dp) {
        Box(Modifier.heightIn(min = hauteur)) {
            if (cible != null) FondParcelleMenu(cible.item, Modifier.matchParentSize())
            else Image(painterResource(R.drawable.forest_background), null, Modifier.matchParentSize(),
                contentScale = ContentScale.Crop)
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                .0f to Color(0x12081912), .43f to Color.Transparent, 1f to Color(0xF0072018))))
            Column(Modifier.fillMaxWidth().heightIn(min = hauteur).padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween) {
                if (apercu != null) {
                    Row(Modifier.background(Color(0xF012352B), CircleShape).padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.History, null, Modifier.size(17.dp))
                        Text(stringResource(if (apercu.consultee) R.string.carte_mode_resume else R.string.carte_mode_recent),
                            fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 17.sp)
                    }
                } else Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val nom = cible?.owner?.takeIf { it.isNotBlank() }
                    val parcelle = cible?.let { stringResource(R.string.carte_mode_parcel, it.item.name) }
                    val surface = cible?.item?.hectares?.takeIf { it.isFinite() && it > 0 }?.let {
                        val format = NumberFormat.getNumberInstance(androidx.compose.ui.platform.LocalConfiguration.current.locales[0])
                        format.minimumFractionDigits = 2
                        format.maximumFractionDigits = 2
                        "${format.format(it)} ha"
                    }
                    Column(Modifier.weight(1f)) {
                        val titre = if (chargement) stringResource(R.string.carte_mode_loading)
                            else nom ?: parcelle ?: stringResource(R.string.carte_mode_free)
                        Text(titre, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, lineHeight = 24.sp,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val sousTitre = if (cible == null && !chargement) stringResource(R.string.carte_mode_empty)
                            else listOfNotNull(parcelle.takeIf { nom != null }, surface).joinToString(" · ")
                        if (sousTitre.isNotBlank()) Text(sousTitre, fontWeight = FontWeight.Medium,
                            fontSize = 15.sp, lineHeight = 21.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (!chargement) Box(Modifier.size(48.dp).background(Color(0xF5FFFFFF), CircleShape),
                        contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, tint = Color(0xFF114635))
                    }
                }
            }
        }
    }
}
