package com.forestry.counter.presentation.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forestry.counter.R
import com.forestry.counter.data.preferences.PlotMarkerColor
import com.forestry.counter.data.preferences.UserPreferencesManager
import java.io.IOException
import kotlinx.coroutines.launch

@get:StringRes
private val PlotMarkerColor.label: Int get() = when (this) {
    PlotMarkerColor.SAGE -> R.string.plot_markers_sage
    PlotMarkerColor.LAKE -> R.string.plot_markers_lake
    PlotMarkerColor.OCHRE -> R.string.plot_markers_ochre
    PlotMarkerColor.CLAY -> R.string.plot_markers_clay
    PlotMarkerColor.PLUM -> R.string.plot_markers_plum
}

private val PlotMarkerColor.paint get() = Color(android.graphics.Color.parseColor(hex))

/** Une seule préférence par appareil. Le brouillon de teinte reste local à la fenêtre. */
internal class PlotMarkerEditor(
    val saved: PlotMarkerColor?,
    val draft: PlotMarkerColor?,
    val saving: Boolean,
    val failed: Boolean,
    val select: (PlotMarkerColor?) -> Unit,
    val apply: () -> Unit,
) {
    val color get() = draft ?: saved ?: PlotMarkerColor.SAGE
    val isOpen get() = draft != null
    fun open() = select(saved)
    fun close() = select(null)
}

@Composable
internal fun rememberPlotMarkerEditor(preferences: UserPreferencesManager): PlotMarkerEditor {
    val saved by preferences.plotMarkerColor.collectAsStateWithLifecycle(initialValue = null)
    var draft by rememberSaveable { mutableStateOf<PlotMarkerColor?>(null) }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun select(color: PlotMarkerColor?) {
        if (saving) return
        failed = false
        draft = color
    }
    fun apply() {
        val choice = draft ?: return
        if (saving) return
        saving = true
        failed = false
        scope.launch {
            try {
                preferences.setPlotMarkerColor(choice)
                draft = null
            } catch (_: IOException) {
                failed = true
            } finally {
                saving = false
            }
        }
    }
    return PlotMarkerEditor(saved, draft, saving, failed, ::select, ::apply)
}

@Composable
internal fun PlotMarkerButton(editor: PlotMarkerEditor, enabled: Boolean, modifier: Modifier = Modifier) {
    val name = stringResource(editor.color.label)
    OutlinedButton(
        onClick = editor::open, enabled = enabled && editor.saved != null,
        modifier = modifier.heightIn(min = 48.dp).semantics { stateDescription = name },
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Box(Modifier.size(18.dp).border(1.5.dp, Color.White, CircleShape).background(editor.color.paint, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.plot_markers))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlotMarkerPreference(preferences: UserPreferencesManager) {
    val editor = rememberPlotMarkerEditor(preferences)
    val color = editor.saved ?: PlotMarkerColor.SAGE
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(18.dp), shadowElevation = 1.dp,
        enabled = editor.saved != null, onClick = editor::open,
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(40.dp).background(color.paint, CircleShape).border(2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center) {
                Text("3", Modifier.clearAndSetSemantics {}, color = Color.White,
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.plot_markers_settings), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.plot_markers_summary, stringResource(color.label)),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
    if (editor.isOpen) {
        val saving by rememberUpdatedState(editor.saving)
        val state = rememberModalBottomSheetState(skipPartiallyExpanded = true,
            confirmValueChange = { it != SheetValue.Hidden || !saving })
        ModalBottomSheet(onDismissRequest = editor::close, sheetState = state) {
            PlotMarkerPalette(editor, Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 12.dp))
        }
    }
}

@Composable
internal fun PlotMarkerPalette(editor: PlotMarkerEditor, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.5.dp)) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.plot_markers_title), Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = { editor.select(PlotMarkerColor.SAGE) }, enabled = !editor.saving,
                    contentPadding = PaddingValues(horizontal = 4.dp)) {
                    Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.plot_markers_default))
                }
            }
            Text(stringResource(R.string.plot_markers_scope), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        PlotMarkerSwatches(editor)
        if (editor.failed) Text(stringResource(R.string.plot_markers_error),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = editor::close, enabled = !editor.saving, modifier = Modifier.weight(1f).heightIn(min = 50.dp)) {
                Text(stringResource(R.string.cancel))
            }
            Button(onClick = editor.apply, enabled = !editor.saving, modifier = Modifier.weight(1.4f).heightIn(min = 50.dp)) {
                Text(stringResource(R.string.plot_markers_apply))
            }
        }
    }
}

@Composable
private fun PlotMarkerSwatches(editor: PlotMarkerEditor) {
    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
        val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val columns = if (maxWidth >= 300.dp * scale) 5 else if (maxWidth >= 180.dp * scale) 3 else 2
        val cellWidth = maxWidth / columns
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PlotMarkerColor.entries.chunked(columns).forEach { colors ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    colors.forEach { color ->
                        PlotMarkerSwatch(color, editor, Modifier.width(cellWidth))
                    }
                }
            }
        }
    }
}

@Composable
private fun PlotMarkerSwatch(color: PlotMarkerColor, editor: PlotMarkerEditor, modifier: Modifier) {
    val selected = editor.color == color
    val scheme = MaterialTheme.colorScheme
    val ring = if (scheme.surface.luminance() > 0.5f) color.paint else scheme.onSurface
    Column(modifier.clip(RoundedCornerShape(14.dp)).selectable(
        selected = selected, enabled = !editor.saving, role = Role.RadioButton, onClick = { editor.select(color) },
    ).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(54.dp).then(if (selected) Modifier.border(2.dp, ring, CircleShape) else Modifier),
            contentAlignment = Alignment.Center) {
            Box(Modifier.size(42.dp).shadow(2.dp, CircleShape).background(color.paint, CircleShape)
                .border(1.dp, Color.White.copy(alpha = .38f), CircleShape), contentAlignment = Alignment.Center) {
                if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White)
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(stringResource(color.label), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) scheme.onSurface else scheme.onSurfaceVariant)
    }
}
