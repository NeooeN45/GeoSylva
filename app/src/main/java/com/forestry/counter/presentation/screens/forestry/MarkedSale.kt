package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.domain.calculation.*
import com.forestry.counter.domain.usecase.export.TimberAnalysis
import com.forestry.counter.domain.usecase.export.woodMoney
import com.forestry.counter.domain.usecase.export.woodVolume
import java.math.BigDecimal
import com.forestry.counter.data.packs.DepartmentTimberPack

/** Les choix de lecture restent attachés à ce martelage et à sa consigne. */
@Stable
internal class MarkedSaleState {
    var net by mutableStateOf(true)
    var compare by mutableStateOf(false)
    var reference by mutableStateOf(WoodSaleMode.modes[1])
    var detail by mutableStateOf(WoodSaleMode.modes[3])
    var grade by mutableStateOf<SpeciesBalance?>(null)
    var offer by mutableStateOf<WoodSaleMode?>(null)
    var details by mutableStateOf(false)
    var custom by mutableStateOf(false)
}

@Composable
internal fun SpeciesBalance.diameters(): String {
    val first = classes.first().diameter
    val last = classes.last().diameter
    val size = if (first == last) "$first" else "$first–$last"
    return "${stemCount(part.stems)} · Ø $size cm"
}

internal fun WoodDelivery.caption() = if (this == WoodDelivery.STANDING) "Sur pied" else "Bord de route"
internal fun WoodSettlement.caption() = if (this == WoodSettlement.BLOCK) "En bloc" else "À l’unité"
internal fun WoodSaleMode.caption() = delivery.caption() + " · " + settlement.caption().lowercase()
internal fun BigDecimal.signedMoney() = (if (signum() > 0) "+" else "") + woodMoney(this)
internal fun SaleComparison.originLabel() = when {
    sources.size > 1 -> "Sources mixtes"
    WoodPriceSource.QUOTATION in sources -> "Devis"
    else -> "Simulation"
}

@Composable
internal fun SaleActions(enabled: Boolean, compare: () -> Unit, print: () -> Unit) {
    val c = balanceColors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) {
            BalanceAction("Comparer les ventes", "sale_compare", Icons.Default.SwapHoriz, enabled, compare)
        }
        Row(Modifier.testTag("wood_pdf").clip(RoundedCornerShape(15.dp)).background(c.pale)
            .clickable(enabled, role = Role.Button, onClickLabel = "Préparer les PDF", onClick = print)
            .sizeIn(minWidth = 50.dp, minHeight = 50.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center) {
            Icon(Icons.Default.Description, "Préparer les PDF", tint = c.green, modifier = Modifier.size(20.dp))
            if (!balanceCompact) BalanceLabel(" PDF", color = c.green)
        }
    }
}

@Composable
internal fun MarkedSale(
    a: TimberAnalysis, balance: SurveyBalance, draft: TimberDraft, state: MarkedSaleState,
    pack: DepartmentTimberPack?, bridge: DispatchBridge?, location: String, rates: () -> Unit, print: () -> Unit,
) {
    val result = remember(a) { SaleComparison(a.volume.byEssence, a.products, a.quotes, a.amounts) }
    val products = remember(a.products) { a.products.groupBy { it.species } }
    val next = balance.species.firstOrNull { products[it.code].isNullOrEmpty() } ?: balance.species.firstOrNull { row ->
        products[row.code].orEmpty().sumOf { TimberSale.decimal(it.cubicMetres) ?: BigDecimal.ZERO } < TimberSale.volume(row.part.volume)
    } ?: balance.species.first()
    // Lire le tri au toucher. La référence à une fonction locale conservait parfois le tri initial.
    val edit: (WoodSaleMode) -> Unit = { mode ->
        if (mode.settlement == WoodSettlement.UNIT &&
            (!draft.confirmed || !TimberSale.allocationValid(a.volume.byEssence, draft.products))) {
            val known = draft.products.mapTo(mutableSetOf()) { it.species }
            state.grade = balance.species.firstOrNull { it.code !in known } ?: next
        } else state.offer = mode
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        SaleLot(balance.total, rates)
        GradeList(balance.species, next, products) { state.grade = it }
        HorizontalDivider(color = balanceColors.edge)
        SaleMatrix(state, result, draft, edit)
        SaleSignal(a, state, result, next, edit)
        if ((a.allocated + a.unpriced).compareTo(TimberSale.volume(a.volume.totalM3)) != 0)
            BalanceNote("L’arrondi de chaque essence au millième de m³ explique l’écart avec le total du lot.")
        BalanceRow("Détail des offres et tri", Icons.Default.Assessment, "sale_details",
            if (bridge == null) "Libellés personnalisés et devis" else "Libellés personnalisés, devis et chantier") { state.details = true }
        SaleFieldContext(a)
        if (pack != null) LocalWoodMarket(pack, balance.species, a.products)
    }
    when {
        state.custom -> ProductDialog(a, { state.custom = false }) {
            draft.allocate(it, a.volume.byEssence)
            state.custom = false
        }
        state.grade != null -> {
            val row = state.grade ?: return
            key(row.code) {
                WoodGradeSheet(row, products[row.code].orEmpty(), { state.grade = null }) { selected ->
                    val rows = balance.species.flatMap { if (it.code == row.code) selected else products[it.code].orEmpty() }
                    draft.allocate(rows, a.volume.byEssence)
                    state.grade = null
                }
            }
        }
        state.offer != null -> {
            val mode = state.offer ?: return
            SaleOfferSheet(a, mode, draft.pending[mode], { state.offer = null }) {
                draft.accept(it)
                state.offer = null
            }
        }
        state.compare -> SaleComparisonSheet(balance.total, result, state, edit)
        state.details -> SaleQualityPage(a, draft, location, bridge, { state.details = false },
            { state.custom = true }, edit) {
            BalanceAction("Préparer les PDF", "sale_print", Icons.Default.Description) { state.details = false; print() }
            LocalWoodMarket(pack, balance.species, a.products, inline = true)
        }
    }
}

@Composable
private fun SaleLot(lot: LotMeasurements, rates: () -> Unit) {
    val c = balanceColors
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(c.pale).testTag("sale_lot")
        .clickable(role = Role.Button, onClickLabel = "Ouvrir le cubage", onClick = rates)
        .heightIn(min = 48.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Default.Layers, null, tint = c.green, modifier = Modifier.size(20.dp))
        BalanceLabel(woodVolume(lot.volume), color = c.green)
        BalanceNote("· " + stemCount(lot.stems) + if (lot.stems == 1) " marquée" else " marquées", Modifier.weight(1f))
        Icon(Icons.Default.ChevronRight, null, tint = c.muted, modifier = Modifier.size(19.dp))
    }
}

@Composable
internal fun WoodTile(row: SpeciesBalance) {
    ForestIllustration(row.code, Modifier.size(45.dp, 41.dp).clip(RoundedCornerShape(10.dp))) {
        Icon(Icons.Default.Park, null, tint = balanceColors.green)
    }
}

@Composable
private fun GradeList(
    species: List<SpeciesBalance>, next: SpeciesBalance, products: Map<String, List<ProductAllocation>>,
    edit: (SpeciesBalance) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        BalanceHeading("Qualité des bois", Modifier.weight(1f))
        TextButton({ edit(next) }, Modifier.testTag("wood_quality")) {
            Icon(Icons.Default.Edit, null, Modifier.size(17.dp))
            Text(" Répartir", fontWeight = FontWeight.Bold)
        }
    }
    species.forEachIndexed { index, row ->
        if (index > 0) HorizontalDivider(color = balanceColors.edge)
        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(RoundedCornerShape(10.dp))
            .testTag("sale_species_${row.code}").clickable(role = Role.Button) { edit(row) },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            WoodTile(row)
            val stack = balanceCompact || row.part.stems > 999 || row.classes.size > 1
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                BalanceLabel(row.name)
                GradeCodes(products[row.code].orEmpty(), row.family)
                if (stack) BalanceNote(woodVolume(row.part.volume) + " · " + row.diameters())
            }
            if (!stack) Column(horizontalAlignment = Alignment.End) {
                BalanceLabel(woodVolume(row.part.volume))
                BalanceNote(row.diameters())
            }
            Icon(Icons.Default.ChevronRight, null, tint = balanceColors.muted, modifier = Modifier.size(17.dp))
        }
    }
}

@Composable
private fun GradeCodes(rows: List<ProductAllocation>, family: CubageFamily) {
    val c = balanceColors
    val pine = family == CubageFamily.RESINEUX
    if (rows.isEmpty()) BalanceNote("À répartir")
    rows.groupBy { it.product }.forEach { (name, lines) ->
        if (lines.size > 3 || lines.any { it.grade.length > 1 }) BalanceNote("$name · " + lines.joinToString(", ") { it.grade })
        else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            BalanceNote(name, Modifier.weight(1f, fill = false))
            lines.forEach { line ->
                Text(line.grade, Modifier.background(if (pine) c.water else c.pale, RoundedCornerShape(5.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp), fontSize = 13.sp, lineHeight = 16.sp,
                    fontWeight = FontWeight.Bold, color = if (pine) c.pine else c.oak)
            }
        }
    }
}

@Composable
private fun SaleMatrix(
    state: MarkedSaleState, result: SaleComparison, draft: TimberDraft, edit: (WoodSaleMode) -> Unit,
) {
    val c = balanceColors
    val stacked = saleStacked
    Row(verticalAlignment = Alignment.CenterVertically) {
        BalanceHeading("Modes de vente", Modifier.weight(1f))
        BalanceSegment(listOf("Net HT", "Brut HT"), if (state.net) 0 else 1, "sale_basis") { state.net = it == 0 }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(if (stacked) Modifier else Modifier.weight(1.16f), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Science, null, Modifier.size(17.dp), tint = c.amber)
            BalanceNote(result.originLabel(), Modifier.padding(start = 3.dp), true)
        }
        if (!stacked) WoodSettlement.entries.forEach { kind ->
            Text(kind.caption(), Modifier.weight(1f), color = c.muted, fontSize = 14.sp, textAlign = TextAlign.Center)
        }
    }
    WoodDelivery.entries.forEach { delivery ->
        if (stacked) BalanceLabel(delivery.caption())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!stacked) Row(Modifier.weight(1.16f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                if (!balanceCompact) Icon(if (delivery == WoodDelivery.STANDING) Icons.Default.Park else Icons.Default.LocalShipping,
                    null, Modifier.size(23.dp), tint = c.green)
                Text(delivery.caption(), fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold)
            }
            WoodSettlement.entries.forEach { kind ->
                val mode = WoodSaleMode(delivery, kind)
                PriceCell(Modifier.weight(1f), mode, result, draft, state.net) { edit(mode) }
            }
        }
    }
}

@Composable
private fun PriceCell(
    modifier: Modifier, mode: WoodSaleMode, result: SaleComparison, draft: TimberDraft, net: Boolean, edit: () -> Unit,
) {
    val c = balanceColors
    val best = net && result.best == mode
    val shape = RoundedCornerShape(13.dp)
    val amount = result.amounts[mode]?.amount(net)
    val label = when {
        amount != null -> woodMoney(amount)
        mode.settlement == WoodSettlement.UNIT && !result.ready -> "À répartir"
        mode in draft.pending -> "À revoir"
        else -> "À saisir"
    }
    val basis = if (net) "net HT" else "brut HT"
    val origin = when ((draft.quotes[mode] ?: draft.pending[mode])?.origin) {
        WoodPriceSource.QUOTATION -> "Devis"
        WoodPriceSource.SIMULATION -> "Simulation"
        null -> "Sans offre"
    }
    Box(modifier.clip(shape).background(if (best) c.pale else c.faint)
        .border(1.dp, if (best) c.green else c.edge, shape).heightIn(min = 54.dp)
        .testTag("sale_${mode.delivery}_${mode.settlement}").semantics {
            contentDescription = "${mode.caption()} · $basis · $origin" + if (best) " · meilleur net" else ""
        }.clickable(role = Role.Button, onClick = edit).padding(5.dp), contentAlignment = Alignment.Center) {
        Icon(Icons.Default.NorthEast, null, Modifier.align(Alignment.TopEnd).size(12.dp), tint = c.muted)
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 5.dp)) {
            if (saleStacked) BalanceNote(mode.settlement.caption())
            Text(label, color = if (best) c.green else if (amount == null) c.muted else c.ink, fontWeight = FontWeight.Bold,
                fontSize = if (label.length < 8) 18.sp else 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center)
            if (amount != null && result.sources.size > 1) BalanceNote(origin)
        }
    }
}

@Composable
private fun SaleSignal(
    a: TimberAnalysis, state: MarkedSaleState, result: SaleComparison, next: SpeciesBalance, edit: (WoodSaleMode) -> Unit,
) {
    val missing = WoodSaleMode.modes.firstOrNull { it !in a.amounts }
    val diff = result.delta(WoodSaleMode.modes[3], WoodSaleMode.modes[1], state.net)
    val title = when {
        !result.complete -> "${woodVolume(a.unpriced.toDouble())} hors répartition"
        missing != null -> "Prix et frais à confirmer"
        diff == null -> "Devis et simulations distincts"
        state.net -> "Écart net à l’unité"
        else -> "Écart brut à l’unité"
    }
    BalanceRow(title, if (diff == null) Icons.Default.Info else Icons.Default.SwapHoriz, "sale_difference",
        if (diff != null) "Bord de route − sur pied" else "Comparaison en attente", value = diff?.signedMoney()) {
        when {
            !result.complete -> state.grade = next
            missing != null -> edit(missing)
            else -> {
                state.reference = WoodSaleMode.modes[1]
                state.detail = WoodSaleMode.modes[3]
                state.compare = true
            }
        }
    }
}
