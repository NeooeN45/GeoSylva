package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.forestry.counter.presentation.utils.DateTimeFormatter as DisplayDates
import java.util.Date
import java.util.Locale

@Composable internal fun StationForm.StationSummary() {
    val s = survey
    val checks = s.alerts
    StCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StText(if (checks.isEmpty()) "Contrôles de saisie" else "À vérifier sur place",16,true,modifier = Modifier.weight(1f))
            StBadge(if (checks.isEmpty()) "À jour" else checks.size.toString(),if (checks.isEmpty()) 0 else 2)
        }
        if (checks.isEmpty()) StText("Aucun conflit détecté dans les champs renseignés.",15)
        checks.forEachIndexed { index,c ->
            if (index != 0) HorizontalDivider(color = stationInk.line)
            StEntry(c.titre,c.detail,Icons.Outlined.Info,true) { open(c.section) }
        }
    }
    StCard("Station forestière") {
        StEntry("Type non déterminé",s.limit(),Icons.AutoMirrored.Outlined.MenuBook) { open("read") }
    }
    StCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StText("Fiche de terrain",16,true,modifier = Modifier.weight(1f))
            StBadge(if (s.ready) "À finaliser" else "Brouillon",if (s.ready) 0 else 2)
        }
        Readiness()
        if (s.ready) StButton("Finaliser le relevé",Icons.Outlined.Check,Modifier.fillMaxWidth()) { open("final") }
    }
}

@Composable private fun StationForm.Readiness() {
    val s = survey
    StEntry(if (s.described) "Profil de sol" else "Décrire le profil de sol",
        s.depth?.let { "$it cm · arrêt · ${s.fields["arret"] ?: "à préciser"}" } ?: "Profondeur et texture par horizon",
        if (s.described) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked) { open("sol") }
    HorizontalDivider(color = stationInk.line)
    StEntry(when (s.photoCount) { 0 -> "Ajouter deux photos"; 1 -> "Ajouter la seconde photo"; else -> "Photos du dossier" },
        "${s.photoCount} / 2 photos",if (s.photoCount >= 2) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked) { open("photos") }
}

@Composable private fun StationForm.ReadPanel() {
    val s = survey
    val f = s.fields
    StInfo("Station non déterminée",s.limit() + " La sylvoécorégion seule ne permet pas de classer le relevé.",icon = Icons.AutoMirrored.Outlined.MenuBook)
    StCard("Données disponibles",true) {
        StLine("Contexte",s.point?.ser ?: "Non renseigné")
        StLine("Profondeur sondée",s.depth?.let { "$it cm" } ?: "Non cotée")
        StLine("Éléments > 2 mm sur 40 cm",StationRules.grossiers40(f)?.let { "≈ ${it.stationText()} %" } ?: "Incomplet")
        StLine("Humus",f["forme"] ?: StationRules.humus(f)?.let { "$it à confirmer" } ?: "Indéterminé")
        StLine("Flore confirmée","${s.confirmed.size} mention" + if (s.confirmed.size > 1) "s" else "")
        StLine("Climat local","Non renseigné")
    }
    StText("Les gradients hydrique, trophique, lumineux et humique restent sans note. Une photo, le nombre de champs remplis ou une seule plante ne déterminent pas une station.",15,color = stationInk.muted)
    StHelp("Quels guides ont été vérifiés ?", if (s.point?.guideReview == true)
        "Les 99 périmètres publiés par la Société Forestière le 22 septembre 2026 ont été contrôlés pour cette zone. D’autres documents locaux peuvent exister. Source data.gouv.fr, Licence Ouverte 2.0."
        else "Aucun contrôle local de couverture disponible pour ce point. Consulte le CNPF et vérifie le territoire d’application de chaque guide.")
    StHelp("Cadre retenu","CNPF, Forêt-entreprise 228, p. 28 pour la zone de relevé. IGN, IMOT 2024 pour le relief. CNPF IFC, guide des habitats p. 29 pour les humus aérés. Les observations et les estimations de carte restent distinctes.")
}

@Composable private fun StationForm.MenuPanel(export: (StationObservation) -> Unit) {
    StEntry("Finaliser le relevé",if (survey.ready) "Vérifier et clôturer la fiche" else "Profil et deux photos à vérifier",Icons.Outlined.TaskAlt) { open("final") }
    StEntry("Historique","Retrouver les brouillons et les fiches finalisées",Icons.Outlined.History) { open("history") }
    StEntry("Exporter la fiche PDF","État actuel avec les observations et leurs sources",Icons.Outlined.PictureAsPdf) { export(current.forStorage(false)) }
    StEntry("Changer de point","Chaque point garde ses propres mesures",Icons.Outlined.Map) { open("points") }
    StEntry("Lecture de la station",survey.limit(),Icons.AutoMirrored.Outlined.MenuBook) { open("read") }
    StEntry("Aide à la détermination","Conseils de terrain et limites des calculs",Icons.Outlined.Info) { open("help") }
}

@Composable private fun StationForm.GuidePanel() {
    StInfo("Distinguer carte et terrain","Le bleu identifie les estimations du pack. Les champs du relevé reçoivent tes observations. Une case vide ne signifie jamais zéro.")
    StEntry("Choisir une zone homogène","Repères de surface et de recul",Icons.Outlined.MyLocation) { open("site") }
    StEntry("Mesurer l’exposition","Visée magnétique et direction de carte",Icons.Outlined.Explore) { open("relief") }
    StEntry("Texture au toucher","Comparer trois sensations sur terre fine",Icons.Outlined.Layers) { open("toucher") }
    StEntry("Clé des humus aérés","OL, OF, OH, structure de A et transitions",Icons.Outlined.Eco) { open("humus") }
    StEntry("Eau et drainage","Profondeurs sur le même profil",Icons.Outlined.WaterDrop) { open("eau") }
    StEntry("Interprétation et sources","Consulter les limites du diagnostic",Icons.AutoMirrored.Outlined.MenuBook) { open("read") }
}

@Composable internal fun StationForm.ExtraPanel() {
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        writePdf(uri)
    }
    fun export(row: StationObservation) {
        if (busy) return
        pendingPdf = row
        pdf.launch("GeoSylva-station-${row.id.take(8)}.pdf")
    }
    when (panel) {
        "menu" -> MenuPanel(::export)
        "read" -> ReadPanel()
        "help" -> GuidePanel()
        "final" -> {
            StInfo("Vérifier avant de finaliser","La fiche finalisée reste consultable dans l’historique. La finalisation ne valide pas scientifiquement la station.")
            StCard { Readiness() }
            survey.alerts.forEach { StEntry(it.titre,it.detail,Icons.Outlined.Info,true) { open(it.section) } }
        }
        "history" -> {
            val rows by history.collectAsState()
            if (rows.isEmpty()) StInfo("Aucune fiche enregistrée","Enregistre un premier brouillon pour le retrouver ici.")
            rows.sortedByDescending { it.observationDate }.forEach { row ->
                val date = DisplayDates.displayDate(Locale.FRANCE).format(Date(row.observationDate))
                val label = when { row.surveyUnreadable -> "Version inconnue"; row.survey == null -> "Archive"; row.isDraft -> "Brouillon"; else -> "Finalisé" }
                StEntry("$label · $date",listOfNotNull(row.survey?.point?.name?.let { "Point $it" },
                    row.survey?.depth?.let { "$it cm" },"${row.photos.size} photo" + if (row.photos.size > 1) "s" else "").joinToString(" · "),Icons.Outlined.Description) {
                    selected = row
                    panel = "detail"
                }
                HorizontalDivider(color = stationInk.line)
            }
        }
        "detail" -> selected?.let { row ->
            if (row.survey != null && !row.surveyUnreadable && row.isDraft) StButton("Reprendre le brouillon",Icons.Outlined.Edit,Modifier.fillMaxWidth()) { resume(row) }
            if (!row.surveyUnreadable) StButton("Exporter la fiche PDF",Icons.Outlined.PictureAsPdf,Modifier.fillMaxWidth(),false) { export(row) }
            row.stationReport().forEach { (name,lines) -> StCard(name,true) { lines.forEach { StText(it) } } }
            row.photos.forEach { photo -> coil.compose.AsyncImage(photo.uri,photo.legend,Modifier.fillMaxWidth().height(170.dp)) }
            if (!row.surveyUnreadable) TextButton(onClick = { confirm = "delete" }) { StText("Supprimer cette fiche",14,true,stationInk.red) }
        }
    }
}
