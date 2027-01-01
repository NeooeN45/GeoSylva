package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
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
import com.forestry.counter.data.packs.DepartmentTimberPack
import com.forestry.counter.domain.calculation.*
import com.forestry.counter.domain.usecase.export.TimberAnalysis
import com.forestry.counter.domain.usecase.export.woodMoney

@Composable
internal fun SalePage(
    analysis: TimberAnalysis, draft: TimberDraft, pack: DepartmentTimberPack?,
    bridge: DispatchBridge?, location: String, allowed: Boolean, changeIntent: () -> Unit, print: () -> Unit,
) {
    if (!allowed) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            BalanceHeading("Vente")
            BalanceNote("Les marques ne définissent pas un lot à couper. Aucune valeur de vente n’est déduite.",
                Modifier.testTag("sale_blocked"), warning = true)
            BalanceRow("Vérifier la consigne", Icons.Default.Edit, "sale_intent", onClick = changeIntent)
        }
        return
    }
    var products by remember { mutableStateOf(false) }
    var offer by remember { mutableStateOf<WoodSaleMode?>(null) }
    var details by remember { mutableStateOf(false) }
    var packageInfo by remember { mutableStateOf(false) }
    var delivery by remember { mutableStateOf(WoodDelivery.STANDING) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BalanceHeading("Qualité des bois", Modifier.weight(1f))
            TextButton({ products = true }, Modifier.heightIn(min = 48.dp).testTag("wood_quality")) {
                Icon(Icons.Default.Edit, null, Modifier.size(18.dp))
                Text(" Modifier", fontWeight = FontWeight.Bold)
            }
        }
        analysis.volume.byEssence.keys.sorted().forEach { code ->
            val allocation = analysis.products.filter { it.species == code }
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { products = true },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ForestIllustration(code, Modifier.size(38.dp).clip(CircleShape)) {
                    Icon(Icons.Default.Park, null, tint = balanceColors.green)
                }
                BalanceLabel(analysis.label(code), Modifier.weight(1f))
                BalanceNote(allocation.joinToString(" · ") { it.product + " " + it.grade }
                    .ifBlank { "Non renseignée" }, Modifier.weight(.94f))
            }
        }
        HorizontalDivider(color = balanceColors.edge)
        BalanceHeading("Comparer deux offres")
        BalanceSegment(listOf("Sur pied", "Bord de route"), delivery.ordinal, "sale_delivery", expanded = true) {
            delivery = WoodDelivery.entries[it]
        }
        OfferRows(analysis, delivery, { products = true }) { offer = it }
        BalanceNote("Simulation HT sur les données saisies. Les quantités commerciales doivent être précisées pour chaque produit. Vérifiez le périmètre et les frais des deux offres.")
        BalanceRow("Détail des offres et tri", Icons.Default.Assessment, "sale_details",
            "Produits, frais, quantités et devis") { details = true }
        if (pack != null) {
            BalanceRow("Données du département", Icons.Default.Map, "sale_pack") { packageInfo = !packageInfo }
            if (packageInfo) LocalWoodMarket(pack)
        }
    }
    if (details) SaleQualityPage(analysis, draft, location, bridge, { details = false },
        { products = true }, { offer = it }) {
        BalanceAction("Préparer les PDF", "sale_print", Icons.Default.Description, onClick = print)
        LocalWoodMarket(pack)
    }
    if (products) ProductDialog(analysis, { products = false }) { allocations ->
        draft.allocate(allocations, analysis.volume.byEssence)
        products = false
    }
    offer?.let { mode -> QuoteDialog(analysis, mode, { offer = null }) { value ->
        draft.accept(value)
        offer = null
    } }
}

@Composable
private fun OfferRows(
    analysis: TimberAnalysis, delivery: WoodDelivery,
    allocate: () -> Unit, edit: (WoodSaleMode) -> Unit,
) {
    val block = WoodSaleMode(delivery, WoodSettlement.BLOCK)
    val unit = WoodSaleMode(delivery, WoodSettlement.UNIT)
    val ready = analysis.confirmed && TimberSale.allocationValid(analysis.volume.byEssence, analysis.products)
    for (mode in listOf(block, unit)) {
        val missing = mode == unit && !ready
        val label = if (mode == block) "En bloc" else "À l’unité de produit"
        val amounts = analysis.amounts[mode]
        val detail = when {
            missing -> "Définir les produits et les quantités"
            amounts == null -> "Hypothèses à renseigner"
            else -> "Après frais saisis · " + woodMoney(amounts.net)
        }
        BalanceRow(label, Icons.Default.EuroSymbol, "offer_${mode.settlement}", detail) {
            if (missing) allocate() else edit(mode)
        }
    }
    val a = analysis.amounts[block]
    val b = analysis.amounts[unit]
    if (a != null && b != null) {
        if (analysis.quotes[unit]?.origin != analysis.quotes[block]?.origin || analysis.unpriced.signum() != 0) {
            BalanceNote("Écart non calculé. Vérifiez les sources et les volumes non affectés.", warning = true)
        } else BalanceLabel("Écart net à l’unité par rapport au bloc · " + woodMoney(b.net - a.net),
            Modifier.testTag("sale_difference"))
    }
}
