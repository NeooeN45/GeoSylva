package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.domain.model.*
import android.app.Activity
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.stringResource
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.domain.field.FieldTarget
import com.forestry.counter.domain.field.FieldTargetKind
import com.forestry.counter.presentation.navigation.JourneyNavigation
import com.forestry.counter.presentation.navigation.Screen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@Composable
fun ForestDetailScreen(
    viewModel: ForestDetailViewModel,
    app: ForestryCounterApplication,
    onNavigateBack: () -> Unit,
    onDeleted: () -> Unit,
    navigate: (String) -> Unit,
    navigateToTab: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val current = state as? ForestDetailUiState.Success
    val scope = rememberCoroutineScope()
    ForestStyles {
        if (current == null || !viewModel.isCurrentState(current)) {
            Box(Modifier.fillMaxSize().background(inkSet.page), contentAlignment = Alignment.Center) {
                if (state == ForestDetailUiState.Loading) CircularProgressIndicator()
                else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Ce dossier n’est plus disponible.", color = inkSet.ink)
                    ForestButton("Retour", action = onNavigateBack)
                }
            }
        } else {
            val a = current.accessSnapshot
            key(current.foret.foretId, a?.sessionGeneration, a?.ownershipEpoch) {
                ForestContent(viewModel, app, current, onNavigateBack, navigate, navigateToTab) { original, edited, finish ->
                    scope.launch {
                        val result = if (edited == null) viewModel.removeDetails(original) else viewModel.saveDetails(original, edited)
                        if (result == ForestSaveResult.OK && edited == null) onDeleted() else finish(result)
                    }
                }
            }
        }
    }
}

private data class EditRequest(val item: ForestDetailUiState.Success, val page: ForestEditPage)

@Composable
private fun ForestContent(
    vm: ForestDetailViewModel, app: ForestryCounterApplication, state: ForestDetailUiState.Success,
    back: () -> Unit, navigate: (String) -> Unit, switchMain: (String) -> Unit,
    write: (ForestDetailUiState.Success, Foret?, (ForestSaveResult) -> Unit) -> Unit,
) {
    val view = LocalView.current
    DisposableEffect(view) {
        val bars = (view.context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view) }
        val original = bars?.isAppearanceLightStatusBars
        bars?.isAppearanceLightStatusBars = false
        onDispose { if (original != null) bars.isAppearanceLightStatusBars = original }
    }
    val forest = state.foret
    val id = forest.foretId
    val scope = rememberCoroutineScope()
    val messages = remember { SnackbarHostState() }
    fun tell(message: String) { scope.launch { messages.showSnackbar(message) } }
    var tab by rememberSaveable(id) { mutableStateOf(ForestTab.SUMMARY) }
    var selected by rememberSaveable(id) { mutableStateOf<String?>(null) }
    var edit by remember { mutableStateOf<EditRequest?>(null) }
    var info by remember { mutableStateOf<Parcelle?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    val profession by app.userPreferences.userProfession.collectAsStateWithLifecycle(initialValue = null)
    val destinations = JourneyNavigation.tabs(JourneyNavigation.access(profession))
    val observed = remember(state, refresh) {
        app.observeForestDossier(state).map { Result.success(it) }.catch { emit(Result.failure(it)) }
    }
    val result = key(observed) { observed.collectAsStateWithLifecycle(initialValue = null).value }
    val data = result?.getOrNull()
    val parcel = data?.parcels?.firstOrNull { it.parcel.id == selected } ?: data?.parcels?.firstOrNull()
    fun go(route: String, parcelId: String? = null) {
        val snapshot = state.accessSnapshot ?: return
        scope.launch {
            val allowed = try {
                vm.stillAvailable(state) && (parcelId == null ||
                    (state.parcelles.any { it.id == parcelId } && app.businessReadAccess.canReadParcelle(parcelId, snapshot)))
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { false }
            if (allowed) navigate(route) else tell("Accès modifié. Rouvrez ce dossier.")
        }
    }
    fun journal() = go(Screen.FieldJournal.createRoute(FieldTarget(FieldTargetKind.FOREST, id)))
    fun openSurvey(survey: ForestSurvey) {
        val session = survey.session
        val pid = session.parcelleId
        go(session.placetteId?.let { Screen.Martelage.forPlacette(pid, it, session.sessionId) }
            ?: Screen.Martelage.forParcelle(pid, session.sessionId), pid)
    }
    fun choose(which: ForestParcel, destination: ForestTab) {
        selected = which.parcel.id
        tab = destination
    }
    fun showPlots(item: ForestParcel) = go(Screen.Placettes.createRoute(item.parcel.id), item.parcel.id)
    fun openEditor(page: ForestEditPage) { edit = EditRequest(state, page) }
    val files = rememberForestFiles(app, vm, state, ::tell)
    var full by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(full) { full = false }
    val compactMap = tab == ForestTab.MAP && full
    Box(Modifier.fillMaxSize().background(inkSet.page)) {
        Column(Modifier.fillMaxSize()) {
            if (!compactMap) ForestHeader(forest, data?.management, tab, back, { openEditor(ForestEditPage.MENU) }) { tab = it }
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                when {
                    result == null -> CircularProgressIndicator(color = inkSet.green.text)
                    data == null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Chargement du dossier interrompu.", color = inkSet.ink)
                        ForestButton("Réessayer") { refresh++ }
                    }
                    tab == ForestTab.MAP -> ForestMapTab(data, parcel, full, { full = !full },
                        { selected = it.parcel.id }, { info = it.parcel })
                    else -> key(tab) {
                        val scroll = rememberScrollState()
                        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            when (tab) {
                                ForestTab.SUMMARY -> ForestOverview(data, forest, parcel,
                                    { choose(it, ForestTab.MAP) }, { choose(it, ForestTab.PARCELS) },
                                    { survey ->
                                        val session = survey.session
                                        val plot = session.placetteId
                                        if (plot == null) openSurvey(survey)
                                        else go(Screen.PlacetteDetail.createRoute(session.parcelleId, plot), session.parcelleId)
                                    },
                                    { openEditor(ForestEditPage.CONTACTS) }, { tab = ForestTab.PARCELS },
                                    { openEditor(ForestEditPage.MANAGEMENT) })
                                ForestTab.PARCELS -> ForestParcelList(data, parcel, { selected = it.parcel.id },
                                    { choose(it, ForestTab.MAP) }, ::showPlots, { info = it.parcel },
                                    { go(Screen.PlacetteDetail.createRoute(it.parcelleId, it.id), it.parcelleId) })
                                ForestTab.DOCUMENTS -> ForestDocumentsTab(forest, data, files, ::openSurvey,
                                    { openEditor(ForestEditPage.MANAGEMENT) })
                                ForestTab.HISTORY -> ForestHistory(forest, data, files, ::openSurvey, ::journal,
                                    { openEditor(ForestEditPage.RECORD) })
                                ForestTab.MAP -> Unit
                            }
                        }
                    }
                }
            }
            if (!compactMap) {
                HorizontalDivider(color = inkSet.line)
                Row(Modifier.fillMaxWidth().background(inkSet.card).navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val button = Modifier.weight(1f).heightIn(min = 52.dp)
                    when {
                        tab == ForestTab.DOCUMENTS -> ForestButton("Ajouter un document", button,
                            Icons.Outlined.AttachFile, enabled = !files.busy, action = files.add)
                        tab == ForestTab.HISTORY -> ForestButton("Ouvrir le carnet terrain", button, Icons.AutoMirrored.Outlined.MenuBook, action = ::journal)
                        tab == ForestTab.MAP && parcel != null -> ForestButton("Voir les placettes", button, Icons.Outlined.MyLocation) { showPlots(parcel) }
                        else -> ForestButton("Ajouter une parcelle", button, Icons.Outlined.Add) { go(Screen.CreateParcelle.createRoute(id)) }
                    }
                    Box {
                        var show by remember { mutableStateOf(false) }
                        IconButton({ show = true }, Modifier.size(52.dp).background(inkSet.quiet, CircleShape)) {
                            Icon(Icons.Outlined.Apps, "Menu principal", tint = inkSet.green.text)
                        }
                        DropdownMenu(show, { show = false }, containerColor = inkSet.card) {
                            destinations.forEach { item ->
                                DropdownMenuItem(text = { Text(stringResource(item.labelRes)) },
                                    leadingIcon = { Icon(item.unselectedIcon, null) },
                                    onClick = { show = false; if (vm.isCurrentState(state)) switchMain(item.route) })
                            }
                        }
                    }
                }
            }
        }
        SnackbarHost(messages, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 74.dp))
    }
    edit?.let { request ->
        ForestEditor(request.item, data, request.page, { edit = null }) { updated, done ->
            write(request.item, updated) { response ->
                if (response == ForestSaveResult.OK) {
                    edit = null
                    tell("Modifications enregistrées")
                } else done(response)
            }
        }
    }
    info?.let { original ->
        val item = data?.parcels?.find { it.parcel.id == original.id }
        if (item != null) {
            var busy by remember { mutableStateOf(false) }
            var error by remember { mutableStateOf<String?>(null) }
            val stationFlow = remember(original.id) {
                app.stationEnvironnementaleRepository.getByParcelle(original.id)
                    .catch { failure -> if (failure is CancellationException) throw failure }
            }
            val station by stationFlow.collectAsStateWithLifecycle(initialValue = null)
            ParcelInfoDialog(original, forest, forest.nom, PlotSummary(item.count, item.plots.size - item.count),
                profession == "forestier_onf", station = station?.takeIf { it.parcelleId == original.id }, busy = busy, error = error,
                dismiss = { if (!busy) info = null }, save = { updated ->
                    if (!busy) {
                        busy = true
                        scope.launch {
                            try {
                                check(updated.id == original.id && updated.foretId == original.foretId && updated.forestId == original.forestId)
                                check(app.parcelleRepository.getParcelleById(original.id).first() == original &&
                                    vm.stillAvailable(state) && state.accessSnapshot?.let { app.businessReadAccess.canReadParcelle(original.id, it) } == true)
                                if (updated != original) app.parcelleRepository.updateParcelle(updated.copy(updatedAt = System.currentTimeMillis()))
                                info = null
                            } catch (e: CancellationException) { throw e }
                            catch (_: Exception) { error = "Enregistrement impossible. Rouvrez la parcelle." }
                            finally { busy = false }
                        }
                    }
                })
        }
    }
}
