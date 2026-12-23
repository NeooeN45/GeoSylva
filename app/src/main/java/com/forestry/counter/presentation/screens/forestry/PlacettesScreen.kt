package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forestry.counter.R
import com.forestry.counter.data.preferences.UserPreferencesManager
import com.forestry.counter.domain.model.Placette
import com.forestry.counter.domain.model.PlotNumberConflict
import com.forestry.counter.domain.model.PlotNumbering
import com.forestry.counter.domain.repository.ForetRepository
import com.forestry.counter.domain.repository.InventaireSessionRepository
import com.forestry.counter.domain.repository.ParcelleRepository
import com.forestry.counter.domain.repository.PlacetteRepository
import com.forestry.counter.presentation.components.AppMiniDialog
import com.forestry.counter.presentation.components.LoadingState
import com.forestry.counter.presentation.utils.rememberHapticFeedback
import com.forestry.counter.presentation.utils.rememberSoundFeedback
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogNotice
import kotlin.math.PI
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Composable
fun PlacettesScreen(
    parcelleId: String,
    placetteRepository: PlacetteRepository,
    parcelleRepository: ParcelleRepository,
    userPreferences: UserPreferencesManager,
    onNavigateToMartelage: (String, String) -> Unit,
    onNavigateBack: () -> Unit,
    onNavigateToMartelageForParcelle: ((String) -> Unit)? = null,
    onNavigateToMap: ((String) -> Unit)? = null,
    onNavigateToDiagnostic: ((String) -> Unit)? = null,
    onNavigateToCreatePlacette: ((String) -> Unit)? = null,
    sessionRepository: InventaireSessionRepository? = null,
    onOpenSessionSynthesis: ((String, String) -> Unit)? = null,
    onOpenFieldJournal: (() -> Unit)? = null,
    forestRepository: ForetRepository? = null,
) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    // Les flux restent soumis aux droits du compte actif.
    val placettesFlow = remember(placetteRepository, parcelleId) { placetteRepository.getPlacettesByParcelle(parcelleId) }
    val placettesState by placettesFlow.collectAsStateWithLifecycle(initialValue = null)
    val placettes = placettesState ?: emptyList<Placette>()
    val parcelleFlow = remember(parcelleRepository, parcelleId) {
        parcelleRepository.getParcelleById(parcelleId).map { Result.success(it) }
    }
    val parcelle by parcelleFlow.collectAsStateWithLifecycle(initialValue = null)
    val forestFlow = remember(forestRepository) { forestRepository?.getAll() ?: flowOf(emptyList()) }
    val forests by forestFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    val hapticEnabled by userPreferences.hapticEnabled.collectAsStateWithLifecycle(initialValue = true)
    val soundEnabled by userPreferences.soundEnabled.collectAsStateWithLifecycle(initialValue = true)
    val hapticIntensity by userPreferences.hapticIntensity.collectAsStateWithLifecycle(initialValue = 2)
    val animationsEnabled by userPreferences.animationsEnabled.collectAsStateWithLifecycle(initialValue = true)
    val backgroundImageEnabled by userPreferences.backgroundImageEnabled.collectAsStateWithLifecycle(initialValue = true)
    val backgroundImageUri by userPreferences.backgroundImageUri.collectAsStateWithLifecycle(initialValue = null)
    val haptic = rememberHapticFeedback()
    val sound = rememberSoundFeedback()

    fun playClickFeedback() {
        if (hapticEnabled) haptic.performWithIntensity(hapticIntensity)
        if (soundEnabled) sound.click()
    }

    var editPlacette by remember(parcelleId) { mutableStateOf<Placette?>(null) }
    var deletePlacette by remember(parcelleId) { mutableStateOf<Placette?>(null) }
    var editName by remember { mutableStateOf("") }
    var editSurfaceM2 by remember { mutableStateOf("") }
    var editRayonM by remember { mutableStateOf("") }
    var editType by remember { mutableStateOf("CIRC") }
    var saving by remember(parcelleId) { mutableStateOf(false) }
    var editError by remember(parcelleId) { mutableStateOf<Int?>(null) }

    if (placettesState == null || parcelle == null) {
        LoadingState(stringResource(R.string.loading))
        return
    }
    val parent = parcelle?.getOrNull()?.takeIf { it.id == parcelleId && it.deletedAt == null }
    if (parent == null) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp)) {
            ParcelHeader(stringResource(R.string.plots_unavailable), false, onNavigateBack, R.string.placettes_title, "placettes_")
        }
        return
    }
    val forest = forests.firstOrNull { it.foretId == (parent.foretId ?: parent.forestId) && it.deletedAt == null }
    val background = departmentBackdrop(forest?.departement)
    LaunchedEffect(placettes, editPlacette, deletePlacette) {
        fun present(id: String?) = placettes.any { it.id == id && it.parcelleId == parent.id && it.deletedAt == null }
        if (!present(editPlacette?.id)) editPlacette = null
        if (!present(deletePlacette?.id)) deletePlacette = null
    }
    Box(Modifier.fillMaxSize()) {
        PlacetteListContent(
            parent = parent, forestName = forest?.nom, rows = placettes,
            background = if (backgroundImageEnabled) backgroundImageUri ?: background else null,
            onBack = { playClickFeedback(); onNavigateBack() },
            onAdd = { playClickFeedback(); onNavigateToCreatePlacette?.invoke(parcelleId) },
            onMap = onNavigateToMap?.let { navigate -> { playClickFeedback(); navigate(parcelleId) } },
            onJournal = onOpenFieldJournal,
            onSynthesis = onNavigateToMartelageForParcelle?.let { navigate -> { playClickFeedback(); navigate(parcelleId) } },
            onOpen = { playClickFeedback(); onNavigateToMartelage(parcelleId, it.id) },
            onEdit = { pl ->
                playClickFeedback()
                editError = null
                editName = pl.name.orEmpty()
                editSurfaceM2 = pl.surfaceM2?.toString().orEmpty()
                editRayonM = pl.rayonM?.toString().orEmpty()
                editType = pl.type ?: "CIRC"
                editPlacette = pl
            },
            onDelete = { playClickFeedback(); deletePlacette = it },
        )
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 110.dp))
    }

    if (editPlacette != null) {
        AppMiniDialog(
            onDismissRequest = { if (!saving) editPlacette = null },
            confirmEnabled = !saving,
            animationsEnabled = animationsEnabled,
            icon = Icons.Default.Edit,
            title = stringResource(if (editPlacette?.type == "ENTIRE_PARCEL") R.string.plots_edit_survey else R.string.plots_edit),
            confirmText = stringResource(R.string.save),
            dismissText = stringResource(R.string.cancel),
            onConfirm = {
                val p = editPlacette ?: return@AppMiniDialog
                val newSurface = editSurfaceM2.replace(',', '.').toDoubleOrNull()
                val newRayon = editRayonM.replace(',', '.').toDoubleOrNull()
                val hasMappedGeometry = p.type == "ENTIRE_PARCEL" || p.type == "HEX" ||
                    p.samplingPlanJson != null || p.footprintGeoJson != null
                val retainedRadius = newRayon?.takeIf { it.isFinite() && it > 0.0 && (PI * it * it).isFinite() } ?: p.rayonM
                val retainedType = if (hasMappedGeometry) p.type else editType.ifBlank { p.type }
                val retainedArea = when {
                    hasMappedGeometry -> p.surfaceM2
                    retainedType == "CIRC" && retainedRadius != p.rayonM -> retainedRadius?.let { PI * it * it }
                    retainedType == "CIRC" -> p.surfaceM2
                    else -> newSurface?.takeIf { it.isFinite() && it > 0.0 } ?: p.surfaceM2
                }
                if (saving) return@AppMiniDialog
                saving = true
                scope.launch {
                    try {
                        placetteRepository.updatePlacette(
                            p.copy(
                                name = editName.trim().ifBlank { null },
                                surfaceM2 = retainedArea,
                                rayonM = if (hasMappedGeometry) p.rayonM else retainedRadius,
                                type = retainedType,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                        editPlacette = null
                    } catch (failure: CancellationException) {
                        throw failure
                    } catch (_: PlotNumberConflict) {
                        editError = R.string.plots_duplicate
                        return@launch
                    } catch (_: Exception) {
                        editError = R.string.plots_failed
                        return@launch
                    } finally {
                        saving = false
                    }
                    val label = if (p.type == "ENTIRE_PARCEL") R.string.plots_survey_saved else R.string.placette_updated
                    snackbar.showSnackbar(context.getString(label))
                }
            }
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val nameLabel = stringResource(R.string.name)
                Text(nameLabel, style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = editName,
                    onValueChange = { editName = it; editError = null },
                    enabled = !saving, isError = editError != null,
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = nameLabel },
                    singleLine = true
                )
                editError?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                if (editPlacette?.type != "ENTIRE_PARCEL") {
                    val effective = PlotNumbering.editedName(editPlacette?.name, editName)
                    if (effective != null && effective != editName.trim()) {
                        Text(stringResource(R.string.plots_retained_name, effective), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (editPlacette?.let { it.type == "ENTIRE_PARCEL" || it.type == "HEX" ||
                        it.samplingPlanJson != null || it.footprintGeoJson != null } == true) {
                    GeoDialogNotice {
                        Text(stringResource(if (editPlacette?.type == "ENTIRE_PARCEL")
                            R.string.plot_whole_edit_hint else R.string.plot_geometric_edit_hint))
                    }
                } else {
                OutlinedTextField(
                    value = editSurfaceM2,
                    onValueChange = { txt -> editSurfaceM2 = txt.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                    label = { Text(stringResource(R.string.placette_surface_m2)) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = editType != "CIRC",
                    singleLine = true,
                    suffix = { Text(stringResource(R.string.unit_m2)) }
                )
                OutlinedTextField(
                    value = editRayonM,
                    onValueChange = { txt -> editRayonM = txt.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                    label = { Text(stringResource(R.string.placette_rayon_m)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    suffix = { Text(stringResource(R.string.unit_m)) }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("CIRC" to stringResource(R.string.sampling_mode_circular), "FIXED_AREA" to stringResource(R.string.sampling_mode_fixed_area)).forEach { (key, label) ->
                        FilterChip(
                            selected = editType == key,
                            onClick = { editType = key },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                }
            }
        }
    }

    if (deletePlacette != null) {
        val p = deletePlacette ?: return
        val survey = p.type == "ENTIRE_PARCEL"
        val current = placettes.filter { it.parcelleId == parent.id && it.deletedAt == null }
        val label = plotLabels(context, current)[p.id]?.full ?: return
        AppMiniDialog(
            onDismissRequest = { if (!saving) deletePlacette = null },
            confirmEnabled = !saving,
            animationsEnabled = animationsEnabled,
            icon = Icons.Default.Delete,
            title = stringResource(if (survey) R.string.plots_delete_survey else R.string.delete_placette_title),
            description = stringResource(if (survey) R.string.plots_delete_info else R.string.delete_placette_confirm_name_format,
                label),
            warning = stringResource(R.string.plots_delete_warning),
            confirmText = stringResource(R.string.delete),
            dismissText = stringResource(R.string.cancel),
            confirmIsDestructive = true,
            onConfirm = {
                if (saving) return@AppMiniDialog
                saving = true
                scope.launch {
                    val message = try {
                        placetteRepository.deletePlacette(p.id)
                        if (survey) R.string.plots_survey_deleted else R.string.placette_deleted
                    } catch (failure: CancellationException) {
                        throw failure
                    } catch (_: Exception) {
                        R.string.plots_failed
                    } finally {
                        saving = false
                        deletePlacette = null
                    }
                    snackbar.showSnackbar(context.getString(message))
                }
            }
        )
    }
}
