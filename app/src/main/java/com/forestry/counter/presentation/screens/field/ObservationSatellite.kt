package com.forestry.counter.presentation.screens.field

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.domain.field.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.material.icons.filled.Place
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import com.forestry.counter.BuildConfig
import com.forestry.counter.domain.location.ParcelGeometry
import com.forestry.counter.domain.location.WktUtils
import com.forestry.counter.domain.repository.ObservationArea
import com.forestry.counter.presentation.components.maps.MapboxRenderStatusOverlay
import com.mapbox.geojson.MultiPolygon
import com.mapbox.geojson.Polygon
import com.quintessences.geosylva.cartography.mapbox.*
import java.util.UUID
import kotlin.math.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun parseArea(raw: String): ParcelGeometry? = try {
    if (raw.trimStart().startsWith("{")) ParcelGeometry.fromGeoJson(raw) else ParcelGeometry.fromWkt(raw)
} catch (_: IllegalArgumentException) { null }

internal data class ObservationScene(val outline: MapOverlayScene, val corners: List<MapCoordinate>, val center: MapCoordinate?)

internal fun ObservationArea.scene(): ObservationScene {
    val main = primary?.let(::parseArea)
    val shapes = if (main == null) parcels.mapNotNull { it.firstNotNullOfOrNull(::parseArea) } else listOf(main)
    val (x, y) = WktUtils.parsePointZ(centerWkt)
    val center = if (x != null && y != null && x in -180.0..180.0 && y in -90.0..90.0) MapCoordinate(x, y) else null
    val style = MapOverlayStyle("#8DF4C4", lineWidth = 2.8, strokeWidth = 1.1, strokeColorHex = "#164832", fillOpacity = .12)
    val features = shapes.mapIndexed { i, shape ->
        val json = shape.toGeoJson()
        val geometry = if (json.contains("\"MultiPolygon\"")) MultiPolygon.fromJson(json) else Polygon.fromJson(json)
        MapOverlayFeature(MapFeatureKey("limites", i.toString()), geometry, style, selectable = false)
    }
    val corners = shapes.flatMap { it.bounds.run { listOf(MapCoordinate(west, south), MapCoordinate(east, north)) } }
    return ObservationScene(MapOverlayScene(UUID.randomUUID().toString(), 1, features), corners, center)
}

@Composable private fun sceneFor(vm: FieldJournalViewModel): ObservationScene? {
    val scene by produceState<ObservationScene?>(null, vm) {
        value = try {
            val area = vm.observationArea()
            withContext(Dispatchers.Default) { area.scene() }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { ObservationScene(MapOverlayScene.Empty, emptyList(), null) }
    }
    return scene
}

private fun ObservationPoint.coordinate() = MapCoordinate(lon, lat)

@Composable private fun Pin(at: Offset, gps: Boolean, small: Boolean = false) {
    val size = if (small) 29.dp else if (gps) 24.dp else 46.dp
    val n = with(LocalDensity.current) { size.toPx() }
    val top = if (gps) n / 2 else n * .92f
    Box(Modifier.offset { IntOffset((at.x - n / 2).roundToInt(), (at.y - top).roundToInt()) }
        .size(size).testTag(if (gps) "observation_live_dot" else "observation_marker")
        .semantics { contentDescription = if (gps) "Position GPS" else "Point du constat" }, contentAlignment = Alignment.Center) {
        if (gps) {
            Box(Modifier.fillMaxSize().background(Color(0xff167ee8), CircleShape).border(3.dp, Color.White, CircleShape))
            Box(Modifier.size(6.dp).background(Color.White, CircleShape))
        } else {
            Icon(Icons.Outlined.Place, null, Modifier.fillMaxSize(), tint = Color.White)
            Icon(androidx.compose.material.icons.Icons.Filled.Place, null, Modifier.fillMaxSize(.88f), tint = Color(0xff0C6346))
        }
    }
}

@Composable internal fun ObservationMiniMap(vm: FieldJournalViewModel, point: ObservationPoint, modifier: Modifier, open: () -> Unit) {
    val scene = sceneFor(vm)
    Box(modifier.background(journalColors().mint).clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))) {
        if (scene == null) return@Box
        key(point) {
            var px by remember { mutableStateOf<Offset?>(null) }
            val initial = remember { MapCameraPosition(point.lon, point.lat, 13.6) }
            val anchors = remember { mapOf("constat" to point.coordinate()) }
            SharedMapboxCanvas(BuildConfig.MAPBOX_PUBLIC_ACCESS_TOKEN, MapboxStyles.Satellite, initial,
                Modifier.fillMaxSize().testTag("obs_thumbnail"), contentPadding = PaddingValues(3.dp),
                overlays = scene.outline, onCoordinateTap = { open(); true },
                statusBarDarkIcons = false, scaleBarVisible = false, anchors = anchors, onAnchorsProjected = { px = it["constat"] })
            px?.let { Pin(it, false, small = true) }
        }
    }
}

@Composable internal fun BoxScope.ObservationSatellite(
    vm: FieldJournalViewModel, c: JournalColors, point: ObservationPoint?, live: Boolean,
    focusRequest: Int, place: (ObservationPoint) -> Unit,
) {
    val scene = sceneFor(vm)
    if (scene == null) {
        CircularProgressIndicator(Modifier.align(Alignment.Center))
        return
    }
    val density = LocalDensity.current
    fun offset(dp: Int) = with(density) { dp.dp.toPx().toDouble() }
    val initial = remember(scene) {
        val p = point?.coordinate() ?: scene.center ?: scene.corners.firstOrNull()
        if (p == null) MapCameraPosition(2.4, 46.5, 5.0) else MapCameraPosition(p.longitude, p.latitude, 15.0)
    }
    var camera by remember { mutableStateOf(initial) }
    var command by remember { mutableStateOf<MapCameraCommand?>(null) }
    var frame by remember { mutableStateOf<MapCameraFitCommand?>(null) }
    var status by remember { mutableStateOf<MapRenderStatus>(MapRenderStatus.Loading(MapboxStyles.Satellite.id)) }
    var retry by remember { mutableIntStateOf(0) }
    var follow by remember { mutableStateOf(true) }
    var px by remember(point, retry) { mutableStateOf<Offset?>(null) }
    val anchors = remember(point) { point?.let { mapOf("constat" to it.coordinate()) }.orEmpty() }
    fun locate(position: MapCameraPosition) {
        frame = null
        command = MapCameraCommand(UUID.randomUUID().toString(), position)
    }
    fun fit() {
        follow = true
        val coords = scene.corners + listOfNotNull(point?.coordinate())
        val center = scene.center
        when {
            center != null && point == null && scene.corners.isNotEmpty() && vm.target.kind == FieldTargetKind.PLOT ->
                locate(MapCameraPosition(center.longitude, center.latitude, 17.0))
            coords.distinct().size >= 2 -> {
                command = null
                frame = MapCameraFitCommand(UUID.randomUUID().toString(), coords,
                    offset(127), offset(32), offset(80), offset(66))
            }
            point != null -> locate(MapCameraPosition(point.lon, point.lat, 16.0))
            else -> locate(initial)
        }
    }
    LaunchedEffect(scene, retry) { fit() }
    LaunchedEffect(focusRequest) {
        if (focusRequest > 0 && point != null) locate(MapCameraPosition(point.lon, point.lat, 16.0))
    }
    LaunchedEffect(live) { follow = true }
    LaunchedEffect(point, live) {
        if (live && follow && point != null) locate(MapCameraPosition(point.lon, point.lat, camera.zoom.coerceIn(15.0, 20.0)))
    }
    key(retry) {
        SharedMapboxCanvas(BuildConfig.MAPBOX_PUBLIC_ACCESS_TOKEN, MapboxStyles.Satellite, initial,
            Modifier.fillMaxSize().testTag("observation_satellite"), cameraCommand = command, overlays = scene.outline,
            frameCommand = frame, statusBarDarkIcons = false, contentPadding = PaddingValues(start = 13.dp, end = 12.dp, bottom = 16.dp, top = 108.dp),
            onStatusChanged = { status = it }, onCameraChanged = { camera = it },
            onCommandConsumed = { if (command?.id == it) command = null },
            onFrameCommandConsumed = { if (frame?.id == it) frame = null },
            onCameraUserGesture = { follow = false; command = null; frame = null },
            anchors = anchors, onAnchorsProjected = { px = it["constat"] },
            onCoordinateTap = { tap ->
                if (status is MapRenderStatus.Ready) place(ObservationPoint(tap.latitude, tap.longitude))
                true
            })
    }
    MapboxRenderStatusOverlay(status, onRetry = { retry++ }, modifier = Modifier.align(Alignment.Center))
    if (status is MapRenderStatus.Ready) {
        Box(Modifier.fillMaxSize().testTag("observation_ready")) {
            px?.let { position ->
                if (live && point?.accuracy != null) {
                    val metres = 40075016.686 * cos(Math.toRadians(point.lat)) / (512.0 * 2.0.pow(camera.zoom))
                    val radius = with(density) { (point.accuracy / metres.coerceAtLeast(.001)).coerceAtMost(4000.0).dp.toPx() }
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(Color(0x482790ff), radius, position)
                        drawCircle(Color(0xff98dbff), radius, position, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                    }
                }
                Pin(position, live)
            }
        }
    }
    Surface(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 119.dp, end = 13.dp),
        shape = RoundedCornerShape(26.dp), color = c.card, contentColor = c.ink, shadowElevation = 6.dp) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            IconButton({ locate(camera.copy(zoom = (camera.zoom + 1).coerceAtMost(21.0), nativePose = null)) }, Modifier.testTag("obs_zoom_in")) {
                Icon(Icons.Outlined.Add, "Zoom avant")
            }
            HorizontalDivider(Modifier.width(26.dp), color = c.line)
            IconButton({ locate(camera.copy(zoom = (camera.zoom - 1).coerceAtLeast(0.0), nativePose = null)) }, Modifier.testTag("obs_zoom_out")) {
                Icon(Icons.Outlined.Remove, "Zoom arrière")
            }
            HorizontalDivider(Modifier.width(26.dp), color = c.line)
            IconButton(::fit, Modifier.testTag("obs_fit")) { Icon(Icons.Outlined.CenterFocusStrong, "Cadrer le dossier", tint = c.green) }
        }
    }
}
