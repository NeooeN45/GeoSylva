package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forestry.counter.R
import com.forestry.counter.domain.location.ForestSearchResult
import com.forestry.counter.domain.location.ParcelBounds
import com.forestry.counter.domain.location.ParcelMapRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.*
import java.util.Locale

/** Select a real forest first; the manual wizard remains available for unlisted/private forests. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForestMapCreationScreen(
    viewModel: CreateForestViewModel,
    maps: ParcelMapRepository,
    onNavigateBack: () -> Unit,
    onCreated: () -> Unit,
) {
    var manual by rememberSaveable { mutableStateOf(false) }
    val selected by viewModel.selectedForest.collectAsStateWithLifecycle()
    var retry by remember { mutableStateOf(0) }
    var contourError by remember { mutableStateOf(false) }
    // Le formulaire peut lui aussi être restauré après la fermeture du processus.
    LaunchedEffect(selected, retry) {
        contourError = try {
            !viewModel.restoreContour(mapRetry = retry > 0)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            true
        }
    }
    if (manual) {
        CreateForestWizard(viewModel, onNavigateBack = { manual = false }, onCreated = onCreated)
        return
    }
    val lookup by viewModel.mapLookupState.collectAsStateWithLifecycle()
    val saving by viewModel.isSaving.collectAsStateWithLifecycle()
    val saved by viewModel.isSaved.collectAsStateWithLifecycle()
    val saveError by viewModel.saveError.collectAsStateWithLifecycle()
    var viewport by remember { mutableStateOf<ParcelBounds?>(null) }
    var zoom by remember { mutableStateOf(0.0) }
    var forests by remember { mutableStateOf(emptyList<ForestSearchResult>()) }
    var loading by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf(false) }
    var choices by remember { mutableStateOf(emptyList<ForestSearchResult>()) }
    val camera = selected?.geometry?.bounds ?: selected?.center?.let {
        ParcelBounds(it.longitude - 0.015, it.latitude - 0.015, it.longitude + 0.015, it.latitude + 0.015)
    } ?: ParcelBounds(-5.2, 41.3, 9.7, 51.1)
    LaunchedEffect(saved) { if (saved) onCreated() }
    val needsZoom = viewport?.let { bounds ->
        zoom < 8.0 || bounds.east - bounds.west > 1.0 || bounds.north - bounds.south > 1.0
    } ?: true
    LaunchedEffect(viewport, needsZoom, retry) {
        val bounds = viewport
        if (needsZoom || bounds == null) { forests = emptyList(); loading = false; return@LaunchedEffect }
        delay(350); loading = true; loadError = false
        try { forests = maps.loadForests(bounds) }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { forests = emptyList(); loadError = true }
        finally { loading = false }
    }
    val features = remember(forests, selected) {
        forestFeatureCollection((listOfNotNull(selected) + forests).filter { it.geometry != null }.distinctBy { it.id })
    }
    val focus = LocalFocusManager.current
    val density = LocalDensity.current
    var headerHeight by remember { mutableIntStateOf(0) }
    var footerHeight by remember { mutableIntStateOf(0) }
    val confirmedContour = selected?.takeIf { it.geometry != null }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val topInset = with(density) { headerHeight.toDp() }.coerceIn(12.dp, maxOf(12.dp, maxHeight * .55f))
        val bottomInset = with(density) { footerHeight.toDp() }.coerceIn(12.dp, maxOf(12.dp, maxHeight * .46f))
        GeographicSelectionMap(
            featureCollectionJson = features,
            selectedFeatureId = selected?.id,
            initialBounds = camera,
            onMapClick = { point ->
                if (!saving) {
                    focus.clearFocus()
                    val hits = forests.filter { it.geometry?.contains(point) == true }
                    choices = if (hits.size == 1) {
                        viewModel.selectForest(hits.single())
                        emptyList()
                    } else hits
                }
            },
            onViewportChanged = { bounds, level -> viewport = bounds; zoom = level },
            modifier = Modifier.matchParentSize(),
            controlsTopPadding = topInset,
            mapBottomPadding = bottomInset,
            scaleBarVisible = false,
            expandableControls = true,
        )
        ForestMapSearchOverlay(
            query = lookup.query,
            candidates = choices.ifEmpty { lookup.suggestions },
            enabled = !saving,
            onNavigateBack = onNavigateBack,
            onQueryChange = {
                choices = emptyList()
                viewModel.updateMapQuery(it)
            },
            onCandidate = {
                viewModel.selectForest(it)
                choices = emptyList()
                focus.clearFocus()
            },
            onSearch = {
                viewModel.submitMapQuery()
                focus.clearFocus()
            },
            modifier = Modifier.align(Alignment.TopCenter).onSizeChanged { headerHeight = it.height },
        )
        ForestMapBottomOverlay(
            selected = confirmedContour,
            saving = saving,
            saved = saved,
            loading = loading || lookup.isLoading,
            needsZoom = needsZoom,
            // Tant que le contour manque, « Réessayer » doit le recharger avant l’enregistrement.
            saveError = saveError && !contourError,
            loadError = contourError || loadError || lookup.hasError,
            onRetry = { viewModel.retryLookup(); retry++ },
            onCreate = viewModel::save,
            onManual = {
                viewModel.beginManualEntry()
                manual = true
            },
            modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { footerHeight = it.height }
                .heightIn(max = maxHeight * .46f),
        )
        Spacer(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars)
                .background(MaterialTheme.colorScheme.surface),
        )
    }
}

@Composable
private fun ForestMapSearchOverlay(
    query: String,
    candidates: List<ForestSearchResult>,
    enabled: Boolean,
    onNavigateBack: () -> Unit,
    onQueryChange: (String) -> Unit,
    onCandidate: (ForestSearchResult) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val surface = MaterialTheme.colorScheme.surface
    Column(
        modifier = modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color(0xE51A3127), Color(0xA61A3127), Color.Transparent)))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(shape = CircleShape, color = Color(0xFF254537), contentColor = Color.White) {
                IconButton(onClick = onNavigateBack, enabled = enabled, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                }
            }
            Text(
                stringResource(R.string.forest_map_title),
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.forest_map_search)) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            enabled = enabled,
            shape = CircleShape,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = surface,
                unfocusedContainerColor = surface,
                disabledContainerColor = surface,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        )
        if (candidates.isNotEmpty()) {
            Surface(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth(), shadowElevation = 4.dp) {
                Column(Modifier.heightIn(max = 132.dp).verticalScroll(rememberScrollState())) {
                    candidates.forEach { candidate ->
                        TextButton(onClick = { onCandidate(candidate) }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                            Text(candidate.name + (candidate.department?.let { " · $it" } ?: ""))
                        }
                    }
                }
            }
        }
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface) {
            Text(
                stringResource(R.string.forest_map_public_layer),
                Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

@Composable
private fun ForestMapBottomOverlay(
    selected: ForestSearchResult?,
    saving: Boolean,
    saved: Boolean,
    loading: Boolean,
    needsZoom: Boolean,
    saveError: Boolean,
    loadError: Boolean,
    onRetry: () -> Unit,
    onCreate: () -> Unit,
    onManual: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(start = 16.dp, end = 94.dp, bottom = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        when {
            saving || loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
            saveError || loadError -> Surface(shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp)) {
                    Text(
                        stringResource(if (saveError) R.string.geographic_save_failed else R.string.geographic_data_unavailable),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    TextButton(onClick = if (saveError) onCreate else onRetry) {
                        Text(stringResource(R.string.geographic_retry))
                    }
                }
            }
            selected == null -> Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            ) {
                Text(
                    stringResource(if (needsZoom) R.string.forest_map_zoom_hint else R.string.forest_map_select_hint),
                    Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
        val geometry = selected?.geometry
        if (selected != null && geometry != null) {
            Surface(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(selected.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(
                            R.string.forest_map_summary,
                            String.format(Locale.getDefault(), "%.2f", geometry.areaSquareMetres / 10_000.0),
                            selected.department ?: "—",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(stringResource(R.string.forest_map_owner_unknown), style = MaterialTheme.typography.bodySmall)
                    Text(selected.sourceLabel, style = MaterialTheme.typography.labelSmall)
                }
            }
            Button(onClick = onCreate, enabled = !saving && !saved, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text(stringResource(R.string.forest_map_confirm))
            }
        }
        Button(
            onClick = onManual,
            enabled = !saving,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
        ) {
            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(if (selected != null) R.string.forest_map_details else R.string.forest_map_manual))
        }
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        ) {
            Text(
                stringResource(R.string.forest_map_attribution),
                Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

private fun forestFeatureCollection(forests: List<ForestSearchResult>) = buildJsonObject {
    put("type", "FeatureCollection")
    putJsonArray("features") {
        forests.forEach { f -> f.geometry?.let { geometry -> add(buildJsonObject {
            put("type", "Feature"); put("id", f.id); put("geometry", Json.parseToJsonElement(geometry.toGeoJson()))
            putJsonObject("properties") { put("parcel_id", f.id); put("parcel_label", f.name) }
        }) } }
    }
}.toString()
