package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.R
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction

@Composable
internal fun ParcelTerrainForm(info: ParcelCardInfo, change: (ParcelDraft) -> Unit) {
    val draft = info.draft
    InfoNote(stringResource(R.string.parcel_info_update))
    FieldEntry("acces", R.string.parcel_info_access, draft.access, { change(draft.copy(access = it)) })
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            FieldEntry("altitude", R.string.parcelle_altitude_m, draft.altitude ?: info.mapAltitude.orEmpty(),
                { change(draft.copy(altitude = it)) }, numeric = true)
            MapHint(draft.altitude != null, info.mapAltitude) { change(draft.copy(altitude = null)) }
        }
        Column(Modifier.weight(1f)) {
            FieldEntry("pente", R.string.parcelle_slope_pct, draft.slope ?: info.mapSlope.orEmpty(),
                { change(draft.copy(slope = it)) }, numeric = true)
            MapHint(draft.slope != null, info.mapSlope) { change(draft.copy(slope = null)) }
        }
    }
    DirectionEntry(info) { change(draft.copy(aspect = it)) }
    MapHint(draft.aspect != null, info.suggestionAspect) { change(draft.copy(aspect = null)) }
    Sampling(draft, change)
    InfoHeading(R.string.parcel_info_record)
    FieldEntry("nom", R.string.name, draft.name, { change(draft.copy(name = it)) })
    FieldEntry("surface", R.string.surface_ha, draft.surface ?: info.mapSurface.orEmpty(),
        { change(draft.copy(surface = it)) }, numeric = true)
    MapHint(draft.surface != null && draft.surface != info.mapSurface, info.mapSurface) {
        change(draft.copy(surface = null))
    }
    FieldEntry("remarques", R.string.parcelle_remarks, draft.notes, { change(draft.copy(notes = it)) }, lines = 3)
    InfoNote(stringResource(R.string.parcel_info_derived))
}

@Composable
private fun MapHint(manual: Boolean, value: String?, onRestore: () -> Unit) {
    if (value == null) return
    if (manual) {
        TextButton(onClick = onRestore, contentPadding = PaddingValues(horizontal = 3.dp)) {
            Text(stringResource(R.string.parcel_info_restore, value), color = infoGreen, fontSize = 13.sp)
        }
    } else {
        Text(stringResource(R.string.parcel_info_map, value), color = infoGrey,
            fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.padding(vertical = 5.dp))
    }
}

@Composable
private fun FieldEntry(tag: String, label: Int, value: String, edit: (String) -> Unit,
    numeric: Boolean = false, lines: Int = 1) {
    OutlinedTextField(
        value = value, onValueChange = edit, singleLine = lines == 1, minLines = lines, maxLines = lines + 2,
        shape = RoundedCornerShape(13.dp), label = { Text(stringResource(label)) },
        modifier = Modifier.padding(top = 8.dp).fillMaxWidth().testTag("infos_" + tag),
        keyboardOptions = KeyboardOptions(
            keyboardType = if (numeric) KeyboardType.Decimal else KeyboardType.Text,
            imeAction = if (lines == 1) ImeAction.Next else ImeAction.Default,
        ),
    )
}

@Composable
private fun DirectionEntry(info: ParcelCardInfo, select: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        OutlinedTextField(
            value = info.draft.aspect ?: info.suggestionAspect.orEmpty(), onValueChange = select,
            label = { Text(stringResource(R.string.parcelle_aspect)) }, singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("infos_exposition"), shape = RoundedCornerShape(13.dp),
            trailingIcon = {
                IconButton(onClick = { open = true }) {
                    Icon(Icons.Default.ArrowDropDown, stringResource(R.string.parcelle_aspect))
                }
            },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            directions.forEach {
                val name = stringResource(it)
                DropdownMenuItem(text = { Text(name) }, onClick = { select(name); open = false })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun Sampling(draft: ParcelDraft, change: (ParcelDraft) -> Unit) {
    InfoHeading(R.string.parcel_info_sampling)
    var open by remember { mutableStateOf(false) }
    val modes = mapOf("CIRCULAR" to stringResource(R.string.sampling_mode_circular),
        "FIXED_AREA" to stringResource(R.string.sampling_mode_fixed_area))
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
        OutlinedTextField(value = modes[draft.mode] ?: draft.mode, onValueChange = {}, readOnly = true,
            label = { Text(stringResource(R.string.sampling_mode)) }, shape = RoundedCornerShape(13.dp),
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
            modifier = Modifier.menuAnchor().fillMaxWidth().testTag("infos_mode"))
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            modes.forEach { (key, label) ->
                DropdownMenuItem(text = { Text(label) }, onClick = { change(draft.copy(mode = key)); open = false })
            }
        }
    }
    FieldEntry("tolerance", R.string.tolerance_pct_label, draft.tolerance, { change(draft.copy(tolerance = it)) }, numeric = true)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (n in 5..30 step 5) FilterChip(selected = parcelDecimal(draft.tolerance) == n.toDouble(),
            onClick = { change(draft.copy(tolerance = n.toString())) }, label = { Text(n.toString()) })
    }
}
