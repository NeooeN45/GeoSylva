package com.forestry.counter.presentation.screens.forestry

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.EmojiNature
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.pluralStringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.scale
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import android.widget.ImageView
import android.net.Uri
import com.forestry.counter.domain.model.Parcelle
import com.forestry.counter.domain.model.Foret
import com.forestry.counter.domain.repository.ParcelleRepository
import com.forestry.counter.domain.repository.PlacetteRepository
import com.forestry.counter.domain.repository.TigeRepository
import com.forestry.counter.domain.repository.InventaireSessionRepository
import com.forestry.counter.data.preferences.UserPreferencesManager
import com.forestry.counter.presentation.components.AppMiniDialog
import com.forestry.counter.presentation.components.LoadingState
import com.forestry.counter.presentation.components.TipCard
import com.forestry.counter.presentation.utils.localizeDefaultName
import com.forestry.counter.presentation.utils.rememberHapticFeedback
import com.forestry.counter.presentation.utils.rememberSoundFeedback
import com.forestry.counter.presentation.utils.StaggerEntrance
import com.forestry.counter.domain.repository.GroupRepository
import com.forestry.counter.data.packs.AdministrativeTerritoryCoverage
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import com.forestry.counter.R
import android.os.Build
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun ParcellesScreen(
    forestId: String?,
    groupRepository: GroupRepository,
    parcelleRepository: ParcelleRepository,
    placetteRepository: PlacetteRepository,
    tigeRepository: TigeRepository,
    userPreferences: UserPreferencesManager,
    onNavigateToPlacettes: (String) -> Unit,
    onNavigateBack: (() -> Unit)? = null,
    onNavigateToMartelage: ((String) -> Unit)? = null,
    onNavigateToMap: (() -> Unit)? = null,
    onNavigateToDiagnostic: ((String) -> Unit)? = null,
    onNavigateToIbp: ((String) -> Unit)? = null,
    onNavigateToCreateParcelle: ((String) -> Unit)? = null,
    sessionRepository: InventaireSessionRepository? = null,
    onOpenSessionSynthesis: ((String, String) -> Unit)? = null,
    managedForest: Foret? = null,
    managedParcelles: List<Parcelle>? = null,
    onNavigateToForestDetails: (() -> Unit)? = null,
    canUseManagedState: () -> Boolean = { true },
    validateManagedState: suspend () -> Boolean = { true },
    onOpenFieldJournal: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val parcellesFlow = remember(parcelleRepository, forestId, managedForest != null) {
        // Canonical management receives forest and parcels in the same guarded publication.
        if (managedForest != null) kotlinx.coroutines.flow.flowOf(emptyList())
        else if (forestId != null) parcelleRepository.getParcellesByForest(forestId) else parcelleRepository.getAllParcelles()
    }
    val parcellesState by parcellesFlow.collectAsStateWithLifecycle(initialValue = null)
    val parcelles = managedParcelles ?: parcellesState ?: emptyList<Parcelle>()

    var editParcelle by remember { mutableStateOf<Parcelle?>(null) }
    var deleteParcelle by remember { mutableStateOf<Parcelle?>(null) }
    val group by remember(groupRepository, forestId, managedForest != null) {
        if (managedForest == null && forestId != null) groupRepository.getGroupById(forestId)
        else kotlinx.coroutines.flow.flowOf(null)
    }.collectAsStateWithLifecycle(initialValue = null)

    var showRenameProjectDialog by remember { mutableStateOf(false) }
    var renameProjectName by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf(ParcelleSort.NAME) }

    val hapticEnabled by userPreferences.hapticEnabled.collectAsStateWithLifecycle(initialValue = true)
    val soundEnabled by userPreferences.soundEnabled.collectAsStateWithLifecycle(initialValue = true)
    val hapticIntensity by userPreferences.hapticIntensity.collectAsStateWithLifecycle(initialValue = 2)
    val animationsEnabled by userPreferences.animationsEnabled.collectAsStateWithLifecycle(initialValue = true)
    val pressScale by userPreferences.pressScale.collectAsStateWithLifecycle(initialValue = 0.96f)
    val animDurationShort by userPreferences.animDurationShort.collectAsStateWithLifecycle(initialValue = 140)
    val backgroundImageEnabled by userPreferences.backgroundImageEnabled.collectAsStateWithLifecycle(initialValue = false)
    val backgroundImageUri by userPreferences.backgroundImageUri.collectAsStateWithLifecycle(initialValue = null)
    val haptic = rememberHapticFeedback()
    val sound = rememberSoundFeedback()

    fun playClickFeedback() {
        if (hapticEnabled) haptic.performWithIntensity(hapticIntensity)
        if (soundEnabled) sound.click()
    }
    var busy by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    fun beginEdit(parcel: Parcelle) {
        if (!canUseManagedState() || busy) return
        playClickFeedback()
        errorMessage = null
        editParcelle = parcel
    }

    suspend fun stillAvailable(parcel: Parcelle): Boolean {
        if (!validateManagedState()) return false
        val current = parcelleRepository.getParcelleById(parcel.id).firstOrNull() ?: return false
        return current == parcel && current.deletedAt == null && canUseManagedState()
    }


    fun addParcelle() {
        if (!canUseManagedState()) return
        if (managedForest != null) {
            if (onNavigateToCreateParcelle != null && forestId != null) {
                playClickFeedback()
                onNavigateToCreateParcelle(forestId)
            }
            return
        }
        playClickFeedback()
        scope.launch {
            if (!validateManagedState()) return@launch
            val id = UUID.randomUUID().toString()
            val defaultName = context.getString(R.string.parcelle_default_name_format, parcelles.size + 1)
            parcelleRepository.insertParcelle(
                Parcelle(
                    id = id,
                    forestId = forestId,
                    name = defaultName,
                    surfaceHa = null,
                    shape = null,
                    slopePct = null,
                    aspect = null,
                    access = null,
                    altitudeM = null,
                    objectifType = null,
                    objectifVal = null,
                    tolerancePct = null,
                    samplingMode = "CIRCULAR",
                    sampleAreaM2 = 2000.0,
                    targetSpeciesCsv = null,
                    srid = null,
                    remarks = null
                )
            )
            snackbar.showSnackbar(context.getString(R.string.parcelle_added))
        }
    }

    if ((managedForest == null && parcellesState == null) || !canUseManagedState()) {
        LoadingState("Chargement des parcelles…")
        return
    }

    if (managedForest != null) {
        val background = departmentBackdrop(managedForest.departement)
        // Chaque ligne visible observe ses propres placettes via le dépôt soumis aux droits du compte.
        val counts: (String) -> Flow<PlotSummary> = remember(placetteRepository, managedForest.foretId) {
            { id ->
                placetteRepository.getPlacettesByParcelle(id)
                    .map { rows ->
                        val active = rows.filter { it.deletedAt == null && it.parcelleId == id }
                        val whole = active.count { it.type == "ENTIRE_PARCEL" }
                        PlotSummary(active.size - whole, whole)
                    }
                    .catch { failure ->
                        if (failure is CancellationException) throw failure
                        emit(PlotSummary(0))
                    }
            }
        }
        Box(Modifier.fillMaxSize()) {
            key(managedForest.foretId) {
                ParcelListContent(
                    title = managedForest.nom,
                    parcels = parcelles,
                    background = if (backgroundImageEnabled) backgroundImageUri ?: background else null,
                    plotCounts = counts, onBack = { onNavigateBack?.invoke() }, onAdd = { addParcelle() },
                    onMap = { playClickFeedback(); onNavigateToMap?.invoke() },
                    onJournal = onOpenFieldJournal,
                    onSynthesis = { playClickFeedback(); onNavigateToMartelage?.invoke(managedForest.foretId) },
                    onDetails = { playClickFeedback(); onNavigateToForestDetails?.invoke() },
                    onOpen = { p -> playClickFeedback(); onNavigateToPlacettes(p.id) },
                    onEdit = { beginEdit(it) },
                    onDelete = { p ->
                        if (canUseManagedState() && !busy) {
                            playClickFeedback()
                            deleteParcelle = p
                        }
                    },
                )
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 174.dp))
        }
    } else Box(modifier = Modifier.fillMaxSize()) {
        if (backgroundImageEnabled) {
            val uriString = backgroundImageUri
            if (uriString != null) {
                val uri = remember(uriString) { Uri.parse(uriString) }
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        ImageView(context).apply {
                            scaleType = ImageView.ScaleType.CENTER_CROP
                        }
                    },
                    update = { imageView ->
                        imageView.setImageURI(uri)
                    }
                )
            } else {
                Image(
                    painter = painterResource(id = R.drawable.forest_background),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
        }

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbar) },
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                stringResource(R.string.parcelles_title),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleLarge
                            )
                            val subtitle = group?.name?.takeIf { it.isNotBlank() }
                                ?: pluralStringResource(R.plurals.parcel_list_count, parcelles.size, parcelles.size)
                            val full = if (group?.name?.isNotBlank() == true) {
                                "$subtitle · ${pluralStringResource(R.plurals.parcel_list_count, parcelles.size, parcelles.size)}"
                            } else subtitle
                            Text(
                                full,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    navigationIcon = {
                        if (onNavigateBack != null) {
                            IconButton(onClick = {
                                playClickFeedback()
                                onNavigateBack()
                            }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back)) }
                        }
                    },
                    actions = {
                        onOpenFieldJournal?.let { open ->
                            com.forestry.counter.presentation.screens.field.FieldJournalButton(open)
                        }
                        if (onNavigateToForestDetails != null) {
                            TextButton(onClick = {
                                if (canUseManagedState()) onNavigateToForestDetails()
                            }) {
                                Text(stringResource(R.string.forest_management_details))
                            }
                        }
                        if (onNavigateToMap != null) {
                            IconButton(onClick = {
                                playClickFeedback()
                                onNavigateToMap()
                            }) {
                                Icon(Icons.Default.Map, contentDescription = stringResource(R.string.map_view))
                            }
                        }
                        if (forestId != null) {
                            IconButton(onClick = {
                                playClickFeedback()
                                renameProjectName = group?.name ?: ""
                                showRenameProjectDialog = true
                            }) {
                                Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.rename_project))
                            }
                        }
                        if (forestId != null && onNavigateToMartelage != null) {
                            IconButton(onClick = {
                                playClickFeedback()
                                onNavigateToMartelage(forestId)
                            }) {
                                Icon(Icons.Default.Straighten, contentDescription = stringResource(R.string.martelage_synthesis_title))
                            }
                        }
                    }
                )
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = {
                        if (onNavigateToCreateParcelle != null && forestId != null) {
                            onNavigateToCreateParcelle(forestId)
                        } else addParcelle()
                    },
                    modifier = Modifier.offset(x = 8.dp),
                ) {
                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.create_parcelle))
                }
            },
            containerColor = Color.Transparent
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                val displayedParcelles = remember(parcelles, sortMode) {
                    when (sortMode) {
                        ParcelleSort.NAME -> parcelles.sortedBy { it.name.lowercase() }
                        ParcelleSort.SURFACE -> parcelles.sortedWith(
                            compareByDescending<Parcelle> { it.surfaceHa ?: Double.NEGATIVE_INFINITY }
                                .thenBy { it.name.lowercase() }
                        )
                        ParcelleSort.UPDATED_AT -> parcelles.sortedWith(
                            compareByDescending<Parcelle> { it.updatedAt }
                                .thenBy { it.name.lowercase() }
                        )
                    }
                }

                Crossfade(
                    targetState = parcelles.isEmpty(),
                    animationSpec = if (animationsEnabled) {
                        tween(durationMillis = 220, easing = FastOutSlowInEasing)
                    } else {
                        tween(durationMillis = 0)
                    },
                    label = "parcellesCrossfade"
                ) { isEmpty ->
                    if (isEmpty) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(stringResource(R.string.parcelles_empty_title), style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                stringResource(R.string.parcelles_empty_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(onClick = { addParcelle() }) {
                                Text(stringResource(R.string.create_parcelle))
                            }
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .weight(1f),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Tri compact en chips discrets en tête de liste
                                item {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        shape = RoundedCornerShape(12.dp),
                                        tonalElevation = 1.dp
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Filled.Sort,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                            )
                                            ParcelleSort.entries.forEach { mode ->
                                                val label = when (mode) {
                                                    ParcelleSort.NAME -> stringResource(R.string.sort_by_name)
                                                    ParcelleSort.SURFACE -> stringResource(R.string.sort_by_surface)
                                                    ParcelleSort.UPDATED_AT -> stringResource(R.string.sort_by_last_update)
                                                }
                                                FilterChip(
                                                    selected = sortMode == mode,
                                                    onClick = { sortMode = mode },
                                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                                    modifier = Modifier.height(28.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                item {
                                    TipCard(
                                        tipKey = "parcelles_tip",
                                        title = stringResource(R.string.tip_parcelles_title),
                                        message = stringResource(R.string.tip_parcelles_msg)
                                    )
                                }
                                itemsIndexed(displayedParcelles, key = { _, p -> p.id }) { idx, p ->
                                    StaggerEntrance(index = idx, staggerMs = 50) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ParcelleCard(
                                        parcelle = p,
                                        animationsEnabled = animationsEnabled,
                                        pressScale = pressScale,
                                        animDurationShort = animDurationShort,
                                        onClick = {
                                            playClickFeedback()
                                            onNavigateToPlacettes(p.id)
                                        },
                                        onEdit = { beginEdit(p) },
                                        onDelete = {
                                            playClickFeedback()
                                            deleteParcelle = p
                                        },
                                        modifier = if (animationsEnabled) Modifier.animateItemPlacement() else Modifier
                                    )
                                    }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editParcelle?.let { parcel ->
        if (parcelles.none { it.id == parcel.id && it.foretId == parcel.foretId && it.deletedAt == null }) {
            LaunchedEffect(parcel.id) { editParcelle = null }
            return@let
        }
        key(parcel.id, parcel.foretId) {
            val profession by userPreferences.userProfession.collectAsStateWithLifecycle(initialValue = null)
            val application = context.applicationContext as? com.forestry.counter.ForestryCounterApplication
            val stationFlow = remember(parcel.id, application) {
                application?.stationEnvironnementaleRepository?.getByParcelle(parcel.id)
                    ?.catch { failure -> if (failure is CancellationException) throw failure }
                    ?: kotlinx.coroutines.flow.flowOf(null)
            }
            val station by stationFlow.collectAsStateWithLifecycle(initialValue = null)
            val summary = remember(parcel.id, placetteRepository) {
                placetteRepository.getPlacettesByParcelle(parcel.id).map { rows ->
                    val active = rows.filter { it.deletedAt == null && it.parcelleId == parcel.id }
                    val whole = active.count { it.type == "ENTIRE_PARCEL" }
                    PlotSummary(active.size - whole, whole)
                }.catch { failure -> if (failure is CancellationException) throw failure }
            }
            val count by summary.collectAsStateWithLifecycle(initialValue = null)
            ParcelInfoDialog(
                parcel, managedForest, managedForest?.nom ?: group?.name, count, profession == "forestier_onf",
                station = station?.takeIf { it.parcelleId == parcel.id },
                busy = busy, error = errorMessage, dismiss = { if (!busy) editParcelle = null },
                save = save@{ updated ->
                    if (busy) return@save
                    busy = true
                    errorMessage = null
                    scope.launch {
                        try {
                            if (!stillAvailable(parcel)) {
                                editParcelle = null
                                snackbar.showSnackbar(context.getString(R.string.parcel_list_unavailable))
                                return@launch
                            }
                            if (updated != parcel) {
                                parcelleRepository.updateParcelle(updated.copy(updatedAt = System.currentTimeMillis()))
                            }
                            editParcelle = null
                            busy = false
                            if (updated != parcel) snackbar.showSnackbar(context.getString(R.string.parcelle_updated))
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            errorMessage = context.getString(R.string.parcel_list_failed)
                        } finally {
                            busy = false
                        }
                    }
                },
            )
        }
    }

    val p = deleteParcelle
    if (p != null) {
        AppMiniDialog(
            onDismissRequest = { if (!busy) deleteParcelle = null },
            confirmEnabled = !busy,
            animationsEnabled = animationsEnabled,
            icon = Icons.Default.Delete,
            title = stringResource(R.string.delete_parcelle_title),
            description = stringResource(R.string.delete_parcelle_confirm_format, p.name),
            warning = stringResource(R.string.plots_parcel_warning),
            confirmText = stringResource(R.string.delete),
            dismissText = stringResource(R.string.cancel),
            confirmIsDestructive = true,
            onConfirm = {
                if (busy) return@AppMiniDialog
                busy = true
                scope.launch {
                    val message = try {
                        if (!stillAvailable(p)) R.string.parcel_list_unavailable
                        else {
                            // Le dépôt conserve la vérification des sessions actives et la suppression atomique.
                            parcelleRepository.deleteParcelle(p.id)
                            R.string.parcelle_deleted
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        if (failure.message == "MARTELAGE_ACTIVE_PARCEL_DELETE_REFUSED") R.string.parcel_list_delete_blocked
                        else R.string.parcel_list_failed
                    } finally {
                        deleteParcelle = null
                        busy = false
                    }
                    snackbar.showSnackbar(context.getString(message))
                }
            }
        )
    }

    if (showRenameProjectDialog && forestId != null) {
        AppMiniDialog(
            onDismissRequest = { showRenameProjectDialog = false },
            animationsEnabled = animationsEnabled,
            icon = Icons.Default.Edit,
            title = stringResource(R.string.rename_project),
            confirmText = stringResource(R.string.save),
            dismissText = stringResource(R.string.cancel),
            onConfirm = {
                val newName = renameProjectName.trim()
                if (newName.isNotBlank()) {
                    scope.launch {
                        val current = group
                        if (current != null) {
                            groupRepository.updateGroup(
                                current.copy(
                                    name = newName,
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                        }
                        showRenameProjectDialog = false
                    }
                } else {
                    showRenameProjectDialog = false
                }
            }
        ) {
            OutlinedTextField(
                value = renameProjectName,
                onValueChange = { renameProjectName = it },
                label = { Text(stringResource(R.string.name)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }
    }
}

internal fun parcelDecimal(text: String): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

internal enum class ParcelleSort {
    NAME,
    SURFACE,
    UPDATED_AT
}

@Composable
private fun ParcelleCard(
    parcelle: Parcelle,
    animationsEnabled: Boolean,
    pressScale: Float,
    animDurationShort: Int,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (animationsEnabled && isPressed) pressScale else 1f,
        animationSpec = if (animationsEnabled) tween(durationMillis = animDurationShort, easing = FastOutSlowInEasing) else tween(0),
        label = "parcelleCardScale"
    )

    Card(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier
            .fillMaxWidth()
            .scale(scale),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        ListItem(
            headlineContent = { Text(localizeDefaultName(parcelle.name)) },
            supportingContent = {
                val surfaceHa = parcelle.surfaceHa
                if (surfaceHa != null && surfaceHa > 0.0) {
                    Text(stringResource(R.string.surface_ha_format, surfaceHa))
                }
            },
            trailingContent = {
                Row {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.cd_edit))
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete_parcelle))
                    }
                }
            }
        )
    }
}

internal data class PlotSummary(val points: Int, val whole: Int = 0)

@Composable
internal fun departmentBackdrop(department: String?): Int? {
    val context = LocalContext.current
    val assets = context.applicationContext.assets
    val background by produceState<Int?>(null, department, assets) {
        value = withContext(Dispatchers.IO) {
            val names = try {
                assets.open(AdministrativeTerritoryCoverage.ASSET_PATH).use(AdministrativeTerritoryCoverage::departmentNames)
            } catch (_: IOException) {
                emptyMap()
            } catch (_: IllegalArgumentException) {
                emptyMap()
            }
            forestBackground(ForestDepartments(names).resolve(department)?.code)
        }
    }
    return background
}
