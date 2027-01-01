package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.forestry.counter.R
import com.forestry.counter.domain.model.InventaireSession
import com.forestry.counter.domain.model.MartelageStates
import com.forestry.counter.domain.model.SurveyPurpose
import com.forestry.counter.domain.model.Tige
import com.forestry.counter.domain.repository.SurveyContextRepository
import com.forestry.counter.presentation.components.SurveyBadge
import com.forestry.counter.presentation.components.SurveyTone
import com.forestry.counter.presentation.components.colors
import com.forestry.counter.presentation.components.labelResource
import com.forestry.counter.presentation.components.visualIcon
import com.forestry.counter.presentation.components.visualTone
import com.forestry.counter.presentation.utils.DateTimeFormatter as DisplayDates
import java.util.Date
import kotlinx.coroutines.CancellationException
import com.quintessences.geosylva.cartography.ui.dialog.GeoContextDialog
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogKind
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogConfirmButton
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogDismissButton
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogNotice
import androidx.compose.ui.platform.testTag

@Composable
internal fun PlacetteActionsMenu(
    expanded: Boolean,
    canReorder: Boolean,
    onDismiss: () -> Unit,
    onReorder: () -> Unit,
    onPhoto: () -> Unit,
    onDelete: () -> Unit,
) {
    val (dangerContainer, dangerContent) = SurveyTone.DANGER.colors()
    MaterialTheme(shapes = MaterialTheme.shapes.copy(extraSmall = RoundedCornerShape(18.dp))) {
        DropdownMenu(expanded = expanded, onDismissRequest = onDismiss,
            modifier = Modifier.widthIn(min = 248.dp).padding(horizontal = 5.dp)) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.survey_reorder_species), style = MaterialTheme.typography.titleSmall) },
                leadingIcon = { SurveyBadge(Icons.Default.SwapVert, SurveyTone.INVENTORY) },
                enabled = canReorder,
                onClick = onReorder,
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.photo_take), style = MaterialTheme.typography.titleSmall) },
                leadingIcon = { SurveyBadge(Icons.Default.CameraAlt, SurveyTone.INVENTORY) },
                onClick = onPhoto,
            )
            DropdownMenuItem(
                modifier = Modifier.padding(vertical = 3.dp).clip(RoundedCornerShape(12.dp)).background(dangerContainer),
                text = { Text(stringResource(R.string.delete_placette), color = dangerContent,
                    style = MaterialTheme.typography.titleSmall) },
                leadingIcon = {
                    Icon(Icons.Default.Delete, contentDescription = null, tint = dangerContent,
                        modifier = Modifier.padding(horizontal = 8.dp).size(24.dp))
                },
                onClick = onDelete,
            )
        }
    }
}

@Composable
internal fun PlacetteDeleteDialog(
    name: String,
    hasActiveSurvey: Boolean,
    canDelete: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    GeoContextDialog(
        kind = GeoDialogKind.SENSITIVE,
        modifier = Modifier.testTag("survey_dialog_panel"),
        title = { Text(stringResource(R.string.survey_plot_delete_title)) },
        icon = { Icon(Icons.Default.Delete, contentDescription = null) },
        onDismissRequest = { if (!busy) onDismiss() },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GeoDialogNotice(sensitive = true) { Text(stringResource(R.string.survey_plot_delete_description, name)) }
                if (hasActiveSurvey) Text(stringResource(R.string.survey_plot_delete_active),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        dismissButton = {
            GeoDialogDismissButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.cancel)) }
        },
        confirmButton = {
            GeoDialogConfirmButton(onClick = onConfirm, enabled = canDelete && !busy) { Text(stringResource(R.string.delete)) }
        },
    )
}

@Composable
internal fun EmptySurveyHistory() {
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(17.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SurveyBadge(Icons.Outlined.Description, SurveyTone.INVENTORY)
            Text(stringResource(R.string.survey_history_no_entries), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.survey_history_no_entries_description),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun SurveyHistoryCard(
    session: InventaireSession,
    trees: List<Tige>,
    contextRepository: SurveyContextRepository?,
    contextRevision: Int,
    onOpen: ((String) -> Unit)?,
) {
    val purpose by produceState<SurveyPurpose?>(null, session.sessionId, contextRepository, contextRevision) {
        try {
            value = contextRepository?.getContext(session.sessionId)?.draft?.purpose
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Un contexte indisponible ne permet pas de déduire le type du relevé.
            value = null
        }
    }
    val running = session.martelageState == MartelageStates.RUNNING
    val open = if (running) null else onOpen
    val shape = RoundedCornerShape(16.dp)
    Surface(modifier = Modifier.fillMaxWidth(), shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, if (running) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant), shadowElevation = 1.dp) {
        Row(
            Modifier.fillMaxWidth().then(if (open == null) Modifier else Modifier.clickable(role = Role.Button) {
                open(session.sessionId)
            }).padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalAlignment = Alignment.Top,
        ) {
            SurveyBadge(purpose.visualIcon, purpose.visualTone)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SurveyHistoryTitle(purpose, session.martelageState)
                SurveyHistoryDetails(session, purpose, trees)
            }
            if (open != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(R.string.martelage_session_open_synthesis),
                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.Bottom).size(18.dp))
        }
    }
}

@Composable
private fun SurveyHistoryTitle(purpose: SurveyPurpose?, state: String?) {
    val running = state == MartelageStates.RUNNING
    val paused = state == MartelageStates.PAUSED
    val (background, foreground) = when {
        running -> SurveyTone.FOREST.colors()
        paused -> SurveyTone.AMBER.colors()
        else -> MaterialTheme.colorScheme.surfaceContainerLow to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(purpose.labelResource), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold)
        Surface(shape = RoundedCornerShape(16.dp), color = background, contentColor = foreground) {
            Text(
                stringResource(when {
                    running -> R.string.martelage_session_running
                    paused -> R.string.martelage_session_paused
                    else -> R.string.martelage_session_closed
                }),
                Modifier.padding(horizontal = 8.dp, vertical = 3.dp), style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun SurveyHistoryDetails(session: InventaireSession, purpose: SurveyPurpose?, trees: List<Tige>) {
    val locale = LocalConfiguration.current.locales[0]
    val date = remember(session.dateDebut, locale, java.util.TimeZone.getDefault().id) {
        DisplayDates.displayDateTime(locale).format(Date(session.dateDebut))
    }
    Text(stringResource(R.string.survey_history_metadata, date,
        stringResource(R.string.martelage_session_revision, session.revisionNumber)),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val treeCount = trees.size
    val speciesCount = remember(trees) { trees.map { it.essenceCode }.distinct().size }
    val treePlural = if (purpose == SurveyPurpose.MARKING) R.plurals.tree_count else R.plurals.survey_stem_count
    Text(stringResource(R.string.survey_history_metadata, pluralStringResource(treePlural, treeCount, treeCount),
        pluralStringResource(R.plurals.species_count, speciesCount, speciesCount)), style = MaterialTheme.typography.labelLarge)
}
