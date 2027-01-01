package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.R
import com.forestry.counter.domain.calculation.*
import com.forestry.counter.domain.usecase.export.TimberAnalysis
import com.forestry.counter.domain.usecase.export.woodVolume

internal fun MarkingIntent.label() = when (this) {
    MarkingIntent.UNKNOWN -> "Consigne à préciser"
    MarkingIntent.CUT -> "Marque à couper"
    MarkingIntent.KEEP -> "Marque à conserver"
    MarkingIntent.MIXED -> "Marques mixtes"
}

@Composable
internal fun SummaryPage(
    analysis: TimberAnalysis, balance: SurveyBalance, marking: Boolean, intent: MarkingIntent,
    harvest: PlannedHarvest?, metric: BalanceMetric, onMetric: (BalanceMetric) -> Unit,
    onTariffs: () -> Unit, onIntent: () -> Unit, onLink: () -> Unit,
) {
    var selected by remember { mutableStateOf<SpeciesBalance?>(null) }
    var details by remember { mutableStateOf(false) }
    var diameter by remember { mutableStateOf(false) }
    var shares by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        MainFigures(balance.total, marking, intent, metric, onMetric, onIntent) { details = true }
        Column {
            SharesHeading(marking, metric) { shares = true }
            SharesBar(balance, metric) { shares = true }
            balance.species.forEachIndexed { index, row ->
                if (index > 0) HorizontalDivider(color = balanceColors.edge)
                SpeciesRow(row, metric, swatch(index, true), row.part.share(balance.total, metric)) { selected = row }
            }
        }
        if (marking) HarvestPrompt(intent, harvest, metric, onLink, onIntent)
        else BalanceRow("Tarifs de cubage", Icons.Default.Tune, "wood_reopen", analysis.volume.confirmations
            .toSortedMap().values.joinToString(" · ") { FamilyTariff(it.series, it.number).shortTitle() }, onClick = onTariffs)
        BalanceRow("Voir les diamètres", Icons.Default.BarChart, "balance_diameters") { diameter = true }
    }
    selected?.let { row ->
        SpeciesDetail(row, analysis.volume, harvest?.remainingBySpecies?.get(row.code), onTariffs) { selected = null }
    }
    if (shares) SharesSheet(balance, marking, metric) { shares = false }
    if (diameter) DiameterSheet(balance) { diameter = false }
    if (details) CalculationSheet(analysis, balance, onTariffs) { details = false }
}

internal val BalanceMetric.unitLabel: String get() = when (this) {
    BalanceMetric.VOLUME -> "m³"
    BalanceMetric.STEMS -> "tiges"
    BalanceMetric.BASAL -> "m²"
}

private val BalanceMetric.label: String get() = when (this) {
    BalanceMetric.VOLUME -> "Volume"
    BalanceMetric.STEMS -> "Tiges"
    BalanceMetric.BASAL -> "Surface terrière"
}

@Composable
internal fun BalanceMetric.formatLot(lot: LotMeasurements): String = when (this) {
    BalanceMetric.VOLUME -> woodVolume(lot.volume)
    BalanceMetric.STEMS -> stemCount(lot.stems)
    BalanceMetric.BASAL -> balanceNumber(lot.basal) + " m²"
}

@Composable
private fun MainFigures(
    total: LotMeasurements, marking: Boolean, intent: MarkingIntent, metric: BalanceMetric,
    onMetric: (BalanceMetric) -> Unit, onIntent: () -> Unit, calculation: () -> Unit,
) {
    val c = balanceColors
    val stack = balanceCompact || total.volume >= 100.0 || total.basal >= 10.0 || total.stems >= 1000
    Column(Modifier.fillMaxWidth().background(c.pale, RoundedCornerShape(20.dp)).padding(5.dp)) {
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            val volume: @Composable (Modifier) -> Unit = { modifier ->
                Metric(BalanceMetric.VOLUME, woodVolume(total.volume), if (marking) "Volume marqué" else "Volume sur pied",
                    modifier.testTag("balance_volume"), metric, onMetric)
            }
            if (stack) volume(Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                if (!stack) volume(Modifier.weight(1.12f).fillMaxHeight())
                Metric(BalanceMetric.STEMS, total.stems.toString(), if (total.stems == 1) "Tige" else "Tiges",
                    Modifier.weight(if (stack) 1f else .64f).fillMaxHeight().testTag("balance_stems"), metric, onMetric)
                Metric(BalanceMetric.BASAL, BalanceMetric.BASAL.formatLot(total), BalanceMetric.BASAL.label,
                    Modifier.weight(1.12f).fillMaxHeight().testTag("balance_basal"), metric, onMetric)
            }
        }
        FigureActions(marking, intent, onIntent, calculation)
    }
}

@Composable
private fun FigureActions(marking: Boolean, intent: MarkingIntent, onIntent: () -> Unit, calculation: () -> Unit) {
    val c = balanceColors
    Row(Modifier.fillMaxWidth().padding(horizontal = 7.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        val tone = if (marking) c.amber else c.green
        Row(Modifier.weight(1f, fill = false).heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp))
            .testTag("balance_intent").clickable(role = Role.Button, onClick = if (marking) onIntent else calculation),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Icon(if (marking && intent != MarkingIntent.UNKNOWN) Icons.Default.Check else Icons.Default.Info, null,
                Modifier.size(16.dp), tint = tone)
            Text(if (marking) intent.label() else "Lot observé", Modifier.weight(1f, fill = false),
                color = tone, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp, letterSpacing = 0.sp)
            if (marking) Icon(Icons.Default.ExpandMore, null, Modifier.size(17.dp), tint = tone)
        }
        TextButton(calculation, Modifier.heightIn(min = 48.dp).testTag("balance_calculation"),
            contentPadding = PaddingValues(start = 8.dp)) {
            Text("Calcul", color = c.green, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Icon(Icons.Default.ChevronRight, null, Modifier.size(18.dp), tint = c.green)
        }
    }
}

@Composable
private fun Metric(
    axis: BalanceMetric, value: String, label: String, modifier: Modifier,
    selected: BalanceMetric, choose: (BalanceMetric) -> Unit,
) {
    val c = balanceColors
    val active = axis == selected
    val ink = if (active) c.onGreen else c.ink
    Column(modifier.heightIn(min = 70.dp).clip(RoundedCornerShape(15.dp))
        .background(if (active) c.green else c.pale)
        .selectable(active, role = Role.RadioButton) { choose(axis) }
        .padding(start = 2.dp, end = 2.dp, top = 9.dp, bottom = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 26.sp,
            color = ink, letterSpacing = (-.5).sp, textAlign = TextAlign.Center)
        Text(label, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium,
            color = ink, textAlign = TextAlign.Center, letterSpacing = (-.2).sp)
        Spacer(Modifier.height(4.dp))
        Box(Modifier.size(18.dp, 2.dp).background(if (active) ink else Color.Transparent, CircleShape))
    }
}

@Composable
private fun SharesHeading(marking: Boolean, metric: BalanceMetric, show: () -> Unit) {
    val title = if (marking) "Bois marqués" else "Répartition"
    val button: @Composable () -> Unit = {
        TextButton(show, Modifier.heightIn(min = 48.dp).testTag("balance_metric")
            .semantics { liveRegion = LiveRegionMode.Polite }, contentPadding = PaddingValues(horizontal = 6.dp)) {
            Text(metric.label, color = balanceColors.green, fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp, letterSpacing = 0.sp)
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Default.BarChart, "Comparer les parts", Modifier.size(19.dp), tint = balanceColors.green)
        }
    }
    if (balanceCompact) {
        BalanceHeading(title)
        button()
    } else Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        BalanceHeading(title, Modifier.weight(1f))
        button()
    }
}

private val palette = listOf(0xFF4D7023, 0xFF0B5558, 0xFF95501F, 0xFF475A89, 0xFF794875, 0xFF4F605D)
@Composable
private fun swatch(index: Int, dot: Boolean): Color = when {
    dot && !cubageLight && index == 0 -> balanceColors.oak
    dot && !cubageLight && index == 1 -> balanceColors.pine
    dot && !cubageLight -> Color(palette[index % palette.size]).let { androidx.compose.ui.graphics.lerp(it, Color.White, .46f) }
    else -> Color(palette[index % palette.size])
}

@Composable
private fun minimumVisibleShare() = if (balanceCompact) 33 else 24

@Composable
private fun SharesBar(summary: SurveyBalance, metric: BalanceMetric, show: () -> Unit) {
    val portions = summary.species.map { it.part.share(summary.total, metric) }
    // Ne jamais forcer un pourcentage dans un segment trop étroit.
    val minShare = minimumVisibleShare()
    val unit = metric.label.lowercase(java.util.Locale.FRANCE)
    val shares = summary.species.mapIndexed { i, row -> row.name + " " + percent(portions[i]) }.joinToString(", ")
    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).testTag("balance_bar")
        .clickable(role = Role.Button, onClickLabel = "Comparer les parts", onClick = show)
        .semantics { contentDescription = "Parts en $unit. $shares" }, contentAlignment = Alignment.Center) {
        Row(Modifier.fillMaxWidth().heightIn(min = 27.dp).clip(RoundedCornerShape(9.dp)).height(IntrinsicSize.Min)) {
            portions.forEachIndexed { i, part ->
                Box(Modifier.weight(part.toFloat()).fillMaxHeight().background(swatch(i, false)),
                    contentAlignment = Alignment.Center) {
                    if (i > 0) Box(Modifier.align(Alignment.CenterStart).width(1.5.dp).fillMaxHeight().background(balanceColors.paper))
                    if (part >= minShare) Text(percent(part), Modifier.padding(vertical = 3.dp).clearAndSetSemantics {},
                        fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.sp)
                }
            }
        }
    }
}

@Composable
private fun SpeciesRow(row: SpeciesBalance, metric: BalanceMetric, color: Color, share: Double, show: () -> Unit) {
    val span = row.classes.map { it.diameter }
    val diameter = if (span.size == 1) span.first().toString() else "${span.first()}–${span.last()}"
    val value = metric.formatLot(row.part)
    val context = if (metric == BalanceMetric.STEMS) woodVolume(row.part.volume) else stemCount(row.part.stems)
    val stack = balanceCompact || value.length > 10
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).testTag("balance_species_${row.code}")
        .clickable(role = Role.Button, onClick = show).padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        ForestIllustration(row.code, Modifier.size(54.dp, 47.dp).clip(RoundedCornerShape(11.dp))) {
            Icon(if (row.family == CubageFamily.FEUILLUS) Icons.Default.Eco else Icons.Default.Park,
                null, Modifier.size(48.dp), tint = color)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(8.dp).background(color, CircleShape))
                BalanceLabel(row.name)
            }
            BalanceNote("$context · Ø $diameter cm")
            if (stack) BalanceLabel(if (share < minimumVisibleShare()) "$value · ${percent(share)}" else value)
        }
        if (!stack) Column(horizontalAlignment = Alignment.End) {
            BalanceLabel(value)
            if (share < minimumVisibleShare()) BalanceNote(percent(share))
        }
    }
}

@Composable
private fun SharesSheet(balance: SurveyBalance, marking: Boolean, metric: BalanceMetric, dismiss: () -> Unit) {
    BalanceSheet("Comparer les parts", dismiss) {
        val scope = if (marking) "du martelage" else "de l’inventaire"
        BalanceNote("Part de chaque essence dans le lot $scope · " + stemCount(balance.total.stems) + ".")
        Column(Modifier.fillMaxWidth().testTag("shares_table"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Les noms restent lisibles même avec de nombreuses essences ou de grands caractères.
            balance.species.chunked(if (balanceCompact) 1 else 2).forEach { group ->
                Column {
                    MeasureRow(listOf("Mesure") + group.map { it.name }, header = true)
                    BalanceMetric.entries.forEach { axis ->
                        val values = group.map { percent(it.part.share(balance.total, axis)) }
                        val active = axis == metric
                        Column(Modifier.background(if (active) balanceColors.pale else Color.Transparent)
                            .semantics { selected = active }) {
                            MeasureRow(listOf(axis.label) + values)
                        }
                    }
                }
            }
        }
        if (marking) BalanceNote("Le taux de prélèvement se rapporte à l’inventaire initial.")
        BalanceNote("Changer de tarif modifie les volumes. Les diamètres et les effectifs restent identiques.")
    }
}

@Composable
private fun SpeciesDetail(
    row: SpeciesBalance, rates: FamilyCubageResult, remaining: LotMeasurements?,
    tariffs: () -> Unit, dismiss: () -> Unit,
) {
    val selected = rates.confirmations.getValue(row.family)
    BalanceSheet(row.name, dismiss) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ForestIllustration(row.code, Modifier.size(52.dp).clip(RoundedCornerShape(12.dp))) {
                Icon(if (row.family == CubageFamily.FEUILLUS) Icons.Default.Eco else Icons.Default.Park,
                    null, tint = balanceColors.green)
            }
            Column(Modifier.weight(1f)) {
                BalanceLabel(familyTitle(row.family) + " · " + stemCount(row.part.stems))
                BalanceNote(woodVolume(row.part.volume) + " · " + balanceNumber(row.part.basal) + " m² de surface terrière")
            }
        }
        BalanceLabel("${selected.series.label} n° ${selected.number}")
        Column {
            row.classes.forEach { (d, part) ->
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).semantics(mergeDescendants = true) {},
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        BalanceLabel("Ø $d cm")
                        BalanceNote(part.stems.toString() + " × " + balanceNumber(part.volume / part.stems, 5) + " m³")
                    }
                    BalanceLabel(woodVolume(part.volume))
                }
                HorizontalDivider(color = balanceColors.edge)
            }
        }
        if (remaining != null) {
            BalanceLabel("Après coupe prévue", Modifier.testTag("species_remaining"))
            BalanceNote(stemCount(remaining.stems) + " · " + woodVolume(remaining.volume))
        }
        BalanceNote("Diamètres à 1,30 m. Le calcul additionne les valeurs non arrondies. Les décimales du tarif ne mesurent pas la précision sur le terrain.")
        BalanceRow("Revoir le tarif", Icons.Default.Tune, "species_rates") { dismiss(); tariffs() }
    }
}

@Composable
private fun DiameterSheet(balance: SurveyBalance, dismiss: () -> Unit) {
    val top = balance.classes.maxOf { it.part.stems }
    val lines = remember(balance) {
        balance.species.flatMapIndexed { index, row -> row.classes.map { index to it } }.sortedBy { it.second.diameter }
    }
    BalanceSheet("Classes de diamètre", dismiss) {
        BalanceNote("Nombre de tiges par classe mesurée à 1,30 m · pas de 5 cm.")
        Column(Modifier.fillMaxWidth().background(balanceColors.faint, RoundedCornerShape(13.dp)).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            balance.classes.forEach { (d, part) ->
                val species = lines.filter { it.second.diameter == d }.singleOrNull()
                val color = species?.let { swatch(it.first, true) } ?: balanceColors.green
                Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BalanceLabel("Ø $d")
                    Box(Modifier.weight(1f).height(13.dp).clip(RoundedCornerShape(4.dp)).background(balanceColors.edge)) {
                        Box(Modifier.fillMaxWidth(part.stems.toFloat() / top).height(13.dp)
                            .clip(RoundedCornerShape(4.dp)).background(color))
                    }
                    BalanceLabel(part.stems.toString())
                }
            }
        }
        Column(Modifier.testTag("diameter_table")) {
            if (!balanceCompact) MeasureRow(listOf("Ø (cm)", "Essence", "Tiges", "m³"), header = true)
            lines.forEach { (index, row) ->
                val label = balance.species[index].name
                if (balanceCompact) {
                    BalanceLabel("Ø ${row.diameter} cm · $label")
                    BalanceNote(stemCount(row.part.stems) + " · " + woodVolume(row.part.volume))
                    HorizontalDivider(Modifier.padding(vertical = 7.dp), color = balanceColors.edge)
                } else MeasureRow(listOf(row.diameter.toString(), label, row.part.stems.toString(),
                    balanceNumber(row.part.volume)))
            }
        }
        BalanceLabel("Total · " + stemCount(balance.total.stems) + " · " + woodVolume(balance.total.volume))
    }
}

@Composable
private fun CalculationSheet(
    analysis: TimberAnalysis, balance: SurveyBalance, onTariffs: () -> Unit, dismiss: () -> Unit,
) {
    BalanceSheet("Détail du calcul", dismiss) {
        BalanceNote("Classes de diamètre mesurées à 1,30 m. Le tarif s’applique à chaque classe de chaque essence.")
        analysis.volume.confirmations.toSortedMap().forEach { (family, choice) ->
            BalanceLabel(familyTitle(family) + " · " + choice.series.label + " n° " + choice.number)
            balance.species.filter { it.family == family }.forEach { row ->
                BalanceNote(row.name + " · " + stemCount(row.part.stems) + " · " + woodVolume(row.part.volume))
            }
        }
        BalanceLabel("Volume total · " + woodVolume(balance.total.volume))
        BalanceNote("Surface terrière · somme des sections π × (diamètre en cm / 200)², soit " +
            balanceNumber(balance.total.basal) + " m². Les totaux sont arrondis après calcul.")
        BalanceNote("Résultats limités au lot observé. Ils ne donnent ni une estimation à l’hectare ni la quantité facturable.")
        if (analysis.source.plot.type == "ENTIRE_PARCEL") {
            BalanceNote("« Toute la parcelle » identifie le dossier. Ce libellé seul ne garantit pas un recensement complet.")
        }
        BalanceRow("Tarifs de cubage", Icons.Default.Tune, "balance_to_rates") { dismiss(); onTariffs() }
    }
}
