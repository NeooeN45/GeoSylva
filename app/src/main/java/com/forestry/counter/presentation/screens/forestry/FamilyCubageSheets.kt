package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.R
import com.forestry.counter.domain.calculation.*
import com.forestry.counter.domain.usecase.export.woodVolume
import com.quintessences.geosylva.cartography.ui.dialog.GeoContextDialog
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogConfirmButton
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogDismissButton
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogKind
import java.util.Locale
import kotlin.math.abs

@Composable
internal fun CubageOverlays(state: CubageDrafts, sector: String, subtitle: String, enabled: Boolean,
    onSkip: (() -> Unit)?, onConfirm: (Map<CubageFamily, FamilySelection>) -> Unit) {
    state.editor?.let { edit ->
        key(edit) { CubageSheet(state, edit, enabled) }
    }
    if (state.help) CubageHelp(state, sector, subtitle, enabled, onSkip)
    if (state.review) ReviewCubage(state, sector, enabled, onConfirm)
}

@Composable
private fun ReviewCubage(state: CubageDrafts, sector: String, enabled: Boolean, confirm: (Map<CubageFamily, FamilySelection>) -> Unit) {
    var checked by remember { mutableStateOf(false) }
    GeoContextDialog(
        kind = GeoDialogKind.EDIT,
        bodyOwnsScroll = true,
        onDismissRequest = { state.review = false },
        title = { Text(stringResource(R.string.cub_v2_check)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (sector.isNotBlank()) Text(sector, fontWeight = FontWeight.SemiBold)
                state.choices.forEach { (group, draft) ->
                    Text(stringResource(R.string.cub_v2_action, familyTitle(group), tariffLabel(requireNotNull(draft.tariff))))
                }
                VolumeLine(stringResource(R.string.class_volume), state.total, "family_review_total")
                CubageCheck(stringResource(R.string.cub_v2_confirm), "family_d130", checked, enabled) { checked = it }
            }
        },
        confirmButton = {
            GeoDialogConfirmButton(onClick = {
                if (checked && state.review && state.total != null) {
                    state.review = false
                    confirm(state.choices.mapValues { (_, draft) -> FamilySelection(requireNotNull(draft.tariff), true, draft.action) })
                }
            }, enabled = enabled && checked && state.total != null, modifier = Modifier.testTag("family_confirm")) {
                Text(stringResource(R.string.family_cubage_confirm))
            }
        }, dismissButton = {
            GeoDialogDismissButton(onClick = { state.review = false }) { Text(stringResource(R.string.cancel)) }
        })
}

@Composable
private fun CubageHelp(state: CubageDrafts, sector: String, subtitle: String, enabled: Boolean, onSkip: (() -> Unit)?) {
    GeoContextDialog(
        kind = GeoDialogKind.INFO,
        bodyOwnsScroll = true,
        onDismissRequest = { state.help = false },
        title = { Text(stringResource(if (state.comparing) R.string.cub_v2_compare else R.string.family_cubage_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (sector.isNotBlank()) Text(listOf(sector, subtitle).joinToString("\n"), fontWeight = FontWeight.SemiBold)
                state.groups.forEach { (family, group) ->
                    Text(familyTitle(family), fontWeight = FontWeight.Bold)
                    Text(group.speciesNames.joinToString(" · "))
                    Text(stringResource(R.string.cub_v2_detail, stemCount(group.count), diameterLabel(group)))
                }
                Text(stringResource(if (state.comparing) R.string.cub_v2_explain else R.string.cub_v2_guidance))
                Text(stringResource(R.string.cub_v2_memo))
            }
        }, confirmButton = {
            GeoDialogConfirmButton(onClick = { state.help = false }) { Text(stringResource(R.string.close)) }
        }, dismissButton = {
            if (onSkip != null && !state.comparing) {
                GeoDialogDismissButton(onClick = { state.help = false; onSkip() }, enabled = enabled,
                    modifier = Modifier.testTag("family_skip")) { Text(stringResource(R.string.wood_only)) }
            }
        })
}

private class Editor(val family: CubageFamily, val group: FamilyPrompt, val initial: CubageDraft,
    val adding: Boolean, val options: List<FamilyTariff>) {
    var removing by mutableStateOf(adding && options.size == 40)
    var series by mutableStateOf(initial.tariff?.series)
    var number by mutableStateOf(initial.tariff?.number)
    var action by mutableStateOf(initial.action)
    val tariff get() = series?.let { s -> number?.let { n -> FamilyTariff(s, n) } }
    val draft get() = CubageDraft(tariff, action)
    val volume get() = group.preview(tariff)
    fun taken(s: SchaefferSeries, n: Int) = adding && FamilyTariff(s, n) in options
    fun free(s: SchaefferSeries) = (1..20).filterNot { taken(s, it) }

    init {
        if (adding && !removing) {
            val current = requireNotNull(series)
            select(if (free(current).isNotEmpty()) current else SchaefferSeries.entries.first { free(it).isNotEmpty() })
        }
    }

    fun select(s: SchaefferSeries) {
        if (series != s && action == DefaultAction.SET) action = DefaultAction.KEEP
        series = s
        number?.let { n -> if (taken(s, n)) number = free(s).minByOrNull { abs(it - n) } }
    }

    fun pick(n: Int) {
        if (number != n && action == DefaultAction.SET) action = DefaultAction.KEEP
        number = n
    }

    fun setDefault(mark: Boolean) {
        action = when {
            mark -> DefaultAction.SET
            tariff == group.memory.default -> DefaultAction.CLEAR
            else -> DefaultAction.KEEP
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CubageSheet(state: CubageDrafts, edit: CubageEdit, enabled: Boolean) {
    val family = edit.family
    val draft = remember { Editor(family, state.groups.getValue(family), state.choices.getValue(family),
        edit.add, state.options[family].orEmpty()) }
    val dismiss = { state.editor = null }
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = cubagePaper, contentColor = MaterialTheme.colorScheme.onSurface, dragHandle = null) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 10.dp)) {
            EditorHeader(draft, dismiss)
            if (draft.removing) RemoveRates(draft, state::remove)
            else {
                SeriesPicker(draft)
                NumberGrid(draft)
                if (draft.adding) Text(stringResource(R.string.cub_v2_existing), Modifier.padding(vertical = 10.dp),
                    style = MaterialTheme.typography.bodyMedium)
                else Preference(draft)
                EditorActions(draft, enabled) {
                    if (draft.adding) state.add(requireNotNull(draft.tariff))
                    else state.edit(family, draft.draft)
                }
            }
        }
    }
}

@Composable
private fun EditorHeader(draft: Editor, dismiss: () -> Unit) {
    val title = when {
        draft.removing -> stringResource(R.string.cub_v2_remove)
        draft.adding -> stringResource(R.string.cub_v2_add)
        else -> stringResource(R.string.cub_v2_change, familyTitle(draft.family).lowercase(Locale.FRANCE))
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), fontSize = 21.sp, fontWeight = FontWeight.Bold)
        IconButton(onClick = dismiss, modifier = Modifier.testTag("family_cancel")) {
            Icon(Icons.Default.Close, stringResource(R.string.cub_v2_cancel))
        }
    }
    Row(Modifier.padding(top = 5.dp, bottom = 15.dp), verticalAlignment = Alignment.CenterVertically) {
        CubagePhoto(draft.family, draft.group, 50)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(speciesTitle(draft.group), fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.cub_v2_detail, stemCount(draft.group.count), diameterLabel(draft.group)),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SeriesPicker(draft: Editor) {
    Row(Modifier.fillMaxWidth().selectableGroup().background(MaterialTheme.colorScheme.surfaceContainer,
        RoundedCornerShape(13.dp)).padding(3.dp)) {
        SchaefferSeries.entries.forEach { series ->
            val selected = draft.series == series
            val enabled = draft.free(series).isNotEmpty()
            val color = cubageAccent(draft.family)
            Box(Modifier.weight(1f).clip(RoundedCornerShape(11.dp))
                .background(if (selected) color else Color.Transparent)
                .testTag("family_series_${series.name}").selectable(selected, enabled, Role.RadioButton) { draft.select(series) }
                .heightIn(min = 48.dp).padding(horizontal = 6.dp, vertical = 5.dp), contentAlignment = Alignment.Center) {
                Text(seriesLabel(series), fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 19.sp,
                    color = when {
                        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = .45f)
                        !selected -> MaterialTheme.colorScheme.onSurface
                        color.luminance() > .5f -> Color.Black
                        else -> Color.White
                    })
            }
        }
    }
}

@Composable
private fun NumberGrid(draft: Editor) {
    Text(stringResource(R.string.cub_v2_number), Modifier.padding(top = 14.dp, bottom = 8.dp), fontWeight = FontWeight.SemiBold)
    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
        val columns = if (maxWidth < 276.dp || LocalDensity.current.fontScale > 1.5f) 4 else 5
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            (1..20).chunked(columns).forEach { group ->
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    group.forEach { number -> NumberCell(draft, number, Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun NumberCell(draft: Editor, number: Int, modifier: Modifier) {
    val selected = draft.number == number
    val enabled = draft.series?.let { !draft.taken(it, number) } ?: false
    val color = if (selected) cubageAccent(draft.family) else MaterialTheme.colorScheme.surfaceContainer
    val text = if (color.luminance() > .5f) Color(0xFF14241E) else Color.White
    val label = stringResource(R.string.family_cubage_number_value, number)
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(color).testTag("family_number_$number")
        .semantics { contentDescription = label }
        .selectable(selected, enabled, Role.RadioButton) { draft.pick(number) }
        .heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
        Text(number.toString(), color = if (enabled) text else text.copy(alpha = .48f),
            textDecoration = if (!enabled && draft.adding) TextDecoration.LineThrough else null,
            fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Preference(draft: Editor) {
    val memory = draft.group.memory
    val last = memory.last
    if (last != null && last != memory.suggested && last != draft.tariff) {
        TextButton(onClick = { draft.select(last.series); draft.pick(last.number) }) {
            Text(stringResource(R.string.family_cubage_last, seriesLabel(last.series), last.number))
        }
    }
    CubageCheck(stringResource(R.string.cub_v2_form, familyTitle(draft.family).lowercase(Locale.FRANCE)),
        "family_default_${draft.family.name}", draft.draft.marked(memory), draft.tariff != null, draft::setDefault)
}

@Composable
private fun EditorActions(draft: Editor, enabled: Boolean, save: () -> Unit) {
    val pair = draft.tariff
    val group = draft.family
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp).background(cubageTint(group), RoundedCornerShape(12.dp))
        .padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(pair?.let { tariffLabel(it) } ?: stringResource(R.string.cub_v2_choose),
            Modifier.weight(1f), fontSize = 15.sp, color = cubageAccent(group))
        draft.volume?.let { Text(woodVolume(it), color = cubageAccent(group), fontSize = 18.sp,
            fontWeight = FontWeight.Bold, modifier = Modifier.testTag("family_preview")) }
    }
    CubageButton(stringResource(if (draft.adding) R.string.cub_v2_add_confirm else R.string.cub_v2_save),
        "family_save", enabled && draft.volume != null && (!draft.adding || pair !in draft.options), group, onClick = save)
    if (draft.adding && draft.options.size > 1) {
        TextButton(onClick = { draft.removing = true }, modifier = Modifier.fillMaxWidth().testTag("family_remove")) {
            Text(stringResource(R.string.cub_v2_remove))
        }
    } else if (!draft.adding) {
        var why by remember { mutableStateOf(false) }
        TextButton(onClick = { why = !why }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.cub_v2_why)) }
        if (why) Text(stringResource(R.string.cub_v2_explicit), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun RemoveRates(draft: Editor, remove: (FamilyTariff) -> Unit) {
    for (tariff in draft.options.filterNot { it == draft.initial.tariff }) {
        TextButton(onClick = { remove(tariff) }, Modifier.fillMaxWidth()
            .testTag("family_drop_${tariff.series.name}_${tariff.number}")) {
            Text(stringResource(R.string.cub_v2_delete, tariffLabel(tariff)))
        }
    }
}
