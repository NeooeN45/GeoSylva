package com.forestry.counter.presentation.screens.packs

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.forestry.counter.R
import com.forestry.counter.domain.model.pack.GeoPackDescriptor
import com.forestry.counter.domain.model.pack.PackStatus
import com.forestry.counter.domain.usecase.pack.*
import com.forestry.counter.presentation.viewmodel.PackManagerViewModel
import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private enum class DeptPanel { SEARCH, LIST, CONTENT, STORAGE, DETAILS, DISABLE, RESTORE, DELETE, EXIT, NETWORK }

/** Point commun du premier lancement et des réglages. Les fonds Mapbox restent gérés séparément. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DepartmentPacksScreen(firstLaunch: Boolean, onBack: () -> Unit, onMaps: (() -> Unit)? = null) {
    val context = LocalContext.current.applicationContext
    val options = remember(context) { DepartmentPackOptions(context) }
    val factory = remember(context) { viewModelFactory { initializer { PackManagerViewModel(PackManager.getInstance(context)) } } }
    val manager: PackManagerViewModel = viewModel(factory = factory)
    val state by manager.packState.collectAsStateWithLifecycle()
    val actions by manager.actionState.collectAsStateWithLifecycle()
    val prefs = remember(context) { context.getSharedPreferences("pack_territory_selection", Context.MODE_PRIVATE) }
    fun stored() = runCatching { Json.decodeFromString<Map<String, String>>(prefs.getString("territories", "{}") ?: "{}") }
    val initial = remember { stored() }
    var selected by rememberSaveable { mutableStateOf(initial.getOrDefault(emptyMap()).keys
        .filter { it.startsWith("department:") }.map { it.substringAfter(':') }) }
    var focus by rememberSaveable { mutableStateOf(selected.lastOrNull()) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var beforeAdding by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var advanced by rememberSaveable { mutableStateOf(false) }
    var panel by rememberSaveable { mutableStateOf<DeptPanel?>(null) }
    var inspected by remember { mutableStateOf<GeoPackDescriptor?>(null) }
    var wifi by remember { mutableStateOf(options.wifi) }
    var auto by remember { mutableStateOf(options.automatic) }
    var lastDownload by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var selectionError by remember { mutableStateOf(initial.isFailure) }
    val picking = firstLaunch || adding
    val outlines = rememberDepartmentOutlines()
    val selectedCodes = selected.toSet()
    val pending = state.pendingDepartments(selectedCodes)
    val busy = actions.running.isNotEmpty() || actions.downloadingSelection || actions.planning
    val installed = state.activePacks.filter { it.departmentFile() }
    val inactive = state.retainedPacks.filter { old -> old.departmentFile() &&
        state.activePacks.none { it.id == old.id && it.version == old.version } }
    val night = MaterialTheme.colorScheme.surface.luminance() < .5f
    val c = remember(night) { DepartmentPalette(night) }
    val plan = actions.plan
    val connected by options.wifiChanges.collectAsStateWithLifecycle(initialValue = options.wifiConnected())
    val networkOk = !wifi || connected
    val changing = actions.errors.isNotEmpty() || actions.planError != null
    val transfer = actions.downloadingSelection || state.downloadProgress.isNotEmpty()
    val scroll = key(picking) { rememberScrollState() }
    LaunchedEffect(manager) { manager.refreshCatalog() }

    fun configure(onlyWifi: Boolean, scheduled: Boolean) {
        options.configure(onlyWifi, scheduled)
        wifi = onlyWifi
        auto = scheduled
    }
    fun choose(codes: List<String>) {
        selected = codes.distinct()
        focus = selected.lastOrNull()
        val previous = stored().getOrNull()
        if (previous == null) { selectionError = true; return }
        val next = departmentPreferences(previous, outlines.filter { it.code in codes }.associate { it.code to it.name },
            if (adding) beforeAdding.toSet() else emptySet())
        prefs.edit().putString("territories", Json.encodeToString(next)).apply()
    }
    fun prepare(ids: List<String>) {
        panel = null
        lastDownload = ids
        manager.prepareDownload(ids.toSet())
    }
    fun back() {
        when {
            actions.downloadingSelection -> panel = DeptPanel.EXIT
            adding -> adding = false
            else -> onBack()
        }
    }
    if (advanced) {
        fun returnFromRegions() {
            selected = stored().getOrDefault(emptyMap()).keys.filter { it.startsWith("department:") }.map { it.substringAfter(':') }
            focus = selected.lastOrNull()
            advanced = false
        }
        BackHandler { returnFromRegions() }
        if (firstLaunch) RegionalPackOnboardingScreen(onContinue = ::returnFromRegions)
        else PackManagerScreen(onNavigateBack = ::returnFromRegions)
        return
    }
    BackHandler { back() }
    // Les icônes Android doivent rester lisibles sur la photographie, même en thème clair.
    val view = androidx.compose.ui.platform.LocalView.current
    val threshold = with(androidx.compose.ui.platform.LocalDensity.current) { 103.dp.roundToPx() }
    val photoVisible by remember(scroll, threshold) { derivedStateOf { scroll.value < threshold } }
    val window = (view.context as? android.app.Activity)?.window
    if (window != null && !view.isInEditMode) {
        val bars = remember(window, view) { androidx.core.view.WindowCompat.getInsetsController(window, view) }
        DisposableEffect(bars, night) {
            onDispose { bars.isAppearanceLightStatusBars = !night }
        }
        SideEffect { bars.isAppearanceLightStatusBars = !night && !photoVisible }
    }
    CompositionLocalProvider(LocalDept provides c, LocalContentColor provides c.ink) {
        Column(Modifier.fillMaxSize().background(c.paper).windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).testTag("dept_page")) {
                Box(Modifier.fillMaxWidth().background(c.paper)) {
                    DeptHeader(picking, busy || state.catalogRefreshing, ::back, manager::refreshCatalog)
                    Box(Modifier.fillMaxWidth().height(22.dp).align(Alignment.BottomCenter)
                        .background(c.paper, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)))
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
                    if (state.catalogRefreshing || actions.planning) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (!state.catalogRefreshing && (actions.catalogRefreshFailed || state.catalogIssue != null ||
                            state.catalogFromCache || state.catalogError != null || state.offers().isEmpty())) {
                        CatalogStatusPanel(state, actions.catalogRefreshFailed)
                        if (picking) TextButton(onClick = manager::refreshCatalog, enabled = !busy) {
                            Text(stringResource(R.string.dept_check))
                        }
                    }
                    if (selectionError) DeptNote(stringResource(R.string.dept_pref_error))
                    if (picking) {
                        DepartmentSelection(outlines, selectedCodes, state, focus,
                            toggle = { code -> choose(if (code in selected) selected - code else selected + code) },
                            showList = { panel = if (it) DeptPanel.SEARCH else DeptPanel.LIST },
                            contents = { panel = DeptPanel.CONTENT })
                    } else {
                        DepartmentUpdates(outlines, state, busy || state.catalogRefreshing, options.checkedAt,
                            wifi, auto, ::configure, add = {
                                beforeAdding = stored().getOrDefault(emptyMap()).keys.filter { it.startsWith("department:") }
                                    .map { it.substringAfter(':') }
                                selected = emptyList()
                                focus = null
                                adding = true
                            }, details = { inspected = it; panel = DeptPanel.DETAILS },
                            prepare = { prepare(listOf(it)) }, storage = { panel = DeptPanel.STORAGE })
                        if (onMaps != null) DeptButton(stringResource(R.string.dept_mapbox), onMaps, "mapbox",
                            !busy, Icons.Default.Map, true)
                        TextButton(onClick = { advanced = true }, modifier = Modifier.fillMaxWidth(), enabled = !busy) {
                            Text(stringResource(R.string.dept_advanced), color = c.green)
                        }
                    }
                    Spacer(Modifier.height(9.dp))
                }
            }
            if (transfer) {
                val progress = state.downloadProgress.values.firstOrNull()
                Column(Modifier.padding(16.dp).navigationBarsPadding()) {
                    if (progress != null) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    else LinearProgressIndicator(Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DeptNote(stringResource(R.string.dept_transferring) +
                            (progress?.let { " · " + (it * 100).toInt() + " %" } ?: ""), Modifier.weight(1f))
                        if (actions.downloadingSelection) TextButton(onClick = manager::interruptSelection,
                            modifier = Modifier.testTag("dept_pause")) { Text(stringResource(R.string.dept_stop)) }
                    }
                }
            } else if (picking) {
                DepartmentDownloadBar(pending, selected.isNotEmpty() && installed.any { it.codeINSEE in selectedCodes },
                    wifi, state.availableStorageBytes, busy || state.catalogRefreshing,
                    toggleWifi = { panel = DeptPanel.NETWORK },
                    submit = { if (pending.isEmpty()) back() else prepare(pending.map { it.id }) })
            } else Spacer(Modifier.navigationBarsPadding())
        }

        fun dismiss() {
            if (plan != null) manager.dismissPlan()
            if (changing) manager.acknowledgeErrors()
            panel = null
        }
        if (plan != null || changing || panel != null) {
            ModalBottomSheet(onDismissRequest = ::dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = c.paper, contentColor = c.ink) {
                if (panel in listOf(DeptPanel.LIST, DeptPanel.SEARCH) && plan == null && !changing) {
                    DepartmentSearch(outlines, selectedCodes, state, panel == DeptPanel.SEARCH) {
                        choose(it)
                        dismiss()
                    }
                } else Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
                    .padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    when {
                        changing -> {
                            val downloadIssue = lastDownload.isNotEmpty()
                            DeptTitle(stringResource(when {
                                actions.planError != null -> R.string.dept_plan_error
                                downloadIssue -> R.string.dept_problem
                                else -> R.string.dept_failed
                            }), Modifier.testTag("dept_error"))
                            if (downloadIssue) {
                                if (!networkOk) DeptNote(stringResource(R.string.dept_connection))
                                DeptButton(stringResource(R.string.dept_retry), {
                                    dismiss()
                                    val remaining = state.offers().filter { it.id in lastDownload && it.status != PackStatus.INSTALLED }
                                    if (remaining.isEmpty()) manager.refreshCatalog() else prepare(remaining.map { it.id })
                                }, "retry", !busy)
                            }
                        }
                        plan != null -> {
                            val update = plan.packs.any { next -> installed.any { it.id == next.id } }
                            DeptTitle(stringResource(if (update) R.string.dept_confirm_update else R.string.dept_confirm))
                            for (pack in plan.packs) {
                                PackFacts(pack, outlines)
                                HorizontalDivider(color = c.line)
                            }
                            if (picking && selected.any { code -> state.offers().none { it.codeINSEE == code } })
                                DeptNote(stringResource(R.string.dept_unavailable))
                            DeptNote(stringResource(if (update) R.string.dept_safe else R.string.dept_verify), icon = Icons.Default.VerifiedUser)
                            DeptNote(stringResource(R.string.dept_free, humanBytes(plan.availableBytes)), icon = Icons.Default.Storage)
                            DeptSwitch(stringResource(R.string.dept_wifi), Icons.Default.Wifi, wifi, "wifi") { configure(it, auto) }
                            if (!networkOk) DeptNote(stringResource(R.string.dept_connection))
                            if (!plan.fits) DeptNote(stringResource(R.string.dept_space))
                            DeptButton(stringResource(if (update) R.string.dept_update else R.string.dept_download) +
                                " · " + humanBytes(plan.archiveBytes), manager::confirmDownload, "confirm",
                                !busy && plan.fits && networkOk && plan.packs.isNotEmpty(), Icons.Default.FileDownload)
                        }
                        panel == DeptPanel.CONTENT -> {
                            DeptTitle(stringResource(R.string.dept_content))
                            DeptNote(stringResource(R.string.dept_info))
                            DeptNote(stringResource(R.string.dept_separate))
                            for (pack in (state.offers() + installed).distinctBy { it.id }.filter { it.codeINSEE in selectedCodes }) {
                                PackFacts(pack, outlines, showSources = true)
                            }
                            TextButton(onClick = { dismiss(); advanced = true }) { Text(stringResource(R.string.dept_advanced)) }
                        }
                        panel == DeptPanel.NETWORK -> {
                            DeptTitle(stringResource(R.string.dept_downloads))
                            DeptSwitch(stringResource(R.string.dept_wifi), Icons.Default.Wifi, wifi, "wifi") { configure(it, auto) }
                            DeptNote(stringResource(R.string.dept_connection))
                        }
                        panel == DeptPanel.STORAGE -> {
                            DeptTitle(stringResource(R.string.dept_volume))
                            DeptNote(stringResource(R.string.dept_previous))
                            if (inactive.isEmpty()) DeptNote(stringResource(R.string.dept_inactive))
                            for (pack in inactive) {
                                PackFacts(pack, outlines)
                                DeptButton(stringResource(R.string.dept_enable), { inspected = pack; panel = DeptPanel.RESTORE },
                                    "restore_" + pack.codeINSEE, !busy)
                                TextButton(onClick = { inspected = pack; panel = DeptPanel.DELETE }, enabled = !busy) {
                                    Text(stringResource(R.string.dept_remove), color = MaterialTheme.colorScheme.error)
                                }
                            }
                            DeptNote(stringResource(R.string.dept_separate))
                        }
                        panel == DeptPanel.EXIT -> {
                            DeptTitle(stringResource(R.string.dept_leaving))
                            DeptButton(stringResource(R.string.dept_stop), {
                                manager.interruptSelection()
                                dismiss()
                                if (adding) adding = false else onBack()
                            }, "exit")
                        }
                        else -> inspected?.let { file ->
                            PackFacts(file, outlines, showSources = true)
                            val action = panel
                            if (action == DeptPanel.DETAILS) {
                                for (old in inactive.filter { it.id == file.id }) {
                                    DeptButton(stringResource(R.string.dept_enable) + " · " + old.editionLabel(),
                                        { inspected = old; panel = DeptPanel.RESTORE }, "previous_" + old.codeINSEE,
                                        !busy, outlined = true)
                                }
                                DeptButton(stringResource(R.string.dept_disable), { panel = DeptPanel.DISABLE },
                                    "deactivate", !busy, outlined = true)
                            } else {
                                val (notice, label) = when (action) {
                                    DeptPanel.DELETE -> R.string.dept_remove_warning to R.string.dept_remove
                                    DeptPanel.RESTORE -> R.string.dept_reenable to R.string.dept_enable
                                    else -> R.string.dept_disable_warning to R.string.dept_disable
                                }
                                DeptNote(stringResource(notice))
                                DeptButton(stringResource(label), {
                                    lastDownload = emptyList()
                                    when (action) {
                                        DeptPanel.DISABLE -> manager.deactivateEdition(file.id, file.version)
                                        DeptPanel.DELETE -> manager.removeInactive(file.id, file.version)
                                        DeptPanel.RESTORE -> manager.reactivatePack(file.id, file.version)
                                        else -> Unit
                                    }
                                    dismiss()
                                }, "action", !busy)
                            }
                        }
                    }
                    TextButton(onClick = ::dismiss, modifier = Modifier.fillMaxWidth()
                        .testTag(if (changing) "dept_error_close" else "dept_close")) {
                        Text(stringResource(if (plan != null) R.string.dept_cancel else R.string.dept_close), color = c.green)
                    }
                }
            }
        }
    }
}
