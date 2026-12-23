package com.forestry.counter.presentation.screens.field

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.forestry.counter.BuildConfig
import com.forestry.counter.presentation.components.maps.MapboxRenderStatusOverlay
import com.quintessences.geosylva.cartography.mapbox.*
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext

@Composable internal fun JournalSystemBars(darkIcons: Boolean) {
    val view = LocalView.current
    val owner = remember(view) {
        generateSequence(view.context) { (it as? android.content.ContextWrapper)?.baseContext }
            .filterIsInstance<android.app.Activity>().firstOrNull()
    }
    DisposableEffect(view, owner, darkIcons) {
        val window = owner?.window ?: (view.context as? android.app.Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val original = controller?.isAppearanceLightStatusBars
        val listener = android.view.ViewTreeObserver.OnPreDrawListener {
            if (controller != null && controller.isAppearanceLightStatusBars != darkIcons)
                controller.isAppearanceLightStatusBars = darkIcons
            true
        }
        view.viewTreeObserver.addOnPreDrawListener(listener)
        onDispose {
            if (view.viewTreeObserver.isAlive) view.viewTreeObserver.removeOnPreDrawListener(listener)
            if (original != null) controller.isAppearanceLightStatusBars = original
        }
    }
}

internal enum class TeamPanel(val title: String) {
    FILTER("Mes équipes"), LIST("Observations"), SHARE("Partager ce constat"), FOLLOW("Suivi du constat"),
    ASSIGN("Attribuer le suivi"), COMMENT("Commenter"), LEGEND("Lire la carte"), PHOTO("Photos du constat")
}

internal fun JournalPoint.symbol() = preset?.journalIcon() ?: kind.journalIcon()
internal fun JournalPoint.color() = when (kind.name) {
    "INCIDENT" -> Color(0xffa44726)
    "ACCESS" -> Color(0xff295e83)
    "BEFORE", "AFTER" -> Color(0xff805414)
    "ACTIVITY" -> Color(0xff675289)
    else -> Color(0xff176744)
}
internal fun Treatment?.icon() = when (this) {
    null -> Icons.Outlined.Lock
    Treatment.OPEN -> Icons.Outlined.RadioButtonUnchecked
    Treatment.DOING -> Icons.Outlined.Timelapse
    Treatment.DONE -> Icons.Outlined.Check
}
internal fun Treatment?.color() = when (this) {
    null -> Color(0xff465065)
    Treatment.OPEN -> Color(0xff935208)
    Treatment.DOING -> Color(0xff186397)
    Treatment.DONE -> Color(0xff146144)
}

@Composable internal fun TeamJournalMap(
    vm: FieldJournalViewModel, state: FieldJournalState, c: JournalColors,
    workspace: TeamJournalWorkspace, board: JournalBoard, quit: () -> Unit,
) {
    val observed by rememberUpdatedState(board)
    val points = remember(board, state.entries) { board.points(state.entries) }
    var filter by remember { mutableStateOf(TeamFilter()) }
    val visible = remember(points, filter) { points.filter(filter::matches) }
    var selected by remember { mutableStateOf<String?>(null) }
    val active = visible.firstOrNull { it.id == selected } ?: visible.firstOrNull { it.location != null } ?: visible.firstOrNull()
    var panel by remember { mutableStateOf<TeamPanel?>(null) }
    var panelId by remember { mutableStateOf<String?>(null) }
    val pinned = points.firstOrNull { it.id == panelId }
    var busy by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf(false) }
    var previous by remember { mutableStateOf<TeamPanel?>(null) }
    val jobs = rememberCoroutineScope()
    val sheet = panel
    fun open(value: TeamPanel?, point: JournalPoint? = active) {
        if (busy) return
        failure = false
        if (value == TeamPanel.PHOTO) previous = panel
        panelId = point?.id
        panel = value
    }
    fun close() {
        when (panel) {
            TeamPanel.ASSIGN, TeamPanel.COMMENT -> open(TeamPanel.FOLLOW, pinned)
            TeamPanel.PHOTO -> open(previous, pinned)
            else -> open(null)
        }
    }
    BackHandler { if (panel != null) close() else quit() }
    fun runAction(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        failure = false
        jobs.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { failure = true }
            finally { busy = false }
        }
    }
    fun update(record: TeamRecord, change: TeamAction) = runAction {
        val current = workspace.board(vm.target).value?.forTarget(vm.journalAccount(), vm.target)
        check(current?.authorize(record, change) == true)
        workspace.update(record.scope, record.id, record.revision, change)
        panel = TeamPanel.FOLLOW
    }
    fun send(point: JournalPoint, grant: JournalGrant) = runAction {
        val entry = checkNotNull(point.local)
        val current = checkNotNull(workspace.board(vm.target).value?.forTarget(vm.journalAccount(), vm.target))
        check(grant.publish && grant in current.grants)
        val pending = vm.prepareShare(workspace, grant.scope, entry.id)
        check(pending.preview.version == entry)
        val id = withContext(Dispatchers.IO) { pending.client.confirm(pending.preview) }
        // La confirmation peut arriver avant ou après la nouvelle liste. Ne basculer
        // le suivi que lorsque la version effectivement reçue correspond au partage.
        val acknowledged = withTimeoutOrNull(12_000) {
            snapshotFlow { observed }.first { result ->
                result.records.any { it.id == id && it.scope == grant.scope && it.note.entryId == entry.id }
            }
        }
        filter = TeamFilter(team = grant.scope.team)
        selected = id.toString()
        panelId = selected
        panel = if (acknowledged != null) TeamPanel.FOLLOW else TeamPanel.LIST
    }

    val title = vm.target.caption(state.title)
    Column(Modifier.fillMaxSize().background(c.ground)) {
        Box(Modifier.fillMaxWidth().weight(1f)) {
            TeamBaseMap(c, visible, board.outline, active) { selected = it.id }
            val scopeLabel = if (filter.privateOnly) "Mes notes privées" else
                board.grants.firstOrNull { it.scope.team == filter.team }?.scope?.label ?: "Toutes les équipes"
            Column(Modifier.statusBarsPadding().padding(horizontal = 12.dp, vertical = 7.dp)) {
                Surface(shape = RoundedCornerShape(22.dp), color = c.card, shadowElevation = 6.dp) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(quit, Modifier.testTag("team_exit")) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Retour au carnet", tint = c.green) }
                        Column(Modifier.weight(1f)) {
                            Text("Observations", fontWeight = FontWeight.Bold, color = c.ink, fontSize = 18.sp)
                            Text(title, fontSize = 13.sp, color = c.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton({ open(TeamPanel.LEGEND) }, Modifier.testTag("team_legend")) {
                            Icon(Icons.Outlined.Info, "Lire la carte", tint = c.green)
                        }
                    }
                }
                Row(Modifier.padding(top = 9.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(onClick = { open(TeamPanel.FILTER) }, shape = CircleShape, color = c.green,
                        contentColor = c.onGreen, shadowElevation = 4.dp,
                        modifier = Modifier.weight(1f, fill = false).testTag("team_filter")) {
                        Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 13.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Outlined.Groups, null, Modifier.size(19.dp))
                            Text(scopeLabel, Modifier.weight(1f, fill = false), fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(Icons.Outlined.ExpandMore, null, Modifier.size(17.dp))
                        }
                    }
                    Surface(onClick = { open(TeamPanel.FILTER) }, shape = CircleShape, color = c.card, contentColor = c.green, shadowElevation = 4.dp) {
                        Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Tune, null, Modifier.size(19.dp))
                            Text(filter.status?.title ?: "Filtres", Modifier.padding(start = 5.dp), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        Surface(color = c.card, shape = RoundedCornerShape(topStart = 25.dp, topEnd = 25.dp), shadowElevation = 6.dp) {
            Column(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 17.dp, vertical = 12.dp)) {
                    if (active == null) Text("Aucun constat pour ces critères.", color = c.sub)
                    else PointSummary(vm, workspace, c, active) { open(TeamPanel.PHOTO, active) }
                }
                JournalFooter(c) {
                    JournalButton(c, "Liste · " + visible.size, Icons.Outlined.Layers,
                        Modifier.weight(1f).testTag("team_list"), primary = false) { open(TeamPanel.LIST) }
                    val canPublish = board.grants.any { it.publish }
                    when {
                        active == null -> JournalButton(c, "Tout afficher", null, Modifier.weight(1f)) { filter = TeamFilter() }
                        active.shared != null -> JournalButton(c, "Suivi", Icons.Outlined.Forum, Modifier.weight(1f).testTag("team_follow")) {
                            open(TeamPanel.FOLLOW)
                        }
                        else -> JournalButton(c, "Partager", Icons.Outlined.Share, Modifier.weight(1f).testTag("team_share"), enabled = canPublish) {
                            open(TeamPanel.SHARE)
                        }
                    }
                }
            }
        }
    }

    if (sheet != null) {
        val needsPoint = sheet !in listOf(TeamPanel.FILTER, TeamPanel.LIST, TeamPanel.LEGEND)
        if (needsPoint && pinned == null) {
            if (!busy) LaunchedEffect(sheet, panelId) { panel = null }
        } else key(sheet, panelId) {
            TeamJournalSheet(vm, c, workspace, board, title, sheet, pinned, points, filter, busy, failure,
                { if (!busy) { filter = it; open(null) } }, { selected = it.id; open(null) },
                { open(it, pinned) }, ::close, ::update, ::send)
        }
    }
}
@Composable private fun BoxScope.TeamBaseMap(
    c: JournalColors, points: List<JournalPoint>, outline: MapOverlayScene,
    selected: JournalPoint?, select: (JournalPoint) -> Unit,
) {
    val anchors = remember(points) { points.mapNotNull { p -> p.location?.let { p.id to it } }.toMap() }
    val start = anchors.values.firstOrNull()
    if (start == null) {
        Text(if (points.isEmpty()) "Aucun point à afficher" else "Aucune position disponible. Consultez la liste.",
            Modifier.align(Alignment.Center).padding(24.dp), color = c.ink)
        return
    }
    val density = LocalDensity.current
    fun offset(dp: Int) = with(density) { dp.dp.toPx().toDouble() }
    val initial = remember { MapCameraPosition(start.longitude, start.latitude, 15.0) }
    var camera by remember { mutableStateOf(initial) }
    var command by remember { mutableStateOf<MapCameraCommand?>(null) }
    var frame by remember { mutableStateOf<MapCameraFitCommand?>(null) }
    var status by remember { mutableStateOf<MapRenderStatus>(MapRenderStatus.Loading(MapboxStyles.Satellite.id)) }
    var retry by remember { mutableIntStateOf(0) }
    var pixels by remember(anchors, retry) { mutableStateOf<Map<String, Offset>>(emptyMap()) }
    fun locate(position: MapCameraPosition) {
        frame = null
        command = MapCameraCommand(UUID.randomUUID().toString(), position)
    }
    fun fit() {
        val coords = anchors.values.distinct()
        command = null
        if (coords.size == 1) {
            locate(MapCameraPosition(start.longitude, start.latitude, 15.0))
        } else frame = MapCameraFitCommand(UUID.randomUUID().toString(), coords,
            offset(194), offset(40), offset(88), offset(90))
    }
    LaunchedEffect(anchors, retry) { fit() }
    var lastSelected by remember(anchors) { mutableStateOf(selected?.id) }
    LaunchedEffect(selected?.id) {
        val p = selected?.location
        if (lastSelected != selected?.id && p != null && selected.id !in pixels)
            locate(MapCameraPosition(p.longitude, p.latitude, camera.zoom.coerceAtLeast(14.0)))
        lastSelected = selected?.id
    }
    key(retry) {
        SharedMapboxCanvas(
            BuildConfig.MAPBOX_PUBLIC_ACCESS_TOKEN, MapboxStyles.Satellite, initial,
            Modifier.fillMaxSize().testTag("team_satellite"), cameraCommand = command, overlays = outline,
            scaleBarVisible = false, frameCommand = frame, statusBarDarkIcons = false,
            onStatusChanged = { status = it }, onCameraChanged = { camera = it },
            onCommandConsumed = { if (command?.id == it) command = null },
            onFrameCommandConsumed = { if (frame?.id == it) frame = null },
            onCameraUserGesture = { command = null; frame = null }, anchors = anchors,
            onAnchorsProjected = { pixels = it },
        )
    }
    MapboxRenderStatusOverlay(status, onRetry = { retry++ }, modifier = Modifier.align(Alignment.Center))
    if (status is MapRenderStatus.Ready) {
        val radius = offset(25).toInt()
        var width by remember { mutableIntStateOf(0) }
        var height by remember { mutableIntStateOf(0) }
        Box(Modifier.fillMaxSize().onSizeChanged { width = it.width; height = it.height }) {
            points.sortedBy { it == selected }.forEach { point ->
                val px = pixels[point.id] ?: return@forEach
                if (px.y < offset(166) || px.y > height - offset(64) ||
                    px.x !in radius.toFloat()..(width - radius).toFloat() ||
                    (px.x > width - offset(87) && px.y < offset(340))) return@forEach
                key(point.id) {
                    val state = point.shared?.status
                    val on = point.id == selected?.id
                    Box(Modifier.offset { IntOffset(px.x.roundToInt() - radius, px.y.roundToInt() - radius) }
                        .size(50.dp).testTag("marker_" + point.id).clickable { select(point) }
                        .semantics { contentDescription = point.label + " · " + point.title + " · " + point.status },
                        contentAlignment = Alignment.Center) {
                        Box(Modifier.size(if (on) 46.dp else 38.dp).shadow(4.dp, CircleShape)
                            .background(point.color(), CircleShape).border(if (on) 3.dp else 2.dp, Color.White, CircleShape),
                            contentAlignment = Alignment.Center) {
                            Icon(point.symbol(), null, Modifier.size(21.dp), tint = Color.White)
                        }
                        Box(Modifier.align(Alignment.BottomEnd).size(19.dp).background(state.color(), CircleShape)
                            .border(1.5.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
                            Icon(state.icon(), null, Modifier.size(12.dp), tint = Color.White)
                        }
                    }
                }
            }
        }
    }
    Surface(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 141.dp, end = 12.dp),
        shape = RoundedCornerShape(26.dp), color = c.card, contentColor = c.green, shadowElevation = 6.dp) {
        Column {
            IconButton({ locate(camera.copy(zoom = (camera.zoom + 1).coerceAtMost(21.0), nativePose = null)) }) {
                Icon(Icons.Outlined.Add, "Zoom avant")
            }
            IconButton({ locate(camera.copy(zoom = (camera.zoom - 1).coerceAtLeast(0.0), nativePose = null)) }) {
                Icon(Icons.Outlined.Remove, "Zoom arrière")
            }
            IconButton(::fit) { Icon(Icons.Outlined.CenterFocusStrong, "Cadrer les points") }
        }
    }
}
