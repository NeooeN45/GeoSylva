package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forestry.counter.R
import com.forestry.counter.data.repository.ParcelMapRepositoryImpl
import com.forestry.counter.domain.location.ParcelMapSource
import com.forestry.counter.domain.location.SourceParcel
import java.util.Locale

private val ParcelMapScrim = Color(0xFF0B1C15)

@Composable
fun ParcelMapCreationScreen(viewModel: ParcelMapCreationViewModel, onNavigateBack: () -> Unit, onCreated: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) { if (state.saved) onCreated() }
    val features = remember(state.parcels, state.selected) { viewModel.featureCollection() }
    val density = LocalDensity.current
    var headerHeight by remember { mutableIntStateOf(0) }
    var footerHeight by remember { mutableIntStateOf(0) }
    val colors = MaterialTheme.colorScheme
    val mapColors = if (colors.surface.luminance() > 0.5f) {
        colors.copy(
            surface = Color(0xFFF7F2E8),
            onSurface = Color(0xFF202923),
            primaryContainer = Color(0xFFC1E5CB),
            onPrimaryContainer = Color(0xFF123922),
            secondaryContainer = Color(0xFFF7CC76),
            onSecondaryContainer = Color(0xFF303019),
        )
    } else {
        colors.copy(
            primaryContainer = colors.surfaceContainerHighest,
            onPrimaryContainer = colors.onSurface,
            secondaryContainer = colors.surfaceContainerHighest,
            onSecondaryContainer = colors.onSurface,
        )
    }

    MaterialTheme(colorScheme = mapColors) {
        BoxWithConstraints(Modifier.fillMaxSize().background(ParcelMapScrim)) {
            val topPadding = if (headerHeight == 0) 176.dp else with(density) { headerHeight.toDp() }
            val bottomPadding = if (footerHeight == 0) 106.dp else with(density) { footerHeight.toDp() }
            val compactHeight = maxHeight < 440.dp
            val editing = WindowInsets.ime.getBottom(density) > 0
            val maxPanelHeight = if (editing) 120.dp else maxOf(144.dp, maxHeight * .42f)
            val hasMap = state.initialBounds != null
            val foreground: @Composable BoxScope.(Boolean, () -> Unit, () -> Unit) -> Unit =
                { satellite, toggleStyle, zoomIn ->
                    ParcelMapHeader(
                        state = state,
                        showMapStyle = hasMap && !editing,
                        compactHeight = compactHeight,
                        isSatellite = satellite,
                        onToggleStyle = toggleStyle,
                        onNavigateBack = onNavigateBack,
                        onSourceChange = viewModel::changeSource,
                        onfAvailable = state.onfProfession && viewModel.sourceAvailable(ParcelMapSource.ONF),
                        modifier = Modifier.align(Alignment.TopCenter).onSizeChanged { headerHeight = it.height },
                    )
                    ParcelMapFooter(
                        state = state,
                        hasMap = hasMap,
                        editing = editing,
                        maxPanelHeight = maxPanelHeight,
                        zoomIn = zoomIn,
                        retry = if (state.saveError) viewModel::save else viewModel::retry,
                        updateName = viewModel::updateName,
                        clear = viewModel::clearSelection,
                        save = viewModel::save,
                        modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { footerHeight = it.height },
                    )
                }
            if (hasMap) {
                GeographicSelectionMap(
                    featureCollectionJson = features,
                    selectedFeatureId = state.selected?.id,
                    initialBounds = state.initialBounds,
                    onMapClick = viewModel::selectAt,
                    onViewportChanged = viewModel::viewportChanged,
                    modifier = Modifier.matchParentSize(),
                    parcelGeometry = state.parentGeometry,
                    controlsTopPadding = topPadding,
                    mapBottomPadding = bottomPadding,
                    expandableControls = true,
                    floatingToolsAboveFooter = true,
                    showControls = !editing,
                    statusBarDarkIcons = false,
                    foreground = foreground,
                )
            } else {
                foreground(true, {}, {})
                Spacer(Modifier.align(Alignment.TopCenter).fillMaxWidth()
                    .windowInsetsTopHeight(WindowInsets.statusBars).background(colors.surface))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ParcelMapHeader(
    state: ParcelMapCreationState,
    showMapStyle: Boolean,
    compactHeight: Boolean,
    isSatellite: Boolean,
    onToggleStyle: () -> Unit,
    onNavigateBack: () -> Unit,
    onSourceChange: (ParcelMapSource) -> Unit,
    onfAvailable: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth()
            .background(Brush.verticalGradient(0f to ParcelMapScrim.copy(alpha = .92f),
                .46f to ParcelMapScrim.copy(alpha = .76f), 1f to Color.Transparent))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                onClick = onNavigateBack,
                enabled = !state.saving,
                shape = CircleShape,
                modifier = Modifier.size(48.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 4.dp,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.parcel_map_title), color = Color.White,
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() })
                Text(state.forest?.nom ?: stringResource(R.string.geographic_loading), color = Color.White,
                    style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (showMapStyle) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ParcelSourcePill(ParcelMapSource.CADASTRE, state, true, onSourceChange)
                if (state.onfProfession) ParcelSourcePill(ParcelMapSource.ONF, state, onfAvailable, onSourceChange)
                if (compactHeight) ParcelMapStylePill(isSatellite, onToggleStyle)
            }
            if (!compactHeight) ParcelMapStylePill(isSatellite, onToggleStyle)
            if (state.onfProfession && !onfAvailable) {
                Text(stringResource(R.string.parcel_map_onf_pending), color = Color.White,
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun ParcelSourcePill(
    source: ParcelMapSource,
    state: ParcelMapCreationState,
    available: Boolean,
    changeSource: (ParcelMapSource) -> Unit,
) {
    val selected = state.source == source
    val colors = MaterialTheme.colorScheme
    Surface(
        selected = selected,
        onClick = { changeSource(if (selected && source == ParcelMapSource.ONF) ParcelMapSource.CADASTRE else source) },
        enabled = available && !state.saving,
        shape = CircleShape,
        color = if (selected) colors.primaryContainer else colors.surface,
        contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface.copy(alpha = if (available) 1f else .62f),
        shadowElevation = 4.dp,
    ) {
        Text(stringResource(if (source == ParcelMapSource.CADASTRE) R.string.parcel_map_cadastre else R.string.parcel_map_onf),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 13.dp),
            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ParcelMapStylePill(satellite: Boolean, toggleStyle: () -> Unit) {
    Surface(onClick = toggleStyle, shape = CircleShape, shadowElevation = 4.dp) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(stringResource(if (satellite) R.string.map_layer_satellite else R.string.forest_map_plan),
                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ParcelMapFooter(
    state: ParcelMapCreationState,
    hasMap: Boolean,
    editing: Boolean,
    maxPanelHeight: Dp,
    zoomIn: () -> Unit,
    retry: () -> Unit,
    updateName: (String) -> Unit,
    clear: () -> Unit,
    save: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth()
            .background(Brush.verticalGradient(0f to Color.Transparent, .24f to ParcelMapScrim.copy(alpha = .52f),
                1f to ParcelMapScrim.copy(alpha = .86f)))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        if (hasMap) {
            val credits = if (state.source == ParcelMapSource.ONF) {
                "© IGN / DGFiP · ${ParcelMapRepositoryImpl.ONF_ATTRIBUTION}"
            } else ParcelMapRepositoryImpl.CADASTRE_ATTRIBUTION
            Text(credits, Modifier.padding(horizontal = 6.dp), color = Color.White,
                style = MaterialTheme.typography.labelSmall)
        }
        Surface(
            modifier = Modifier.fillMaxWidth().heightIn(max = maxPanelHeight),
            shape = RoundedCornerShape(24.dp),
            shadowElevation = 6.dp,
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (!editing) {
                        ParcelMapFeedback(state, hasMap, zoomIn, retry)
                        ParcelMapContourWarnings(state)
                    }
                    state.selected?.let { selected ->
                        ParcelMapNameField(state.name, !state.saving, updateName)
                        if (!editing) ParcelMapSelectionDetails(selected)
                    }
                }
                if (state.selected != null && !editing) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = clear, enabled = !state.saving, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.parcel_map_clear))
                        }
                        Button(onClick = save, enabled = state.name.isNotBlank() && !state.saving && !state.saved,
                            modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.parcel_map_confirm))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ParcelMapFeedback(state: ParcelMapCreationState, hasMap: Boolean, zoomIn: () -> Unit, retry: () -> Unit) {
    if (state.loading || state.saving || (!hasMap && !state.error)) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        return
    }
    val error = state.saveError || state.error
    val message = when {
        state.saveError -> R.string.geographic_save_failed
        state.error -> R.string.geographic_data_unavailable
        state.outsideForest -> R.string.parcel_map_outside
        state.needsZoom -> R.string.parcel_map_zoom
        state.truncated -> R.string.parcel_map_truncated
        state.selected == null -> R.string.parcel_map_tap
        else -> return
    }
    val canZoom = hasMap && !error && state.selected == null && (state.needsZoom || state.truncated)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(message), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
            color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
        if (error) {
            TextButton(onClick = retry) { Text(stringResource(R.string.geographic_retry)) }
        } else if (canZoom) {
            Button(
                onClick = zoomIn,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 3.dp),
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.pack_map_zoom_in), Modifier.padding(start = 6.dp))
            }
        }
    }
}

@Composable
private fun ParcelMapContourWarnings(state: ParcelMapCreationState) {
    if (state.unavailableSourceIds.isNotEmpty()) {
        Text(stringResource(R.string.pack_invalid_contours_ids, state.unavailableSourceIds.sorted().joinToString(", ")),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
    if (state.rejected > 0) {
        Text(stringResource(R.string.pack_rejected_contours, state.rejected),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun ParcelMapNameField(name: String, enabled: Boolean, updateName: (String) -> Unit) {
    val focus = LocalFocusManager.current
    OutlinedTextField(
        value = name,
        onValueChange = updateName,
        singleLine = true,
        label = { Text(stringResource(R.string.parcel_map_name)) },
        shape = RoundedCornerShape(18.dp),
        enabled = enabled,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ParcelMapSelectionDetails(selected: SourceParcel) {
    fun hectares(area: Double) = String.format(Locale.getDefault(), "%.2f", area / 10_000.0)
    Text(stringResource(R.string.parcel_map_surface, hectares(selected.geometry.areaSquareMetres)),
        style = MaterialTheme.typography.bodyMedium)
    selected.sourceAreaSquareMetres?.let {
        Text(stringResource(R.string.parcel_map_source_area, hectares(it)), style = MaterialTheme.typography.bodySmall)
    }
    selected.cadastralAreaSquareMetres?.let {
        Text(stringResource(R.string.parcel_map_cadastral_area, hectares(it)), style = MaterialTheme.typography.bodySmall)
    }
    Text(stringResource(R.string.parcel_map_terrain_unknown), style = MaterialTheme.typography.bodySmall)
    Text(selected.attribution, style = MaterialTheme.typography.labelSmall)
}
