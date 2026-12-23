package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.forestry.counter.R
import com.forestry.counter.domain.model.station.*
import com.forestry.counter.domain.usecase.station.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

internal typealias StationForm = StationDiagnosticViewModel

@Composable private fun StationForm.measure(key: String,title: String,unit: String = "") {
    StField(key,title,edit.fields[key].orEmpty(),unit) { change(key,it) }
}

@Composable private fun StationForm.pick(key: String,title: String,vararg choices: String) {
    StDrop(title,edit.fields[key],choices.toList()) { change(key,it) }
}

@Composable private fun StationForm.question(key: String,title: String,vararg options: String) {
    if (title.isNotBlank()) StText(title,14,true)
    StPills(options.toList().ifEmpty { listOf("Oui","Non","Doute") },edit.fields[key]) { change(key,it) }
}

@Composable internal fun StationForm.SiteForm() {
    val context = LocalContext.current
    val date = edit.fields["date"]?.let { LocalDate.parse(it) } ?: LocalDate.now()
    StInfo("Choisir une zone homogène","Vise environ 400 m², à 20 m ou plus des chemins, clairières et lisières. Vérifie la végétation et le relief sur place.",icon = Icons.Outlined.MyLocation)
    StPair({
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            StText("Date du relevé",14,true)
            Row(Modifier.fillMaxWidth().clip(stationShape).border(1.dp,stationInk.muted,stationShape)
                .clickable {
                    android.app.DatePickerDialog(context,{ _,y,m,d -> change("date",LocalDate.of(y,m+1,d).toString()) },
                        date.year,date.monthValue-1,date.dayOfMonth).show()
                }.heightIn(min = 50.dp).padding(horizontal = 10.dp),verticalAlignment = Alignment.CenterVertically) {
                StText(date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")),15,modifier = Modifier.weight(1f))
                Icon(Icons.Outlined.DateRange,null,Modifier.size(18.dp),tint = stationInk.text)
            }
        }
    },{ measure("surface","Surface étudiée","m²") })
    edit.point?.road?.let { StInfo("Voie cartographiée à ${it.stationText()} m" + if (it < 20) " · À vérifier" else "",warning = it < 20,icon = Icons.Outlined.Map) }
    StPair({ measure("chemin","Chemin le plus près","m") },{ measure("lisiere","Lisière ou clairière","m") })
    question("homogene","Milieu homogène sur toute la surface ?")
    question("perturbe","Ouverture récente du couvert ?")
    StHelp("Repères CNPF · relevé de station","Ces distances et cette surface sont des repères méthodologiques. Si le milieu change, répartis les observations entre plusieurs relevés. La limite cadastrale ne vaut pas lisière.")
}

internal val StationPoint.bearing get() = direction?.let { "≈ ${it.roundToInt()%360}° · nord géogr." }
    ?: if (slope != null && slope < 5) "Pente faible · à vérifier" else "Non disponible"

@Composable internal fun StationForm.ReliefForm() {
    val p = edit.point
    if (p?.altitude != null) StCard("Estimation de la carte",true) {
        StLine("Altitude EGM96","≈ ${p.altitude} m")
        HorizontalDivider(color = stationInk.line)
        StLine("Pente",p.slope?.let { "≈ ${it.stationText()} %" } ?: "Non disponible")
        HorizontalDivider(color = stationInk.line)
        StLine("Direction de descente",p.bearing)
    } else StInfo("Saisie de terrain","Aucune estimation disponible à ce point.")
    StText("Mesures de terrain",16,true)
    StPair({ measure("alt","Altitude","m") },{ measure("pente","Pente","%") })
    StPair({ measure("az","Azimut magnétique") },{ pick("unite","Unité de visée","°","gon") })
    StationRules.azimut(edit.fields)?.let {
        val dir = listOf("Nord","Nord-est","Est","Sud-est","Sud","Sud-ouest","Ouest","Nord-ouest")[((it+22.5)/45).toInt()%8]
        StInfo("${it.stationText()}° · $dir magnétique",icon = Icons.Outlined.Explore)
    }
    pick("topo","Position topographique","Crête / sommet","Haut de versant","Mi-versant","Bas de versant","Fond de vallon","Plaine / plateau","Indéterminée")
    StHelp("Comment mesurer l’exposition ?","Vise le bas selon la plus grande pente. À partir de 5 % mesurés, l’IGN relève l’exposition sur 20 ares si le relief est observable. Ici, simple rappel. Les grades magnétiques ne se comparent pas directement à un azimut de carte. Au plat, laisse la visée vide.")
}

@Composable internal fun StationForm.SoilForm() {
    val tabs = listOf("Profil","Texture","Humus","Analyses")
    StPills(tabs,tabs[soilTab],true) { soilTab = tabs.indexOf(it) }
    when (soilTab) {
        0 -> ProfileForm()
        1 -> TouchForm()
        2 -> HumusForm()
        3 -> ChemistryForm()
    }
}

@Composable private fun StationForm.Horizon(second: Boolean) {
    val suffix = if (second) "2" else ""
    val top = if (second) edit.fields["fin"]?.let { "$it cm" } ?: "?" else "0 cm"
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(stationShape).border(1.dp,stationInk.line,stationShape)) {
        Column(Modifier.width(62.dp).fillMaxHeight().background(Brush.verticalGradient(if (second)
            listOf(Color(0xff935630),Color(0xffb7793e)) else listOf(Color(0xff523a22),Color(0xff905c41))))
            .padding(top = 12.dp),horizontalAlignment = Alignment.CenterHorizontally,verticalArrangement = Arrangement.spacedBy(6.dp)) {
            StText(if (second) "02" else "01",14,true,Color.White,Modifier.background(Color.Black.copy(.35f),stationShape).padding(7.dp))
            StText(top,13,true,Color.White,lines = 2)
            Icon(Icons.Outlined.ArrowDownward,null,Modifier.size(18.dp),tint = Color.White)
        }
        Column(Modifier.weight(1f).padding(10.dp),verticalArrangement = Arrangement.spacedBy(4.dp)) {
            StPair({ measure("fin$suffix","Jusqu’à","cm") },{ measure("eg$suffix","Éléments > 2 mm","%") })
            pick("tex$suffix","Texture de la terre fine","Sableuse","Limoneuse","Argileuse","Sablo-limoneuse",
                "Limono-sableuse","Limono-argileuse","Argilo-limoneuse","Sablo-argileuse","Argilo-sableuse","Équilibrée","Indéterminée")
        }
    }
}

@Composable private fun StationForm.ProfileForm() {
    val f = edit.fields
    StText("Zéro au sol minéral. Éléments grossiers en % du volume.",color = stationInk.muted)
    Horizon(false)
    if (f.has("ajout") || f.has("fin2")) Horizon(true)
    else StButton("Décrire un second horizon",Icons.Outlined.Add,Modifier.fillMaxWidth(),false) { change("ajout","1") }
    StPair({ pick("outil","Sondage","Tarière","Fosse","Coupe visible","Autre") },
        { pick("arret","Motif d’arrêt","Dalle","Pierres","Compacité","Outil en butée","Arrêt volontaire","Indéterminé") })
    val gross = StationRules.grossiers40(f)
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(stationShape).background(stationInk.green).clickable { open = !open }.padding(horizontal = 10.dp)) {
        Row(Modifier.heightIn(min = 46.dp),verticalAlignment = Alignment.CenterVertically) {
            StText("Éléments > 2 mm · 0–40 cm",14,true,stationInk.brand,Modifier.weight(1f))
            StText(gross?.let { "≈ ${it.stationText()} %" } ?: "Incomplet",14,true,stationInk.brand)
            Icon(Icons.Outlined.ExpandMore,null,Modifier.size(18.dp),tint = stationInk.brand)
        }
        if (open) StText("Moyenne des proportions pondérées par l’épaisseur de chaque horizon sur les 40 premiers centimètres. Aucun prolongement en dessous de la profondeur observée.",modifier = Modifier.padding(bottom = 10.dp))
    }
    StInfo("Sondage et enracinement peuvent différer.",warning = true)
}

@Composable private fun StationForm.Hint(key: String, hint: String?, reason: String) {
    if (hint == null) return
    val value = edit.fields[key]
    val different = value != null && value != hint
    Column(Modifier.fillMaxWidth().clip(stationShape).background(stationInk.green).padding(12.dp),verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StText("Piste · $hint",16,true,stationInk.brand,Modifier.weight(1f))
            StBadge(if (value == hint) "Retenue" else "À confirmer")
        }
        StText(reason)
        if (value != hint) StButton(if (different) "Remplacer « $value » par cette piste" else "Retenir cette piste",
            Icons.Outlined.Check,Modifier.fillMaxWidth(),false) { change(key,hint,true) }
    }
}

@Composable private fun StationForm.TouchForm() {
    StInfo("Premier horizon · terre fine","Écarte les éléments de plus de 2 mm et malaxe un échantillon légèrement humide. Compare ces trois sensations.",icon = Icons.Outlined.Layers)
    question("grains","Grains rugueux perceptibles ?")
    question("doux","Toucher doux, proche du talc ?")
    question("colle","Pâte plastique et collante ?")
    val hint = StationRules.texture(edit.fields)
    Hint("tex",hint,"Indices tactiles du premier horizon")
    if (hint == null) StText("Aucune dominante univoque. Vérifie les indices ou décris directement la texture dans Profil.",color = stationInk.muted)
    StHelp("Pourquoi une simple piste ?","Le toucher oriente vers une fraction dominante. Les mélanges et les doutes nécessitent une vérification. La granulométrie exige une analyse. Le second horizon reste indépendant.")
}

@Composable private fun StationForm.HumusForm() {
    val f = edit.fields
    question("aere","Humus aéré, hors engorgement ?")
    question("ol","OL · feuilles ou aiguilles identifiables ?")
    question("of","OF · fragments de feuilles reconnaissables","Continu","Sporadique","Absent","Doute")
    question("oh","OH · matière organique fine","Présent","Absent","Doute")
    question("structure","A · horizon organo-minéral","Grumeleux","Non grumeleux","Absent","Incertain")
    if (StationRules.needsOh(f)) StCard(inset = true) {
        StPair({ measure("epoh","Épaisseur OH","mm") },{ pick("transition","Vers le minéral","Brutale","Graduelle","Doute") })
        StText("Brutale vers le minéral ou un horizon de diffusion. Graduelle vers un A où grains et matière organique restent juxtaposés.",13,color = stationInk.muted)
    }
    if (StationRules.needsOl(f)) StCard(inset = true) {
        StPair({ pick("oln","OLn · de l’année","Continu","Sporadique","Doute") },
            { pick("olv","OLv · anciennes","Épais et continu","Sporadique","Absent","Doute") })
        if (f["olv"] == "Absent" && f["structure"] == "Grumeleux") pick("grumeaux","Grumeaux de A","Fins","Nets et stables","Doute")
    }
    StationRules.doute(f)?.let { StInfo("Interprétation à vérifier",it,true) }
    Hint("forme",StationRules.humus(f),f["epoh"]?.let { "OH $it mm · transition ${f["transition"]?.lowercase()}" } ?: "Clé CNPF · humus aérés")
    pick("forme","Détermination retenue","Dysmull","Hémimoder","Eumull","Mésomull","Oligomull","Eumoder","Dysmoder","Mor","Autre","Indéterminée")
    StHelp("Reconnaître les horizons","OL contient des feuilles entières, récentes (OLn) ou anciennes, blanchies (OLv). Des fragments sont encore visibles dans OF. OH ressemble à du terreau. A mêle matière organique et minérale. Les microgrumeaux comptent ici comme grumeaux. La clé des humus aérés du CNPF IFC, page 29, distingue huit formes. Une coupe récente, un ancien usage agricole ou des robiniers peuvent modifier la lecture.")
}

@Composable private fun StationForm.ChemistryForm() {
    StCard("Acidité",true) {
        StPair({ measure("ph","pH") },{ measure("zph","Prélèvement","cm") })
        pick("protocole","Méthode","pH eau","pH KCl","pH CaCl₂","Estimation colorimétrique","Autre")
    }
    StCard("Réaction sur terre fine",true) {
        pick("hcl","Résultat du test HCl","Non réalisé","Négative","Positive","Incertain")
        if (edit.fields["hcl"] in listOf("Positive","Négative")) measure("zcal","Profondeur testée","cm")
    }
    StInfo("Mesures indépendantes","Une réaction des cailloux ne caractérise pas la terre fine. Le pH ne remplit pas le résultat du test HCl.")
}

@Composable internal fun StationForm.WaterForm() {
    StInfo(edit.depth?.let { "Sondage jusqu’à $it cm · même profil" } ?: "Sondage non coté · zéro au sol minéral",icon = Icons.Outlined.Layers)
    @Composable fun sign(title: String,info: String,key: String,depth: String) {
        StCard(title,true) {
            StText(info,color = stationInk.muted)
            question(key,"","Observé","Non vu","Incertain","Non examiné")
            if (edit.fields[key] == "Observé") measure(depth,"Première apparition","cm")
        }
    }
    sign("Taches rouille","Sur la terre fine, en excluant les pierres seules.","rouille","pox")
    sign("Horizon de gley","Matrice gris bleu ou gris vert uniforme.","gley","pg")
    StPair({ measure("nappe","Eau libre ce jour","cm") },{ pick("drainage","Drainage estimé","Rapide","Bon","Imparfait","Mauvais","Indéterminé") })
    StHelp("Portée des observations","« Non vu » se limite à la profondeur examinée. Vérifie la saison et l’origine des marques. Ces indices seuls ne permettent pas de classer une zone humide.")
}
