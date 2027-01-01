package com.forestry.counter.presentation.screens.forestry

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forestry.counter.R
import com.forestry.counter.data.service.MartelageGpsService
import com.forestry.counter.domain.model.InventaireSession
import com.forestry.counter.domain.model.MartelageStates

/** Seul un appui sur le bouton autorise le départ du tracé pour la séance affichée. */
@Composable
fun MartelageGpsTracking(session: InventaireSession?, enabled: Boolean = true) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var permitted by remember { mutableStateOf(MartelageGpsService.hasPermission(context)) }
    val status by MartelageGpsService.currentStatus.collectAsStateWithLifecycle()
    val active = session?.takeIf {
        it.placetteId != null && it.martelageState == MartelageStates.RUNNING
    }
    val activeId = active?.sessionId
    // Oublier la demande si le dossier ou la séance change pendant la fenêtre système.
    var pending by remember(activeId, active?.placetteId, active?.segmentStartedElapsedMs, active?.segmentBootCount, enabled) {
        mutableStateOf(false)
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permitted = MartelageGpsService.hasPermission(context)
        val accepted = pending && permitted && enabled
        pending = false
        if (accepted && active != null) MartelageGpsService.start(context, active)
    }
    DisposableEffect(lifecycle, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permitted = MartelageGpsService.hasPermission(context)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(session?.sessionId, activeId, permitted, status.sessionId, status.recording) {
        if (session != null && status.recording && status.sessionId == session.sessionId &&
            (activeId == null || !permitted)) {
            MartelageGpsService.stop(context, session.sessionId)
        }
    }
    if (active != null) {
        val currentStatus = status.takeIf { permitted && it.sessionId == activeId }
        val recording = currentStatus?.recording == true
        Column {
            if (currentStatus != null) {
                Text(currentStatus.message, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(stringResource(R.string.survey_gps_scope), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(
                onClick = {
                    when {
                        recording -> MartelageGpsService.stop(context, active.sessionId)
                        permitted -> MartelageGpsService.start(context, active)
                        else -> {
                            pending = true
                            request.launch(if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.POST_NOTIFICATIONS)
                            else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        }
                    }
                },
                enabled = recording || (enabled && !pending),
                modifier = Modifier.heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 4.dp),
            ) {
                Icon(Icons.Outlined.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                Text(stringResource(if (recording) R.string.survey_gps_stop else R.string.survey_gps_activate),
                    Modifier.padding(start = 5.dp))
            }
        }
    }
}
