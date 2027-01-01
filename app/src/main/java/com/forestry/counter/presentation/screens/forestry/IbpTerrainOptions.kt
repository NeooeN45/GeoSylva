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
import android.app.DatePickerDialog
import androidx.compose.ui.platform.LocalContext
import com.forestry.counter.presentation.utils.NumberFormatter.countFr
import java.util.Calendar

@Composable
private fun ListeIbp(libelle: String, elements: List<String>, index: Int, choisir: (Int) -> Unit) {
    var ouvert by remember { mutableStateOf(false) }
    IbpTexte(libelle,true)
    Box {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(inkSet.page)
            .border(1.dp,inkSet.line,RoundedCornerShape(14.dp)).clickable { ouvert = true }
            .heightIn(min = 50.dp).padding(horizontal = 13.dp,vertical = 7.dp),verticalAlignment = Alignment.CenterVertically) {
            IbpTexte(elements[index],couleur = inkSet.ink,taille = 16,modifier = Modifier.weight(1f))
            Icon(Icons.Outlined.ExpandMore,null,tint = inkSet.muted)
        }
        DropdownMenu(ouvert,{ ouvert = false }) {
            elements.forEachIndexed { i,t ->
                DropdownMenuItem(text = { Text(t) }, onClick = { ouvert = false; choisir(i) })
            }
        }
    }
}

@Composable
internal fun ParametresIbp(releve: IbpEvaluation, lieu: LieuIbp, fermer: () -> Unit, appliquer: (IbpEvaluation) -> Unit) {
    val z = requireNotNull(releve.answers.zone)
    var nom by rememberSaveable { mutableStateOf(releve.evaluatorName) }
    var date by rememberSaveable { mutableLongStateOf(releve.observationDate) }
    var methode by rememberSaveable { mutableStateOf(z.methode) }
    var cas by rememberSaveable { mutableIntStateOf(z.cas) }
    var special by rememberSaveable { mutableStateOf(z.exceptionCas2) }
    var surface by rememberSaveable { mutableStateOf(z.surfaceM2.saisieIbp()) }
    var lineaire by rememberSaveable { mutableStateOf(z.lineaire) }
    var longueur by rememberSaveable { mutableStateOf(z.longueurM.saisieIbp()) }
    var groupe by rememberSaveable { mutableStateOf(z.groupe) }
    var lisiere by rememberSaveable { mutableStateOf(z.lisiereHorsZoneM.takeIf { it > 0 } .saisieIbp()) }
    var peuplement by rememberSaveable { mutableStateOf(z.peuplementM2.saisieIbp()) }
    val contexte = LocalContext.current
    val partiel = methode == MethodeIbp.PARTIEL
    val auKm = lineaire && methode == MethodeIbp.PLEIN
    val suivant = z.copy(methode = methode,cas = cas,exceptionCas2 = cas == 2 && special,
        longueurM = if (auKm) longueur.nombreIbp() else null,
        surfaceM2 = if (auKm) null else surface.nombreIbp(),groupe = if (methode == MethodeIbp.SYSTEMATIQUE) groupe.trim() else "",
        lisiereHorsZoneM = if (partiel) lisiere.nombreIbp() ?: 0.0 else 0.0,
        peuplementM2 = if (partiel && (lisiere.nombreIbp() ?: 0.0) > 0) peuplement.nombreIbp() else null)
    val ok = (if (auKm) (suivant.longueurM ?: 0.0) > 0 else surface.isBlank() || suivant.surfaceValide) && suivant.complementValide &&
        (!partiel || lisiere.isBlank() || lisiere.nombreIbp() != null)
    IbpVolet("Paramètres du relevé",lieu.secteur,fermer,validation = "Appliquer",actif = ok,valider = {
        val croissance = when (cas) {
            3 -> IbpGrowthConditions.SUBALPINE
            4 -> IbpGrowthConditions.MEDITERRANEAN
            else -> IbpGrowthConditions.LOWLAND
        }
        appliquer(releve.copy(evaluatorName = nom.trim(),observationDate = date,
            growthConditions = croissance,answers = suivant.reponses()))
    }) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(inkSet.page)
            .border(1.dp,inkSet.line,RoundedCornerShape(15.dp)).padding(11.dp),
            horizontalArrangement = Arrangement.spacedBy(11.dp),verticalAlignment = Alignment.CenterVertically) {
            ForestGlyph(Icons.Outlined.MyLocation,inkSet.blue,true)
            Column {
                IbpTexte(lieu.placette,true)
                lieu.surface?.let { IbpTexte("Surface de la placette · ${it.saisieIbp()} m²") }
            }
        }
        IbpTexte("Observateur",true)
        IbpChamp(nom,"Nom ou initiales") { nom = it }
        IbpTexte("Date de visite",true)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(inkSet.page)
            .border(1.dp,inkSet.line,RoundedCornerShape(14.dp)).clickable {
                val cal = Calendar.getInstance().apply { timeInMillis = date }
                DatePickerDialog(contexte,{ _,an,mois,jour ->
                    cal.set(an,mois,jour); date = cal.timeInMillis
                },cal.get(Calendar.YEAR),cal.get(Calendar.MONTH),cal.get(Calendar.DAY_OF_MONTH))
                    .apply { datePicker.maxDate = System.currentTimeMillis() }.show()
            }.heightIn(min = 50.dp).padding(horizontal = 14.dp),verticalAlignment = Alignment.CenterVertically) {
            IbpTexte(dateIbp(date,"dd/MM/yyyy"),couleur = inkSet.ink,taille = 16,modifier = Modifier.weight(1f))
            Icon(Icons.Outlined.CalendarToday,null,Modifier.size(18.dp),tint = inkSet.muted)
        }
        ListeIbp("Méthode de relevé",MethodeIbp.values().map { it.titre },methode.ordinal) { methode = MethodeIbp.values()[it] }
        ListeIbp("Conditions de croissance",casIbp,cas) { cas = it }
        if (cas == 2) IbpChoix("Dérogation pour A et G",special,
            "Lapiaz, dune, tourbière, genévrier thurifère dominant ou macroclimat du cas 3") { special = !special }
        if (methode != MethodeIbp.INCONNUE) {
            if (methode == MethodeIbp.PLEIN) IbpChoix("Peuplement linéaire de moins de 15 m de large",lineaire) { lineaire = !lineaire }
            if (auKm) {
                IbpTexte("Longueur réellement prospectée (m)",true)
                IbpChamp(longueur,"Longueur en mètres",true) { longueur = it }
                IbpInfo("Les facteurs C à F sont calculés au kilomètre. La règle des lisières s’applique au facteur G.")
            } else {
            IbpTexte("Surface réellement prospectée (m²)",true)
            IbpChamp(surface,"1 hectare = 10 000 m²",true) { surface = it }
            if (lieu.surface != null && lieu.surface > 0) IbpChoix("Utiliser les ${lieu.surface.saisieIbp()} m² de la placette",
                surface.nombreIbp() == lieu.surface) { surface = if (surface.nombreIbp() == lieu.surface) "" else lieu.surface.saisieIbp() }
            }
            if (suivant.systematique) {
                IbpTexte("Groupe de placettes",true)
                IbpChamp(groupe,"Nom du peuplement ou du groupe") { groupe = it }
                IbpInfo("Le calcul se fait sur les placettes du même groupe à sélectionner dans le bilan. Saisissez les couverts en pourcentage.")
            }
            if (partiel) {
                IbpTexte("Lisières hors zone à ajouter (m)",true)
                IbpChamp(lisiere,"Facultatif",true) { lisiere = it }
                if (lisiere.isNotBlank()) {
                    IbpTexte("Surface totale du peuplement (m²)",true)
                    IbpChamp(peuplement,"Supérieure à la zone prospectée",true) { peuplement = it }
                }
                IbpInfo("Incluez les observations complémentaires pour A, I et J. Pour G, excluez toute lisière qui recoupe la zone, même en partie.")
            }
            if (suivant.surfaceValide && (suivant.surfaceM2 ?: 0.0) < 10000)
                IbpInfo("Moins d’un hectare. Vérifiez la représentativité de cette surface avant d’interpréter l’indice.",true)
        }
        when {
            !ok -> IbpInfo("Vérifiez les surfaces ou longueurs saisies.",true)
            suivant.mesures.keys.any { !suivant.renseignee(it) } -> IbpInfo("Des facteurs seront à revoir avec ces paramètres.",true)
            !suivant.parametresOk -> IbpInfo("La méthode et les conditions du site sont à confirmer sur le terrain. Vous pouvez déjà noter vos observations.")
        }
    }
}

@Composable
internal fun FiltresIbp(filtre: Int, fermer: () -> Unit, choisir: (Int) -> Unit) {
    val c = inkSet
    val textes = listOf("Deux onglets · A à J","Uniquement les facteurs manquants","A, C, E, F et H","C, D et E")
    val icones = listOf(Icons.Outlined.FormatListBulleted,Icons.Outlined.Edit,Icons.Outlined.Bolt,Icons.Outlined.Park)
    val tons = listOf(c.green,c.blue,c.gold,c.green)
    IbpVolet("Afficher les facteurs","Vue du relevé",fermer,Icons.Outlined.FilterList) {
        Column {
            filtresIbp.forEachIndexed { i, titre ->
                if (i > 0) HorizontalDivider(color = c.line)
                Row(Modifier.fillMaxWidth().clickable { choisir(i) }.heightIn(min = 62.dp).padding(vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ForestGlyph(icones[i],tons[i],true)
                    Column(Modifier.weight(1f)) {
                        IbpTexte(titre,true,if (i == filtre) c.button else c.ink)
                        IbpTexte(textes[i])
                    }
                    if (filtre == i) Icon(Icons.Outlined.CheckCircle,"Filtre sélectionné",tint = c.button)
                    else Icon(Icons.Outlined.ChevronRight,null,tint = c.muted)
                }
            }
        }
        IbpInfo("Le filtre modifie la liste affichée. La progression reste calculée sur dix facteurs.")
    }
}

@Composable
internal fun BilanIbp(releve: IbpEvaluation, lieu: LieuIbp, autres: List<IbpEvaluation>, fermer: () -> Unit,
    ouvrir: (String) -> Unit, exporter: () -> Unit) {
    val zone = releve.answers.zone
    val groupe = zone?.systematique == true
    val candidats = autres.filter { e ->
        val z = e.answers.zone
        groupe && zone != null && e.placetteId != releve.placetteId && e.parcelleId == releve.parcelleId &&
            e.placetteId in lieu.noms && z != null && z.pretPourGroupe && z.cas == zone.cas &&
            z.exceptionCas2 == zone.exceptionCas2 && z.groupe.trim() == zone.groupe.trim()
    }
    var choix by rememberSaveable { mutableStateOf(listOf<String>()) }
    val retenus = candidats.filter { it.id in choix }.distinctBy { it.placetteId }
    val zones = listOfNotNull(zone) + retenus.mapNotNull { it.answers.zone }
    val bilan = if (groupe) IbpCnpf.groupe(zones) else releve.answers
    IbpVolet(if (groupe) "Bilan du groupe" else "Bilan du relevé",lieu.placette,fermer,Icons.Outlined.Assessment,
        validation = if (releve.isComplete && zone != null) "Exporter le PDF" else "Fermer",
        valider = if (releve.isComplete && zone != null) exporter else fermer) {
        if (zone == null) IbpInfo("Archives · Les notes d’origine sont conservées sans recalcul.",true)
        else if (!zone.parametresOk) ForestButton("Compléter les paramètres") { ouvrir("reglages") }
        else IbpTexte("${zone.methode.titre} · Cas ${zone.cas} · " + (if (zone.lineaire) "${zone.longueurM.saisieIbp()} m" else "${zone.surfaceM2.saisieIbp()} m²"))
        if (groupe) {
            IbpInfo("Groupe « ${zone?.groupe} ». Sélectionnez une visite par autre placette compatible. Ce bilan est recalculé à la demande.")
            if (candidats.isEmpty()) IbpTexte("Aucune autre placette complète de ce groupe dans la parcelle.")
            candidats.forEach { e ->
                IbpChoix(lieu.noms[e.placetteId].orEmpty() + " · " + dateIbp(e.observationDate),e.id in choix) {
                    choix = if (e.id in choix) choix - e.id else (choix - candidats.filter { it.placetteId == e.placetteId }.map { it.id }.toSet()) + e.id
                }
            }
            IbpTexte("${countFr(zones.size, "placette")} · ${zones.sumOf { it.surfaceM2 ?: 0.0 }.saisieIbp()} m²",true)
        }
        if (bilan.isComplete) {
            IbpTexte("Peuplement   ${bilan.scoreA} / 35",true,inkSet.green.text,18)
            IbpTexte("Contexte   ${bilan.scoreB} / 15",true,inkSet.blue.text,18)
            if (zone != null) IbpInfo("Biodiversité potentielle · ${IbpCnpf.classePeuplement(bilan.scoreA).lowercase()} pour le peuplement, ${IbpCnpf.classeContexte(bilan.scoreB).lowercase()} pour le contexte.")
            IbpTexte("Somme indicative   ${bilan.scoreTotal} / 50",true)
         } else IbpInfo(when {
            groupe && (zones.size < 2 || zones.any { !it.pretPourGroupe }) -> "Il faut au moins deux placettes complètes de même groupe et de même cas."
            bilan.e2 < 0 && (groupe || zone?.renseignee("B") == true && zone.parametresOk) -> "Facteur B à vérifier. Aucune strate n’atteint 20 % de couvert sur la zone."
            else -> "Bilan incomplet. Vérifiez les facteurs sans note et la surface prospectée."
        },true)
        IbpCriterionId.ALL.forEachIndexed { i,id ->
            val points = bilan.get(id)
            Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                IbpTexte(id.displayCode + "   " + titresIbp[i],true,modifier = Modifier.weight(1f))
                IbpTexte(if (points >= 0) "$points / 5" else "—",true,inkSet.button)
            }
            HorizontalDivider(color = inkSet.line)
        }
        if (releve.globalNote.isNotBlank()) IbpTexte(releve.globalNote)
    }
}
