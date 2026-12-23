package com.forestry.counter.presentation.screens.forestry

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forestry.counter.data.packs.AdministrativeTerritoryCoverage
import com.forestry.counter.data.sync.hierarchy.BusinessReadAccess
import com.forestry.counter.domain.model.Foret
import com.forestry.counter.domain.repository.ForetRepository
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Les anciens groupes conservent leur entrée distincte et ne participent pas au décompte. */
@Composable
fun ForestListScreen(
    foretRepository: ForetRepository,
    businessReadAccess: BusinessReadAccess,
    onNavigateBack: () -> Unit,
    onNavigateToForest: (String) -> Unit,
    onCreateForest: () -> Unit,
    onLegacyGroups: () -> Unit,
    modifier: Modifier = Modifier,
    backgroundEnabled: Boolean = true,
) {
    var retry by remember { mutableIntStateOf(0) }
    val assets = LocalContext.current.applicationContext.assets
    val states = remember(foretRepository, businessReadAccess, assets, retry) {
        flow<ForestListState> {
            // Si le catalogue local manque, les dossiers restent consultables avec leur libellé original.
            val names = try {
                assets.open(AdministrativeTerritoryCoverage.ASSET_PATH).use(AdministrativeTerritoryCoverage::departmentNames)
            } catch (_: IOException) {
                emptyMap()
            } catch (_: IllegalArgumentException) {
                emptyMap()
            }
            val departments = ForestDepartments(names)
            val source: Flow<ForestListState> = foretRepository.getAll().map { ForestListState.Rows(it) }
            emitAll(businessReadAccess.observe(source, ForestListState.Loading) { state, access ->
                if (state is ForestListState.Rows) {
                    val entries = forestListEntries(state.forests, departments) { id ->
                        businessReadAccess.canReadForest(id, access)
                    }
                    ForestListState.Ready(entries, access)
                } else ForestListState.Loading
            })
        }.flowOn(Dispatchers.IO).catch { failure ->
            if (failure is CancellationException) throw failure
            emit(ForestListState.Failed)
        }
    }
    val captured by key(states) { states.collectAsStateWithLifecycle(initialValue = ForestListState.Loading) }
    val ready = (captured as? ForestListState.Ready)?.takeIf { businessReadAccess.isCurrent(it.access) }
    // Ne jamais réutiliser le choix de décor ou le défilement d’un autre compte.
    key(ready?.access?.accountId, ready?.access?.sessionGeneration) {
        val scope = rememberCoroutineScope()
        var actionPending by remember { mutableStateOf(false) }
        var actionFailed by remember { mutableStateOf(false) }

        fun withCapturedAccess(forestId: String? = null, action: () -> Unit) {
            val access = ready?.access ?: return
            if (actionPending || !businessReadAccess.isCurrent(access)) return
            actionPending = true
            actionFailed = false
            scope.launch {
                try {
                    if (forestId != null) {
                        val forest = foretRepository.getById(forestId)
                        if (forest == null || forest.deletedAt != null) {
                            actionFailed = true
                            return@launch
                        }
                    }
                    if (!businessReadAccess.revalidate(access) || !businessReadAccess.isCurrent(access) ||
                        (forestId != null && !businessReadAccess.canReadForest(forestId, access))) return@launch
                    action()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    actionFailed = true
                } finally {
                    actionPending = false
                }
            }
        }

        ForestListContent(
            entries = ready?.entries,
            backgroundEnabled = backgroundEnabled,
            loadFailed = captured is ForestListState.Failed,
            pending = actionPending,
            actionFailed = actionFailed,
            onRetry = { retry++ },
            onBack = onNavigateBack,
            onAdd = { withCapturedAccess(action = onCreateForest) },
            onLegacy = { withCapturedAccess(action = onLegacyGroups) },
            onSelect = { id -> withCapturedAccess(id) { onNavigateToForest(id) } },
            modifier = modifier,
        )
    }
}

private sealed interface ForestListState {
    data object Loading : ForestListState
    data object Failed : ForestListState
    data class Rows(val forests: List<Foret>) : ForestListState
    data class Ready(
        val entries: List<ForestListEntry>,
        val access: BusinessReadAccess.AccessSnapshot,
    ) : ForestListState
}
