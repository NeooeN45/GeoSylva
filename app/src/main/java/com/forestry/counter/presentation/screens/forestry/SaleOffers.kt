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
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun SaleOfferSheet(
    analysis: TimberAnalysis, mode: WoodSaleMode, pending: SaleQuote?, dismiss: () -> Unit, save: (SaleQuote) -> Unit,
) {
    val existing = analysis.quotes[mode] ?: pending
    var drafts by remember(mode, existing) { mutableStateOf(OfferDrafts.open(mode, analysis.day, existing)) }
    val quote = drafts.quote
    val candidate = drafts.candidate()
    val estimate = candidate?.let {
        TimberSale.compare(analysis.volume.byEssence, analysis.products, analysis.confirmed, it, analysis.day)
    }
    val unit = mode.settlement == WoodSettlement.UNIT
    val label = when {
        pending != null -> "Confirmer les prix"
        quote.origin == WoodPriceSource.QUOTATION -> "Valider le devis"
        else -> "Valider la simulation"
    }
    BalanceSheet(mode.caption(), dismiss, footer = {
        BalanceAction(label, "save_offer", Icons.Default.Check, estimate != null) {
            if (candidate != null && estimate != null) save(candidate)
        }
    }) {
        OfferOrigin(quote, drafts.dateText, { drafts = drafts.edit(quote, it) }, { drafts = drafts.edit(it) },
            { drafts = drafts.select(it) })
        if (unit) UnitPrices(analysis, quote, pending != null) { drafts = drafts.edit(it) }
        else CostInput("Prix global proposé", "Pour le lot entier", quote.totalEur, "quote_lot") {
            drafts = drafts.edit(quote.copy(totalEur = it))
        }
        BalanceLabel("Frais à la charge du vendeur")
        if (mode.delivery == WoodDelivery.ROADSIDE) CostInput("Exploitation", "Abattage, façonnage et débardage",
            quote.operationEur, "quote_logging") { drafts = drafts.edit(quote.copy(operationEur = it)) }
        else BalanceNote("Exploitation à la charge de l’acheteur.")
        CostInput("Honoraires", "", quote.feesEur, "quote_fees") { drafts = drafts.edit(quote.copy(feesEur = it)) }
        CostInput("Autres frais", "", quote.otherCostsEur, "quote_other") { drafts = drafts.edit(quote.copy(otherCostsEur = it)) }
        SaleBreakdown(estimate, mode)
        when {
            candidate == null || candidate.date > analysis.day -> BalanceNote("Vérifiez la date. Les dates futures sont exclues.", warning = true)
            quote.reference.isBlank() -> BalanceNote("Indiquez la référence de l’offre.", warning = true)
            estimate == null -> BalanceNote("Renseignez chaque montant HT avec deux décimales au maximum. Saisissez 0 si le poste est nul.", warning = true)
            unit -> BalanceNote("Estimation avant réception contradictoire. Le règlement dépendra du tri et des quantités reçues.")
            else -> BalanceNote("Le prix forfaitaire couvre le lot convenu, indépendamment du volume estimé.")
        }
        if (unit && analysis.unpriced.signum() != 0) BalanceNote("Volume non valorisé · ${woodVolume(analysis.unpriced.toDouble())}.", warning = true)
    }
}

@Composable
private fun OfferOrigin(quote: SaleQuote, date: String, onDate: (String) -> Unit, update: (SaleQuote) -> Unit,
    select: (WoodPriceSource) -> Unit) {
    val bid = quote.origin == WoodPriceSource.QUOTATION
    var open by remember { mutableStateOf(bid) }
    val label = if (bid) "Devis" else "Simulation"
    val stamp = (if (date == quote.date.toString()) quote.date.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.FRANCE))
        else date.ifBlank { "Date à saisir" }) + " · HT"
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("offer_origin")
        .clickable(role = Role.Button) { open = !open }, verticalAlignment = Alignment.CenterVertically) {
        if (balanceCompact) {
            Column(Modifier.weight(1f)) {
                BalanceLabel(label, color = balanceColors.amber)
                BalanceNote(stamp)
            }
        } else {
            BalanceLabel(label, Modifier.weight(1f), balanceColors.amber)
            BalanceNote(stamp)
        }
        Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, "Source et date")
    }
    if (open) {
        BalanceSegment(listOf("Simulation", "Devis"), if (bid) 1 else 0, "source_type", expanded = true) {
            select(WoodPriceSource.entries[it])
        }
        OutlinedTextField(quote.reference, { if (it.length <= 100) update(quote.copy(reference = it)) },
            Modifier.fillMaxWidth().testTag("quote_source"), label = { Text("Source ou référence") }, singleLine = true)
        OutlinedTextField(date, onDate, Modifier.fillMaxWidth().testTag("quote_date"),
            label = { Text("Date (AAAA-MM-JJ)") }, singleLine = true)
    }
}

@Composable
private fun UnitPrices(a: TimberAnalysis, quote: SaleQuote, review: Boolean, update: (SaleQuote) -> Unit) {
    BalanceLabel("Prix par produit")
    if (review) BalanceNote("Tri modifié. Vérifiez à nouveau les prix, leur source et les frais avant de confirmer.", warning = true)
    a.products.forEachIndexed { index, p ->
        CostInput(a.label(p.species), "${p.product} ${p.grade} · ${woodVolume(TimberSale.decimal(p.cubicMetres)?.toDouble() ?: 0.0)}",
            quote.prices[p.key].orEmpty(), "quote_price_$index", "€/m³") {
            update(quote.copy(prices = quote.prices + (p.key to it)))
        }
    }
}

@Composable
private fun CostInput(
    name: String, hint: String, raw: String, tag: String, unit: String = "€", update: (String) -> Unit,
) {
    val stack = balanceCompact || raw.length > 8
    val label: @Composable () -> Unit = {
        Column {
            BalanceLabel(name)
            if (hint.isNotEmpty()) BalanceNote(hint)
        }
    }
    if (stack) label()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        if (!stack) Box(Modifier.weight(1f)) { label() }
        SaleNumber(raw, tag, "$name $hint en $unit", unit, if (stack) Modifier.fillMaxWidth() else Modifier.width(143.dp), update)
    }
}

@Composable
private fun SaleBreakdown(amount: SaleAmounts?, mode: WoodSaleMode) {
    val c = balanceColors
    Column(Modifier.fillMaxWidth().background(c.pale, RoundedCornerShape(14.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SumRow("Montant brut", amount?.gross?.let(::woodMoney))
        SumRow("Exploitation", if (mode.delivery == WoodDelivery.STANDING) "Acheteur" else amount?.let { woodMoney(-it.operation) })
        SumRow("Honoraires et autres frais", amount?.let { woodMoney(-it.fees - it.other) })
        HorizontalDivider(color = c.edge)
        SumRow("Net vendeur HT", amount?.net?.let(::woodMoney), true)
    }
}

@Composable
private fun SumRow(name: String, value: String?, strong: Boolean = false) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (strong) BalanceLabel(name, Modifier.weight(1f), balanceColors.green) else BalanceNote(name, Modifier.weight(1f))
        val size = if (balanceCompact || (value?.length ?: 0) > 10) Modifier.weight(1f, fill = false) else Modifier
        if (strong) BalanceLabel(value ?: "—", size.testTag("sale_total"), balanceColors.green) else BalanceLabel(value ?: "—", size)
    }
}

@Composable
internal fun SaleComparisonSheet(lot: LotMeasurements, result: SaleComparison, state: MarkedSaleState, edit: (WoodSaleMode) -> Unit) {
    val net = state.net
    val basis = if (net) "net" else "brut"
    val selected = state.detail
    val base = state.reference
    val allocate = !result.ready && selected.settlement == WoodSettlement.UNIT
    BalanceSheet("Comparer les ventes", { state.compare = false }, footer = {
        BalanceAction(if (allocate) "Choisir les qualités" else "Modifier les prix et les frais", "sale_edit",
            Icons.Default.Edit) { edit(selected) }
    }) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            BalanceNote(woodVolume(lot.volume) + " · " + stemCount(lot.stems) + " à couper", Modifier.weight(1f))
            BalanceNote(result.originLabel(), warning = true)
        }
        ModeChoice("Comparer le $basis HT avec", "reference", base) { state.reference = it }
        ComparisonGrid(result, base, net) { state.reference = it }
        ModeChoice("Décomposer une vente", "detail", selected) { state.detail = it }
        SaleBreakdown(result.amounts[selected], selected)
        val threshold = if (net) result.threshold(selected, base) else null
        val note = when {
            result.sources.size > 1 -> "Les devis et simulations sont de nature différente. Aucun classement."
            !result.complete -> "Répartissez le volume de chaque essence pour comparer le même lot."
            !result.comparable -> "Renseignez et confirmez les quatre offres pour calculer les écarts."
            threshold == null -> "Les écarts portent sur le même lot et la même répartition."
            threshold.signum() < 0 -> "Même sans frais d’exploitation, le net de cette vente reste inférieur à la référence."
            else -> "À prix et frais annexes constants, ${woodMoney(threshold)} HT d’exploitation donneraient le même net que la référence."
        }
        BalanceNote("$note À confirmer à la réception.", Modifier.testTag("sale_threshold"), !result.comparable)
    }
}

@Composable
private fun ModeChoice(label: String, tag: String, value: WoodSaleMode, pick: (WoodSaleMode) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val c = balanceColors
    Box {
        Row(Modifier.fillMaxWidth().border(1.dp, c.muted, RoundedCornerShape(13.dp)).clip(RoundedCornerShape(13.dp))
            .testTag("sale_$tag").clickable(role = Role.Button) { open = true }
            .padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                BalanceNote(label)
                BalanceLabel(value.caption())
            }
            Icon(Icons.Default.ExpandMore, null)
        }
        DropdownMenu(open, { open = false }) {
            WoodSaleMode.modes.forEachIndexed { i, mode ->
                DropdownMenuItem(text = { Text(mode.caption()) }, modifier = Modifier.testTag("${tag}_$i"),
                    trailingIcon = { if (mode == value) Icon(Icons.Default.Check, "Sélectionné") },
                    onClick = { pick(mode); open = false })
            }
        }
    }
}

@Composable
private fun ComparisonGrid(result: SaleComparison, base: WoodSaleMode, net: Boolean, pick: (WoodSaleMode) -> Unit) {
    val c = balanceColors
    val basis = if (net) "net" else "brut"
    val stack = balanceCompact || result.amounts.values.any { woodMoney(it.gross).length > 8 || woodMoney(it.net).length > 8 }
    Column(Modifier.fillMaxWidth()) {
        if (!stack) Row(Modifier.fillMaxWidth().padding(5.dp)) {
            BalanceNote("Vente", Modifier.weight(1.47f))
            listOf("Brut HT", "Net HT", "Écart $basis").forEach {
                Text(it, Modifier.weight(1f), fontSize = 13.sp, lineHeight = 17.sp, textAlign = TextAlign.End, color = c.muted)
            }
        }
        WoodSaleMode.modes.forEachIndexed { i, mode ->
            val selected = mode == base
            val diff = result.delta(mode, base, net)
            val a = result.amounts[mode]
            val label = if (a == null) "Incomplet" else if (selected) "Réf." else diff?.signedMoney() ?: "—"
            val modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).testTag("compare_mode_$i")
                .selectable(selected, role = Role.RadioButton) { pick(mode) }
                .background(if (selected) c.pale else c.paper).heightIn(min = 54.dp).padding(horizontal = 5.dp, vertical = 5.dp)
            if (stack) Column(modifier) {
                BalanceLabel(mode.caption())
                BalanceNote("Brut ${a?.gross?.let(::woodMoney) ?: "—"} · Net ${a?.net?.let(::woodMoney) ?: "—"}")
                BalanceLabel("Écart $basis · $label", color = if (diff?.signum() == -1) MaterialTheme.colorScheme.error else c.green)
            } else Row(modifier, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1.47f)) {
                    Text(mode.delivery.caption(), fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 18.sp)
                    BalanceNote(mode.settlement.caption())
                }
                Figure(a?.gross?.let(::woodMoney) ?: "—", !net)
                Figure(a?.net?.let(::woodMoney) ?: "—", net)
                Figure(label, diff != null && !selected, diff?.signum())
            }
            HorizontalDivider(color = c.edge)
        }
    }
}

@Composable
private fun RowScope.Figure(text: String, strong: Boolean, sign: Int? = null) {
    val c = balanceColors
    Text(text, Modifier.weight(1f), textAlign = TextAlign.End, fontSize = if (text.length > 7) 13.sp else 15.sp,
        lineHeight = 18.sp, fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal,
        color = when (sign) { 1 -> c.green; -1 -> MaterialTheme.colorScheme.error; else -> c.ink })
}
