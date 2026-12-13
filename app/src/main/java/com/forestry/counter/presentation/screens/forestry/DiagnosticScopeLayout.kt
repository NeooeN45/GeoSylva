package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Forest
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Water
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.forestry.counter.R
import com.forestry.counter.presentation.components.SurveyTone
import com.forestry.counter.presentation.components.colors

private enum class DiagnosticPicker(val label: Int, val title: Int, val icon: ImageVector) {
    FOREST(R.string.diag_scope_forest, R.string.diag_scope_choose_forest, Icons.Outlined.Forest),
    PARCEL(R.string.diag_scope_parcel, R.string.diag_scope_choose_parcel, Icons.Outlined.Map),
    PLOT(R.string.diag_scope_plot, R.string.diag_scope_choose_plot, Icons.Outlined.GpsFixed),
}

private data class DiagnosticOption(val id: String?, val label: String)

@Composable
internal fun DiagnosticScopeLayout(
    state: DiagnosticScopeUiState,
    enabled: Boolean,
    onChooseForest: (String?) -> Unit,
    onChooseParcel: (String) -> Unit,
    onChoosePlot: (String?) -> Unit,
    onOpenDiagnostic: (ScopedDiagnosticKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    var picker by rememberSaveable { mutableStateOf<DiagnosticPicker?>(null) }
    val parcel = state.selectedParcel
    val plot = state.selectedPlot
    val forestLabel = state.selectedForest?.nom ?: stringResource(R.string.diag_scope_all_forests)
    val parcelLabel = parcel?.let { diagnosticParcelLabel(it.name) }
    val plotLabel = plot?.let { it.name?.takeIf(String::isNotBlank) ?: stringResource(R.string.placette_essences_title) }

    LaunchedEffect(state.loaded, parcel?.id) {
        if (state.loaded && parcel == null && picker == DiagnosticPicker.PLOT) picker = null
    }

    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        if (!state.loaded) {
            Text(stringResource(R.string.martelage_session_loading), Modifier.padding(20.dp))
        } else {
            Column(
                Modifier.widthIn(max = 600.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(start = 13.dp, end = 13.dp, top = 8.dp, bottom = 82.dp),
            ) {
                DiagnosticSector(state) {
                    DiagnosticSelector(DiagnosticPicker.FOREST, forestLabel, enabled) { picker = DiagnosticPicker.FOREST }
                    HorizontalDivider(Modifier.padding(horizontal = 10.dp))
                    DiagnosticSelector(
                        DiagnosticPicker.PARCEL, parcelLabel ?: stringResource(R.string.diag_scope_choose_parcel), enabled,
                        highlight = parcel == null,
                    ) { picker = DiagnosticPicker.PARCEL }
                    HorizontalDivider(Modifier.padding(horizontal = 10.dp))
                    DiagnosticSelector(
                        DiagnosticPicker.PLOT,
                        plotLabel ?: stringResource(if (parcel == null) R.string.diag_scope_choose_parcel_first else R.string.diag_scope_choose_plot),
                        enabled && parcel != null, highlight = plot == null,
                    ) { picker = DiagnosticPicker.PLOT }
                }

                Text(
                    stringResource(R.string.diag_scope_choices),
                    Modifier.padding(start = 2.dp, top = 14.dp, bottom = 8.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScopedDiagnosticKind.entries.forEach { kind ->
                        val missing = when {
                            parcel == null -> DiagnosticPicker.PARCEL
                            kind.requiresPlot && plot == null -> DiagnosticPicker.PLOT
                            else -> null
                        }
                        val label = when (kind) {
                            ScopedDiagnosticKind.IBP, ScopedDiagnosticKind.DEPERIS -> plotLabel ?: stringResource(
                                if (parcel == null) R.string.diag_scope_plot_required else R.string.diag_scope_choose_plot,
                            )
                            else -> parcelLabel ?: stringResource(R.string.diag_scope_at_parcel)
                        }
                        DiagnosticEntry(kind, label, missing, enabled) {
                            if (missing == null) onOpenDiagnostic(kind) else picker = missing
                        }
                    }
                }
            }
        }
    }

    val dismiss = { picker = null }
    if (state.loaded && enabled) {
        when (picker) {
            DiagnosticPicker.FOREST -> DiagnosticSelectionSheet(
                DiagnosticPicker.FOREST, stringResource(R.string.diag_scope_forest_filter),
                listOf(DiagnosticOption(null, stringResource(R.string.diag_scope_all_forests))) +
                    state.forests.map { DiagnosticOption(it.foretId, it.nom) },
                state.selectedForest?.foretId, dismiss,
            ) { choice -> dismiss(); onChooseForest(choice) }
            DiagnosticPicker.PARCEL -> DiagnosticSelectionSheet(
                DiagnosticPicker.PARCEL, forestLabel,
                state.parcels.map { DiagnosticOption(it.id, diagnosticParcelLabel(it.name)) },
                parcel?.id, dismiss, emptyText = stringResource(R.string.diag_scope_no_parcels),
            ) { choice -> dismiss(); choice?.let(onChooseParcel) }
            DiagnosticPicker.PLOT -> if (parcelLabel != null) {
                val unnamedPlot = stringResource(R.string.placette_essences_title)
                val choices = state.plots.map { DiagnosticOption(it.id, it.name?.takeIf(String::isNotBlank) ?: unnamedPlot) }
                DiagnosticSelectionSheet(
                    DiagnosticPicker.PLOT, parcelLabel,
                    if (choices.isEmpty()) choices else listOf(DiagnosticOption(null, stringResource(R.string.diag_scope_without_plot))) + choices,
                    plot?.id, dismiss, emptyText = stringResource(R.string.diag_scope_no_plots),
                ) { choice -> dismiss(); onChoosePlot(choice) }
            }
            null -> Unit
        }
    }
}

@Composable
private fun diagnosticParcelLabel(name: String): String = when {
    name.isBlank() -> stringResource(R.string.diag_scope_parcel)
    name.all(Char::isDigit) -> stringResource(R.string.diag_scope_parcel_number, name)
    else -> name
}

@Composable
private fun DiagnosticSector(state: DiagnosticScopeUiState, selectors: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val status = when {
        state.parcels.isEmpty() -> R.string.diag_scope_no_parcels
        state.selectedParcel == null -> R.string.diag_scope_intro
        state.hasObservations -> R.string.diag_scope_observations_present
        else -> R.string.diag_scope_observations_absent
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = diagnosticPanelColor(),
        border = BorderStroke(1.dp, scheme.outlineVariant),
    ) {
        Column {
            DiagnosticSectorPhoto(stringResource(status))
            selectors()
        }
    }
}

@Composable
private fun DiagnosticSectorPhoto(status: String) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.4f
    val mutedPhoto = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.55f) }) }
    val shade = Brush.verticalGradient(
        0.28f to Color(0xFF13271C).copy(alpha = if (dark) 0.29f else 0.07f),
        0.66f to Color(0xFF13271C).copy(alpha = if (dark) 0.68f else 0.55f),
        1f to Color(0xF20D1D14),
    )
    Box(Modifier.fillMaxWidth().heightIn(min = 128.dp), contentAlignment = Alignment.BottomStart) {
        Image(
            painterResource(R.drawable.diagnostics_foret_perigord), contentDescription = null,
            modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop,
            alignment = BiasAlignment(0f, 0.24f), colorFilter = if (dark) mutedPhoto else null,
        )
        Box(Modifier.matchParentSize().background(shade))
        Column(Modifier.fillMaxWidth().padding(start = 15.dp, end = 15.dp, top = 42.dp, bottom = 12.dp)) {
            Text(
                stringResource(R.string.diag_scope_sector), Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold,
            )
            Text(status, style = MaterialTheme.typography.bodySmall, color = Color(0xFFF0F5F0))
        }
    }
}

@Composable
private fun DiagnosticSelector(
    picker: DiagnosticPicker,
    value: String,
    enabled: Boolean,
    highlight: Boolean = false,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 67.dp).padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        DiagnosticIcon(picker.icon, scheme.surfaceContainer, scheme.primary, 37.dp)
        Column(Modifier.weight(1f)) {
            Text(stringResource(picker.label), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            Text(
                value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
                color = when {
                    !enabled -> scheme.onSurfaceVariant
                    highlight -> scheme.primary
                    else -> scheme.onSurface
                },
            )
        }
        if (enabled) Icon(Icons.Outlined.ExpandMore, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(21.dp))
    }
}

@Composable
private fun DiagnosticEntry(
    kind: ScopedDiagnosticKind,
    scopeLabel: String,
    missing: DiagnosticPicker?,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val (title, description, style) = when (kind) {
        ScopedDiagnosticKind.IBP -> Triple(R.string.diag_scope_ibp, R.string.diag_scope_ibp_description, Icons.Outlined.Eco to SurveyTone.FOREST)
        ScopedDiagnosticKind.STATION -> Triple(R.string.diag_scope_station, R.string.diag_scope_station_description, Icons.Outlined.Layers to SurveyTone.AMBER)
        ScopedDiagnosticKind.DEPERIS -> Triple(R.string.deperis_title, R.string.deperis_subtitle, Icons.Outlined.MonitorHeart to SurveyTone.INVENTORY)
        ScopedDiagnosticKind.RIPISYLVE -> Triple(R.string.diag_scope_ripisylve, R.string.diag_scope_ripisylve_description, Icons.Outlined.Water to SurveyTone.PROTOCOL)
    }
    val (icon, tone) = style
    val (iconBackground, iconTint) = tone.colors()
    val (attentionBackground, attentionTint) = SurveyTone.AMBER.colors()
    val scheme = MaterialTheme.colorScheme
    val needsPlot = missing == DiagnosticPicker.PLOT
    Surface(
        onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp), color = diagnosticPanelColor(),
        border = BorderStroke(1.dp, scheme.outlineVariant),
    ) {
        Row(
            Modifier.heightIn(min = 98.dp).padding(horizontal = 11.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DiagnosticIcon(icon, iconBackground, iconTint, 46.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(stringResource(description), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                Surface(
                    shape = CircleShape, color = if (needsPlot) attentionBackground else scheme.surfaceContainer,
                    contentColor = if (needsPlot) attentionTint else scheme.primary,
                ) {
                    Text(scopeLabel, Modifier.padding(horizontal = 8.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold)
                }
            }
            Icon(
                if (missing == null) Icons.AutoMirrored.Outlined.KeyboardArrowRight else Icons.Outlined.ExpandMore,
                contentDescription = null, tint = scheme.primary, modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun DiagnosticIcon(icon: ImageVector, background: Color, tint: Color, size: Dp) {
    Surface(Modifier.size(size), shape = RoundedCornerShape(12.dp), color = background, contentColor = tint) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp)) }
    }
}

@Composable
private fun diagnosticPanelColor(): Color = MaterialTheme.colorScheme.run {
    if (surface.luminance() < 0.4f) surfaceContainer else surfaceContainerLowest
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DiagnosticSelectionSheet(
    picker: DiagnosticPicker,
    context: String,
    options: List<DiagnosticOption>,
    selectedId: String?,
    onDismiss: () -> Unit,
    emptyText: String = "",
    onSelect: (String?) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = diagnosticPanelColor(),
    ) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(picker.title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold)
                    Text(context, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
                FilledTonalIconButton(onClick = onDismiss, modifier = Modifier.size(52.dp)) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.close))
                }
            }
            if (options.isEmpty()) {
                Text(emptyText, Modifier.padding(vertical = 14.dp), color = scheme.onSurfaceVariant)
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                        .heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.56f).selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    items(options) { option ->
                        DiagnosticSelectionRow(picker, option.label, option.id == selectedId) { onSelect(option.id) }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticSelectionRow(picker: DiagnosticPicker, label: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp),
        color = if (selected) scheme.primaryContainer else diagnosticPanelColor(),
        contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
        border = BorderStroke(1.dp, if (selected) scheme.primary else scheme.outlineVariant),
    ) {
        Row(
            Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick)
                .heightIn(min = 63.dp).padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            DiagnosticIcon(picker.icon, scheme.surfaceContainer, scheme.primary, 37.dp)
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            if (selected) Icon(Icons.Outlined.Check, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(20.dp))
        }
    }
}
