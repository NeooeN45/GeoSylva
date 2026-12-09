package com.forestry.counter.presentation.screens.forestry

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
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
    menuHeight: Dp,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = expanded) { expanded = false }
    Column(modifier, horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AnimatedVisibility(visible = expanded) {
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
        Column(
            modifier = Modifier.clip(CircleShape).clickable(role = Role.Button) { expanded = !expanded },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = if (expanded) MaterialTheme.colorScheme.inverseSurface else MaterialTheme.colorScheme.primaryContainer,
                contentColor = if (expanded) MaterialTheme.colorScheme.inverseOnSurface else MaterialTheme.colorScheme.onPrimaryContainer,
                shadowElevation = 4.dp,
            ) {
                Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                    Icon(if (expanded) Icons.Default.Close else Icons.Default.Tune, contentDescription = null)
                }
            }
            MapToolLabel(stringResource(if (expanded) R.string.close else R.string.forest_map_tools))
        }
    }
}

@Composable
private fun ForestMapStylePicker(isSatellite: Boolean, onSelectSatellite: (Boolean) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    Box(contentAlignment = Alignment.CenterEnd) {
        MapToolAction(Icons.Default.Layers, stringResource(R.string.forest_map_background)) { choosing = true }
        DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
            listOf(true to R.string.map_layer_satellite, false to R.string.forest_map_plan).forEach { (satellite, label) ->
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    onClick = {
                        onSelectSatellite(satellite)
                        choosing = false
                    },
                    trailingIcon = if (isSatellite == satellite) {
                        { Icon(Icons.Default.Check, contentDescription = stringResource(R.string.forest_map_style_selected)) }
                    } else null,
                )
            }
        }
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
        Surface(shape = CircleShape, shadowElevation = 4.dp) {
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
