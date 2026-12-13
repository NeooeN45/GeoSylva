package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.Park
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.R
import com.forestry.counter.domain.calculation.CubageFamily
import com.forestry.counter.domain.calculation.DefaultAction
import com.forestry.counter.domain.calculation.FamilyCubageIssue
import com.forestry.counter.domain.calculation.FamilyCubageOpening
import com.forestry.counter.domain.calculation.FamilyPrompt
import com.forestry.counter.domain.calculation.FamilySelection
import com.forestry.counter.domain.calculation.FamilyTariff
import com.forestry.counter.domain.calculation.SchaefferSeries

private data class FamilyDraft(
    val series: SchaefferSeries?,
    val number: Int?,
    val action: DefaultAction = DefaultAction.KEEP,
) {
    val tariff: FamilyTariff? get() = if (series != null && number != null) FamilyTariff(series, number) else null
}

private val cubageGreen: Color
    @Composable get() = if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) Color(0xFF00543F)
        else MaterialTheme.colorScheme.primary

/** Le parent gère le bandeau, le défilement et l'accès en lecture sans cubage. */
@Composable
fun FamilyCubagePanel(
    opening: FamilyCubageOpening,
    onConfirm: (Map<CubageFamily, FamilySelection>) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    // Une réouverture ne restaure jamais une attestation D130, même avec deux choix par défaut.
    key(opening) {
        var confirmed by remember { mutableStateOf(false) }
        var drafts by remember {
            mutableStateOf(opening.groups.mapValues { (_, group) ->
                val proposal = group.memory.suggested
                FamilyDraft(proposal?.series, proposal?.number)
            })
        }
        Column(modifier.fillMaxWidth()) {
            Text(stringResource(R.string.family_cubage_title), Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (opening.issue != null) {
                Text(stringResource(issueMessage(opening.issue)), color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@Column
            }
            Text(stringResource(R.string.family_cubage_hint), style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            for ((family, group) in opening.groups) {
                Spacer(Modifier.height(12.dp))
                FamilyTariffCard(family, group, drafts.getValue(family), enabled) { updated ->
                    drafts = drafts + (family to updated)
                }
            }
            Spacer(Modifier.height(16.dp))
            HorizontalDivider()
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .testTag("family_d130").toggleable(confirmed, enabled, Role.Checkbox) { confirmed = it },
                verticalAlignment = Alignment.CenterVertically) {
                Icon(if (confirmed) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                    null, Modifier.size(26.dp), tint = cubageGreen)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.family_cubage_d130), style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = {
                    onConfirm(drafts.mapValues { (_, value) ->
                        FamilySelection(requireNotNull(value.tariff), confirmed, value.action)
                    })
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("family_confirm"),
                enabled = enabled && confirmed && drafts.isNotEmpty() && drafts.values.all { it.tariff != null },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = cubageGreen,
                    contentColor = if (cubageGreen.luminance() > 0.5f) Color.Black else Color.White),
            ) {
                Text(stringResource(R.string.family_cubage_confirm), fontSize = 18.sp,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f, fill = false))
                Spacer(Modifier.width(12.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, null)
            }
        }
    }
}

private fun issueMessage(issue: FamilyCubageIssue): Int = when (issue) {
    FamilyCubageIssue.INACTIVE_SESSION -> R.string.family_cubage_inactive
    FamilyCubageIssue.INVALID_SCOPE -> R.string.family_cubage_scope
    FamilyCubageIssue.NO_TREES -> R.string.family_cubage_empty
    FamilyCubageIssue.INVALID_TREE, FamilyCubageIssue.INVALID_SOURCE -> R.string.family_cubage_invalid
    FamilyCubageIssue.UNKNOWN_SPECIES_FAMILY -> R.string.family_cubage_species_missing
    FamilyCubageIssue.DIAMETER_OUTSIDE_CLASSES -> R.string.family_cubage_classes
    FamilyCubageIssue.INVALID_ARCHIVE -> R.string.family_cubage_archive
}

@Composable
private fun seriesLabel(series: SchaefferSeries) = stringResource(when (series) {
    SchaefferSeries.RAPID -> R.string.class_volume_rapid
    SchaefferSeries.SLOW -> R.string.class_volume_slow
})

@Composable
private fun FamilyTariffCard(
    family: CubageFamily,
    group: FamilyPrompt,
    draft: FamilyDraft,
    enabled: Boolean,
    onUpdate: (FamilyDraft) -> Unit,
) {
    val broad = family == CubageFamily.FEUILLUS
    val title = stringResource(if (broad) R.string.family_cubage_broad else R.string.family_cubage_conifer)
    val colors = MaterialTheme.colorScheme
    val light = colors.surface.luminance() > 0.5f
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(9.dp),
        border = BorderStroke(1.dp, if (light) Color(0xFFA8B5B1) else colors.outline),
        color = if (light) Color.White else colors.surfaceContainer, contentColor = colors.onSurface) {
        Column(Modifier.padding(horizontal = 10.dp).padding(top = 9.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Icon(if (broad) Icons.Outlined.Eco else Icons.Outlined.Park, null,
                    Modifier.size(36.dp), tint = cubageGreen)
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(title, Modifier.weight(1f).semantics { heading() }, fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium, fontSize = 19.sp)
                        Text(pluralStringResource(R.plurals.family_cubage_stems, group.count, group.count),
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Text(group.speciesNames.joinToString(" · "), style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(5.dp))
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val series: @Composable (Modifier) -> Unit = { modifier ->
                    val label = draft.series?.let { seriesLabel(it) } ?: stringResource(R.string.family_cubage_method)
                    TariffDropdown(modifier, "family_series_${family.name}", label, enabled,
                        stringResource(R.string.family_cubage_method_label, title, label)) { dismiss ->
                        SchaefferSeries.entries.forEach { option ->
                            DropdownMenuItem(text = { Text(seriesLabel(option)) },
                                modifier = Modifier.testTag("family_series_${option.name}"), onClick = {
                                    if (draft.series != option) onUpdate(FamilyDraft(option, null))
                                    dismiss()
                                })
                        }
                    }
                }
                val number: @Composable (Modifier) -> Unit = { modifier ->
                    val label = draft.number?.let { stringResource(R.string.family_cubage_number_value, it) }
                        ?: stringResource(R.string.family_cubage_number)
                    TariffDropdown(modifier, "family_number_${family.name}", label, enabled && draft.series != null,
                        stringResource(R.string.family_cubage_number_label, title, label)) { dismiss ->
                        for (n in 1..20) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.family_cubage_number_value, n)) },
                                modifier = Modifier.testTag("family_number_$n"), onClick = {
                                    if (n != draft.number) onUpdate(FamilyDraft(draft.series, n))
                                    dismiss()
                                })
                        }
                    }
                }
                if (maxWidth < 275.dp * LocalDensity.current.fontScale) {
                    Column { series(Modifier.fillMaxWidth()); number(Modifier.fillMaxWidth()) }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        series(Modifier.weight(0.65f))
                        number(Modifier.weight(0.35f))
                    }
                }
            }
            val marked = when (draft.action) {
                DefaultAction.SET -> true
                DefaultAction.CLEAR -> false
                DefaultAction.KEEP -> draft.tariff != null && draft.tariff == group.memory.default
            }
            val canMark = enabled && draft.tariff != null
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("family_default_${family.name}")
                .toggleable(marked, canMark, Role.Checkbox) {
                    onUpdate(draft.copy(action = if (it) DefaultAction.SET else DefaultAction.CLEAR))
                }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = marked, onCheckedChange = null, enabled = canMark,
                    colors = CheckboxDefaults.colors(checkedColor = cubageGreen))
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.family_cubage_default), style = MaterialTheme.typography.bodyLarge)
            }
            val last = group.memory.last
            if (last != null && last != group.memory.suggested && last != draft.tariff) {
                Text(stringResource(R.string.family_cubage_last, seriesLabel(last.series), last.number),
                    Modifier.clickable(enabled = enabled) { onUpdate(FamilyDraft(last.series, last.number)) }
                        .fillMaxWidth().padding(vertical = 12.dp), color = cubageGreen)
            }
        }
    }
}

@Composable
private fun TariffDropdown(
    modifier: Modifier,
    tag: String,
    label: String,
    enabled: Boolean,
    description: String,
    options: @Composable (dismiss: () -> Unit) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Box(modifier.heightIn(min = 48.dp).testTag(tag).semantics { contentDescription = description }
        .clickable(enabled, role = Role.Button) { expanded = true }, contentAlignment = Alignment.Center) {
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(7.dp),
            color = if (colors.surface.luminance() > 0.5f) Color(0xFFFAFBFA) else colors.surface,
            contentColor = if (enabled) colors.onSurface else colors.onSurfaceVariant,
            border = BorderStroke(1.dp, colors.outline)) {
            Row(Modifier.heightIn(min = 39.dp).padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Icon(Icons.Filled.ExpandMore, null, Modifier.size(20.dp))
            }
        }
        DropdownMenu(expanded = expanded && enabled, onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 320.dp)) {
            options { expanded = false }
        }
    }
}
