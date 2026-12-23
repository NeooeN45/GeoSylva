package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.forestry.counter.R
import com.forestry.counter.domain.calculation.*
import com.forestry.counter.domain.usecase.export.TimberAnalysis
import com.forestry.counter.domain.usecase.export.woodMoney
import com.forestry.counter.domain.usecase.export.woodVolume
import com.forestry.counter.presentation.screens.field.*

@Composable
internal fun SaleQualityPage(
    analysis: TimberAnalysis, draft: TimberDraft, location: String, bridge: DispatchBridge?,
    back: () -> Unit, allocate: () -> Unit, edit: (WoodSaleMode) -> Unit,
    documents: @Composable () -> Unit,
) {
    var preparing by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf<WoodSaleMode?>(null) }
    var success by remember(analysis.products) { mutableStateOf<String?>(null) }
    val complete = analysis.confirmed && TimberSale.allocationValid(analysis.volume.byEssence, analysis.products)
    val lot = draft.lot.ifBlank { stringResource(R.string.dispatch_lot) + " 01" }
    val palette = MaterialTheme.colorScheme
    val origins = analysis.quotes.values.map { it.origin }.distinct()
    val badge = when {
        origins.size > 1 -> R.string.dispatch_mixed
        origins.singleOrNull() == WoodPriceSource.QUOTATION -> R.string.dispatch_quotes
        else -> R.string.dispatch_simulation
    }
    TimberOverlay(back) {
        TimberPage(false, location, "$lot · " + woodVolume(analysis.volume.totalM3), back) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.dispatch_quality), Modifier.weight(1f), color = timberInk(),
                    fontWeight = FontWeight.Bold, fontSize = 19.sp, lineHeight = 23.sp)
                TextButton(allocate, Modifier.testTag("wood_quality")) {
                    Icon(Icons.Default.Edit, null, Modifier.size(19.dp), tint = timberInk())
                    Text(" " + stringResource(R.string.wood_change), color = timberInk(),
                        textDecoration = TextDecoration.Underline, fontSize = 15.sp)
                }
            }
            SpeciesCard(analysis)
            if (!complete) Text(stringResource(R.string.dispatch_plan_hint),
                Modifier.padding(vertical = 5.dp), style = MaterialTheme.typography.bodySmall)
            if (complete && analysis.unpriced.signum() > 0) {
                WoodLine(stringResource(R.string.wood_loss), analysis.unpriced.cubicLabel())
                Text(stringResource(R.string.wood_partial), color = palette.error, style = MaterialTheme.typography.bodySmall)
            }
            if (analysis.source.snapshot != null)
                Text(stringResource(R.string.wood_notice), style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(12.dp))
            TimberHeading(stringResource(R.string.dispatch_net), stringResource(badge), warm = true)
            val best = analysis.amounts.values.takeIf {
                it.size > 1 && analysis.unpriced.signum() == 0 && origins.size == 1
            }?.maxOfOrNull { it.net }
            TimberCard {
                WoodSaleMode.modes.forEachIndexed { index, mode ->
                    if (index > 0) HorizontalDivider()
                    val visible = expanded == mode
                    val amounts = analysis.amounts[mode]
                    val selected = best != null && amounts?.net == best
                    val shade = if (!selected) Color.Transparent else if (timberLight()) Color(0xFFD8F5E3)
                        else palette.primaryContainer.copy(.5f)
                    Row(Modifier.fillMaxWidth().background(shade).heightIn(min = 48.dp)
                        .testTag("wood_mode_${mode.delivery}_${mode.settlement}")
                        .clickable { expanded = if (visible) null else mode }
                        .padding(start = 12.dp, end = 5.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        val source = if (origins.size > 1 && amounts != null) "\n" + stringResource(
                            if (analysis.quotes[mode]?.origin == WoodPriceSource.QUOTATION) R.string.dispatch_quotes
                            else R.string.dispatch_simulation) else ""
                        Text(mode.title() + source, Modifier.weight(1f).padding(end = 4.dp), fontSize = 15.sp, lineHeight = 19.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                        Text(amounts?.let { woodMoney(it.net) } ?: stringResource(R.string.wood_incomplete),
                            Modifier.widthIn(max = 125.dp),
                            fontWeight = if (amounts == null) FontWeight.Medium else FontWeight.Bold,
                            fontSize = if (amounts == null) 14.sp else 17.sp, lineHeight = 21.sp,
                            color = if (amounts == null) palette.onSurfaceVariant else timberInk())
                        Icon(if (visible) Icons.Default.ExpandLess else Icons.Default.ChevronRight,
                            null, Modifier.size(23.dp), tint = timberInk())
                    }
                    if (visible) Column(Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (amounts != null) {
                            WoodLine(stringResource(R.string.wood_gross), woodMoney(amounts.gross))
                            if (mode.delivery == WoodDelivery.ROADSIDE)
                                WoodLine(stringResource(R.string.wood_oper), woodMoney(-amounts.operation))
                            WoodLine(stringResource(R.string.wood_fees), woodMoney(-amounts.fees))
                            WoodLine(stringResource(R.string.wood_more), woodMoney(-amounts.other))
                            HorizontalDivider()
                            WoodLine(stringResource(R.string.wood_net), woodMoney(amounts.net), true)
                            val q = analysis.quotes.getValue(mode)
                            Text("${q.reference} · ${q.date}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (mode.settlement == WoodSettlement.UNIT && !complete) {
                            Text(stringResource(R.string.wood_unitneed), style = MaterialTheme.typography.bodySmall)
                            TextButton(allocate) { Text(stringResource(R.string.wood_quality)) }
                        } else TextButton({ edit(mode) }, Modifier.testTag("wood_cost")) {
                            Icon(Icons.Default.Edit, null, Modifier.size(17.dp))
                            Text(" " + stringResource(R.string.wood_cost))
                        }
                    }
                }
            }
            TextButton(onClick = {
                val choice = expanded ?: analysis.amounts.maxByOrNull { it.value.net }?.key ?: WoodSaleMode.modes.first()
                expanded = choice
                if (choice.settlement == WoodSettlement.UNIT && !complete) allocate() else edit(choice)
            }, modifier = Modifier.fillMaxWidth().testTag("dispatch_costs")) {
                Text(stringResource(R.string.dispatch_costs), color = timberInk(), fontSize = 15.sp,
                    textDecoration = TextDecoration.Underline)
            }
            if (bridge != null) {
                Spacer(Modifier.height(12.dp))
                TimberAction(stringResource(R.string.dispatch_prepare), "dispatch_prepare", complete) { preparing = true }
                Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center) {
                    Icon(Icons.Default.Lock, null, Modifier.size(16.dp), tint = palette.onSurfaceVariant)
                    Text("  " + stringResource(R.string.dispatch_private), fontSize = 14.sp, color = palette.onSurfaceVariant)
                }
                success?.let { Text(stringResource(R.string.dispatch_success, it), color = timberInk()) }
            }
            Spacer(Modifier.height(22.dp))
            documents()
            Spacer(Modifier.height(9.dp))
            Text(stringResource(R.string.wood_hint), style = MaterialTheme.typography.bodySmall, color = palette.onSurfaceVariant)
        }
        if (preparing && bridge != null && complete)
            PrepareDispatch(bridge, analysis, location, lot, { preparing = false }) { site, name ->
                draft.lot = name
                success = site
                preparing = false
            }
    }
}

@Composable
private fun SpeciesCard(analysis: TimberAnalysis) {
    val assets = LocalContext.current.assets
    val photos by produceState<Map<String, EssencePhoto>>(emptyMap(), assets) { value = chargerPhotosEssences(assets) }
    val products = analysis.products.groupBy { it.species }
    TimberCard {
        analysis.volume.byEssence.toSortedMap().entries.forEachIndexed { i, (code, volume) ->
            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 10.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 13.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                val thumbnail = Modifier.size(66.dp).clip(RoundedCornerShape(10.dp))
                ForestIllustration(code, thumbnail) {
                    AsyncImage(photos[code]?.uri, null, thumbnail, contentScale = ContentScale.Crop)
                }
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(analysis.label(code), Modifier.weight(1f).padding(end = 4.dp),
                            fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
                        Text(woodVolume(volume), color = timberInk(), fontSize = 17.sp,
                            lineHeight = 21.sp, fontWeight = FontWeight.Bold)
                    }
                    val lines = products[code].orEmpty()
                    if (lines.isEmpty()) Text(stringResource(R.string.wood_incomplete),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                    lines.forEach { p ->
                        val quantity = TimberSale.decimal(p.cubicMetres)?.cubicLabel() ?: "—"
                        Text("${p.product} ${p.grade} · $quantity", color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 14.sp, lineHeight = 18.sp)
                    }
                }
            }
        }
    }
}
