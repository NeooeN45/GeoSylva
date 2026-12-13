package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.forestry.counter.R
import com.forestry.counter.data.sync.hierarchy.BusinessReadAccess
import com.forestry.counter.domain.repository.ForetRepository
import com.forestry.counter.domain.repository.ParcelleRepository
import com.forestry.counter.domain.repository.PlacetteRepository
import com.forestry.counter.domain.repository.TigeRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticScopeScreen(
    foretRepository: ForetRepository,
    parcelleRepository: ParcelleRepository,
    placetteRepository: PlacetteRepository,
    tigeRepository: TigeRepository,
    readAccess: BusinessReadAccess,
    onIbp: (parcelleId: String, placetteId: String) -> Unit,
    onDeperis: (parcelleId: String, placetteId: String) -> Unit,
    onStation: (parcelleId: String) -> Unit,
    onRipisylve: (parcelleId: String) -> Unit,
    onBack: () -> Unit,
) {
    val factory = remember(foretRepository, parcelleRepository, placetteRepository, tigeRepository, readAccess) {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = DiagnosticScopeViewModel(
                foretRepository, parcelleRepository, placetteRepository, tigeRepository, readAccess,
            ) as T
        }
    }
    val model: DiagnosticScopeViewModel = viewModel(factory = factory)
    val state by model.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var opening by remember { mutableStateOf(false) }
    fun open(kind: ScopedDiagnosticKind) {
        if (opening) return
        val displayed = state
        opening = true
        scope.launch {
            try {
                val target = model.resolveTarget(kind, displayed)
                if (target == null) snackbar.showSnackbar(context.getString(R.string.diag_scope_changed))
                else when (kind) {
                    ScopedDiagnosticKind.IBP -> onIbp(target.parcelId, checkNotNull(target.plotId))
                    ScopedDiagnosticKind.DEPERIS -> onDeperis(target.parcelId, checkNotNull(target.plotId))
                    ScopedDiagnosticKind.STATION -> onStation(target.parcelId)
                    ScopedDiagnosticKind.RIPISYLVE -> onRipisylve(target.parcelId)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                snackbar.showSnackbar(context.getString(R.string.diag_scope_changed))
            } finally {
                opening = false
            }
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.diag_scope_title), fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.surface,
    ) { padding ->
        DiagnosticScopeLayout(
            state = state,
            enabled = !opening,
            onChooseForest = model::chooseForest,
            onChooseParcel = model::chooseParcel,
            onChoosePlot = model::choosePlot,
            onOpenDiagnostic = ::open,
            modifier = Modifier.padding(padding),
        )
    }
}
