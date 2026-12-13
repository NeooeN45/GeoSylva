package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.forestry.counter.R
import com.forestry.counter.data.packs.DepartmentTimberPack
import com.forestry.counter.data.preferences.FamilyCubageRequest
import com.forestry.counter.data.preferences.FamilyCubageStore
import com.forestry.counter.data.preferences.SurveyTariffStore
import com.forestry.counter.data.sync.hierarchy.BusinessReadAccess
import com.forestry.counter.domain.calculation.*
import com.forestry.counter.domain.model.Foret
import com.forestry.counter.domain.repository.ForetRepository
import java.math.BigDecimal
import com.forestry.counter.domain.usecase.export.TimberAnalysis
import com.forestry.counter.domain.usecase.export.woodMoney
import com.forestry.counter.domain.usecase.export.woodVolume
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal fun SynthesisUiState.familySource(): FamilyCubageSource? {
    val current = session ?: return null
    if (error || loading || report == null || (closed && !sealedCalculation)) return null
    val currentPlot = plots.singleOrNull { it.id == current.placetteId } ?: return null
    return FamilyCubageSource(parcel ?: return null, currentPlot, current, observations, essences, snapshot)
}

internal enum class WoodTab(val label: Int) {
    SURVEY(R.string.synthesis_observations), VOLUME(R.string.wood_tab),
    SALE(R.string.sale_tab), ECOLOGY(R.string.analysis_section_ecology)
}

@Composable
internal fun TimberWorkspace(
    state: SynthesisUiState, source: FamilyCubageSource, access: BusinessReadAccess,
    forestRepository: ForetRepository?, purpose: String, vm: MartelageViewModel,
    busy: Boolean, scroll: ScrollState, onArchive: () -> Unit, allowExport: (Boolean) -> Unit,
    onPrint: (TimberAnalysis, Boolean) -> Unit, onBack: () -> Unit, original: @Composable (WoodTab) -> Unit,
) {
    val context = LocalContext.current
    val snapshot = state.accessSnapshot ?: return
    val store = remember(access) { FamilyCubageStore(context, access) }
    val otherStore = remember(access) { SurveyTariffStore(context, access) }
    val surveyActions = rememberSurveyActions(otherStore, snapshot, source, purpose, busy) {
        val live = vm.uiState.value
        live.accessSnapshot == snapshot && live.selection == state.selection && live.familySource() == source &&
            vm.isReadable(live) && !vm.busy.value
    }
    val scope = rememberCoroutineScope()
    var request by remember { mutableStateOf<FamilyCubageRequest?>(null) }
    var result by remember { mutableStateOf<FamilyCubageResult?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    var tab by remember { mutableStateOf(WoodTab.VOLUME) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var bypass by remember { mutableStateOf(false) }
    var forest by remember { mutableStateOf<Foret?>(null) }
    var pack by remember { mutableStateOf<DepartmentTimberPack?>(null) }
    val currentState by rememberUpdatedState(state)
    LaunchedEffect(revision) {
        vm.clearClassTariff()
        loading = true
        failed = false
        request = try { store.open(snapshot, source) }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { null }
        loading = false
        failed = request == null
    }
    LaunchedEffect(source.parcel.id, snapshot) {
        try {
            val id = source.parcel.foretId ?: source.parcel.forestId
            if (id != null && forestRepository != null && access.canReadForest(id, snapshot)) {
                val record = forestRepository.getById(id)
                if (record?.deletedAt == null && access.revalidateSources(snapshot, setOf(id), setOf(source.parcel.id))) {
                    forest = record
                }
            }
            pack = DepartmentTimberPack.load(context.assets, source.parcel.codeInseeCommune, forest?.departement)
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { pack = null }
    }
    LaunchedEffect(tab, result, revision, bypass) { scroll.scrollTo(0) }
    val parcel = source.parcel.name.let { if (it.all(Char::isDigit)) stringResource(R.string.diag_scope_parcel_number, it) else it }
    val sector = listOfNotNull(forest?.nom, parcel, source.plot.name).filter { it.isNotBlank() }.joinToString(" · ")
    val subtitle = pluralStringResource(R.plurals.wood_status, source.trees.size, purpose, source.trees.size)
    val location = listOfNotNull(forest?.nom, parcel).filter { it.isNotBlank() }.joinToString(" · ")
    if (bypass || result != null || failed || request?.opening?.issue != null) WoodBanner(sector, subtitle)
    fun skip() {
        vm.clearClassTariff()
        tab = WoodTab.SURVEY
        bypass = true
    }
    fun restart() {
        allowExport(false)
        request = null
        result = null
        bypass = false
        failed = false
        vm.clearClassTariff()
        revision++
    }
    val output = result
    LaunchedEffect(output, bypass, state.report, state.parameters) {
        val matched = when {
            state.closed -> true
            bypass -> state.parameters.classTariff == null && state.parameters.familyPlan == null
            output == null -> false
            output.confirmations.size == 1 -> state.parameters.classTariff == output.confirmations.values.single()
            else -> state.parameters.familyPlan == FamilyTariffPlan(output.confirmations, output.families, output.sourceFingerprint)
        }
        allowExport(matched && (bypass || (output != null && (state.closed || state.report?.volumeM3 == output.totalM3))))
    }
    val ticket = request
    if (output == null && !bypass) {
        when {
            loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
            failed || ticket == null -> {
                Text(stringResource(R.string.synthesis_error), color = MaterialTheme.colorScheme.error)
                TextButton(onClick = ::restart) { Text(stringResource(R.string.synthesis_refresh)) }
            }
            else -> CompositionLocalProvider(LocalSurveyActions provides surveyActions) {
                FamilyCubagePanel(ticket.opening, { choices ->
                    if (!loading && !busy) {
                        loading = true
                        scope.launch {
                            try {
                                val captured = currentState
                                val active = captured.familySource()
                                val accepted = active?.let { store.confirm(ticket, it, choices) }
                                if (accepted != null && vm.applyFamilyResult(captured, accepted)) {
                                    tab = WoodTab.VOLUME
                                    result = accepted
                                } else failed = true
                            } catch (e: CancellationException) { throw e }
                            catch (_: Exception) { failed = true }
                            finally { loading = false }
                        }
                    }
                }, enabled = !busy, sector = location, subtitle = subtitle, details = sector,
                    onBack = onBack, onSkip = ::skip)
            }
        }
        if (failed || ticket?.opening?.issue != null) TextButton(onClick = ::skip,
            enabled = !loading && !busy, modifier = Modifier.fillMaxWidth().testTag("wood_skip")) {
            Text(stringResource(R.string.wood_only))
        }
    } else if (output == null) {
        Row(Modifier.fillMaxWidth()) {
            listOf(WoodTab.SURVEY, WoodTab.ECOLOGY).forEach { page ->
                TextButton(onClick = { tab = page }, modifier = Modifier.weight(1f).testTag("wood_tab_${page.name}")) {
                    Text(stringResource(page.label), fontWeight = if (tab == page) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
        TextButton(onClick = ::restart) { Text(stringResource(R.string.wood_reopen)) }
        original(tab)
    } else {
        val session = remember(output) { vm.draftFor(state, output) }
        val analysis = TimberAnalysis(sector, purpose, source, output, session.products, session.quotes,
            session.confirmed, LocalDate.now())
        WoodTabs(tab) { tab = it }
        when (tab) {
            WoodTab.VOLUME, WoodTab.SALE -> TimberPanels(analysis, session, tab, pack, ::restart,
                { tab = it }, { detail -> onPrint(analysis, detail) }, onArchive)
            else -> original(tab)
        }
        if (tab == WoodTab.VOLUME) CompositionLocalProvider(LocalSurveyActions provides surveyActions) {
            ticket?.opening?.survey?.let { AdditionalCubageEntry(it, sector, !busy) }
        }
    }
}

@Composable
internal fun WoodBanner(sector: String, subtitle: String) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).heightIn(min = 77.dp),
        contentAlignment = Alignment.CenterStart) {
        Image(painterResource(R.drawable.diagnostics_foret_perigord), null, Modifier.matchParentSize(),
            contentScale = ContentScale.Crop)
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(Color(0xDB0A201B), Color(0x70203624)))))
        Column(Modifier.padding(horizontal = 13.dp, vertical = 10.dp)) {
            Text(sector, fontSize = 17.sp, lineHeight = 21.sp, color = Color.White, fontWeight = FontWeight.Bold)
            Text(subtitle, fontSize = 15.sp, lineHeight = 20.sp, color = Color.White)
        }
    }
}

@Composable
internal fun WoodTabs(current: WoodTab, select: (WoodTab) -> Unit) {
    Row(Modifier.fillMaxWidth()) {
        WoodTab.entries.forEach { tab ->
            val active = current == tab
            Column(Modifier.weight(1f).clip(RoundedCornerShape(4.dp)).clickable { select(tab) }
                .testTag("wood_tab_${tab.name}"), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(tab.label), color = if (active) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, lineHeight = 18.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                }
                Box(Modifier.fillMaxWidth(.8f).height(3.dp).background(if (active) MaterialTheme.colorScheme.primary
                    else Color.Transparent, RoundedCornerShape(2.dp)))
            }
        }
    }
}

internal class TimberDraft {
    var products by mutableStateOf(emptyList<ProductAllocation>())
    var confirmed by mutableStateOf(false)
    var quotes by mutableStateOf(emptyMap<WoodSaleMode, SaleQuote>())
}

@Composable
private fun WoodGroup(content: @Composable ColumnScope.() -> Unit) {
    val palette = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp),
        color = if (palette.surface.luminance() > .5f) Color.White else palette.surfaceContainer,
        border = BorderStroke(1.dp, palette.outlineVariant)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp), content = content)
    }
}

@Composable
private fun WoodLine(left: String, right: String, emphasis: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(left, Modifier.weight(1f), fontSize = 14.sp, lineHeight = 19.sp)
        Text(right, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = if (emphasis) FontWeight.Bold else FontWeight.Medium,
            color = if (emphasis) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun WoodCta(label: Int, tag: String, pdf: Boolean = false, click: () -> Unit) {
    Button(onClick = click, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()
        .heightIn(min = 52.dp).testTag(tag)) {
        if (pdf) Icon(Icons.Default.PictureAsPdf, null, Modifier.padding(end = 8.dp))
        Text(stringResource(label), fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        if (!pdf) Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.padding(start = 8.dp))
    }
}

@Composable
internal fun TimberPanels(
    analysis: TimberAnalysis, draft: TimberDraft, tab: WoodTab, pack: DepartmentTimberPack?,
    restart: () -> Unit, switch: (WoodTab) -> Unit, print: (Boolean) -> Unit, archive: () -> Unit,
) {
    val result = analysis.volume
    var allocating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<WoodSaleMode?>(null) }
    var printing by remember { mutableStateOf(false) }
    var review by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf<WoodSaleMode?>(null) }
    val palette = MaterialTheme.colorScheme
    val isLight = palette.surface.luminance() > .5f
    if (tab == WoodTab.VOLUME) {
        val assets = LocalContext.current.assets
        val photos by produceState<Map<String, EssencePhoto>>(emptyMap(), assets) { value = chargerPhotosEssences(assets) }
        WoodGroup {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.wood_head), Modifier.weight(1f), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = {
                    if (draft.products.isEmpty() && draft.quotes.isEmpty()) restart() else review = true
                }, modifier = Modifier.testTag("wood_reopen")) {
                    Icon(Icons.Default.Tune, stringResource(R.string.wood_reopen), tint = palette.primary)
                }
            }
            Row(Modifier.fillMaxWidth().background(palette.surfaceVariant.copy(.55f), RoundedCornerShape(7.dp)).padding(6.dp)) {
                Text(stringResource(R.string.wood_spp), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                Text(stringResource(R.string.wood_count), style = MaterialTheme.typography.labelLarge)
                Text(stringResource(R.string.wood_vol), Modifier.widthIn(min = 90.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.End, style = MaterialTheme.typography.labelLarge)
            }
            for ((code, volume) in result.byEssence.toSortedMap()) {
                val method = result.confirmations.getValue(result.families.getValue(code))
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (ForestIllustrations.cell(code) != null || photos[code] != null) {
                        ForestIllustration(code, Modifier.size(45.dp, 32.dp).clip(RoundedCornerShape(6.dp))) {
                            AsyncImage(photos[code]?.uri, null, Modifier.size(45.dp, 32.dp).clip(RoundedCornerShape(6.dp)),
                                contentScale = ContentScale.Crop)
                        }
                        Spacer(Modifier.width(7.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(analysis.label(code), fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text("${method.series.label} n° ${method.number}", fontSize = 12.sp, lineHeight = 15.sp, color = palette.primary)
                    }
                    Text(analysis.counts.getValue(code).toString(), Modifier.widthIn(min = 28.dp), fontSize = 14.sp)
                    Text(woodVolume(volume), Modifier.widthIn(min = 90.dp), fontSize = 14.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.End, fontWeight = FontWeight.SemiBold)
                }
                HorizontalDivider(color = palette.outlineVariant)
            }
            Row(Modifier.fillMaxWidth().background(palette.primaryContainer.copy(.55f), RoundedCornerShape(7.dp)).padding(8.dp)) {
                Text(stringResource(R.string.wood_total), Modifier.weight(1f), fontWeight = FontWeight.Bold)
                Text(analysis.source.trees.size.toString(), Modifier.widthIn(min = 28.dp), fontWeight = FontWeight.Bold)
                Text(woodVolume(result.totalM3), Modifier.widthIn(min = 90.dp), fontWeight = FontWeight.Bold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End, fontSize = 15.sp)
            }
            val groups = result.confirmations.keys.sorted()
            val shares = groups.associateWith { family ->
                result.byEssence.filterKeys { result.families[it] == family }.values.sum() / result.totalM3
            }
            Row(Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(6.dp))) {
                shares.forEach { (family, ratio) ->
                    val color = if (family == CubageFamily.FEUILLUS) palette.primary else if (isLight) Color(0xFF16778A) else palette.tertiary
                    Box(Modifier.weight(ratio.toFloat()).fillMaxHeight().background(color))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                shares.forEach { (family, ratio) ->
                    val label = stringResource(if (family == CubageFamily.FEUILLUS) R.string.wood_dec else R.string.wood_con)
                    Text("$label " + String.format(Locale.FRANCE, "%.1f %%", ratio * 100), fontWeight = FontWeight.Medium, fontSize = 13.sp)
                }
            }
        }
        WoodGroup {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.wood_quality), Modifier.weight(1f), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                TextButton(onClick = { allocating = true }, modifier = Modifier.testTag("wood_quality")) {
                    Icon(Icons.Default.Edit, null, Modifier.size(17.dp))
                    Text(" " + stringResource(R.string.wood_change))
                }
            }
            if (draft.products.isEmpty()) OutlinedButton(onClick = { allocating = true }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.wood_empty))
            }
            draft.products.forEach { p ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(analysis.label(p.species), fontSize = 14.sp, lineHeight = 18.sp)
                        Text(p.product, fontSize = 12.sp, lineHeight = 15.sp, color = palette.onSurfaceVariant)
                    }
                    Text(p.grade, Modifier.widthIn(max = 86.dp).background(
                        if (isLight && p.grade == "C") Color(0xFFF9E5BB) else palette.primaryContainer,
                        RoundedCornerShape(5.dp)).padding(horizontal = 8.dp, vertical = 2.dp),
                        fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (isLight) Color(0xFF233F32) else palette.onPrimaryContainer)
                    Text(woodVolume(TimberSale.decimal(p.cubicMetres)!!.toDouble()), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        WoodCta(R.string.wood_compare, "wood_compare") { switch(WoodTab.SALE) }
        Text(stringResource(if (analysis.source.snapshot != null) R.string.wood_notice else R.string.wood_lot),
            color = palette.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = { printing = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.wood_pdf)) }
    } else {
        Text(stringResource(R.string.wood_compare), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.wood_scenario), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            color = if (isLight) Color(0xFF714C0D) else palette.onSurface,
            modifier = Modifier.background(if (isLight) Color(0xFFFFEDCB) else palette.surfaceVariant, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp))
        Text(stringResource(R.string.wood_netmsg), fontSize = 15.sp)
        if (analysis.source.snapshot != null)
            Text(stringResource(R.string.wood_notice), style = MaterialTheme.typography.bodySmall)
        if (analysis.confirmed) {
            WoodLine(stringResource(R.string.wood_allocated), woodVolume(analysis.allocated.toDouble()))
            if (analysis.unpriced.signum() > 0) {
                WoodLine(stringResource(R.string.wood_loss), woodVolume(analysis.unpriced.toDouble()))
                Text(stringResource(R.string.wood_partial), color = palette.error, style = MaterialTheme.typography.bodySmall)
            }
        }
        WoodSaleMode.modes.forEach { mode ->
            val visible = expanded == mode
            val amounts = analysis.amounts[mode]
            WoodGroup {
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp)
                    .testTag("wood_mode_${mode.delivery}_${mode.settlement}")
                    .clickable { expanded = if (visible) null else mode }, verticalAlignment = Alignment.CenterVertically) {
                    Text(mode.title(), Modifier.weight(1f), fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold)
                    Text(amounts?.let { woodMoney(it.net) } ?: stringResource(R.string.wood_incomplete),
                        fontWeight = FontWeight.Bold, fontSize = 14.sp, color = palette.primary)
                    Icon(if (visible) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
                }
                if (visible) {
                    if (amounts != null) {
                        WoodLine(stringResource(R.string.wood_gross), woodMoney(amounts.gross))
                        if (mode.delivery == WoodDelivery.ROADSIDE) WoodLine(stringResource(R.string.wood_oper), woodMoney(-amounts.operation))
                        WoodLine(stringResource(R.string.wood_fees), woodMoney(-amounts.fees))
                        WoodLine(stringResource(R.string.wood_more), woodMoney(-amounts.other))
                        HorizontalDivider()
                        WoodLine(stringResource(R.string.wood_net), woodMoney(amounts.net), true)
                        val q = analysis.quotes.getValue(mode)
                        Text("${q.reference} · ${q.date}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (mode.settlement == WoodSettlement.UNIT && !draft.confirmed) {
                        Text(stringResource(R.string.wood_unitneed), style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { allocating = true }) { Text(stringResource(R.string.wood_quality)) }
                    } else TextButton(onClick = { editing = mode }, modifier = Modifier.testTag("wood_cost")) {
                        Icon(Icons.Default.Edit, null, Modifier.size(17.dp))
                        Text(" " + stringResource(R.string.wood_cost))
                    }
                }
            }
        }
        Text(stringResource(R.string.wood_hint), style = MaterialTheme.typography.bodySmall, color = palette.onSurfaceVariant)
        WoodCta(R.string.wood_pdf, "wood_pdf", true) { printing = true }
        LocalWoodMarket(pack)
    }
    if (review) AlertDialog(onDismissRequest = { review = false },
        title = { Text(stringResource(R.string.wood_reopen)) },
        text = { Text(stringResource(R.string.wood_warn_new)) },
        confirmButton = { TextButton(onClick = { review = false; restart() }) { Text(stringResource(R.string.wood_reopen)) } },
        dismissButton = { TextButton(onClick = { review = false }) { Text(stringResource(R.string.cancel)) } })
    if (allocating) ProductDialog(analysis, { allocating = false }) { allocations ->
        if (allocations != draft.products) draft.quotes = draft.quotes.filterKeys { it.settlement == WoodSettlement.BLOCK }
        draft.products = allocations
        draft.confirmed = true
        allocating = false
    }
    editing?.let { mode -> QuoteDialog(analysis, mode, { editing = null }) { value ->
        draft.quotes = draft.quotes + (mode to value)
        editing = null
    } }
    if (printing) AlertDialog(onDismissRequest = { printing = false }, title = { Text(stringResource(R.string.wood_pdf)) },
        text = { Column {
            TextButton(onClick = { printing = false; print(false) }, modifier = Modifier.testTag("wood_print_volumes")) {
                Text(stringResource(R.string.wood_sheet))
            }
            TextButton(enabled = analysis.amounts.isNotEmpty(), onClick = { printing = false; print(true) },
                modifier = Modifier.testTag("wood_print_sale")) { Text(stringResource(R.string.wood_sheet_sale)) }
            TextButton(onClick = { printing = false; archive() }) { Text(stringResource(R.string.wood_report)) }
        } }, confirmButton = { TextButton(onClick = { printing = false }) { Text(stringResource(R.string.cancel)) } })
}

@Composable
internal fun WoodSaleMode.title(): String =
    stringResource(if (delivery == WoodDelivery.STANDING) R.string.wood_stand else R.string.wood_road) + " · " +
        stringResource(if (settlement == WoodSettlement.BLOCK) R.string.wood_block else R.string.wood_unit)

@Composable
private fun LocalWoodMarket(pack: DepartmentTimberPack?) {
    var open by remember { mutableStateOf(false) }
    val handler = LocalUriHandler.current
    WoodGroup {
        TextButton(onClick = { open = !open }, modifier = Modifier.fillMaxWidth().testTag("wood_market")) {
            Text(listOfNotNull(stringResource(R.string.wood_local), pack?.name).joinToString(" · "), Modifier.weight(1f))
            Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
        }
        if (open) {
            val b = pack?.bulletin
            if (b == null) Text(stringResource(R.string.wood_market_missing)) else {
                Text("${b.publisher} · ${b.edition}", fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.wood_archived), style = MaterialTheme.typography.bodySmall)
                b.ranges.forEach { r ->
                    val unit = when (r.unit) { WoodUnit.M3 -> "m³"; WoodUnit.TONNE -> "t"; WoodUnit.STERE -> "st" }
                    WoodLine("${r.species} · ${r.product}", "${r.low}–${r.high} €/$unit")
                    Text(r.condition, style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = { runCatching { handler.openUri(b.source) } }) { Text(stringResource(R.string.wood_browse)) }
            }
            if (pack != null) Text(DepartmentTimberPack.ATTRIBUTION, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun WoodEditor(title: String, valid: Boolean, dismiss: () -> Unit, apply: () -> Unit,
                       content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.padding(12.dp).widthIn(max = 520.dp).imePadding(), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.padding(14.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp), content = content)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) }
                    Button(onClick = apply, enabled = valid, modifier = Modifier.testTag("wood_apply")) {
                        Text(stringResource(R.string.wood_save))
                    }
                }
            }
        }
    }
}

@Composable
private fun WoodInput(label: String, current: String, tag: String, numeric: Boolean = true, change: (String) -> Unit) {
    OutlinedTextField(current, { if (it.length <= (if (numeric) 14 else 80)) change(it) },
        modifier = Modifier.fillMaxWidth().testTag(tag), label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Decimal else KeyboardType.Text),
        shape = RoundedCornerShape(10.dp))
}

@Composable
private fun ProductDialog(analysis: TimberAnalysis, dismiss: () -> Unit, apply: (List<ProductAllocation>) -> Unit) {
    val volumes = analysis.volume.byEssence
    var rows by remember { mutableStateOf(analysis.products.ifEmpty {
        volumes.keys.sorted().map { ProductAllocation(it, "", "", "") }
    }) }
    var consent by remember { mutableStateOf(false) }
    val valid = TimberSale.allocationValid(volumes, rows)
    fun update(i: Int, r: ProductAllocation) {
        rows = rows.toMutableList().apply { set(i, r) }
        consent = false
    }
    WoodEditor(stringResource(R.string.wood_quality), valid && consent, dismiss, { apply(rows) }) {
        Text(stringResource(R.string.wood_explain), style = MaterialTheme.typography.bodySmall)
        if (analysis.quotes.keys.any { it.settlement == WoodSettlement.UNIT })
            Text(stringResource(R.string.wood_reprice), color = MaterialTheme.colorScheme.error)
        volumes.toSortedMap().forEach { (code, v) ->
            val subset = rows.withIndex().filter { it.value.species == code }
            val assigned = subset.fold(BigDecimal.ZERO) { a, e -> a + (TimberSale.decimal(e.value.cubicMetres) ?: BigDecimal.ZERO) }
            HorizontalDivider()
            Text(analysis.label(code), fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.wood_qual_sum, TimberSale.volume(v).toPlainString().replace('.', ','),
                assigned.toPlainString().replace('.', ',')), color = if (assigned > TimberSale.volume(v))
                MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary, fontSize = 13.sp)
            subset.forEach { (i, row) ->
                WoodInput(stringResource(R.string.wood_product), row.product, "product_$i", false) { update(i, row.copy(product = it)) }
                WoodInput(stringResource(R.string.wood_estgrade), row.grade, "grade_$i", false) { update(i, row.copy(grade = it)) }
                WoodInput(stringResource(R.string.wood_vol) + " (m³)", row.cubicMetres, "quantity_$i") { update(i, row.copy(cubicMetres = it)) }
                if (subset.size > 1) TextButton(onClick = {
                    rows = rows.filterIndexed { idx, _ -> idx != i }
                    consent = false
                }) { Text(stringResource(R.string.wood_delete)) }
            }
            TextButton(onClick = { rows = rows + ProductAllocation(code, "", "", ""); consent = false },
                modifier = Modifier.testTag("add_grade_$code")) {
                Icon(Icons.Default.Add, null)
                Text(stringResource(R.string.wood_add))
            }
        }
        if (!valid) Text(stringResource(R.string.wood_allocmsg), style = MaterialTheme.typography.bodySmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(consent, { consent = it }, enabled = valid, modifier = Modifier.testTag("wood_accept"))
            Text(stringResource(R.string.wood_approve), fontSize = 14.sp)
        }
    }
}

@Composable
private fun QuoteDialog(analysis: TimberAnalysis, mode: WoodSaleMode, dismiss: () -> Unit, apply: (SaleQuote) -> Unit) {
    val technician = stringResource(R.string.wood_current)
    val existing = analysis.quotes[mode]
    var quote by remember { mutableStateOf(existing ?: SaleQuote(mode, WoodPriceSource.SIMULATION, analysis.day, technician)) }
    var date by remember { mutableStateOf(quote.date.toString()) }
    val parsed = runCatching { LocalDate.parse(date) }.getOrNull()
    val estimate = parsed?.let {
        TimberSale.compare(analysis.volume.byEssence, analysis.products, analysis.confirmed, quote.copy(date = it), analysis.day)
    }
    WoodEditor(mode.title(), estimate != null, dismiss, { apply(quote.copy(date = requireNotNull(parsed))) }) {
        Text(stringResource(R.string.wood_price_info), style = MaterialTheme.typography.bodySmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(quote.origin == WoodPriceSource.QUOTATION, { checked ->
                quote = quote.copy(origin = if (checked) WoodPriceSource.QUOTATION else WoodPriceSource.SIMULATION,
                    reference = if (checked) "" else technician)
            })
            Text(stringResource(R.string.wood_quote))
        }
        WoodInput(stringResource(R.string.wood_ref), quote.reference, "quote_source", false) { quote = quote.copy(reference = it) }
        WoodInput(stringResource(R.string.wood_date), date, "quote_date", false) { date = it }
        if (mode.settlement == WoodSettlement.BLOCK) {
            WoodInput(stringResource(R.string.wood_block_price), quote.totalEur, "quote_lot") { quote = quote.copy(totalEur = it) }
        } else analysis.products.forEachIndexed { index, p ->
            Text("${analysis.label(p.species)} · ${p.product} · ${p.grade}", fontWeight = FontWeight.Medium)
            WoodInput("${p.cubicMetres} m³ × €/m³", quote.prices[p.key].orEmpty(), "quote_price_$index") {
                quote = quote.copy(prices = quote.prices + (p.key to it))
            }
        }
        if (mode.delivery == WoodDelivery.ROADSIDE) WoodInput(stringResource(R.string.wood_operations),
            quote.operationEur, "quote_logging") { quote = quote.copy(operationEur = it) }
        WoodInput(stringResource(R.string.wood_honor), quote.feesEur, "quote_fees") { quote = quote.copy(feesEur = it) }
        WoodInput(stringResource(R.string.wood_etc), quote.otherCostsEur, "quote_other") { quote = quote.copy(otherCostsEur = it) }
        WoodLine(stringResource(R.string.wood_net), estimate?.net?.let(::woodMoney) ?: stringResource(R.string.wood_incomplete), true)
    }
}
