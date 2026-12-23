package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.domain.model.*
import android.app.Activity
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.view.WindowCompat
import com.forestry.counter.R

internal data class LieuIbp(val secteur: String, val placette: String, val surface: Double?, val noms: Map<String,String>) {
    val libelle get() = listOf(secteur,placette).filter { it.isNotBlank() }.joinToString("  ·  ")
}

@Composable
internal fun IbpTerrain(
    releve: IbpEvaluation, lieu: LieuIbp, onglet: Int, filtre: Int, occupe: Boolean, change: Boolean,
    choisir: (Int) -> Unit, ouvrir: (String) -> Unit, retour: () -> Unit, sauver: () -> Unit
) {
    val vue = LocalView.current
    DisposableEffect(vue) {
        val barres = (vue.context as? Activity)?.window?.let { WindowCompat.getInsetsController(it,vue) }
        val original = barres?.isAppearanceLightStatusBars
        barres?.isAppearanceLightStatusBars = false
        onDispose { if (original != null) barres.isAppearanceLightStatusBars = original }
    }
    val c = inkSet
    val zone = releve.answers.zone
    val n = releve.answers.answeredCount
    fun fait(i: Int) = zone?.renseignee(lettresIbp[i]) ?: (releve.answers.get(IbpCriterionId.ALL[i]) >= 0)
    val peuple = (0..6).count(::fait)
    val contexte = (7..9).count(::fait)
    val indices = when (filtre) {
        1 -> (0..9).filterNot(::fait)
        2 -> listOf(0,2,4,5,7)
        3 -> listOf(2,3,4)
        else -> if (onglet == 0) (0..6).toList() else (7..9).toList()
    }
    Column(Modifier.fillMaxSize().background(c.page)) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth()) {
                Image(painterResource(R.drawable.ibp_pic_epeiche),null,Modifier.matchParentSize(),
                    contentScale = ContentScale.Crop,alignment = Alignment.CenterEnd)
                Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(Color(0xb5061a0d),Color(0x58122213),Color(0x0d102411))))
                    .background(Brush.verticalGradient(listOf(Color(0x4505140c),Color.Transparent,Color(0xaf08190d)))))
                Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 4.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        IbpRond(Icons.AutoMirrored.Outlined.ArrowBack,"Retour",photo = true,action = retour)
                        IbpRond(Icons.Outlined.MoreVert,"Options du relevé",photo = true) { ouvrir("options") }
                    }
                    Column(Modifier.padding(start = 18.dp,end = 16.dp,top = 12.dp,bottom = 18.dp)) {
                        IbpTexte("Relevé IBP",true,Color.White,27)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(Icons.Outlined.LocationOn,null,Modifier.size(17.dp),tint = Color.White)
                            Text(lieu.libelle,color = Color.White,fontWeight = FontWeight.Medium,fontSize = 15.sp,
                                lineHeight = 21.sp,maxLines = 2,overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Canvas(Modifier.fillMaxWidth().height(12.dp)) {
                        drawRoundRect(c.card,topLeft = androidx.compose.ui.geometry.Offset(0f,-10.dp.toPx()),
                            size = androidx.compose.ui.geometry.Size(size.width,46.dp.toPx()),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(23.dp.toPx()))
                    }
                }
            }
            Column(Modifier.background(c.card)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp).heightIn(min = 40.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IbpTexte("$n / 10",true,c.button,19)
                    IbpTexte(if (n == 1) "facteur renseigné" else "facteurs renseignés",true,modifier = Modifier.weight(1f))
                    Row(Modifier.clip(CircleShape).clickable { ouvrir("guide") }.heightIn(min = 44.dp).padding(horizontal = 3.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.MenuBook,null,Modifier.size(18.dp),tint = c.button)
                        IbpTexte("Guide v3.2",true,c.button,14)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp),horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(10) { i -> Box(Modifier.weight(1f).height(7.dp).background(if (i < n) c.button else c.line,CircleShape)) }
                }
                val complet = zone?.parametresOk == true
                val ton = if (complet) c.green else c.gold
                Row(Modifier.fillMaxWidth().clickable { ouvrir(if (zone == null) "bilan" else "reglages") }
                    .heightIn(min = 70.dp).padding(horizontal = 18.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    ForestGlyph(Icons.Outlined.Tune,ton,small = true)
                    Column(Modifier.weight(1f)) {
                        IbpTexte(if (zone == null) "Relevé historique · lecture seule" else "Paramètres du relevé",true)
                        val precision = when {
                            zone == null -> "Méthode antérieure"
                            zone.methode == MethodeIbp.INCONNUE -> "Méthode à choisir"
                            zone.cas == 0 -> "Cas à confirmer"
                            !zone.lineaire && !zone.surfaceValide -> "Surface à préciser"
                            !complet -> "Paramètres à compléter"
                            else -> zone.methode.titre.removePrefix("Échantillonnage ").replaceFirstChar { it.uppercase() } + " · Cas ${zone.cas}"
                        }
                        IbpTexte(dateIbp(releve.observationDate) + "  ·  " + precision,couleur = if (complet) c.muted else ton.text)
                    }
                    Icon(Icons.Outlined.ChevronRight,null,Modifier.size(20.dp),tint = c.muted)
                }
                HorizontalDivider(color = c.line)
            }
            Column(Modifier.padding(horizontal = 15.dp).padding(top = 12.dp, bottom = 14.dp),verticalArrangement = Arrangement.spacedBy(11.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).clip(CircleShape).background(c.quiet).border(1.dp,c.line,CircleShape)) {
                        if (filtre == 0) listOf("Peuplement  $peuple/7","Contexte  $contexte/3").forEachIndexed { i,titre ->
                            val actif = onglet == i
                            Box(Modifier.weight(1f).clip(CircleShape).background(if (actif) c.button else Color.Transparent)
                                .clickable(role = Role.Tab) { choisir(i) }.heightIn(min = 48.dp).padding(5.dp),
                                contentAlignment = Alignment.Center) {
                                IbpTexte(titre,true,if (actif) c.onButton else c.muted,14)
                            }
                        } else Row(Modifier.fillMaxWidth().clickable { choisir(-1) }.heightIn(min = 48.dp).padding(horizontal = 17.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            IbpTexte(filtresIbp[filtre],true,c.green.text,15,Modifier.weight(1f))
                            Icon(Icons.Outlined.Close,"Retirer le filtre",tint = c.button)
                        }
                    }
                    IbpRond(Icons.Outlined.FilterList,"Afficher les facteurs",actif = filtre > 0) { ouvrir("filtre") }
                }
                if (indices.isNotEmpty()) ForestCard {
                    indices.forEachIndexed { pos,i ->
                        val k = lettresIbp[i]
                        val tonFacteur = when (i) { 2,3 -> c.gold; 7,8,9 -> c.blue; else -> c.green }
                        if (pos > 0) HorizontalDivider(Modifier.padding(start = 64.dp,end = 12.dp),color = c.line)
                        Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { ouvrir(if (zone == null) "bilan" else k) }
                            .heightIn(min = 61.dp).padding(horizontal = 11.dp,vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            IbpPhoto(i)
                            Box(Modifier.size(24.dp).background(tonFacteur.fill,RoundedCornerShape(8.dp)),contentAlignment = Alignment.Center) {
                                IbpTexte(k,true,tonFacteur.text,14)
                            }
                            Column(Modifier.weight(1f)) {
                                IbpTexte(titresIbp[i],true)
                                if (zone != null) resumeIbp(k,zone)?.let { IbpTexte(it,couleur = if (fait(i)) c.muted else c.gold.text,taille = 13) }
                            }
                            if (fait(i)) Icon(Icons.Outlined.CheckCircle,"Renseigné",Modifier.size(22.dp),tint = c.button)
                            else Icon(Icons.Outlined.ChevronRight,null,Modifier.size(19.dp),tint = c.muted)
                        }
                    }
                } else IbpInfo("Les dix facteurs sont renseignés.")
                if ((onglet == 1 && filtre == 0) || n == 10) ForestCard {
                    ForestRow(if (zone?.systematique == true) "Regrouper les placettes" else "Bilan du relevé",
                        when {
                            releve.isComplete -> "Peuplement ${releve.scoreA}/35  ·  Contexte ${releve.scoreB}/15"
                            zone?.systematique == true -> "Calcul à l’échelle du groupe"
                            zone?.parametresOk != true -> "Vérifiez les paramètres du relevé"
                            else -> "Consulter les observations"
                        },Icons.Outlined.Assessment) { ouvrir("bilan") }
                }
            }
        }
        HorizontalDivider(color = c.line)
        Row(Modifier.fillMaxWidth().background(c.card).navigationBarsPadding().padding(horizontal = 16.dp,vertical = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(11.dp),verticalAlignment = Alignment.CenterVertically) {
            val bilan = zone == null || !change
            ForestButton(when {
                occupe -> "Enregistrement…"
                bilan -> "Voir le bilan"
                releve.isComplete -> "Enregistrer le relevé"
                zone?.pretPourGroupe == true -> "Enregistrer la placette"
                else -> "Enregistrer le brouillon"
            },Modifier.weight(1f).heightIn(min = 52.dp),if (bilan) Icons.Outlined.Assessment else Icons.Outlined.Save,enabled = !occupe) {
                if (bilan) ouvrir("bilan") else sauver()
            }
            IbpRond(Icons.Outlined.Apps,"Menu du relevé") { ouvrir("menu") }
        }
    }
}
