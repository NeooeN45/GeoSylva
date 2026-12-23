package com.forestry.counter.presentation.screens.field

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay

/** État éphémère. Aucun historique, accès en arrière-plan ou recours à une dernière position connue. */
internal class ObservationGps {
    var running by mutableStateOf(false)
        private set
    var pending by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
        private set
    var sample by mutableStateOf<ObservationPoint?>(null)
        private set
    private var measured = 0L
    private var since = 0L
    private var generation by mutableLongStateOf(0L)
    val session get() = generation

    fun start() {
        stop()
        since = SystemClock.elapsedRealtimeNanos()
        running = true
    }

    fun stop(reason: String? = null) {
        generation++
        running = false
        pending = false
        sample = null
        measured = 0
        error = reason
    }

    fun receive(location: Location) {
        val stamp = location.elapsedRealtimeNanos
        if (!running || !location.hasAccuracy() || stamp < since || stamp <= measured) return
        val now = SystemClock.elapsedRealtimeNanos()
        if (stamp > now || !observationFixValid(location.latitude, location.longitude,
                location.accuracy.toDouble(), (now - stamp) / 1_000_000L)) return
        measured = stamp
        sample = ObservationPoint(location.latitude, location.longitude, location.accuracy.toDouble())
    }

    fun current(): ObservationPoint? {
        val now = SystemClock.elapsedRealtimeNanos()
        if (!running) return null
        if (measured == 0L && now - since > 30_000_000_000L) stop("Aucun signal GPS. Touchez la carte ou réessayez.")
        if (measured > 0L && now - measured > 15_000_000_000L) stop("Signal GPS perdu. Touchez la carte ou réessayez.")
        return sample
    }
}

private fun Context.preciseLocationAllowed() = ContextCompat.checkSelfPermission(this,
    Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

internal fun Context.observationGpsAvailable(): Boolean = preciseLocationAllowed() && runCatching {
    getSystemService(LocationManager::class.java)?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true
}.getOrDefault(false)

@SuppressLint("MissingPermission") // Contrôle avant abonnement, lors du suivi et avant validation.
@Composable internal fun observationGps(
    gps: ObservationGps, vm: FieldJournalViewModel, draftId: String,
): () -> Unit {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val lifecycle = owner.lifecycle
    val denied = "Localisation précise requise pour le GPS. Le placement sur carte reste disponible."
    val disabled = "GPS indisponible. Activez la localisation ou touchez la carte."
    fun begin() {
        if (draftId != vm.currentPhotoDraftId()) gps.stop()
        else if (!context.preciseLocationAllowed()) gps.stop(denied)
        else if (!context.observationGpsAvailable()) gps.stop(disabled)
        else gps.start()
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (gps.pending) begin()
    }
    var resumed by remember(owner) { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(owner, gps) {
        val observer = LifecycleEventObserver { _, event ->
            resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            if (event == Lifecycle.Event.ON_PAUSE && gps.running) gps.stop("GPS en pause. Relancez-le pour actualiser la position.")
            if (event == Lifecycle.Event.ON_STOP && gps.pending) gps.stop()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); gps.stop() }
    }
    val generation = gps.session
    if (gps.running && resumed) {
        DisposableEffect(gps, generation, context) {
            val provider = context.getSystemService(LocationManager::class.java)
            var attached = false
            fun active() = gps.session == generation && gps.running && resumed && draftId == vm.currentPhotoDraftId()
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    if (active() && location.provider == LocationManager.GPS_PROVIDER) gps.receive(location)
                }
                override fun onProviderDisabled(provider: String) { if (active()) gps.stop(disabled) }
                override fun onProviderEnabled(provider: String) = Unit
                @Deprecated("Anciennes versions Android")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            }
            try {
                if (active() && provider != null && context.observationGpsAvailable()) {
                    provider.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener, Looper.getMainLooper())
                    attached = true
                } else gps.stop(disabled)
            } catch (_: SecurityException) { gps.stop(denied) }
            catch (_: IllegalArgumentException) { gps.stop(disabled) }
            // Ne pas attendre une nouvelle trame Compose quand l’activité passe en arrière-plan.
            fun detach() {
                if (attached) {
                    provider?.removeUpdates(listener)
                    attached = false
                }
            }
            val stopObserver = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) detach()
            }
            lifecycle.addObserver(stopObserver)
            onDispose {
                lifecycle.removeObserver(stopObserver)
                detach()
            }
        }
        LaunchedEffect(gps, generation) {
            while (gps.running && gps.session == generation) {
                if (draftId != vm.currentPhotoDraftId()) gps.stop()
                else if (!context.observationGpsAvailable()) gps.stop(disabled)
                else gps.current()
                delay(500L)
            }
        }
    }
    return {
        if (!gps.running && !gps.pending && resumed) {
            if (context.preciseLocationAllowed()) begin()
            else {
                gps.pending = true
                permission.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
            }
        }
    }
}
