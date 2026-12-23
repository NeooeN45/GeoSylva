package com.forestry.counter.presentation.components

import android.os.Looper
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.forestry.counter.domain.location.TreeHeightRules
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withTimeoutOrNull
import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.forestry.counter.R
import com.quintessences.geosylva.cartography.ui.dialog.GeoContextDialog
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogConfirmButton
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogDismissButton
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogKind

/**
 * Mini-dialogue 2 étapes pour mesurer la distance avec le GPS :
 *  1. Marcher jusqu'au pied de l'arbre → enregistrer position 1
 *  2. Revenir au point de mesure → enregistrer position 2
 *  3. Calcul automatique de la distance horizontale
 */
@Composable
fun GpsDistanceMeasureDialog(
    onResult: (distanceM: Double) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(LocationManager::class.java) }
    fun precise() = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

    var hasPermission by remember { mutableStateOf(precise()) }
    var pos1 by remember { mutableStateOf<Location?>(null) }
    var pos2 by remember { mutableStateOf<Location?>(null) }
    var failure by remember { mutableStateOf<Int?>(null) }
    var request by remember { mutableStateOf<Long?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hasPermission = precise()
    }
    LifecycleResumeEffect(Unit) {
        hasPermission = precise()
        onPauseOrDispose { request = null }
    }
    val loading = request != null
    val step = if (pos1 == null) 1 else if (pos2 == null) 2 else 3
    val distanceM = pos1?.let { first -> pos2?.let { first.distanceTo(it).toDouble() } }
    LaunchedEffect(request) {
        val start = request ?: return@LaunchedEffect
        val point = if (manager != null && precise()) freshPosition(manager, start) else null
        if (request != start) return@LaunchedEffect
        request = null
        hasPermission = precise()
        val base = pos1
        when {
            point == null || !hasPermission -> failure = R.string.height_gps_unavailable
            base == null -> pos1 = point
            !TreeHeightRules.distinctFixes(base.distanceTo(point).toDouble(), base.accuracy, point.accuracy) ->
                failure = R.string.height_gps_overlap
            else -> pos2 = point
        }
    }

    GeoContextDialog(
        kind = GeoDialogKind.EDIT,
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.GpsFixed, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(stringResource(R.string.gps_distance_title)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (!hasPermission) {
                    Text(
                        stringResource(R.string.gps_distance_no_permission),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                    GeoDialogDismissButton(onClick = {
                        permission.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
                    }) { Text(stringResource(R.string.height_gps_permission)) }
                } else {
                    // Indicateur étapes
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StepDot(done = pos1 != null, active = step == 1, number = 1)
                        HorizontalDivider(modifier = Modifier.width(20.dp).height(1.dp))
                        StepDot(done = pos2 != null, active = step == 2, number = 2)
                        HorizontalDivider(modifier = Modifier.width(20.dp).height(1.dp))
                        StepDot(done = distanceM != null, active = step == 3, number = 3)
                    }

                    // Description de l'étape courante
                    val description = when (step) {
                        1 -> stringResource(R.string.gps_distance_step1)
                        2 -> stringResource(R.string.gps_distance_step2)
                        else -> null
                    }
                    description?.let {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    if (step == 1) Icons.Default.Forest else Icons.Default.MyLocation,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(it, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    // Résultat distance
                    distanceM?.let { d ->
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    stringResource(R.string.gps_distance_result_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    String.format("%.1f m", d),
                                    style = MaterialTheme.typography.displaySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    failure?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                    pos1?.let { Text(stringResource(R.string.height_gps_first, it.accuracy)) }
                    pos2?.let { Text(stringResource(R.string.height_gps_second, it.accuracy)) }

                    // Indicateur de chargement GPS
                    if (loading) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text(
                                stringResource(R.string.gps_distance_waiting),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Bouton enregistrer position
                    if (step in 1..2 && !loading) {
                        FilledTonalButton(
                            onClick = {
                                failure = null
                                request = SystemClock.elapsedRealtimeNanos()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                if (step == 1) Icons.Default.Forest else Icons.Default.MyLocation,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (step == 1) stringResource(R.string.gps_distance_record1)
                                else stringResource(R.string.gps_distance_record2)
                            )
                        }
                    }

                }
            }
        },
        confirmButton = {
            if (distanceM != null && hasPermission) {
                GeoDialogConfirmButton(onClick = { onResult(distanceM) }) {
                    Text(stringResource(R.string.gps_distance_use))
                }
            }
        },
        dismissButton = {
            GeoDialogDismissButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
private fun StepDot(done: Boolean, active: Boolean, number: Int) {
    val color = when {
        done   -> Color(0xFF2E7D32)
        active -> MaterialTheme.colorScheme.primary
        else   -> MaterialTheme.colorScheme.outline
    }
    Surface(
        shape = androidx.compose.foundation.shape.CircleShape,
        color = if (done || active) color else color.copy(alpha = 0.2f),
        modifier = Modifier.size(24.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (done) Icon(Icons.Default.Check, null, modifier = Modifier.size(14.dp), tint = Color.White)
            else Text("$number", style = MaterialTheme.typography.labelSmall, color = if (active) Color.White else color)
        }
    }
}

/** Chaque pression attend son propre point GNSS. Une annulation ou un délai dépassé libère l'écoute. */
@SuppressLint("MissingPermission")
private suspend fun freshPosition(manager: LocationManager, start: Long): Location? =
    withTimeoutOrNull(TreeHeightRules.GPS_TIMEOUT_MS) {
        callbackFlow<Location> {
            val provider = LocationManager.GPS_PROVIDER
            val listener = object : LocationListener {
                override fun onLocationChanged(loc: Location) {
                    if (loc.hasAccuracy() && TreeHeightRules.acceptableFix(
                            start, SystemClock.elapsedRealtimeNanos(), loc.elapsedRealtimeNanos, loc.accuracy
                        )) trySend(Location(loc))
                }
                override fun onProviderDisabled(provider: String) { close() }
                override fun onProviderEnabled(provider: String) = Unit
                @Deprecated("Anciennes versions Android")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            }
            try {
                if (manager.isProviderEnabled(provider)) {
                    manager.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
                } else close()
            } catch (_: SecurityException) {
                close()
            } catch (_: IllegalArgumentException) {
                close()
            }
            awaitClose {
                try { manager.removeUpdates(listener) } catch (_: SecurityException) {
                    // L'autorisation a été retirée pendant la mesure.
                }
            }
        }.firstOrNull()
    }
