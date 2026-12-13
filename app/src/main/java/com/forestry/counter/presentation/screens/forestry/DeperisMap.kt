package com.forestry.counter.presentation.screens.forestry

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.forestry.counter.R
import com.forestry.counter.domain.diagnostic.*
import com.forestry.counter.domain.location.ParcelBounds
import com.forestry.counter.domain.location.ParcelCoordinate
import com.forestry.counter.domain.location.ParcelGeometry
import com.forestry.counter.presentation.components.maps.rememberMapPhoneLocation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Chaque demande concerne uniquement le pied de l’arbre en cours. */
@Composable
internal fun CrownLocation(scope: String, position: CrownPosition?, enabled: Boolean, set: (CrownPosition?) -> Unit) {
    var running by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        running = it[Manifest.permission.ACCESS_FINE_LOCATION] == true
        failure = !running
    }
    if (running && enabled) {
        val fix = rememberMapPhoneLocation(true)
        LaunchedEffect(fix) {
            if (fix != null && fix.hasAccuracy() && fix.accuracy.isFinite() && fix.accuracy > 0 && fix.time > 0) {
                set(CrownPosition(fix.longitude, fix.latitude, fix.accuracy.toDouble(), fix.time))
                running = false
            }
        }
        LaunchedEffect(Unit) { delay(25_000); running = false; failure = true }
    }
    LaunchedEffect(enabled) { if (!enabled) running = false }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = {
            failure = false
            if (running) running = false
            else permission.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
        }, modifier = Modifier.weight(1f), enabled = enabled, contentPadding = PaddingValues(4.dp)) {
            Icon(Icons.Outlined.Place, stringResource(R.string.dep_fix))
            Spacer(Modifier.width(6.dp))
            Text(scope, Modifier.weight(1f), fontWeight = FontWeight.Medium)
            if (running) CircularProgressIndicator(Modifier.size(20.dp))
            else Icon(Icons.Outlined.MyLocation, null, Modifier.size(20.dp))
        }
        if (position != null) TextButton(onClick = { set(null) }, enabled = enabled) {
            Text(stringResource(R.string.dep_accuracy, position.accuracyM))
            Icon(Icons.Outlined.Close, stringResource(R.string.dep_clear), Modifier.size(17.dp))
        }
    }
    if (failure) Text(stringResource(R.string.dep_missing), color = MaterialTheme.colorScheme.error)
}

internal fun DeperisGrade.hex() = when (this) {
    DeperisGrade.A -> "#0C553A"
    DeperisGrade.B -> "#307947"
    DeperisGrade.C -> "#587723"
    DeperisGrade.D -> "#AD5505"
    DeperisGrade.E -> "#BD401E"
    DeperisGrade.F -> "#932733"
    DeperisGrade.MORT -> "#454743"
}

@Composable
internal fun CrownPreview(row: DeperisRecord, load: suspend (DeperisRecord) -> ByteArray, modifier: Modifier) {
    if (row.tree.photoId == null) return
    val photo by produceState<ByteArray?>(null, row.observationId) {
        value = try { load(row) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
    }
    photo?.let { CrownImage(it, modifier.clip(RoundedCornerShape(14.dp))) }
}

@Composable
internal fun DeperisMap(
    rows: List<DeperisRecord>, shape: String?, scope: String, photo: suspend (DeperisRecord) -> ByteArray,
    selected: DeperisRecord?, select: (DeperisRecord?) -> Unit, detail: () -> Unit, back: () -> Unit,
) {
    val located = remember(rows) { rows.filter { it.position != null } }
    val geometry by produceState<ParcelGeometry?>(null, shape) {
        value = withContext(Dispatchers.Default) {
            shape?.let { runCatching { if (it.trimStart().startsWith("{")) ParcelGeometry.fromGeoJson(it) else ParcelGeometry.fromWkt(it) }.getOrNull() }
        }
    }
    var page by remember(located) { mutableIntStateOf(0) }
    val subset = remember(located, page) { located.drop(page * 500).take(500) }
    val points = remember(subset) { subset.map { row -> requireNotNull(row.position).let { ParcelCoordinate(it.longitude, it.latitude) } } }
    val badges = remember(subset) { subset.associate {
        val tag = it.tree.tag
        val label = if (tag.length <= 6) tag else "…" + tag.takeLast(4)
        it.observationId to (label to it.tree.grade.hex())
    } }
    val bounds = remember(points, geometry) {
        if (points.isEmpty()) geometry?.bounds else ParcelBounds(
            (points.minOf { it.longitude } - 0.00022).coerceAtLeast(-180.0),
            (points.minOf { it.latitude } - 0.00022).coerceAtLeast(-90.0),
            (points.maxOf { it.longitude } + 0.00022).coerceAtMost(180.0),
            (points.maxOf { it.latitude } + 0.00022).coerceAtMost(90.0))
    }
    val active = subset.singleOrNull { it.observationId == selected?.observationId }
    Box(Modifier.fillMaxSize()) {
        GeographicSelectionMap(
            featureCollectionJson = """{"type":"FeatureCollection","features":[]}""", selectedFeatureId = null,
            initialBounds = bounds, onMapClick = { select(null) }, onViewportChanged = { _, _ -> },
            modifier = Modifier.fillMaxSize(), plotPoints = points, parcelGeometry = geometry,
            plotPointIds = subset.map { it.observationId }, pointBadges = badges, selectedPlotId = active?.observationId,
            onPlotSelected = { id -> select(subset.singleOrNull { it.observationId == id }) },
            controlsTopPadding = 112.dp, mapBottomPadding = if (active == null) 94.dp else 196.dp,
        )
        Surface(Modifier.fillMaxWidth().statusBarsPadding().padding(10.dp), shape = RoundedCornerShape(26.dp), shadowElevation = 4.dp) {
            Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.deperis_back)) }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.dep_map), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                    Text(scope.substringAfter(" · "), style = MaterialTheme.typography.bodyMedium)
                }
                if (located.size > 500) TextButton(onClick = { page = (page + 1) % ((located.size + 499) / 500); select(null) }) {
                    Text("${page + 1} / ${(located.size + 499) / 500}")
                }
            }
        }
        Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(8.dp),
            shape = RoundedCornerShape(24.dp), shadowElevation = 5.dp) {
            if (active == null) Text(stringResource(R.string.dep_located, located.size, rows.size), Modifier.padding(14.dp))
            else Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                CrownPreview(active, photo, Modifier.size(88.dp))
                Column(Modifier.weight(1f)) {
                    Text("${active.tree.tag} · ${active.tree.species}", fontWeight = FontWeight.Bold)
                    Surface(color = Color(android.graphics.Color.parseColor(active.tree.grade.hex())),
                        contentColor = Color.White, shape = RoundedCornerShape(8.dp)) {
                        val grade = active.tree.grade
                        val message = when (grade) {
                            DeperisGrade.A, DeperisGrade.B -> R.string.dep_low
                            DeperisGrade.C -> R.string.dep_mid
                            DeperisGrade.D -> R.string.dep_degraded
                            DeperisGrade.E, DeperisGrade.F -> R.string.dep_severe
                            DeperisGrade.MORT -> R.string.deperis_dead
                        }
                        Text(grade.name.take(1) + " · " + stringResource(message),
                            Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelLarge)
                    }
                    Text("MB ${active.branches} · ${active.criterion} ${active.loss}")
                    Text(stringResource(R.string.dep_accuracy, requireNotNull(active.position).accuracyM))
                }
                OutlinedButton(onClick = detail, contentPadding = PaddingValues(8.dp)) {
                    Text(stringResource(R.string.dep_detail))
                }
            }
        }
    }
}
