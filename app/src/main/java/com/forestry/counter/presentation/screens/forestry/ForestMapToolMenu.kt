package com.forestry.counter.presentation.screens.forestry

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.forestry.counter.R

@Composable
internal fun ForestMapToolMenu(
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onRecenter: (() -> Unit)?,
    isSatellite: Boolean,
    onSelectSatellite: (Boolean) -> Unit,
    headerHeight: Dp,
    footerHeight: Dp,
    modifier: Modifier = Modifier,
    floatingAboveFooter: Boolean = false,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var toggleHeight by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current
    val insets = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
    val navigationHeight = with(density) { insets.getBottom(this).toDp() }
    BackHandler(enabled = expanded) { expanded = false }
    BoxWithConstraints(modifier.windowInsetsPadding(insets)) {
        val toggleBottom = if (floatingAboveFooter) maxOf(12.dp, footerHeight - navigationHeight + 8.dp) else 12.dp
        val actionsBottom = maxOf(footerHeight - navigationHeight, toggleHeight + toggleBottom) + 8.dp
        val availableMenuHeight = maxHeight - headerHeight - actionsBottom - 8.dp
        val useDropdown = floatingAboveFooter && availableMenuHeight < 156.dp
        val menuHeight = availableMenuHeight.coerceIn(48.dp, 254.dp)
        AnimatedVisibility(
            visible = expanded && !useDropdown,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = actionsBottom),
        ) {
            Column(
                modifier = Modifier.heightIn(max = menuHeight).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MapToolAction(Icons.Default.Add, stringResource(R.string.pack_map_zoom_in), onZoomIn)
                MapToolAction(Icons.Default.Remove, stringResource(R.string.pack_map_zoom_out), onZoomOut)
                if (onRecenter != null) {
                    MapToolAction(Icons.Default.CenterFocusStrong, stringResource(R.string.geographic_map_recenter), onRecenter)
                }
                ForestMapStylePicker(isSatellite, onSelectSatellite)
            }
        }
        val toggleModifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = toggleBottom)
            .onSizeChanged { size -> toggleHeight = with(density) { size.height.toDp() } }
        val toggleIcon = if (expanded) Icons.Default.Close else Icons.Default.Tune
        val toggleLabel = stringResource(if (expanded) R.string.close else R.string.forest_map_tools)
        val toggleColor = if (expanded) MaterialTheme.colorScheme.inverseSurface else MaterialTheme.colorScheme.primaryContainer
        val toggleContent = if (expanded) MaterialTheme.colorScheme.inverseOnSurface else MaterialTheme.colorScheme.onPrimaryContainer
        if (floatingAboveFooter) {
            Box(toggleModifier) {
                Surface(
                    onClick = { expanded = !expanded },
                    shape = CircleShape,
                    color = toggleColor,
                    contentColor = toggleContent,
                    shadowElevation = 6.dp,
                ) {
                    Column(
                        Modifier.sizeIn(minWidth = 68.dp, minHeight = 68.dp).padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(toggleIcon, contentDescription = null)
                        Text(toggleLabel, style = MaterialTheme.typography.labelMedium)
                    }
                }
                DropdownMenu(expanded = expanded && useDropdown, onDismissRequest = { expanded = false }) {
                    MapToolDropdownItem(Icons.Default.Add, R.string.pack_map_zoom_in, onZoomIn)
                    MapToolDropdownItem(Icons.Default.Remove, R.string.pack_map_zoom_out, onZoomOut)
                    if (onRecenter != null) {
                        MapToolDropdownItem(Icons.Default.CenterFocusStrong, R.string.geographic_map_recenter, onRecenter)
                    }
                    HorizontalDivider()
                    MapStyleItems(isSatellite) {
                        onSelectSatellite(it)
                        expanded = false
                    }
                }
            }
        } else {
            Column(
                modifier = toggleModifier.clickable(role = Role.Button) { expanded = !expanded },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Surface(shape = CircleShape, color = toggleColor, contentColor = toggleContent, shadowElevation = 4.dp) {
                    Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                        Icon(toggleIcon, contentDescription = null)
                    }
                }
                MapToolLabel(toggleLabel)
            }
        }
    }
}

@Composable
private fun MapToolDropdownItem(icon: ImageVector, label: Int, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(stringResource(label)) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        onClick = onClick,
    )
}

@Composable
private fun ForestMapStylePicker(isSatellite: Boolean, onSelectSatellite: (Boolean) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    Box(contentAlignment = Alignment.CenterEnd) {
        MapToolAction(Icons.Default.Layers, stringResource(R.string.forest_map_background)) { choosing = true }
        DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
            MapStyleItems(isSatellite) {
                onSelectSatellite(it)
                choosing = false
            }
        }
    }
}

@Composable
private fun MapStyleItems(isSatellite: Boolean, select: (Boolean) -> Unit) {
    listOf(true to R.string.map_layer_satellite, false to R.string.forest_map_plan).forEach { (satellite, label) ->
        DropdownMenuItem(
            text = { Text(stringResource(label)) },
            onClick = { select(satellite) },
            trailingIcon = if (isSatellite == satellite) {
                { Icon(Icons.Default.Check, contentDescription = stringResource(R.string.forest_map_style_selected)) }
            } else null,
        )
    }
}

@Composable
private fun MapToolAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onClick).padding(end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MapToolLabel(label)
        Surface(shape = CircleShape, tonalElevation = 4.dp, shadowElevation = 3.dp) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null)
            }
        }
    }
}

@Composable
private fun MapToolLabel(label: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
    ) {
        Text(label, Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium)
    }
}
