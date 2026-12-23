package com.forestry.counter.presentation.components

import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.R
import com.forestry.counter.domain.location.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

@Composable
fun TreeHeightMeasureDialog(
    skipWaistWarning: Boolean,
    phoneHeightM: Float = 1.5f,
    onDismiss: () -> Unit,
    onResult: (heightM: Double) -> Unit,
    onPhoneHeightConfirmed: (Float) -> Unit = {},
    onSkipWarningForever: () -> Unit,
    target: String = ""
) {
    val context = LocalContext.current
    val haptic  = LocalHapticFeedback.current
    val view    = LocalView.current
    var capability by rememberSaveable { mutableStateOf(TreeHeightMeasureTool.detectCapability(context)) }

    // Garde l'écran allumé pendant toute la mesure (essentiel en forêt)
    DisposableEffect(Unit) {
        val previous = view.keepScreenOn
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = previous }
    }

    var step by rememberSaveable { mutableStateOf(MeasureStep.DISTANCE) }
    var gpsEstimate by rememberSaveable { mutableStateOf(false) }
    var camera by rememberSaveable { mutableStateOf(true) }
    var extra by rememberSaveable { mutableStateOf(false) }

    var distanceInput        by rememberSaveable { mutableStateOf("") }
    var angleTop             by rememberSaveable { mutableStateOf<Double?>(null) }
    var angleBase            by rememberSaveable { mutableStateOf<Double?>(null) }
    var liveAngle            by remember { mutableStateOf<AngleMeasurement?>(null) }
    var phoneInput by rememberSaveable { mutableStateOf(phoneHeightM.toString().replace('.', ',')) }
    val phoneHeight = TreeHeightRules.decimal(phoneInput)?.takeIf { it in 0.3..2.5 }
    var useBaseAngle         by rememberSaveable { mutableStateOf(true) }
    var neverShowWarning by rememberSaveable { mutableStateOf(skipWaistWarning) }
    var manualAngleTopInput  by rememberSaveable { mutableStateOf("") }
    var manualAngleBaseInput by rememberSaveable { mutableStateOf("") }
    var showGpsDistance by rememberSaveable { mutableStateOf(false) }

    fun useManualAngles() {
        // Si le second capteur manque après la première visée, ne pas perdre l'angle déjà validé.
        angleTop?.let { manualAngleTopInput = it.toString() }
        angleBase?.let { manualAngleBaseInput = it.toString() }
        capability = SensorCapability.NONE
    }

    val distanceM = TreeHeightRules.decimal(distanceInput)?.takeIf { it > 0.0 }
    val effectiveAngleTop = if (capability == SensorCapability.NONE)
        TreeHeightRules.decimal(manualAngleTopInput) else angleTop
    val effectiveAngleBase = if (capability == SensorCapability.NONE)
        TreeHeightRules.decimal(manualAngleBaseInput) else angleBase

    // La stabilité autorise un appui. Elle ne permet pas de savoir si la cible est dans le viseur.
    val owner = LocalLifecycleOwner.current
    val isAiming = (step == MeasureStep.ANGLE_TOP && angleTop == null) ||
        (step == MeasureStep.ANGLE_BASE && angleBase == null)
    var sightAttempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(owner, step, isAiming, capability, showGpsDistance, sightAttempt) {
        liveAngle = null
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (isAiming && capability != SensorCapability.NONE) {
                var last = SystemClock.elapsedRealtimeNanos()
                val monitor = launch {
                    while (true) {
                        delay(150)
                        val elapsed = SystemClock.elapsedRealtimeNanos() - last
                        if (elapsed > 500_000_000L) liveAngle = null
                        if (elapsed > 5_000_000_000L) {
                            useManualAngles()
                            break
                        }
                    }
                }
                try {
                    TreeHeightMeasureTool.pitchFlow(context, capability).conflate().collectLatest {
                        if (it != null) last = it.elapsedNanos
                        liveAngle = it
                    }
                    useManualAngles()
                } catch (_: SecurityException) {
                    useManualAngles()
                } finally {
                    monitor.cancel()
                    liveAngle = null
                }
            }
        }
    }

    fun resetSight() {
        sightAttempt++
        angleTop = null
        angleBase = null
        manualAngleTopInput = ""
        manualAngleBaseInput = ""
        liveAngle = null
    }
    fun capture(top: Boolean, angle: Double) {
        if (top) {
            angleTop = angle
            angleBase = null
        } else angleBase = angle
        liveAngle = null
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    val result = remember(effectiveAngleTop, distanceM, phoneHeight, effectiveAngleBase, useBaseAngle, capability) {
        val top = effectiveAngleTop
        val d   = distanceM
        if (top != null && d != null && (if (useBaseAngle) effectiveAngleBase != null else phoneHeight != null)) {
            TreeHeightMeasureTool.calculateHeight(
                distanceM    = d,
                angleTopDeg  = top,
                angleBaseDeg = if (useBaseAngle) effectiveAngleBase else null,
                phoneHeightM = phoneHeight ?: Double.NaN,
                capability   = capability
            )
        } else null
    }


    val top = step == MeasureStep.ANGLE_TOP
    fun begin() {
        resetSight()
        camera = capability != SensorCapability.NONE
        step = MeasureStep.ANGLE_TOP
    }
    fun next() {
        liveAngle = null
        step = if (top && useBaseAngle) MeasureStep.ANGLE_BASE else MeasureStep.RESULT
    }
    fun previous() {
        liveAngle = null
        if (step == MeasureStep.RESULT && useBaseAngle) {
            angleBase = null
            step = MeasureStep.ANGLE_BASE
        } else if (step == MeasureStep.ANGLE_BASE || step == MeasureStep.RESULT) {
            angleTop = null
            angleBase = null
            step = MeasureStep.ANGLE_TOP
        } else {
            resetSight()
            step = MeasureStep.DISTANCE
        }
    }

    when {
        showGpsDistance -> GpsDistanceMeasureDialog(
            onResult = { d ->
                distanceInput = String.format("%.1f", d)
                gpsEstimate = true
                showGpsDistance = false
            }, onDismiss = { showGpsDistance = false }
        )
        step == MeasureStep.DISTANCE -> HeightPanel(
            stringResource(R.string.field_start), target, onDismiss, onBack = onDismiss,
            actions = {
                HeightPrimary(stringResource(if (capability == SensorCapability.NONE) R.string.field_no_sensor
                    else R.string.field_vise), if (capability == SensorCapability.NONE)
                    Icons.Default.Edit else Icons.Default.CameraAlt, distanceM != null &&
                    (useBaseAngle || phoneHeight != null), "ouvrir_viseur") {
                    if (neverShowWarning && !skipWaistWarning) onSkipWarningForever()
                    begin()
                }
            }
        ) {
            HeightBlock {
                Text(stringResource(R.string.field_distance), style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold)
                DecimalMeasurement(distanceInput, stringResource(R.string.field_dist_label)) {
                    distanceInput = it
                    gpsEstimate = false
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(10,15,20,25,30).forEach { n ->
                        Surface(onClick = { distanceInput = n.toString(); gpsEstimate = false },
                            color = if (distanceM == n.toDouble()) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(14.dp)) {
                            Box(Modifier.size(59.dp,48.dp), contentAlignment = Alignment.Center) {
                                Text("$n m", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
                Text(stringResource(if (gpsEstimate) R.string.field_gps_value else R.string.field_distwarn),
                    style = MaterialTheme.typography.bodySmall)
            }
            HeightAction(stringResource(R.string.field_estimate),stringResource(R.string.field_estimate_two),
                Icons.Default.MyLocation) { showGpsDistance = true }
            HeightBlock {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(if (useBaseAngle) R.string.field_two else R.string.field_single),
                        Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    if (useBaseAngle) HeightPill(stringResource(R.string.field_advised))
                    IconButton(onClick = { extra = !extra }) {
                        Icon(if (extra) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            stringResource(R.string.field_technical))
                    }
                }
                if (useBaseAngle && !neverShowWarning) {
                    listOf(R.string.field_first,R.string.field_second).forEachIndexed { index, id ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            HeightPill((index+1).toString())
                            Text(stringResource(id), Modifier.padding(start = 9.dp), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Text(stringResource(R.string.field_both), style = MaterialTheme.typography.bodySmall)
                }
                if (extra || !useBaseAngle) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.height_measure_use_base_angle), Modifier.weight(1f))
                        Switch(useBaseAngle, onCheckedChange = { useBaseAngle = it })
                    }
                    if (!useBaseAngle) {
                        DecimalMeasurement(phoneInput, stringResource(R.string.height_measure_phone_height)) { phoneInput = it }
                        Text(stringResource(R.string.height_measure_phone_height_hint),style = MaterialTheme.typography.bodySmall)
                    }
                    if (useBaseAngle && !skipWaistWarning) Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(neverShowWarning,onCheckedChange = { neverShowWarning = it })
                        Text(stringResource(R.string.height_measure_waist_never_show),style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { useManualAngles(); camera = false }) {
                        Text(stringResource(R.string.field_no_sensor))
                    }
                }
            }
        }
        step == MeasureStep.RESULT -> HeightPanel(
            stringResource(R.string.field_verify), target, onDismiss, ::previous,
            actions = {
                FieldIcon(Icons.Default.Refresh, stringResource(R.string.field_retake), ::begin)
                HeightPrimary(if (result != null) stringResource(R.string.field_copy, String.format("%.1f",result.heightM))
                    else stringResource(R.string.height_measure_use_result), Icons.Default.Check, result != null,
                    "reporter_hauteur") {
                    result?.let {
                        if (!useBaseAngle && phoneHeight != null) onPhoneHeightConfirmed(phoneHeight.toFloat())
                        onResult(it.heightM)
                    }
                }
            }
        ) {
            Surface(shape = RoundedCornerShape(22.dp),color = MaterialTheme.colorScheme.primaryContainer) {
                Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Icon(Icons.Default.Forest, null, Modifier.size(64.dp))
                    Column {
                        Text(stringResource(R.string.height_measure_result_title),style = MaterialTheme.typography.bodyMedium)
                        Text(result?.let { String.format("%.1f m",it.heightM) } ?: "—",
                            style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                        Text(stringResource(if (useBaseAngle) R.string.field_two else R.string.field_single),
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            HeightBlock {
                DetailRow(stringResource(if (gpsEstimate) R.string.gps_distance_result_label else R.string.field_distance),
                    "$distanceInput m")
                HorizontalDivider()
                DetailRow(stringResource(R.string.height_measure_detail_angle_top),String.format("%+.2f°",effectiveAngleTop))
                HorizontalDivider()
                if (useBaseAngle) DetailRow(stringResource(R.string.height_measure_detail_angle_base),
                    String.format("%+.2f°",effectiveAngleBase))
                else DetailRow(stringResource(R.string.height_measure_detail_phone_h), "$phoneInput m")
            }
            Text(stringResource(if (result == null) R.string.height_measure_result_incomplete else R.string.field_check),
                style = MaterialTheme.typography.bodyMedium, color = if (result == null) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        camera && capability != SensorCapability.NONE -> HeightCameraAimOverlay(
            liveAngle = liveAngle, isBaseAngle = !top, doubleSight = useBaseAngle, target = target,
            distance = distanceInput, onDismiss = ::previous, onSensor = { camera = false },
            onClose = onDismiss, onRestart = ::begin, onCapture = { angle ->
                capture(top, angle)
                next()
            }
        )
        else -> {
            val manual = capability == SensorCapability.NONE
            val v = if (top) manualAngleTopInput else manualAngleBaseInput
            val angle = if (top) effectiveAngleTop else effectiveAngleBase
            val valid = angle != null && angle > -90.0 && angle < 90.0
            fun input(s: String) {
                if (top) { manualAngleTopInput = s; manualAngleBaseInput = "" }
                else manualAngleBaseInput = s
            }
            HeightPanel(stringResource(if (top) R.string.field_aim_top else R.string.field_aim_base),
                target, onDismiss, ::previous, actions = {
                    HeightPrimary(stringResource(if (manual) R.string.height_measure_next else R.string.height_measure_capture),
                        Icons.Default.Check, if (manual) valid else
                            TreeHeightRules.canCapture(liveAngle,SystemClock.elapsedRealtimeNanos()), "angle_valider") {
                        if (manual && valid) next()
                        else {
                            val sample = liveAngle
                            if (!manual && sample != null && TreeHeightRules.canCapture(sample,SystemClock.elapsedRealtimeNanos())) {
                                capture(top,sample.avgPitchDeg.toDouble())
                                next()
                            }
                        }
                    }
                }) {
                HeightBlock {
                    Text(stringResource(if (top) R.string.height_measure_aim_top_desc else R.string.height_measure_aim_base_desc))
                    if (manual) {
                        OutlinedTextField(v, ::input, modifier = Modifier.fillMaxWidth(), singleLine = true,
                            label = { Text(stringResource(R.string.field_angle)) }, suffix = { Text("°") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            leadingIcon = { TextButton(onClick = {
                                input(if (v.startsWith("-")) v.drop(1) else "-" + v.removePrefix("+"))
                            }) { Text("±") } }, isError = v.isNotBlank() && !valid)
                        Text(stringResource(if (v.isNotBlank() && !valid) R.string.field_bad_angles
                            else R.string.height_measure_angle_manual_hint), style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text(liveAngle?.let { String.format("%+.1f°",it.avgPitchDeg) } ?: "—",
                            style = MaterialTheme.typography.headlineLarge)
                        Text(stringResource(if (capability == SensorCapability.HIGH) R.string.height_sensor_high
                            else R.string.height_sensor_basic),style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { camera = true }) { Text(stringResource(R.string.height_camera_aim_button)) }
                        TextButton(onClick = ::useManualAngles) { Text(stringResource(R.string.field_no_sensor)) }
                    }
                }
            }
        }
    }
}

private enum class MeasureStep { DISTANCE, ANGLE_TOP, ANGLE_BASE, RESULT }

@Composable
private fun DecimalMeasurement(value: String, label: String, onChange: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = onChange, modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(15.dp), singleLine = true,
        label = { Text(label) }, suffix = { Text("m") },
        textStyle = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done))
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label,Modifier.weight(1f),style = MaterialTheme.typography.bodyMedium)
        Text(value,fontWeight = FontWeight.SemiBold)
    }
}
