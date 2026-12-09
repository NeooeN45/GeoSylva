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

/** Autorisation contextuelle ; la notification permet de continuer écran éteint ou hors de cette page. */
@Composable
fun MartelageGpsTracking(session: InventaireSession?, enabled: Boolean = true) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var permitted by remember { mutableStateOf(MartelageGpsService.hasPermission(context)) }
    val status by MartelageGpsService.currentStatus.collectAsStateWithLifecycle()
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permitted = MartelageGpsService.hasPermission(context)
    }
    DisposableEffect(lifecycle, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permitted = MartelageGpsService.hasPermission(context)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(session?.sessionId, session?.martelageState, permitted) {
        if (session?.placetteId != null && session.martelageState == MartelageStates.RUNNING && permitted) {
            MartelageGpsService.start(context, session.sessionId)
        } else if (session != null && status.sessionId == session.sessionId) {
            MartelageGpsService.stop(context, session.sessionId)
        }
    }
    if (session?.placetteId != null && session.martelageState == MartelageStates.RUNNING) {
        val currentStatus = status.takeIf { permitted && it.sessionId == session.sessionId }
        Column {
            if (currentStatus != null) {
                Text(currentStatus.message, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (currentStatus?.recording != true) {
                TextButton(
                    onClick = {
                        if (permitted) MartelageGpsService.start(context, session.sessionId)
                        else request.launch(if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.POST_NOTIFICATIONS)
                        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                    },
                    enabled = enabled,
                    modifier = Modifier.heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp),
                ) {
                    Icon(Icons.Outlined.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(stringResource(R.string.survey_gps_activate), Modifier.padding(start = 5.dp))
                }
            }
        }
    }
}
