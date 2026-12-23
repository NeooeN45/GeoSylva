package com.forestry.counter.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.forestry.counter.R
import com.quintessences.geosylva.cartography.ui.dialog.GeoContextDialog
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogKind
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogConfirmButton
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogDismissButton
import androidx.compose.material3.Icon
import androidx.compose.ui.platform.testTag

@Composable
internal fun SurveyMissingHeightsDialog(
    essenceName: String,
    tarifLabel: String,
    missingClasses: List<Int>,
    onDismiss: () -> Unit,
    onConfigure: () -> Unit,
    onMeasure: () -> Unit,
    onSnooze: () -> Unit,
    onSkip: () -> Unit,
) {
    GeoContextDialog(
        kind = GeoDialogKind.INFO,
        modifier = Modifier.testTag("survey_dialog_panel"),
        title = { Text(stringResource(R.string.mandatory_heights_title)) },
        icon = { Icon(Icons.Default.Height, contentDescription = null) },
        onDismissRequest = onDismiss,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(essenceName, style = MaterialTheme.typography.titleMedium)
                Text(if (tarifLabel.isBlank()) stringResource(R.string.mandatory_heights_desc)
                    else stringResource(R.string.survey_heights_tarif, tarifLabel), style = MaterialTheme.typography.bodyMedium)
                if (missingClasses.isNotEmpty()) MissingHeightClasses(missingClasses, onMeasure)
            }
        },
        dismissButton = {
            GeoDialogDismissButton(onClick = onSnooze) { Text(stringResource(R.string.survey_heights_report)) }
            GeoDialogDismissButton(onClick = onSkip) { Text(stringResource(R.string.mandatory_heights_skip)) }
        },
        confirmButton = {
            GeoDialogConfirmButton(onClick = onConfigure) { Text(stringResource(R.string.configure_heights)) }
        },
    )
}

@Composable
private fun MissingHeightClasses(classes: List<Int>, onMeasure: () -> Unit) {
    val (background, foreground) = SurveyTone.AMBER.colors()
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
        color = background, contentColor = foreground) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(pluralStringResource(R.plurals.survey_heights_missing_classes, classes.size, classes.size),
                style = MaterialTheme.typography.titleSmall)
            val diameters = classes.map { diameter -> stringResource(R.string.diameter_cm_value_format, diameter) }
            Text(diameters.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = onMeasure, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.survey_heights_measure))
            }
        }
    }
}

@Composable
internal fun SurveyHeightReminderDialog(
    hours: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    GeoContextDialog(
        kind = GeoDialogKind.EDIT,
        modifier = Modifier.testTag("survey_dialog_panel"),
        title = { Text(stringResource(R.string.survey_heights_report)) },
        icon = { Icon(Icons.Outlined.Schedule, contentDescription = null) },
        onDismissRequest = onDismiss,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.survey_heights_report_question), style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (option in listOf(1, 4, 24)) {
                        val selected = hours == option
                        Surface(
                            modifier = Modifier.weight(1f),
                            color = if (selected) SurveyTone.FOREST.colors().first else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Row(
                                Modifier.selectable(selected, role = Role.RadioButton, onClick = { onSelect(option) })
                                    .heightIn(min = 48.dp).padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
                            ) {
                                RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(end = 4.dp))
                                Text(stringResource(R.string.survey_heights_report_hours, option), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            GeoDialogDismissButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
        confirmButton = {
            GeoDialogConfirmButton(onClick = onConfirm) { Text(stringResource(R.string.survey_heights_report)) }
        },
    )
}
