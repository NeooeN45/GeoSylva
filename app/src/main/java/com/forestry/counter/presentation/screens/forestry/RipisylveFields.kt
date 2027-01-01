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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.forestry.counter.presentation.utils.NumberFormatter
import com.forestry.counter.presentation.utils.NumberFormatter.countFr
import com.forestry.counter.presentation.utils.NumberFormatter.riverCountFr
import kotlin.math.ceil
import kotlin.math.sin

private typealias RiverForm = RipisylveViewModel

internal fun String.isReferenceLength() = trim().matches(Regex("""0{0,3}50([.,]0{1,3})?"""))

@Composable internal fun RiverField(
    key: String, title: String, value: String, unit: String = "", caption: String = "",
    text: Boolean = false, hint: String = "—", change: (String) -> Unit
) {
    val p = stationInk
    val slim = caption.isNotEmpty()
    val notes = key == "note"
    val limit = when (key) { "lieu" -> 80; "note" -> 4000; else -> if (text) 240 else 12 }
    val type = when { text -> KeyboardType.Text; unit.isBlank() -> KeyboardType.Number; else -> KeyboardType.Decimal }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!slim) StText(title, 14, true)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp),verticalAlignment = Alignment.CenterVertically) {
            if (slim) Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                StText(title, 14, true)
                StText(caption, 13, color = p.muted)
            }
            Row((if (slim) Modifier.width(110.dp) else Modifier.fillMaxWidth()).border(1.dp,p.muted,stationShape)
                .heightIn(min = if (notes) 100.dp else 50.dp).padding(horizontal = 12.dp),verticalAlignment = Alignment.CenterVertically) {
                BasicTextField(value, { if (it.length <= limit) change(it) },
                    Modifier.weight(1f).testTag("rive_$key").semantics { contentDescription = title }.heightIn(min = 48.dp),
                    singleLine = !notes, textStyle = TextStyle(color = p.text,fontSize = 16.sp),
                    keyboardOptions = KeyboardOptions(keyboardType = type),cursorBrush = SolidColor(p.brand),
                    decorationBox = { content ->
                        Box(Modifier.padding(vertical = 7.dp),contentAlignment = Alignment.CenterStart) {
                            if (value.isEmpty()) StText(hint,15,color = p.muted)
                            content()
                        }
                    })
                if (unit.isNotBlank()) StText(unit,14,color = p.muted)
            }
        }
    }
}

@Composable private fun Choice(label: String, picked: Boolean, modifier: Modifier = Modifier, select: () -> Unit) {
    val p = stationInk
    Box(modifier.clip(stationShape).background(if (picked) p.brand else p.bg)
        .border(1.dp, if (picked) p.brand else p.line, stationShape)
        .semantics { selected = picked }.clickable(role = Role.RadioButton, onClick = select)
        .heightIn(min = 48.dp).padding(7.dp,5.dp), contentAlignment = Alignment.Center) {
        StText(label,14,true,if (picked) p.onBrand else p.text,align = TextAlign.Center)
    }
}

@Composable private fun Result(title: String, hint: String, value: Int?) {
    val p = stationInk
    Row(Modifier.fillMaxWidth().clip(stationShape).background(if (value == null) p.dim else p.green).padding(12.dp,10.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(3.dp)) {
            StText(title,15,true, if (value == null) p.text else p.brand)
            StText(hint,13,color = p.muted)
        }
        if (value != null) StText("${riverPoints(value)} pts",14,true,p.brand,Modifier.clip(stationShape).background(p.card).padding(9.dp))
    }
}

@Composable private fun Thresholds(values: List<Pair<String,Int>>, selected: Int?) {
    val p = stationInk
    Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        values.forEach { (label, score) ->
            val active = score == selected
            val color = if (active) p.brand else p.muted
            val shape = RoundedCornerShape(10.dp)
            Column(Modifier.weight(1f).clip(shape).background(if (active) p.green else p.dim)
                .then(if (active) Modifier.border(1.dp,p.brand,shape) else Modifier).padding(2.dp,7.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                StText(label,12,color = color,align = TextAlign.Center)
                StText("${riverPoints(score)} pts",13,true,color,align = TextAlign.Center)
            }
        }
    }
}

@Composable private fun RiverDiagram(side: String) {
    val p = stationInk
    val ink = Color(0xff134238)
    Column(Modifier.fillMaxWidth().clip(stationShape).border(1.dp,p.line,stationShape).background(p.bg)) {
        Box(Modifier.fillMaxWidth().height(137.dp).background(Color(0xffe1ead5))
            .clearAndSetSemantics { contentDescription = "Le courant va de gauche à droite. Rive gauche en haut et rive droite en bas." }) {
            Canvas(Modifier.fillMaxSize()) {
                val water = Path().apply {
                    moveTo(0f, .52f*size.height)
                    cubicTo(.26f*size.width,.45f*size.height,.28f*size.width,.74f*size.height,.52f*size.width,.49f*size.height)
                    cubicTo(.77f*size.width,.30f*size.height,.8f*size.width,.62f*size.height,size.width,.51f*size.height)
                }
                drawPath(water,Color(0xff91c8d3),style = androidx.compose.ui.graphics.drawscope.Stroke(54.dp.toPx()))
                drawPath(water,Color(0xffbce4e9),style = androidx.compose.ui.graphics.drawscope.Stroke(44.dp.toPx()))
                for (j in 0..1) for (i in 0..19) {
                    val x = i / 19f
                    val y = .2f + .56f * j + .073f * sin(x * 6.28f) + .038f * sin(i * 2.4f)
                    val at = Offset(x * size.width, y * size.height)
                    val radius = (11f + 2.8f * sin(i * 1.8f)).dp.toPx()
                    val alpha = if (side.isBlank() || (j == 0) == (side == "gauche")) 1f else .57f
                    drawCircle(Color(0xff55834b),radius,at,alpha)
                    drawCircle(Color(0xff88af60),radius*.74f,at-Offset(2.dp.toPx(),2.dp.toPx()),alpha)
                }
                val a = center + Offset(-28.dp.toPx(),10.dp.toPx())
                val b = center + Offset(29.dp.toPx(),-8.dp.toPx())
                val stroke = Color(0xff29657a)
                drawLine(stroke,a,b,3.dp.toPx(),StrokeCap.Round)
                drawLine(stroke,b,b-Offset(11.dp.toPx(),4.dp.toPx()),3.dp.toPx(),StrokeCap.Round)
                drawLine(stroke,b,b+Offset(-6.dp.toPx(),10.dp.toPx()),3.dp.toPx(),StrokeCap.Round)
            }
            listOf("gauche","droite").forEachIndexed { index, name ->
                val selected = side == name
                StText("Rive $name",13,true,if (selected) Color.White else ink,
                    Modifier.align(if (index==0) Alignment.TopCenter else Alignment.BottomCenter).padding(6.dp)
                        .clip(CircleShape).background(if (selected) Color(0xff145b3e) else Color(0xfff9fcf4)).padding(18.dp,6.dp))
            }
            StText("Amont",12,true,ink,Modifier.align(Alignment.CenterStart).padding(start = 12.dp))
            StText("Aval",12,true,ink,Modifier.align(Alignment.CenterEnd).padding(end = 12.dp))
        }
        StText("Regardez vers l’aval, dans le sens du courant.",13,color = p.muted,modifier = Modifier.padding(12.dp,8.dp))
    }
}

@Composable private fun RiverForm.Site() {
    RiverDiagram(edit.rive)
    StText("Sur quelle rive êtes-vous ?",15,true)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Choice("Rive gauche",edit.rive == "gauche",Modifier.weight(1f)) { edit = edit.copy(rive = "gauche") }
        Choice("Rive droite",edit.rive == "droite",Modifier.weight(1f)) { edit = edit.copy(rive = "droite") }
    }
    RiverField("lieu","Nom ou repère du tronçon",edit.lieu,text = true,hint = "Ex. Tronçon A") { edit = edit.copy(lieu = it) }
    RiverField("longueur","Longueur parcourue",edit.longueur,"m") { edit = edit.copy(longueur = it) }
    Choice(if (edit.longueur == "50") "50 m confirmés" else "Confirmer 50 m",edit.longueur == "50") { edit = edit.copy(longueur = "50") }
    if (editIssue != null) StInfo("À vérifier",editIssue.orEmpty(),true)
    else if (edit.longueur.isNotBlank() && !edit.longueur.isReferenceLength())
        StInfo("Observation libre","Le total est réservé aux tronçons de 50 m.",true)
    else StInfo("Une rive par relevé","Confirmez les 50 m sur place. Si vous changez de rive ou de tronçon, commencez une nouvelle fiche.")
}

@Composable private fun RiverForm.Continuity() {
    val p = stationInk
    StInfo("Mesurer le long de la rive","Additionnez les portions couvertes par les houppiers des arbres et arbustes. Comptez chaque portion une seule fois.")
    RiverField("couvert","Longueur couverte par les houppiers",edit.couvert,"m") { edit = edit.copy(couvert = it) }
    val rate = preview.coverage
    val score = preview.points[0]
    when {
        editIssue != null -> StInfo("À vérifier",editIssue.orEmpty(),true)
        edit.longueur.isBlank() -> StInfo("Longueur à préciser","Renseignez le tronçon pour obtenir le pourcentage.")
        else -> {
            StCard(inset = true) {
                Box(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(p.line)) {
                    if (rate != null) Box(Modifier.fillMaxHeight().fillMaxWidth((rate/100.0).toFloat().coerceIn(0f,1f)).background(p.brand))
                }
                StLine(if (rate == null) "À mesurer" else "${edit.couvert} m sur ${edit.longueur} m",
                    if (rate == null) "Indéterminé" else if (!edit.longueur.isReferenceLength()) riverPercent(rate) else "${riverPercent(rate)} · ${riverPoints(score)} pts")
            }
            if (!edit.longueur.isReferenceLength()) StInfo("Observation libre","Le total est réservé aux tronçons de 50 m.",true)
            else Thresholds(listOf("≤ 10 %" to 0, "> 10 %" to 5, "> 25 %" to 10, "> 50 %" to 20, "> 75 %" to 30),score)
            if (edit.longueur.isReferenceLength() && rate == 75.0) StText("À 75 % exactement, la grille donne 20 points. Au-delà, elle en donne 30.",color = p.muted)
        }
    }
    StText("Largeur représentative du cordon",15,true)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Choice("Une rangée",edit.largeur == "rang",Modifier.weight(1f)) { edit = edit.copy(largeur = "rang") }
        Choice("1,5 à moins de 5 m",edit.largeur == "moy",Modifier.weight(1f)) { edit = edit.copy(largeur = "moy") }
    }
    Choice("5 m et plus",edit.largeur == "large",Modifier.fillMaxWidth()) { edit = edit.copy(largeur = "large") }
    StHelp("Où mesurer la largeur ?","Partez du bas de la berge jusqu’au pied des ligneux. Retenez la largeur la plus représentative. Écartez un arbre si son houppier est séparé du cordon par plus de 2 m.")
}

@Composable private fun RiverForm.Strata() {
    StInfo("Estimer chaque strate séparément","Les végétaux peuvent se superposer. La somme des trois recouvrements peut dépasser 100 %.")
    RiverField("herbe","Herbacée",edit.herbe,"%","Jusqu’à 70 cm inclus") { edit = edit.copy(herbe = it) }
    RiverField("arbuste","Arbustive",edit.arbuste,"%","Au-dessus de 70 cm et sous 7 m") { edit = edit.copy(arbuste = it) }
    RiverField("arbre","Arborescente",edit.arbre,"%","À partir de 7 m") { edit = edit.copy(arbre = it) }
    Result(preview.layers?.let { countFr(it, "strate retenue", "strates retenues") } ?: "À renseigner",
        "Chaque strate compte à partir de 25 % de la surface étudiée.",preview.points[2])
    if (preview.layers == 0) StInfo("Aucune strate à 25 %","Cas non décrit dans la grille. Total suspendu.",true)
    Thresholds(listOf("1 strate" to 0,"2 strates" to 10,"3 strates" to 20),preview.points[2])
    StHelp("Que signifie une case vide ?","Saisissez 0 si l’absence a été constatée. Si vous ne pouvez pas estimer le recouvrement, laissez la case vide.")
}

@Composable private fun RiverForm.Diameters() {
    RiverField("ess","Espèces ligneuses distinctes",edit.ess) { edit = edit.copy(ess = it) }
    StText("Comptez chaque espèce une seule fois parmi les arbres et arbustes de la rive.",color = stationInk.muted)
    Result(riverCountFr(edit.ess, "espèce")?.takeIf { preview.points[3] != null } ?: "À renseigner",
        "5 à 7 espèces donnent 5 points. Dès 8, la note passe à 10.",preview.points[3])
    StText("Effectifs par diamètre",17,true)
    StText("Mesurez à 1,30 m. Saisissez les tiges de chaque classe, y compris les zéros constatés.",color = stationInk.muted)
    RiverField("tp","Très petit bois",edit.tp,caption = "Jusqu’à 7 cm inclus") { edit = edit.copy(tp = it) }
    RiverField("p","Petit bois",edit.p,caption = "Au-dessus de 7 cm et sous 20 cm") { edit = edit.copy(p = it) }
    RiverField("m","Bois moyen",edit.m,caption = "De 20 à moins de 40 cm") { edit = edit.copy(m = it) }
    RiverField("g","Gros bois",edit.g,caption = "À partir de 40 cm") { edit = edit.copy(g = it) }
    val total = preview.stems
    if (total == 0) StInfo("Répartition indéterminée","Aucune tige. Le total reste suspendu.",true)
    else Result(preview.classes?.let { "${countFr(it, "classe")} sur 4" } ?: "À renseigner",
        total?.let { "${countFr(it, "tige")} · Au moins ${ceil(it/10.0).toInt()} par classe pour atteindre 10 %." }
            ?: "Il faut 10 % des tiges pour retenir une classe.",preview.points[4])
    StHelp("Comment compter les classes ?","Le calcul utilise les tiges de cette seule rive. À partir de 2 tiges sur un total de 20, une classe compte pour la note.")
}

@Composable private fun RiverForm.Habitats() {
    StInfo("Examiner les arbres et le bois mort","Cherchez les cavités, fissures et décollements d’écorce. Vérifiez aussi les gros diamètres.")
    RiverArt(3,Modifier.fillMaxWidth().height(126.dp))
    StText("Cavité dans le tronc · Illustration IA",13,color = stationInk.muted)
    RiverField("micro","Microhabitats comptabilisés",edit.micro) { edit = edit.copy(micro = it) }
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        (0..4).forEach { n ->
            Choice(n.toString(), edit.micro == n.toString(), Modifier.weight(1f)) { edit = edit.copy(micro = n.toString()) }
        }
    }
    Result(riverCountFr(edit.micro, "observation")?.takeIf { preview.points[5] != null } ?: "À renseigner",
        "Un microhabitat donne 5 points, deux ou plus en donnent 10.",preview.points[5])
    StHelp("Quels diamètres vérifier ?","Le tableau retient 70 cm et plus pour un très gros arbre vivant et 30 cm et plus pour le bois mort debout ou au sol. Décrivez les cas incertains en note.")
}

@Composable private fun RiverForm.Banks() {
    StInfo("Distinguer surface et effectif","La santé et les espèces envahissantes concernent la surface couverte. Pour la stabilité, observez les ligneux proches de l’eau.")
    RiverField("san","Végétation atteinte",edit.san,"%","Part de la surface étudiée") { edit = edit.copy(san = it) }
    RiverField("inv","Espèces envahissantes",edit.inv,"%","Part de la surface étudiée") { edit = edit.copy(inv = it) }
    RiverField("inad","Espèces inadaptées",edit.inad,caption = "Nombre de pieds en bord d’eau") { edit = edit.copy(inad = it) }
    RiverField("stab","Ligneux instables",edit.stab,"%","Penchés sur l’eau ou affouillés") { edit = edit.copy(stab = it) }
    val penalties = preview.points.drop(6).filterNotNull()
    Result("${penalties.size} / 4 critères renseignés", if (penalties.size == 4) "Décote indicative" else "Un zéro confirme une absence observée.",
        penalties.takeIf { it.size == 4 }?.sum())
    StHelp("Reconnaître un affouillement","Vérifiez si l’eau a emporté de la terre sous les racines. Des racines visibles à elles seules ne suffisent pas.")
    StHelp("Comment interpréter les décotes ?","La saisie retient le nombre de pieds inadaptés proches de l’eau. La grille propose aussi une lecture par recouvrement. Les bornes de surface restent à confirmer.")
}

@Composable internal fun RipisylveViewModel.Fields(k: Int) {
    if (k in 1..4 && !edit.longueur.isReferenceLength())
        StInfo("Critères en simulation","Confirmez 50 m de relevé sur une seule rive pour obtenir le total.",true)
    when (k) {
        0 -> Continuity()
        1 -> Strata()
        2 -> Diameters()
        3 -> Habitats()
        4 -> Banks()
        5 -> Media()
        6 -> Site()
        7 -> {
            StInfo("Sur le terrain","Une fiche décrit une seule rive sur 50 m. Gardez une autre fiche pour la rive opposée. Un champ vide reste inconnu.")
            RiverDiagram(current.survey.rive)
            StText("Lire le bilan",17,true)
            StText("Les six premiers critères décrivent le cordon boisé et ses habitats. Les quatre suivants peuvent réduire le total. Touchez une ligne pour revoir la saisie.")
            StInfo("Portée du diagnostic",reference,true)
            val browser = androidx.compose.ui.platform.LocalUriHandler.current
            StButton("Grille du CNPF en ligne", Icons.Outlined.OpenInNew, Modifier.fillMaxWidth(), false) {
                try { browser.openUri("https://www.cnpf.fr/sites/socle/files/2022-11/FE242.pdf#page=55") }
                catch (_: Exception) { notice = "Aucun navigateur disponible. La référence reste affichée ici." }
            }
        }
    }
    if (k in 1..5) editIssue?.let { StInfo("À vérifier",it,true) }
}

@Composable internal fun RipisylveViewModel.ReadOnly(k: Int) {
    val s = current.survey
    val values = when (k) {
        0 -> listOf("Longueur couverte" to "${s.couvert} m", "Largeur" to when(s.largeur) {
            "rang" -> "Une rangée"; "moy" -> "1,5 à moins de 5 m"; "large" -> "5 m et plus"; else -> "Non renseignée" })
        1 -> listOf("Herbacée" to "${s.herbe} %", "Arbustive" to "${s.arbuste} %", "Arborescente" to "${s.arbre} %")
        2 -> listOf("Espèces" to s.ess,"Très petit bois" to s.tp,"Petit bois" to s.p,"Bois moyen" to s.m,"Gros bois" to s.g)
        3 -> listOf("Microhabitats" to s.micro)
        4 -> listOf("Végétation atteinte" to "${s.san} %","Envahissantes" to "${s.inv} %","Inadaptées" to (riverCountFr(s.inad, "pied") ?: "Non renseigné"),"Instabilité" to "${s.stab} %")
        else -> emptyList()
    }
    StInfo("Relevé terminé","Les mesures sont conservées en lecture seule.")
    values.forEach { (label,value) -> StLine(label,value) }
    if (k == 5) {
        StText(s.note.ifBlank { "Aucune note" })
        s.photos.forEach { photo ->
            var unreadable by remember(photo.uri) { mutableStateOf(false) }
            AsyncImage(photo.uri, "Photo de terrain", Modifier.fillMaxWidth().height(180.dp).clip(stationShape),
                contentScale = ContentScale.Fit, onError = { unreadable = true })
            if (unreadable) StText("Photo indisponible",color = stationInk.red)
            if (photo.legend.isNotBlank()) StText(photo.legend)
        }
    }
}
