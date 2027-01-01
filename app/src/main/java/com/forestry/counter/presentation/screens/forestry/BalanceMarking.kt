package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.R
import com.forestry.counter.domain.calculation.*
import com.forestry.counter.domain.usecase.export.woodVolume

@Composable
internal fun HarvestPrompt(
    intent: MarkingIntent, harvest: PlannedHarvest?, metric: BalanceMetric, onLink: () -> Unit, onIntent: () -> Unit,
) {
    val c = balanceColors
    val enabled = intent == MarkingIntent.CUT
    val action = if (enabled) onLink else onIntent
    if (enabled && harvest != null) {
        val remaining = metric.formatLot(harvest.remaining)
        val before = metric.formatLot(harvest.before)
        BalanceRow("Prélèvement · ${metric.unitLabel}", Icons.Default.Link, "balance_link",
            "Restant estimé · $remaining sur $before",
            value = percent(harvest.marked.share(harvest.before, metric)), onClick = onLink)
        return
    }
    val title = if (enabled) "Lier un inventaire" else "Consigne"
    val note = when {
        intent == MarkingIntent.KEEP -> "Arbres à conserver"
        intent == MarkingIntent.MIXED -> "Marques à distinguer"
        !enabled -> "À préciser avant calcul"
        else -> "Aucun inventaire lié"
    }
    val left: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Link, null, tint = c.green)
            Column {
                BalanceLabel("Prélèvement")
                BalanceNote(note)
            }
        }
    }
    val button: @Composable () -> Unit = {
        OutlinedButton(action, Modifier.heightIn(min = 48.dp).testTag("balance_link"),
            border = BorderStroke(1.dp, c.green), shape = RoundedCornerShape(13.dp),
            contentPadding = PaddingValues(horizontal = 11.dp)) {
            Text(title, fontWeight = FontWeight.Bold, color = c.green, fontSize = 14.sp, letterSpacing = 0.sp)
        }
    }
    val panel = Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(c.faint)
        .border(1.dp, c.edge, RoundedCornerShape(15.dp)).padding(10.dp)
    if (balanceCompact) Column(panel, verticalArrangement = Arrangement.spacedBy(7.dp)) { left(); button() }
    else Row(panel, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.weight(1f)) { left() }
        button()
    }
}

@Composable
internal fun MarkingSheet(intent: MarkingIntent, dismiss: () -> Unit, apply: (MarkingIntent) -> Unit) {
    BalanceSheet("Sens des marques", dismiss) {
        BalanceNote("La couleur de la peinture ne détermine pas la consigne. Sélectionnez celle du chantier.")
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(MarkingIntent.CUT, MarkingIntent.KEEP, MarkingIntent.UNKNOWN, MarkingIntent.MIXED).forEach { option ->
                val detail = when (option) {
                    MarkingIntent.CUT -> "Arbres désignés pour la coupe."
                    MarkingIntent.KEEP -> "Arbres à garder. Aucune coupe déduite."
                    MarkingIntent.UNKNOWN -> "Conserver uniquement le volume marqué."
                    MarkingIntent.MIXED -> "Distinguer les coupes et les réserves avant tout calcul."
                }
                BalanceRow(option.label(), if (intent == option) Icons.Default.Check else Icons.Default.Edit,
                    "intent_${option.name}", detail, selected = intent == option) { apply(option) }
            }
        }
        BalanceNote("Cette consigne vaut pour cette consultation. La modifier retire la comparaison et efface les hypothèses de vente du martelage.")
    }
}

@Composable
internal fun InventoryPicker(
    matches: List<HarvestComparison>?, count: Int, error: String?, checking: Boolean,
    dismiss: () -> Unit, attach: (HarvestComparison) -> Unit,
) {
    // Plusieurs inventaires compatibles peuvent décrire des passages différents sur la même zone.
    var selected by remember(matches) { mutableStateOf(matches?.singleOrNull()) }
    var accepted by remember(selected) { mutableStateOf(false) }
    val chosen = selected
    BalanceSheet("Lier un inventaire", dismiss, footer = {
        if (chosen != null) BalanceAction("Calculer le prélèvement", "harvest_confirm", Icons.Default.Link,
            accepted && !checking && error == null) { attach(chosen) }
    }) {
        BalanceNote("Le prélèvement se calcule sur la population initiale. Un même nom de parcelle ne suffit pas.")
        when {
            error != null -> BalanceNote(error, warning = true)
            matches == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            matches.isEmpty() -> {
                BalanceLabel("Aucun inventaire compatible", Modifier.testTag("harvest_empty"))
                BalanceNote("Vérifiez la fiche du relevé. Il faut un inventaire complet clôturé avant le martelage, sur la même zone, avec les mêmes références de population, de protocole et de surface.")
                BalanceNote("Les classes par essence et les tarifs de cubage doivent correspondre. Les relevés restent indépendants.")
            }
            else -> {
                if (matches.size > 1) BalanceNote("Choisissez l’inventaire qui décrit le peuplement avant ce martelage.")
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    matches.forEachIndexed { index, option ->
                        val metric = option.before
                        BalanceRow("Inventaire du " + formatSynthesisDate(option.closedAt),
                            if (selected == option) Icons.Default.CheckCircle else Icons.Default.Description,
                            "inventory_$index",
                            "Révision ${option.revision} · " + stemCount(metric.stems) + " · " + woodVolume(metric.volume),
                            enabled = !checking, selected = selected == option) {
                            selected = option
                        }
                    }
                }
                if (chosen != null) CubageCheck(
                    "Je confirme que les seuils sont identiques et que cet inventaire de ${stemCount(chosen.before.stems)} inclut le lot à couper (${stemCount(count)}).",
                    "harvest_accept", accepted, !checking) { accepted = it }
                BalanceNote("Les effectifs par classe sont compatibles. L’identification des mêmes arbres reste à confirmer sur le terrain.")
            }
        }
    }
}

@Composable
internal fun HarvestSheet(data: PlannedHarvest, dismiss: () -> Unit, detach: () -> Unit) {
    BalanceSheet("Prélèvement prévu", dismiss, footer = {
        BalanceAction("Détacher l’inventaire", "harvest_detach", Icons.Default.LinkOff, onClick = detach)
    }) {
        BalanceNote("Coupe prévue pour " + stemCount(data.marked.stems) + " sur " + stemCount(data.before.stems) + ".")
        Column(Modifier.fillMaxWidth().background(balanceColors.pale, RoundedCornerShape(15.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)) {
            WoodLine("Volume marqué", percent(data.marked.share(data.before, BalanceMetric.VOLUME)), true)
            WoodLine("Surface terrière", percent(data.basalPercent), true)
            WoodLine("Nombre de tiges", percent(data.marked.share(data.before, BalanceMetric.STEMS)), true)
        }
        Column(Modifier.testTag("harvest_table")) {
            val columns = listOf(data.before, data.marked, data.remaining)
            MeasureRow(listOf("Mesure", "Avant", "À couper", "Restant"), header = true)
            MeasureRow(listOf("m³") + columns.map { balanceNumber(it.volume) }, accent = true)
            MeasureRow(listOf("m²") + columns.map { balanceNumber(it.basal) }, accent = true)
            MeasureRow(listOf("Tiges") + columns.map { it.stems.toString() }, accent = true)
        }
        BalanceNote("Simulation avant travaux. La coupe n’est pas constatée. La liaison ne modifie aucun des relevés.")
    }
}
