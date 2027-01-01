package com.forestry.counter.presentation.screens.forestry

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.forestry.counter.R
import com.forestry.counter.data.packs.DepartmentTimberPack
import com.forestry.counter.data.preferences.FamilyCubageRequest
import com.forestry.counter.data.preferences.FamilyCubageStore
import com.forestry.counter.domain.calculation.*
import com.forestry.counter.domain.model.SurveyPurpose
import com.forestry.counter.domain.usecase.export.TimberAnalysis
import com.forestry.counter.domain.usecase.export.woodVolume
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class ReadySummary(val calculation: FamilyCubageResult, val balance: SurveyBalance)

private fun SynthesisUiState.matches(volume: FamilyCubageResult): Boolean {
    if (closed) return sealedCalculation && volume.isArchivedAnalysis
    if (report?.volumeM3 != volume.totalM3) return false
    return if (volume.confirmations.size == 1) parameters.classTariff == volume.confirmations.values.single()
    else parameters.familyPlan == FamilyTariffPlan(volume.confirmations, volume.families, volume.sourceFingerprint)
}

@Composable
internal fun SurveyDashboard(
    nav: BalanceNavigation, state: SynthesisUiState, vm: MartelageViewModel,
    store: FamilyCubageStore, source: FamilyCubageSource, ticket: FamilyCubageRequest?,
    busy: Boolean, loading: Boolean, failed: Boolean,
    refresh: (FamilyCubageRequest) -> Unit, retry: () -> Unit,
    parcel: String, sector: String, location: String, purpose: String, pack: DepartmentTimberPack?,
    bridge: DispatchBridge?, allowExport: (Boolean) -> Unit, archive: () -> Unit,
    print: (TimberAnalysis, Boolean) -> Unit, back: () -> Unit, original: @Composable (WoodTab) -> Unit,
) {
    BalanceSystemBars()
    val c = balanceColors
    val current by rememberUpdatedState(state)
    val scope = rememberCoroutineScope()
    var saved by remember(nav) { mutableStateOf<ReadySummary?>(null) }
    var warning by remember(nav) { mutableStateOf(false) }
    // Même grandeur au retour du cubage ou de la vente, sans la transférer au dossier suivant.
    var metric by remember(nav) { mutableStateOf(BalanceMetric.BASAL) }
    var intent by remember(nav) { mutableStateOf(MarkingIntent.UNKNOWN) }
    val output = saved
    val analysisReady = output?.calculation?.let(state::matches) == true
    val canExport = analysisReady || (nav.skip && output == null && (state.closed ||
        (state.parameters.classTariff == null && state.parameters.familyPlan == null)))
    LaunchedEffect(canExport, busy, nav.locked) { allowExport(canExport && !busy && !nav.locked) }
    BackHandler { nav.goBack(back) }
    val draft = remember(nav, output) { output?.let { vm.draftFor(state, it.calculation) } }
    val selection = remember(ticket, output, nav.reset) {
        ticket?.opening?.takeIf { it.issue == null }?.let { RateSelection(it, output?.calculation) }
    }
    val enabled = !busy && !loading && !nav.locked
    fun confirm() {
        val request = ticket ?: return
        val choices = selection?.confirmed() ?: return
        if (!enabled || warning || nav.locked) return
        nav.locked = true
        scope.launch {
            try {
                val captured = current
                val accepted = if (vm.isReadable(captured) && captured.familySource() == source)
                    store.confirm(request, source, choices) else null
                val balance = accepted?.let { withContext(Dispatchers.Default) { SurveyBalance.read(source, it) } }
                val next = if (balance != null) store.open(request.access, source) else null
                if (balance != null && next != null && next.opening.issue == null &&
                    current.familySource() == source && current.accessSnapshot == captured.accessSnapshot &&
                    vm.applyFamilyResult(captured, accepted)) {
                    refresh(next)
                    saved = ReadySummary(accepted, balance)
                    nav.hasBalance = true
                    nav.skip = false
                    nav.page = BalancePage.SUMMARY
                } else warning = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                warning = true
            } finally {
                nav.locked = false
            }
        }
    }
    val colors = MaterialTheme.colorScheme.copy(surface = c.paper, onSurface = c.ink, primary = c.green,
        onPrimary = c.onGreen, onSurfaceVariant = c.muted, outlineVariant = c.edge, primaryContainer = c.pale,
        onPrimaryContainer = c.ink, background = c.paper, onBackground = c.ink)
    MaterialTheme(colorScheme = colors) {
        CompositionLocalProvider(LocalContentColor provides c.ink) {
            val marked = nav.purpose == SurveyPurpose.MARKING
            val allowed = !marked || intent.allowsSale
            val analysis = remember(output, draft?.products, draft?.quotes, draft?.confirmed, sector, purpose, source, allowed, intent) {
                if (output == null || draft == null) null else TimberAnalysis(sector, purpose, source, output.calculation,
                    if (allowed) draft.products else emptyList(), if (allowed) draft.quotes else emptyMap(),
                    allowed && draft.confirmed, LocalDate.now(), if (marked) intent else null)
            }
            val workspace = remember(nav, output, state.sessions) { HarvestWorkspace() }
            val linked = workspace.link?.simulate(intent, accepted = true)
            var showIntent by remember(nav) { mutableStateOf(false) }
            var printing by remember(nav, output, intent) { mutableStateOf(false) }
            val showRate = nav.page == BalancePage.RATES
            val plot = source.plot.name.orEmpty().let {
                when {
                    source.plot.type == "ENTIRE_PARCEL" -> "Toute la parcelle"
                    it.isBlank() -> "Placette"
                    it.all(Char::isDigit) -> "Placette $it"
                    else -> it
                }
            }
            val sale = remember(nav, draft, intent) { MarkedSaleState() }
            val showSale = marked && allowed && nav.page == BalancePage.SALE && analysis != null
            BalanceLayout(nav, parcel, plot, showSale, action = {
                if (showRate && selection != null && !warning) {
                    BalanceAction("Confirmer le cubage", "family_confirm", Icons.Default.Check,
                        enabled && selection.ready, ::confirm)
                } else if (showSale) {
                    SaleActions(enabled && analysisReady, { sale.compare = true }, { printing = true })
                } else if (analysis != null && !showRate) {
                    BalanceAction(stringResource(R.string.wood_pdf), "wood_pdf", Icons.Default.Description,
                        enabled && analysisReady) { printing = true }
                }
            }) {
                if (state.closed) BalanceNote("Simulation sur l’archive · le résultat de clôture reste inchangé.",
                    Modifier.padding(bottom = 10.dp), true)
                when (nav.page) {
                    BalancePage.RECORD, BalancePage.ECOLOGY -> {
                        BalanceRow(if (output == null) "Revenir au cubage" else "Revenir au bilan",
                            Icons.Default.ArrowUpward, "balance_return") {
                            nav.open(if (output == null) BalancePage.RATES else BalancePage.SUMMARY)
                        }
                        original(if (nav.page == BalancePage.RECORD) WoodTab.SURVEY else WoodTab.ECOLOGY)
                    }
                    BalancePage.RATES -> when {
                        loading || nav.locked -> LinearProgressIndicator(Modifier.fillMaxWidth())
                        warning || failed || ticket == null -> {
                            BalanceNote("Le relevé, les droits ou les tarifs ont pu changer. Vérifiez à nouveau les choix.", warning = true)
                            BalanceRow("Actualiser", Icons.Default.Refresh, "balance_retry") { warning = false; retry() }
                        }
                        selection == null -> {
                            FamilyCubagePanel(ticket.opening, {}, enabled = enabled, details = sector)
                            BalanceRow("Continuer sans volume", Icons.AutoMirrored.Filled.List, "balance_skip") {
                                nav.skip = true
                                nav.open(BalancePage.RECORD)
                            }
                        }
                        else -> TariffPage(selection, sector, enabled, output?.calculation,
                            linked != null || !draft?.quotes.isNullOrEmpty() || !draft?.products.isNullOrEmpty())
                    }
                    BalancePage.SUMMARY -> if (analysis != null && output != null) {
                        SummaryPage(analysis, output.balance, marked, intent, linked, metric, { metric = it },
                            { nav.open(BalancePage.RATES) }, { showIntent = true }, { workspace.show = true })
                    }
                    BalancePage.SALE -> if (analysis != null && draft != null) {
                        if (showSale && output != null) MarkedSale(analysis, output.balance, draft, sale, pack, bridge,
                            location, { nav.open(BalancePage.RATES) }, { printing = true })
                        else SalePage(analysis, draft, pack, bridge, location, allowed,
                            { showIntent = true }, { printing = true })
                    }
                }
            }
            if (showIntent) MarkingSheet(intent, { showIntent = false }) { chosen ->
                if (intent != chosen) {
                    workspace.clear()
                    draft?.resetSale()
                    intent = chosen
                }
                showIntent = false
            }
            if (marked && output != null && intent.allowsSale) {
                HarvestDialogs(workspace, vm, state, output.calculation)
            }
            if (printing && analysis != null && analysisReady) {
                BalanceDocuments(analysis, { printing = false }, archive) { financial ->
                    if (!financial || allowed) print(analysis, financial)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BalanceLayout(
    navigation: BalanceNavigation, parcel: String, plot: String, sale: Boolean,
    action: @Composable () -> Unit, content: @Composable () -> Unit,
) {
    val c = balanceColors
    val page = navigation.page
    val details = page == BalancePage.RECORD || page == BalancePage.ECOLOGY
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        val scroll = rememberLazyListState()
        LaunchedEffect(page, navigation.reset) { scroll.scrollToItem(0) }
        LazyColumn(Modifier.widthIn(max = 630.dp).fillMaxWidth().weight(1f).testTag("balance_scroll"), state = scroll,
            contentPadding = PaddingValues(start = 15.dp, end = 15.dp, bottom = 16.dp, top = 2.dp)) {
            item {
                BalanceBanner(parcel, plot, navigation.purpose, sale) { navigation.open(BalancePage.RECORD) }
                Spacer(Modifier.height(3.dp))
            }
            stickyHeader { BalanceTabs(navigation) }
            item {
                Column(Modifier.fillMaxWidth().padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    content()
                }
            }
        }
        if (!details) Surface(shadowElevation = 6.dp, color = c.paper, modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(Modifier.widthIn(max = 630.dp).fillMaxWidth().padding(horizontal = 15.dp, vertical = 9.dp)) { action() }
            }
        }
    }
}

@Composable
private fun BalanceDocuments(
    analysis: TimberAnalysis, dismiss: () -> Unit, archive: () -> Unit, print: (Boolean) -> Unit,
) {
    BalanceSheet("Préparer les PDF", dismiss) {
        BalanceNote(analysis.sector + " · " + woodVolume(analysis.volume.totalM3))
        BalanceRow("Bordereau de cubage", Icons.Default.Description, "wood_print_volumes",
            "Par essence et classe de diamètre, sans prix") { dismiss(); print(false) }
        if (analysis.amounts.isNotEmpty()) BalanceRow("Simulation de vente", Icons.Default.EuroSymbol,
            "wood_print_sale", "Hypothèses commerciales et frais") { dismiss(); print(true) }
        BalanceRow("Autres exports du relevé", Icons.Default.FolderOpen, "wood_print_full",
            if (analysis.source.snapshot != null) "Résultats d’origine à la clôture" else "Synthèse, rapport illustré, JSON et GeoJSON") {
            dismiss()
            archive()
        }
    }
}

private class HarvestWorkspace {
    var show by mutableStateOf(false)
    var link by mutableStateOf<HarvestComparison?>(null)
    fun clear() { show = false; link = null }
}

@Composable
private fun HarvestDialogs(
    workspace: HarvestWorkspace, vm: MartelageViewModel, state: SynthesisUiState, volume: FamilyCubageResult,
) {
    // Une reprise impose de rapprocher à nouveau les deux dossiers.
    LifecycleResumeEffect(workspace) {
        onPauseOrDispose { workspace.clear() }
    }
    if (!workspace.show) return
    val plan = workspace.link?.simulate(MarkingIntent.CUT, accepted = true)
    if (plan != null) {
        HarvestSheet(plan, { workspace.show = false }, workspace::clear)
        return
    }
    var matches by remember(workspace) { mutableStateOf<List<HarvestComparison>?>(null) }
    var warning by remember(workspace) { mutableStateOf<String?>(null) }
    var validating by remember(workspace) { mutableStateOf<HarvestComparison?>(null) }
    LaunchedEffect(workspace, validating) {
        try {
            val candidates = vm.inventoriesFor(state, volume)
            val chosen = validating
            if (chosen == null) matches = candidates
            else if (chosen in candidates) {
                workspace.link = chosen
                workspace.show = false
            } else warning = "La référence a changé. Fermez puis rouvrez le choix d’inventaire."
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            warning = "Les inventaires ne sont pas accessibles pour le moment."
        }
    }
    InventoryPicker(matches, state.observations.size, warning, validating != null, workspace::clear) { validating = it }
}
