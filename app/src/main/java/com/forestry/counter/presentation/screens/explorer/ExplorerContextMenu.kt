package com.forestry.counter.presentation.screens.explorer

import android.content.Context
import com.forestry.counter.domain.model.PlotNumbering
import com.forestry.counter.presentation.screens.forestry.plotLabels
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.R
import com.forestry.counter.data.sync.hierarchy.BusinessReadAccess
import com.forestry.counter.domain.journey.NavigationAccessDecision
import com.forestry.counter.domain.model.SurveyPurpose
import com.forestry.counter.domain.repository.SurveyContextRepository
import com.forestry.counter.presentation.navigation.JourneyNavigation
import com.forestry.counter.presentation.screens.forestry.formatSynthesisDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

internal data class ExplorerChoice(
    val id: String,
    val label: String,
    val detail: String? = null,
    val forestId: String? = null,
    val purpose: SurveyPurpose? = null,
)

private data class SelectedParcel(val choice: ExplorerChoice, val snapshot: BusinessReadAccess.AccessSnapshot)

private data class Catalogue(
    val rows: List<ExplorerChoice> = emptyList(),
    val snapshot: BusinessReadAccess.AccessSnapshot? = null,
    val failed: Boolean = false,
    val expired: Boolean = false,
)

private fun Context.numbered(name: String, format: Int): String =
    if (name.isNotBlank() && name.all(Char::isDigit)) getString(format, name) else name

/** Aucune lecture tant que le menu est fermé. Seule la parcelle choisie charge ses placettes. */
private fun catalogue(
    app: ForestryCounterApplication,
    context: Context,
    category: ExplorerCategory,
    selected: SelectedParcel?,
): Flow<Catalogue> {
    val policy = app.businessReadAccess
    val groups = category == ExplorerCategory.CALCULS
    val forestsOnly = category == ExplorerCategory.PARCELLES
    val summary = category == ExplorerCategory.SYNTHESE
    val parcel = selected?.choice
    val source = when {
        forestsOnly -> app.foretRepository.getAll().map { list ->
            Catalogue(list.filter { it.deletedAt == null }.map { ExplorerChoice(it.foretId, it.nom, it.departement) })
        }
        groups -> app.groupRepository.getAllGroups().map { list ->
            Catalogue(list.map { ExplorerChoice(it.id, it.name) })
        }
        parcel != null -> combine(
            app.parcelleRepository.getParcelleById(parcel.id),
            app.placetteRepository.getPlacettesByParcelle(parcel.id),
            if (summary) app.inventaireSessionRepository.getByParcelle(parcel.id) else flowOf(emptyList()),
        ) { parent, list, sessions ->
            if (parent == null || parent.deletedAt != null || parent.id != parcel.id ||
                (parent.foretId ?: parent.forestId) != parcel.forestId ||
                context.numbered(parent.name, R.string.diag_scope_parcel_number) != parcel.label
            ) return@combine Catalogue(expired = true)
            val (whole, points) = PlotNumbering.partitions(list.filter { it.parcelleId == parcel.id })
            val rows = whole + points
            val labels = plotLabels(context, rows)
            val plots = rows.map { plot -> ExplorerChoice(plot.id, labels.getValue(plot.id).full) }
            if (!summary) return@combine Catalogue(plots)
            val names = plots.associate { it.id to it.label }
            val contexts = app.inventaireSessionRepository as? SurveyContextRepository
            // Le cycle de collecte est partagé. Seule la déclaration du technicien indique la finalité.
            val surveys = sessions.filter { session ->
                session.deletedAt == null && session.parcelleId == parcel.id &&
                    (session.placetteId == null || session.placetteId in names)
            }.sortedByDescending { it.dateDebut }.map { session ->
                val purpose = try {
                    contexts?.getContext(session.sessionId)?.draft?.purpose
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Une finalité illisible ne qualifie pas le relevé et ne masque pas les autres.
                    null
                }
                val label = context.getString(when (purpose) {
                    SurveyPurpose.MARKING -> R.string.survey_preparation_marking
                    SurveyPurpose.INVENTORY -> R.string.survey_preparation_inventory
                    else -> R.string.synthesis_observations
                })
                val revision = context.getString(R.string.synthesis_revision, session.revisionNumber)
                ExplorerChoice(session.sessionId, listOfNotNull(label, names[session.placetteId]).joinToString(" · "),
                    formatSynthesisDate(session.dateDebut) + " · " + revision, purpose = purpose)
            }
            if (surveys.isEmpty() && sessions.any { it.deletedAt == null }) Catalogue(expired = true)
            else Catalogue(surveys.sortedByDescending { it.purpose == SurveyPurpose.MARKING })
        }
        else -> combine(app.parcelleRepository.getAllParcelles(), app.foretRepository.getAll()) { parcels, forests ->
            val names = forests.filter { it.deletedAt == null }.associate { it.foretId to it.nom }
            Catalogue(parcels.filter { it.deletedAt == null }.map { p ->
                val forestId = p.foretId ?: p.forestId
                ExplorerChoice(p.id, context.numbered(p.name, R.string.diag_scope_parcel_number), names[forestId], forestId)
            }.sortedWith(compareBy({ it.detail }, { it.label })))
        }
    }
    return policy.observe(source, Catalogue()) { data, snapshot ->
        if (data.expired || (selected != null && (!policy.isCurrent(selected.snapshot) ||
                !policy.canReadParcelle(selected.choice.id, snapshot)))) return@observe Catalogue(expired = true)
        val allowed = when {
            groups || forestsOnly -> data.rows.filter { policy.canReadForest(it.id, snapshot) }
            parcel != null -> data.rows
            else -> data.rows.filter { policy.canReadParcelle(it.id, snapshot) &&
                (it.forestId == null || policy.canReadForest(it.forestId, snapshot)) }
        }
        Catalogue(allowed, snapshot)
    }.flowOn(Dispatchers.Default).catch { emit(Catalogue(failed = true)) }
}

@Composable
internal fun ExplorerContextMenu(
    app: ForestryCounterApplication,
    access: NavigationAccessDecision,
    category: ExplorerCategory,
    onDismiss: () -> Unit,
    onOpen: (String) -> Unit,
) {
    val context = LocalContext.current
    var parent by remember { mutableStateOf<SelectedParcel?>(null) }
    var chooseForest by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    val selected = parent
    val parcel = selected?.choice
    val action = if (chooseForest) ExplorerCategory.PARCELLES else category
    val groups = action == ExplorerCategory.CALCULS
    val forestsOnly = action == ExplorerCategory.PARCELLES
    val surveys = action == ExplorerCategory.SYNTHESE && parcel != null
    val policy = app.businessReadAccess
    key(action, selected, attempt) {
        val scope = rememberCoroutineScope()
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        val source = remember(app, context) { catalogue(app, context, action, selected) }
        val state by source.collectAsStateWithLifecycle(initialValue = Catalogue())
        val snapshot = state.snapshot?.takeIf(policy::isCurrent)
        var busy by remember { mutableStateOf(false) }
        var stale by remember { mutableStateOf(false) }
        val unavailable = stale || state.expired
        fun open(target: ExplorerCategory, parcelId: String? = null, plotId: String? = null,
                 groupId: String? = null, forestId: String? = null, sessionId: String? = null) {
            val route = JourneyNavigation.explorerRoute(access, target, parcelId, plotId, groupId, forestId, sessionId)
            if (route == null) stale = true else onOpen(route)
        }

        fun verify(row: ExplorerChoice? = null, proceed: (BusinessReadAccess.AccessSnapshot) -> Unit) {
            if (busy || snapshot == null) return
            busy = true
            // Les requêtes Room s’exécutent en arrière-plan. La navigation et le menu restent sur le fil principal.
            scope.launch(Dispatchers.Main.immediate) {
                val allowed = try {
                    // L’action de création exige elle aussi un parent encore présent et autorisé.
                    val fresh = source.first()
                    val exists = if (row == null) fresh.rows.isEmpty() else row in fresh.rows
                    fresh.snapshot != null && exists && policy.revalidate(snapshot)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    false
                } finally {
                    busy = false
                }
                if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return@launch
                if (allowed && policy.isCurrent(snapshot)) proceed(snapshot) else stale = true
            }
        }

        // L'expression libre ne crée ni groupe, ni formule persistante.
        val quick = groups && snapshot != null && state.rows.isEmpty() && !unavailable
        val title = when {
            forestsOnly -> R.string.diag_scope_choose_forest
            groups -> R.string.explorer_group
            surveys -> R.string.explorer_choose_survey
            parcel != null -> R.string.explorer_choose_plot
            else -> R.string.synthesis_choose_parcel
        }
        val fallback = when {
            state.failed || unavailable -> R.string.retry
            groups -> R.string.explorer_quick
            snapshot == null || state.rows.isNotEmpty() -> null
            forestsOnly -> R.string.journey_forests
            surveys -> R.string.explorer_parcel_summary
            parcel != null -> R.string.explorer_open_plots
            else -> R.string.explorer_open_parcels
        }
        val status = when {
            state.failed -> R.string.explorer_read_failed
            unavailable -> R.string.explorer_not_available
            snapshot == null -> R.string.loading
            groups -> R.string.explorer_group_hint
            surveys && state.rows.isEmpty() -> R.string.explorer_no_survey
            state.rows.isNotEmpty() -> null
            forestsOnly -> R.string.forest_list_empty
            parcel != null -> R.string.diag_scope_no_plots
            else -> R.string.parcelles_empty_title
        }
        if (snapshot == null && !state.failed && !unavailable) {
            // La feuille mesure son contenu à la première ouverture. Attendre la liste évite
            // que sa hauteur reste fixée à celle de la ligne de chargement.
            BackHandler(onBack = onDismiss)
            Box(Modifier.fillMaxSize().clickable(onClick = onDismiss), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (quick) {
            LaunchedEffect(Unit) { open(ExplorerCategory.CALCULS) }
        } else ExplorerChoiceSheet(
            title = stringResource(title),
            choices = if (snapshot != null && !unavailable) state.rows else emptyList(),
            subtitle = status?.let { stringResource(it) } ?: parcel?.let { listOfNotNull(it.detail, it.label).joinToString(" · ") },
            secondary = fallback?.let { stringResource(it) },
            onSecondary = {
                when {
                    state.failed || unavailable -> { parent = null; attempt++ }
                    groups -> open(ExplorerCategory.CALCULS)
                    forestsOnly -> open(ExplorerCategory.FORETS)
                    surveys && parcel != null -> verify { open(action, parcel.id) }
                    parcel != null -> verify { open(ExplorerCategory.PLACETTES, parcel.id) }
                    else -> chooseForest = true
                }
            },
            onDismiss = onDismiss,
            onChoose = { row ->
                verify(row) { checked ->
                    when {
                        forestsOnly -> open(action, forestId = row.id)
                        groups -> open(action, groupId = row.id)
                        action == ExplorerCategory.SYNTHESE && parcel != null ->
                            open(action, parcelId = parcel.id, sessionId = row.id)
                        parcel != null -> open(action, parcel.id, row.id)
                        action == ExplorerCategory.ARBRES || action == ExplorerCategory.SYNTHESE ->
                            parent = SelectedParcel(row, checked)
                        else -> open(action, row.id)
                    }
                }
            },
            onBack = if (parcel == null && !chooseForest) null else ({ parent = null; chooseForest = false }),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExplorerChoiceSheet(
    title: String,
    choices: List<ExplorerChoice>,
    onChoose: (ExplorerChoice) -> Unit,
    onDismiss: () -> Unit,
    subtitle: String? = null,
    secondary: String? = null,
    onSecondary: () -> Unit = {},
    onBack: (() -> Unit)? = null,
) {
    var search by remember { mutableStateOf("") }
    val searchable = choices.size > 6
    val shown = remember(choices, search) {
        val query = search.trim()
        if (!searchable || query.isEmpty()) choices else choices.filter {
            it.label.contains(query, ignoreCase = true) || it.detail?.contains(query, ignoreCase = true) == true
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(Modifier.fillMaxWidth().imePadding(), contentPadding = PaddingValues(bottom = 16.dp)) {
            item {
                Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (onBack != null) IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                    Text(title, Modifier.weight(1f).padding(start = 8.dp).semantics { heading() },
                        style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, stringResource(R.string.close)) }
                }
            }
            if (subtitle != null) item {
                Text(subtitle, Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (secondary != null) item {
                FilledTonalButton(onClick = onSecondary, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                    Text(secondary)
                }
            }
            if (searchable) item {
                OutlinedTextField(search, { search = it }, singleLine = true,
                    modifier = Modifier.testTag("explorer_search").fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                    placeholder = { Text(stringResource(R.string.search)) }, shape = MaterialTheme.shapes.large)
            }
            if (choices.isNotEmpty() && shown.isEmpty()) item {
                Text(stringResource(R.string.no_results), Modifier.padding(20.dp))
            }
            items(shown, key = { it.id }) { row ->
                Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { onChoose(row) }
                    .heightIn(min = 60.dp).padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(row.label, style = MaterialTheme.typography.titleSmall)
                        row.detail?.let { Text(it, style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}
