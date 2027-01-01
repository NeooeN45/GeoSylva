package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.data.packs.DepartmentBulletin
import com.forestry.counter.data.packs.HistoricalWoodRange
import com.forestry.counter.data.packs.MunicipalSale
import com.forestry.counter.data.packs.MunicipalStatus
import com.forestry.counter.domain.calculation.ProductAllocation
import com.forestry.counter.domain.calculation.SpeciesBalance
import com.forestry.counter.domain.calculation.WoodDelivery
import com.forestry.counter.domain.calculation.WoodUnit
import com.forestry.counter.domain.usecase.export.woodVolume
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Lecture seule. Aucun accès aux offres, au calcul de cubage ni aux paramètres de tarification. */
@Composable
internal fun LocalSaleMarket(
    bulletin: DepartmentBulletin, species: List<SpeciesBalance>, products: List<ProductAllocation>,
) {
    var page by remember(bulletin) { mutableIntStateOf(0) }
    var selected by remember(species, bulletin) { mutableStateOf(species.firstOrNull()?.code) }
    val sections = listOf("Sur pied", "Bord de route", "Ventes locales")
    BalanceSegment(sections, page, "market_delivery", expanded = true) { page = it }
    if (page == 2) {
        BalanceLabel("Décisions et recettes communales")
        BalanceNote("Montants globaux. Les pièces ne précisent ni le régime de TVA, ni la livraison, ni le règlement en bloc ou à l’unité.")
        bulletin.sales.forEach { sale -> MunicipalRecord(sale) }
        return
    }
    val delivery = if (page == 0) WoodDelivery.STANDING else WoodDelivery.ROADSIDE
    if (species.isNotEmpty()) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            for (row in species) SpeciesButton(row.name, row.code, selected == row.code) { selected = row.code }
            SpeciesButton("Toutes", "all", selected == null) { selected = null }
        }
        species.firstOrNull { it.code == selected }?.let { row ->
            val grades = products.filter { it.species == row.code }.joinToString(" · ") { it.product + " " + it.grade }
            Column(Modifier.fillMaxWidth().background(balanceColors.faint, RoundedCornerShape(13.dp)).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)) {
                BalanceLabel(woodVolume(row.part.volume) + " · " + row.diameters())
                BalanceNote(grades.ifEmpty { "Qualités à répartir" }, Modifier.testTag("market_grades"))
            }
        }
    }
    val rows = bulletin.benchmarks(selected, delivery)
    if (rows.isEmpty()) {
        BalanceLabel("Aucun repère pour cette sélection", Modifier.testTag("market_missing"))
        BalanceNote("Les extraits retenus ne couvrent pas ce cas. Consultez la publication ou demandez une offre pour le produit réel.")
    } else {
        BalanceLabel(bulletin.edition + " · " + (rows.map { it.species }.distinct().singleOrNull() ?: "Tous groupes"),
            Modifier.testTag("market_edition"), balanceColors.green)
        BalanceNote("Sélection historique. Aucune équivalence avec les classes A à D. Vente en bloc ou à l’unité non précisée.", warning = true)
        val showGroup = selected == null
        rows.forEach { range -> PriceRecord(range, showGroup) }
    }
    BalanceNote("Ces indications ne servent pas à chiffrer une transaction. Seuls vos prix et frais alimentent la comparaison.")
    Publication(bulletin.publisher + " · " + bulletin.edition, bulletin.source)
}

@Composable
private fun SpeciesButton(label: String, code: String, active: Boolean, pick: () -> Unit) {
    val c = balanceColors
    Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp))
        .testTag("market_" + code).selectable(active, role = Role.RadioButton, onClick = pick)
        .background(if (active) c.pale else c.faint).padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center) {
        Text(label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
            color = if (active) c.green else c.muted)
    }
}

@Composable
private fun PriceRecord(range: HistoricalWoodRange, showGroup: Boolean) {
    val unit = when (range.unit) {
        WoodUnit.M3 -> "m³"
        WoodUnit.STERE -> "stère"
        WoodUnit.TONNE -> "t"
    }
    val title = if (showGroup) range.species + " · " + range.product else range.product
    val price = range.low.toString() + "–" + range.high + " €/" + unit
    val tag = Modifier.testTag("market_range_" + range.id)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        HorizontalDivider(color = balanceColors.edge)
        if (balanceCompact) {
            BalanceLabel(title)
            BalanceLabel(price, tag, balanceColors.green)
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BalanceLabel(title, Modifier.weight(1f))
                BalanceLabel(price, tag, balanceColors.green)
            }
        }
        BalanceNote(range.condition)
    }
}

@Composable
private fun MunicipalRecord(sale: MunicipalSale) {
    val date = LocalDate.parse(sale.date).format(DateTimeFormatter.ofPattern("d MMMM uuuu", Locale.FRANCE))
    val nature = when (sale.status) {
        MunicipalStatus.ACCEPTED -> "Offre acceptée"
        MunicipalStatus.RECEIVED -> "Recette déclarée"
    }
    val amount = String.format(Locale.FRANCE, "%,d €", sale.totalEur).replace('\u202f', ' ').replace('\u00a0', ' ')
    Column(Modifier.fillMaxWidth().background(balanceColors.faint, RoundedCornerShape(15.dp)).padding(13.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BalanceNote(sale.place + " · " + date)
        BalanceLabel(nature + " · " + amount, Modifier.testTag("market_sale_" + sale.date), balanceColors.green)
        BalanceNote(sale.detail)
        Publication("Pièce communale", sale.source)
    }
}

@Composable
private fun Publication(label: String, url: String) {
    val handler = LocalUriHandler.current
    var unavailable by remember(url) { mutableStateOf(false) }
    TextButton(onClick = {
        unavailable = try {
            handler.openUri(url)
            false
        } catch (_: IllegalArgumentException) {
            true
        } catch (_: android.content.ActivityNotFoundException) {
            true
        }
    }) {
        Icon(Icons.Default.OpenInNew, null, Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(label)
    }
    if (unavailable) BalanceNote("Lien à consulter en ligne\n" + url)
}
