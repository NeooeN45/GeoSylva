package com.forestry.counter.presentation.screens.packs.offline

import android.text.format.Formatter
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.forestry.counter.R
import com.quintessences.geosylva.cartography.ui.dialog.*
import com.forestry.counter.data.packs.offline.OfflinePackPlan

/** Séparer les estimations natives des données de style et des allocations temporaires inconnues. */
@Composable
internal fun OfflinePackEstimateSheet(plan: OfflinePackPlan, wifiOnly: Boolean, busy: Boolean,
    onWifiOnly: (Boolean) -> Unit, onConfirm: () -> Unit, onModify: () -> Unit) {
    val context = LocalContext.current
    val transfer = runCatching { Math.addExact(plan.tiles.tileTransferBytes, plan.datasetTransferBytes) }.getOrNull()
    val minimum = runCatching { plan.knownAdditionalBytes }.getOrNull()
    val fits = runCatching { plan.knownMinimumFits }.getOrDefault(false)
    fun bytes(value: Long?) = value?.let { Formatter.formatFileSize(context, it) }
    GeoContextDialog(
        kind = GeoDialogKind.INFO,
        modifier = Modifier.testTag("offline_estimate_confirmation_sheet"),
        onDismissRequest = onModify,
        title = { Text(plan.input.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.offline_zooms, plan.input.definition.minZoom, plan.input.definition.maxZoom), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.offline_estimate_unknown_parts), style = MaterialTheme.typography.bodySmall)
                EstimateLine(stringResource(R.string.offline_estimate_transfer_label), bytes(transfer) ?: stringResource(R.string.offline_unknown))
                EstimateLine(stringResource(R.string.offline_estimate_minimum_label), bytes(minimum) ?: stringResource(R.string.offline_unknown))
                EstimateLine(stringResource(R.string.offline_storage_free_label), bytes(plan.availableBytes) ?: stringResource(R.string.offline_unknown))
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.offline_wifi_only), Modifier.weight(1f))
                    Switch(wifiOnly, onWifiOnly)
                }
                Text(stringResource(R.string.offline_estimate_margin, plan.tiles.errorMargin.toString()), style = MaterialTheme.typography.bodySmall)
                if (!fits) Text(stringResource(R.string.offline_storage_insufficient), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            GeoDialogDismissButton(onModify, Modifier.testTag("offline_estimate_modify")) {
                Text(stringResource(R.string.offline_modify))
            }
        },
        confirmButton = {
            GeoDialogConfirmButton(onConfirm, enabled = fits && !busy, modifier = Modifier.testTag("offline_estimate_download")) {
                Text(stringResource(R.string.offline_pack_download))
            }
        },
    )
}

@Composable
private fun EstimateLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
    HorizontalDivider()
}
