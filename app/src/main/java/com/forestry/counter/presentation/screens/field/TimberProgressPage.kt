package com.forestry.counter.presentation.screens.field

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.R
import com.forestry.counter.domain.field.*
import com.forestry.counter.domain.model.WoodDepotKind
import com.forestry.counter.domain.repository.FieldError
import com.quintessences.geosylva.cartography.ui.dialog.GeoContextDialog
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogConfirmButton
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogDismissButton
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogKind
import java.math.BigDecimal
import java.math.RoundingMode

@Composable
internal fun dispatchPlace(kind: WoodDepotKind) = stringResource(when (kind) {
    WoodDepotKind.ROADSIDE -> R.string.wood_depots_kind_roadside
    WoodDepotKind.YARD -> R.string.wood_depots_kind_yard
    WoodDepotKind.OTHER -> R.string.wood_depots_kind_other
})

@Composable
internal fun TimberProgressPage(
    sheet: DispatchSheet, archived: Boolean, busy: Boolean, error: FieldError?,
    back: () -> Unit, classify: (Long, List<LineAssignment>) -> Unit, journal: () -> Unit, receive: (() -> Unit)?,
) {
    val plan = sheet.plan
    val totals = sheet.balance
    var sorting by remember(sheet.revision) { mutableStateOf(false) }
    var rules by remember(sheet.revision) { mutableStateOf(false) }
    val palette = MaterialTheme.colorScheme
    val accent = timberInk()
    val unclassified = totals.pending + totals.incompatible > 0
    val status = when {
        archived -> R.string.dispatch_archived
        totals.pending > 0 -> R.string.dispatch_pending
        else -> R.string.dispatch_ongoing
    }
    TimberPage(true, plan.origin?.location.orEmpty(),
        plan.lot + " · " + (plan.destination?.let { dispatchPlace(it) } ?: plan.convention), { if (!busy) back() }) {
        error?.let { FieldErrorCard(it) }
        TimberHeading(stringResource(R.string.dispatch_track_caption), stringResource(status))
        TimberCard {
            Row(Modifier.fillMaxWidth().padding(13.dp).height(IntrinsicSize.Min)) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.dispatch_planned), fontSize = 15.sp)
                    Text(totals.planned.cubicLabel(), color = accent, fontSize = 23.sp,
                        fontWeight = FontWeight.Bold, lineHeight = 28.sp)
                }
                VerticalDivider()
                Column(Modifier.weight(1f).padding(start = 13.dp)) {
                    Text(stringResource(if (unclassified) R.string.dispatch_actual else R.string.dispatch_received), fontSize = 15.sp)
                    Text(totals.received.cubicLabel(), color = accent, fontSize = 23.sp,
                        fontWeight = FontWeight.Bold, lineHeight = 28.sp)
                }
            }
            val ratio = totals.received.divide(totals.planned, 8, RoundingMode.HALF_UP)
            val percent = (ratio * BigDecimal(100)).setScale(0, RoundingMode.HALF_UP)
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f).height(11.dp).clip(RoundedCornerShape(8.dp))
                    .background(palette.outlineVariant.copy(.55f))) {
                    Box(Modifier.fillMaxWidth(ratio.coerceAtMost(BigDecimal.ONE).toFloat()).fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp)).background(accent))
                }
                Text("${percent.toPlainString()} %", fontSize = 14.sp, color = accent, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(9.dp))
        TimberCard {
            Row(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Straighten, null, tint = accent)
                Text(stringResource(R.string.dispatch_delta), Modifier.weight(1f).padding(horizontal = 9.dp),
                    fontSize = 15.sp, lineHeight = 18.sp)
                val difference = totals.difference
                val sign = when (difference.signum()) { -1 -> "−"; 1 -> "+"; else -> "" }
                Text(if (unclassified) "—" else sign + difference.abs().cubicLabel(),
                    Modifier.widthIn(max = 158.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    color = if (timberLight() && difference.signum() != 0) Color(0xFF954000) else accent)
            }
        }
        if (unclassified) OutlinedButton({ sorting = true }, Modifier.fillMaxWidth().testTag("dispatch_pending")) {
            Column {
                if (totals.pending > 0) Text(stringResource(R.string.dispatch_unlinked, totals.pending))
                if (totals.incompatible > 0) Text(stringResource(R.string.dispatch_excluded, totals.incompatible))
            }
            Icon(Icons.Default.ChevronRight, null)
        }
        Spacer(Modifier.height(5.dp))
        TimberHeading(stringResource(R.string.dispatch_products))
        TimberCard {
            val common = plan.products.map { it.product }.distinct().singleOrNull()
            Row(Modifier.fillMaxWidth().background(if (timberLight()) Color(0xFFEDF4F1) else palette.surfaceVariant)
                .padding(horizontal = 12.dp, vertical = 8.dp)) {
                ProgressCells(common ?: stringResource(R.string.dispatch_assortment),
                    stringResource(R.string.dispatch_planned), stringResource(R.string.dispatch_received_short), true)
            }
            plan.products.forEach { product ->
                HorizontalDivider()
                val productName = listOfNotNull(product.species, product.product.takeIf { common == null }, product.grade)
                    .joinToString(" ")
                Row(Modifier.fillMaxWidth().clickable { sorting = true }.heightIn(min = 48.dp)
                    .padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    ProgressCells(productName, product.quantity.cubicNumber(), totals.byProduct.getValue(product).cubicNumber())
                }
            }
        }
        Spacer(Modifier.height(15.dp))
        TimberCard {
            ProgressLink(R.string.dispatch_instructions, Icons.Default.FilterList, "dispatch_rules", !busy) { rules = true }
            HorizontalDivider()
            ProgressLink(R.string.dispatch_journal, Icons.AutoMirrored.Filled.MenuBook, "dispatch_journal", !busy, journal)
        }
        Spacer(Modifier.height(16.dp))
        if (receive != null) TimberAction(stringResource(if (archived) R.string.dispatch_inspect else R.string.dispatch_input),
            "dispatch_receipts", !busy, receive)
        TextButton({ sorting = true }, Modifier.fillMaxWidth().testTag("dispatch_classify"), enabled = !busy) {
            Text(stringResource(if (archived) R.string.dispatch_inspect else R.string.dispatch_link))
        }
    }
    if (rules) GeoContextDialog(
        kind = GeoDialogKind.INFO,
        bodyOwnsScroll = true,
        onDismissRequest = { rules = false },
        title = { Text(stringResource(R.string.dispatch_instructions)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(plan.lot, fontWeight = FontWeight.Bold)
                Text(listOf(plan.convention, plan.version).filter(String::isNotBlank).joinToString(" · "))
                plan.origin?.let { source ->
                    Text(stringResource(R.string.dispatch_scope, dispatchPlot(source.plot)))
                    Text(source.tariffs.joinToString(" · "))
                }
                plan.products.forEach { p ->
                    HorizontalDivider()
                    Text("${p.species} · ${p.product} ${p.grade} · ${p.quantity.cubicLabel()}")
                }
                Text(stringResource(R.string.dispatch_track_help), style = MaterialTheme.typography.bodySmall)
            }
        }, confirmButton = { GeoDialogConfirmButton({ rules = false }) { Text(stringResource(R.string.close)) } })
    if (sorting) ClassifyReceipts(sheet, archived, busy, error, { sorting = false }, classify)
}

@Composable
private fun RowScope.ProgressCells(first: String, second: String, third: String, heading: Boolean = false) {
    Text(first, Modifier.weight(1.55f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 18.sp)
    for (quantity in listOf(second, third)) Text(quantity, Modifier.weight(1f), fontSize = 15.sp,
        fontWeight = if (heading) FontWeight.Bold else FontWeight.Medium, textAlign = TextAlign.End, lineHeight = 18.sp)
}

@Composable
private fun ProgressLink(label: Int, icon: ImageVector, tag: String, enabled: Boolean, action: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(enabled = enabled, onClick = action)
        .testTag(tag).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = timberInk())
        Text(stringResource(label), Modifier.weight(1f).padding(horizontal = 10.dp),
            fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Icon(Icons.Default.ChevronRight, null, tint = timberInk())
    }
}

@Composable
private fun ClassifyReceipts(
    sheet: DispatchSheet, archived: Boolean, busy: Boolean, error: FieldError?, dismiss: () -> Unit,
    save: (Long, List<LineAssignment>) -> Unit,
) {
    val plan = sheet.plan
    val valid = remember(sheet) {
        sheet.validated.flatMap { receipt -> receipt.form.lines.map { receipt to it } }
    }
    val original = remember(sheet) {
        val sources = valid.map { (r, l) -> Triple(r.id, r.revision, l.id) }.toSet()
        plan.copy(assignments = plan.assignments.filter { it.source in sources })
    }
    var edited by remember(original) { mutableStateOf(original) }
    val bySource = remember(edited) { edited.assignments.associateBy { it.source } }
    GeoContextDialog(
        kind = GeoDialogKind.EDIT,
        bodyOwnsScroll = true,
        onDismissRequest = { if (!busy) dismiss() }, title = {
        Text(stringResource(if (archived) R.string.dispatch_inspect else R.string.dispatch_link))
    }, text = {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 500.dp).testTag("dispatch_lines"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            error?.let { item { FieldErrorCard(it) } }
            item { Text(stringResource(if (valid.isEmpty()) R.string.dispatch_empty else R.string.dispatch_assignment_hint)) }
            items(valid.size) { i ->
                val (receipt, line) = valid[i]
                val key = Triple(receipt.id, receipt.revision, line.id)
                val source = receipt.sources.singleOrNull { it.lineId == line.id }
                val selected = bySource[key]
                var open by remember(key) { mutableStateOf(false) }
                Column {
                    HorizontalDivider()
                    Text(receipt.form.title, fontWeight = FontWeight.Bold)
                    Text(source?.objectName ?: stringResource(R.string.dispatch_line, i + 1))
                    Text("${line.quantity} ${unitLabel(line.unit)} · ${line.ledgerConvention()}")
                    if (!plan.compatible(line)) Text(stringResource(R.string.dispatch_excluded_detail),
                        color = MaterialTheme.colorScheme.error)
                    else Box {
                        OutlinedButton({ open = true }, Modifier.fillMaxWidth().testTag("dispatch_line_$i"),
                            enabled = !archived && !busy) {
                            Text(selected?.let { "${it.species} · ${it.product} ${it.grade}" }
                                ?: stringResource(R.string.dispatch_none))
                        }
                        DropdownMenu(open, { open = false }) {
                            (plan.products + listOf<SortProduct?>(null)).forEachIndexed { index, product ->
                                DropdownMenuItem(modifier = Modifier.testTag("dispatch_product_$index"),
                                    text = { Text(product?.let { "${it.species} · ${it.product} ${it.grade}" }
                                        ?: stringResource(R.string.dispatch_none)) },
                                    onClick = {
                                        edited = edited.assign(receipt, line, product)
                                        open = false
                                    })
                            }
                        }
                    }
                }
            }
        }
    }, confirmButton = {
        if (!archived && valid.isNotEmpty()) GeoDialogConfirmButton({ save(sheet.revision, edited.assignments) },
            enabled = !busy && edited != original, modifier = Modifier.testTag("dispatch_classified")) {
            Text(stringResource(R.string.field_save))
        }
    }, dismissButton = { GeoDialogDismissButton(dismiss, enabled = !busy) { Text(stringResource(R.string.close)) } })
}
