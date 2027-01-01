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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.forestry.counter.presentation.utils.NumberFormatter.countFr
import java.text.Normalizer

private val continuite = linkedMapOf(
    "ANCIENNE" to "Forêt ancienne sans défrichement ni reboisement avec travail du sol en plein",
    "SOL_TRAVAILLE" to "Forêt ancienne reboisée avec travail du sol en plein",
    "PARTIELLE" to "Continuité partielle, dont arbres reliques sur au moins 10 %",
    "RECENTE" to "Forêt récente"
)
private val consignes = listOf(
    "Genres autochtones du site · arbre vivant de plus de 50 cm ou mort. Comptez chaque genre une seule fois.",
    "Retenez les strates qui couvrent au moins 20 % de la zone observée.",
    "Comptez les bois morts sur pied dès 1 m de hauteur. Mesurez à 1,30 m, ou à 1 m si le bois ne dépasse pas 1,30 m.",
    "Comptez les pièces au sol d’au moins 1 m de long. Un seul comptage par arbre. Mesurez à 1 m du gros bout.",
    "Distinguez les très gros et gros bois vivants. Mesurez le diamètre à 1,30 m.",
    "Comptez les arbres vivants porteurs par groupe. Un arbre ne compte qu’une fois dans un même groupe.",
    "Estimez la part de la zone occupée par les ouvertures à végétation florifère, lisières incluses.",
    "Comparez le boisement actuel avec le minimum forestier du XIXᵉ siècle. Vérifiez les perturbations du sol.",
    "Milieux du peuplement ou de sa bordure, même temporaires, hors épisodes de crue.",
    "Cumulez les surfaces par type, en m². Un type doit dépasser strictement 20 m² pour compter."
)

internal fun resumeIbp(k: String, zone: IbpZone): String? {
    val m = zone.mesures[k] ?: return null
    if (!zone.renseignee(k)) return "À revoir après modification"
    val n = m.choix.size
    val v = m.valeurs
    val absent = "Absence confirmée"
    return when (k) {
        "A" -> if (n == 0) absent else "$n genre" + (if (n > 1) "s" else "") + " · couvert " +
            (v.firstOrNull()?.let { it.saisieIbp() + " %" } ?: if (m.couvertHaut == true) "≥ 50 %" else "< 50 %")
        "B" -> (if (v.isEmpty()) n else v.count { it >= 20 }).let { if (it == 0) "Aucune strate à 20 %" else "$it strate" + (if (it > 1) "s" else "") }
        "C","D","E" -> if (v.sum() == 0.0) absent else v[0].saisieIbp() +
            (if (k == "E") " très gros · " else " gros · ") + v[1].saisieIbp() +
            (if (k == "E") " gros" else if (v[1] > 1) " moyens" else " moyen")
        "F" -> if (v.sum() == 0.0) absent else countFr(v.count { it > 0 }, "groupe observé", "groupes observés")
        "G" -> if (m.choix.isNotEmpty()) "Lisière florifère" else v.first().saisieIbp() + (if (zone.lineaire) " % du linéaire" else " % de la zone")
        "H" -> continuite[m.choix.first()]
        "I","J" -> if (n == 0) absent else if (n == 1) "1 type observé" else "$n types observés"
        else -> null
    }
}

private fun String.normaliseIbp(): String = Normalizer.normalize(lowercase(),Normalizer.Form.NFD)
    .replace(Regex("\\p{Mn}+"),"").trim()

@Composable
private fun IbpCompteur(titre: String, detail: String?, valeur: String, changer: (String) -> Unit) {
    val c = inkSet
    val nombre = valeur.toIntOrNull() ?: 0
    var saisie by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().heightIn(min = if (detail == null) 62.dp else 82.dp).padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            IbpTexte(titre,true)
            if (detail != null) IbpTexte(detail,taille = 13)
        }
        IconButton({ changer((nombre - 1).toString()) }, Modifier.size(48.dp).background(c.green.fill,CircleShape),
            enabled = nombre > 0) {
            Icon(Icons.Outlined.Remove,"Retirer · $titre",tint = c.green.text)
        }
        Box(Modifier.widthIn(min = 48.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp))
            .background(c.page).clickable(role = Role.Button) { if (valeur.isEmpty()) changer("0") else saisie = true }
            .semantics { contentDescription = "Nombre · $titre" },contentAlignment = Alignment.Center) {
            IbpTexte(valeur.ifBlank { "—" },true,taille = if (valeur.length > 3) 15 else 22)
        }
        IconButton({ changer((nombre + 1).toString()) }, Modifier.size(48.dp).background(c.green.fill,CircleShape),
            enabled = nombre < 999999) {
            Icon(Icons.Outlined.Add,"Ajouter · $titre",tint = c.green.text)
        }
    }
    if (saisie) {
        var texte by rememberSaveable { mutableStateOf(valeur) }
        AlertDialog(onDismissRequest = { saisie = false }, title = { IbpTexte(titre,true) },
            text = { IbpChamp(texte,"Nombre entier",true) { if (it.all(Char::isDigit) && it.length <= 6) texte = it } },
            containerColor = c.card,
            confirmButton = { ForestButton("Appliquer",enabled = texte.toIntOrNull() != null) { changer(texte); saisie = false } },
            dismissButton = { TextButton({ saisie = false }) { Text("Annuler") } })
    }
}

@Composable
private fun IbpEssences(zone: IbpZone, selection: List<String>, choisir: (String) -> Unit,
    haut: Boolean?, fixer: (Boolean) -> Unit, valeur: String, modifier: (String) -> Unit) {
    var filtre by rememberSaveable { mutableStateOf("") }
    val liste = remember(zone.cas,filtre) { GenresIbp.autorises(zone.cas).filter { (latin,nom) ->
        filtre.normaliseIbp() in "$nom $latin".normaliseIbp()
    } }
    IbpChamp(filtre,"Nom français ou latin",recherche = true) { filtre = it }
    IbpGroupe(260) {
        if (liste.isEmpty()) IbpInfo("Aucun genre correspondant pour ce cas.")
        liste.entries.forEachIndexed { index, (latin,nom) ->
            if (index > 0) HorizontalDivider(color = inkSet.line)
            IbpChoix(nom,latin in selection,when (latin) {
                "Quercus deciduae" -> "Quercus · caducs"
                "Quercus sempervirens" -> "Quercus · persistants"
                else -> latin
            }) { choisir(latin) }
        }
    }
    IbpTexte(if (selection.size < 2) "${selection.size} genre retenu" else "${selection.size} genres retenus",
        couleur = inkSet.green.text)
    IbpTexte("Couvert des essences autochtones",true)
    if (zone.systematique) IbpChamp(valeur,"Couvert en %",true,changer = modifier)
    else Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        listOf(false,true).forEach { limite ->
            val forme = RoundedCornerShape(14.dp)
            val ok = haut == limite
            Box(Modifier.weight(1f).clip(forme).background(if (ok) inkSet.green.fill else inkSet.card)
                .border(1.dp, if (ok) inkSet.green.text else inkSet.line,forme)
                .clickable(role = Role.RadioButton) { fixer(limite) }.heightIn(min = 49.dp),
                contentAlignment = Alignment.Center) {
                IbpTexte(if (limite) "50 % ou plus" else "Moins de 50 %",true,if (ok) inkSet.green.text else inkSet.ink)
            }
        }
    }
}

@Composable
internal fun IbpFacteur(index: Int, placette: String, zone: IbpZone, fermer: () -> Unit, envoyer: (IbpMesure?) -> Unit) {
    val k = lettresIbp[index]
    val initial = zone.mesures[k]
    val compte = k in listOf("C","D","E")
    val taille = when (k) { "B" -> 5; "C","D","E" -> 2; "F" -> 15; "J" -> 12; else -> 1 }
    var selection by rememberSaveable { mutableStateOf(initial?.choix.orEmpty().filter {
        k != "A" || it in GenresIbp.autorises(zone.cas) }) }
    var absence by rememberSaveable { mutableStateOf(initial != null && if (compte || k == "F")
        initial.valeurs.all { it == 0.0 } else initial.choix.isEmpty() && (initial.valeurs.isEmpty() || initial.valeurs.all { it == 0.0 })) }
    var haut by rememberSaveable { mutableStateOf(initial?.couvertHaut ?: initial?.valeurs?.singleOrNull()?.let { it >= 50.0 }) }
    var saisies by rememberSaveable { mutableStateOf(List(taille) { i ->
        if (k == "J" && initial != null && i.toString() in initial.choix) initial.surfaceRoche(i).saisieIbp()
        else if (k == "J") "" else initial?.valeurs?.getOrNull(i).saisieIbp()
    }) }
    fun saisir(i: Int, texte: String) {
        absence = false
        saisies = saisies.mapIndexed { j, v -> if (j == i) texte else v }
    }
    fun bascule(id: String) {
        absence = false
        selection = if (id in selection) selection - id else selection + id
    }
    fun inverserAbsence() {
        absence = !absence
        selection = emptyList()
        haut = null
        saisies = List(taille) { if (absence && (compte || k == "F")) "0" else "" }
    }
    val chiffres = saisies.mapNotNull { it.nombreIbp() }
    val mesure = when {
        k == "A" && absence -> IbpMesure(valeurs = listOf(0.0))
        k == "A" && selection.isNotEmpty() -> if (zone.systematique) IbpMesure(selection,chiffres)
            else IbpMesure(selection,couvertHaut = haut)
        k == "B" && zone.systematique -> IbpMesure(valeurs = chiffres,cas = zone.cas)
        k == "B" && (selection.isNotEmpty() || absence) -> IbpMesure(selection,cas = zone.cas)
        k == "G" && zone.lineaire && "LISIERE" in selection -> IbpMesure(choix = listOf("LISIERE"),lineaire = true)
        k == "G" -> IbpMesure(valeurs = chiffres,lineaire = zone.lineaire)
        compte || k == "F" -> IbpMesure(valeurs = chiffres,cas = if (compte) zone.cas else 0)
        k == "H" || k == "I" && (selection.isNotEmpty() || absence) -> IbpMesure(selection)
        k == "J" && (selection.isNotEmpty() || absence) -> IbpMesure(selection,selection.mapNotNull { saisies[it.toInt()].nombreIbp() })
        else -> null
    }
    val ok = mesure != null && zone.valide(k,mesure)
    IbpVolet(titresIbp[index],"Facteur $k · $placette",fermer,index = index,
        validation = when { compte || k == "F" -> "Valider le comptage"; index >= 7 -> "Valider le facteur"; else -> "Valider les observations" },
        actif = ok, valider = { if (ok) envoyer(mesure) },
        effacer = if (initial != null || compte || k == "F") ({ envoyer(null) }) else null) {
        IbpTexte(if (k == "B" && zone.systematique) "Saisissez les cinq couverts en %. Le seuil de 20 % s’applique au groupe." else if (k == "G" && zone.lineaire) "Identifiez les lisières florifères, puis la part des ouvertures si aucune lisière n’est présente." else consignes[index],taille = 15)
        if (initial != null && !zone.valide(k,initial)) IbpInfo("Le protocole a changé. Vérifiez les observations et validez à nouveau.",true)
        if (zone.cas == 0 && (k == "B" || compte)) IbpInfo("Cas 1 indicatif. Confirmez les paramètres puis vérifiez les seuils.",true)
        when (k) {
            "A" -> {
                IbpEssences(zone,selection,::bascule,haut,{ haut = it; absence = false },saisies.first()) { saisir(0,it) }
                IbpChoix("Aucun genre autochtone observé",absence,action = ::inverserAbsence)
            }
            "B" -> {
                val (m,h) = if (zone.cas < 2) 7 to 18 else 5 to 12
                listOf("Herbacées et semi-ligneux","Ligneux de moins de 1,5 m","Ligneux de 1,5 à $m m","Ligneux de $m à $h m",
                    "Ligneux au-dessus de $h m").forEachIndexed { i,titre ->
                    if (zone.systematique) {
                        IbpTexte(titre,true)
                        IbpChamp(saisies[i],"Couvert en %",true) { saisir(i,it) }
                    } else IbpChoix(titre,i.toString() in selection) { bascule(i.toString()) }
                }
                if (!zone.systematique) {
                    IbpChoix("Aucune strate à 20 %",absence,action = ::inverserAbsence)
                    if (absence) IbpInfo("Le barème commence à une strate. La note restera à vérifier.",true)
                }
            }
            "C","D","E" -> {
                val vivant = k == "E"
                val seuil = when (zone.cas) { 2 -> if (vivant) 37 else 17; 3,4 -> if (vivant) 57 else 27; else -> if (vivant) 67 else 37 }
                val bas = when (zone.cas) { 2 -> if (vivant) 17 else 7; 3,4 -> if (vivant) 37 else 17; else -> if (vivant) 47 else 17 }
                if (zone.cas > 0) IbpInfo("Cas ${zone.cas} · Essences à faible croissance, appliquez le cas 2 " +
                    if (vivant) "(Ø > 37,5 et 17,5 < Ø < 37,5 cm)." else "(Ø > 17,5 et 7,5 < Ø < 17,5 cm).")
                IbpTexte("Effectifs sur la zone observée",true)
                IbpCompteur(if (vivant) "Très gros bois" else "Gros bois morts","Ø > $seuil,5 cm",saisies[0]) { saisir(0,it) }
                HorizontalDivider(color = inkSet.line)
                IbpCompteur(if (vivant) "Gros bois" else "Bois morts moyens","$bas,5 < Ø < $seuil,5 cm",saisies[1]) { saisir(1,it) }
                IbpChoix("Aucun bois de ces catégories",absence,action = ::inverserAbsence)
                IbpTexte("Le tiret indique une catégorie non renseignée. Touchez-le pour saisir zéro ou touchez un nombre pour le modifier.")
            }
            "F" -> {
                IbpGroupe(395) {
                    IbpCriterionData.dmhTypes.forEachIndexed { i,titre ->
                        if (i > 0) HorizontalDivider(color = inkSet.line)
                        Box(Modifier.padding(horizontal = 8.dp)) { IbpCompteur(titre,null,saisies[i]) { saisir(i,it) } }
                    }
                }
                ForestButton("Confirmer les autres groupes à zéro",Modifier.fillMaxWidth(),secondary = true,
                    enabled = saisies.any { it.isBlank() }) { saisies = saisies.map { it.ifBlank { "0" } } }
                IbpTexte("Le plafonnement par groupe est appliqué au calcul. Conservez les effectifs entiers observés.")
            }
            "G" -> {
                if (zone.lineaire) IbpChoix("Au moins une lisière florifère","LISIERE" in selection) { bascule("LISIERE") }
                if (!zone.lineaire || "LISIERE" !in selection) {
                IbpTexte(if (zone.lineaire) "Part du linéaire ouvert (%)" else "Surface relative des milieux ouverts (%)",true)
                IbpChamp(saisies[0],"De 0 à 100",true) { saisir(0,it) }
                }
                if (!zone.lineaire) IbpInfo("Comptez 2 m de largeur pour les lisières. En parcours partiel, indiquez les lisières hors zone séparément dans les paramètres.")
            }
            "H" -> continuite.forEach { (id,titre) -> IbpChoix(titre,id in selection) { selection = listOf(id) } }
            "I","J" -> {
                val types = if (k == "I") listOf("Ruisselet ou fossé humide", "Petit cours d’eau", "Rivière ou fleuve", "Bras mort", "Mer ou océan", "Lac profond", "Étang peu profond", "Mare", "Tourbière", "Marais", "Source ou suintement") else IbpCriterionData.rockyTypes
                val ordre = if (k == "I") listOf(10,0,1,2,3,5,6,7,8,9,4) else types.indices.toList()
                IbpGroupe(if (k == "I") 570 else 430) {
                    ordre.forEachIndexed { pos,i ->
                        if (pos > 0) HorizontalDivider(color = inkSet.line)
                        val actif = i.toString() in selection
                        IbpChoix(types[i],actif,if (actif && k == "I") IbpCriterionData.aquaticTypes[i].takeIf { it != types[i] } else null) { bascule(i.toString()) }
                        if (actif && k == "J") Box(Modifier.padding(8.dp)) {
                            IbpChamp(saisies[i],"Surface cumulée en m²",true) { saisir(i,it) }
                        }
                    }
                }
                IbpTexte("${selection.size} / ${types.size} types sélectionnés",couleur = inkSet.green.text)
                IbpChoix(if (k == "I") "Aucun milieu aquatique observé" else "Aucun milieu rocheux observé",absence,action = ::inverserAbsence)
            }
        }
    }
}
