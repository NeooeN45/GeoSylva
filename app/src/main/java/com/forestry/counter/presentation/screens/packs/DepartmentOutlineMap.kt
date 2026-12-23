package com.forestry.counter.presentation.screens.packs

import android.content.res.AssetManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.R
import com.quintessences.geosylva.cartography.ui.dialog.GeoContextDialog
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogConfirmButton
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

// Les fichiers de l’APK sont immuables. Aucune référence au contexte ou à la sélection dans ce cache.
private object DepartmentAssets {
    @Volatile var cache: List<DepartmentOutline>? = null
        private set

    @Synchronized fun read(assets: AssetManager): List<DepartmentOutline> {
        cache?.let { return it }
        fun readText(file: String) = assets.open("packs/$file.geojson").bufferedReader().use { it.readText() }
        val outlines = readDepartmentOutlines(readText("departments"), readText("departments-labels"))
        // Préparer les chemins hors du fil de rendu avant publication en lecture seule.
        outlines.forEach { it.path }
        cache = outlines
        return outlines
    }
}

private object LoadingOutlines : List<DepartmentOutline> by emptyList()

@Composable
internal fun rememberDepartmentOutlines(): List<DepartmentOutline> {
    val assets = LocalContext.current.applicationContext.assets
    val result by produceState<List<DepartmentOutline>?>(DepartmentAssets.cache, assets) {
        if (value == null) value = try {
            withContext(Dispatchers.IO) { DepartmentAssets.read(assets) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        }
    }
    return result ?: LoadingOutlines
}

@Composable
internal fun DepartmentSilhouette(department: DepartmentOutline, modifier: Modifier = Modifier) {
    val ink = LocalContentColor.current
    Canvas(modifier.size(37.dp)) {
        val box = department.bounds
        val unit = size.minDimension / 38f
        val scale = 31f * unit / maxOf(box.width, box.height)
        if (scale > 0) drawOutline(department, box.center, scale, ink.copy(alpha = ink.alpha * 0.29f), ink, 1.45f * unit)
    }
}

private fun DrawScope.drawOutline(
    department: DepartmentOutline,
    origin: Offset,
    scale: Float,
    fill: Color,
    border: Color,
    width: Float,
) {
    withTransform({
        translate(center.x, center.y)
        scale(scale, scale, pivot = Offset.Zero)
        translate(-origin.x, -origin.y)
    }) {
        drawPath(department.path, fill)
        drawPath(department.path, border, style = Stroke(width / scale, join = StrokeJoin.Round))
    }
}

private val ViewSaver = listSaver<DepartmentView, Float>(
    save = { listOf(it.center.x, it.center.y, it.zoom) },
    restore = { DepartmentView(Offset(it[0], it[1]), it[2]) },
)

@Composable
internal fun DepartmentOutlineMap(
    departments: List<DepartmentOutline>,
    selected: Set<String>,
    focusCode: String?,
    onToggle: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val height = (LocalConfiguration.current.screenWidthDp * 0.71f).coerceIn(239f, 293f).dp
    val frame = modifier.fillMaxWidth().height(height)
    if (departments.isEmpty()) {
        Box(frame, contentAlignment = Alignment.Center) {
            if (departments === LoadingOutlines) CircularProgressIndicator()
            else Text(stringResource(R.string.pack_map_render_failed), Modifier.padding(16.dp))
        }
        return
    }

    val camera = rememberSaveable(departmentTarget(selected, focusCode), stateSaver = ViewSaver) {
        mutableStateOf(departmentView(departments, selected, focusCode))
    }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val toggle: (String) -> Unit = { code ->
        if (code !in selected && camera.value == DepartmentView.Overview) {
            camera.value = departmentView(departments, selected + code, code)
        }
        onToggle(code)
    }
    DepartmentMapFrame(departments, selected, camera, toggle, frame) { expanded = true }
    if (expanded) {
        val close = { expanded = false }
        GeoContextDialog(
            kind = GeoDialogKind.EDIT, onDismissRequest = close, bodyOwnsScroll = true,
            icon = { Icon(Icons.Default.Map, null) },
            title = { Text(stringResource(R.string.department_map_choose)) },
            text = { DepartmentMapFrame(departments, selected, camera, toggle, Modifier.fillMaxSize()) },
            confirmButton = { GeoDialogConfirmButton(onClick = close) {
                Text(stringResource(R.string.department_map_confirm, selected.size))
            } },
        )
    }
}

// Palette des contours approuvés en clair et en sombre.
private class OutlineColors(base: DepartmentPalette) {
    private val dark = base.night
    val water = if (dark) Color(0xFF253C40) else Color(0xFFCEDFE4)
    val land = if (dark) listOf(Color(0xFF2D3E32), Color(0xFF324336), Color(0xFF304232))
        else listOf(Color(0xFFE7EDDF), Color(0xFFEEF0E5), Color(0xFFE1E9D8))
    val edge = if (dark) Color(0xFF5A7262) else Color(0xFF98AA94)
    val active = if (dark) Color(0xFF447A57) else Color(0xFF2C7050)
    val outline = if (dark) Color(0xFFD0F0D8) else Color(0xFFF9FFF3)
    val label = if (dark) Color(0xFFCEDDD0) else Color(0xFF425948)
    val card = base.card
    val green = base.green
    val line = base.line
}

@Composable
private fun DepartmentMapFrame(
    departments: List<DepartmentOutline>,
    selected: Set<String>,
    camera: MutableState<DepartmentView>,
    onToggle: (String) -> Unit,
    modifier: Modifier,
    onExpand: (() -> Unit)? = null,
) {
    val palette = deptColors
    val colors = remember(palette) { OutlineColors(palette) }
    val shape = RoundedCornerShape(20.dp)
    BoxWithConstraints(modifier.clip(shape).background(colors.water).border(1.dp, colors.line, shape)) {
        val frame = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        if (frame.minDimension <= 0f) return@BoxWithConstraints
        val view = camera.value
        val bounds = view.bounds(frame)
        val visible = departments.filter { it.bounds.overlaps(bounds) }.sortedByDescending { it.code in selected }
        val currentToggle by rememberUpdatedState(onToggle)
        val description = stringResource(R.string.department_map_description)
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = description }
            .mapGestures(departments, frame, camera) { currentToggle(it) }) {
            for (department in visible.asReversed()) {
                val active = department.code in selected
                drawOutline(department, view.center, view.scale(frame),
                    if (active) colors.active else colors.land[department.colorIndex],
                    if (active) colors.outline else colors.edge,
                    if (active) 2.1.dp.toPx() else 1.dp.toPx())
            }
        }
        DepartmentLabels(visible, selected, view, frame, colors, onToggle)
        if (view == DepartmentView.Overview) OverseasInsets(departments, selected, colors, onToggle)
        MapControls(frame, camera, colors, onExpand)
    }
}

// Une translation ou un pincement ne doit jamais cocher un département au relâchement.
private fun Modifier.mapGestures(
    departments: List<DepartmentOutline>,
    frame: Size,
    camera: MutableState<DepartmentView>,
    onToggle: (String) -> Unit,
) = pointerInput(departments, frame, camera) {
    awaitEachGesture {
        val down = awaitFirstDown()
        var dragged = false
        while (true) {
            val event = awaitPointerEvent()
            if (event.changes.any { it.isConsumed }) break
            if (event.changes.none { it.pressed }) {
                if (!dragged && event.changes.singleOrNull()?.changedToUp() == true) {
                    val point = camera.value.world(down.position, frame)
                    departments.firstOrNull { point in it }?.let { onToggle(it.code) }
                }
                break
            }
            if (!dragged && event.changes.size == 1 &&
                (event.changes.first().position - down.position).getDistance() <= viewConfiguration.touchSlop
            ) continue
            dragged = true
            val pivot = event.calculateCentroid(useCurrent = false)
            if (pivot == Offset.Unspecified) continue
            val next = camera.value.transform(frame, pivot, event.calculatePan(), event.calculateZoom())
            if (next != camera.value || event.changes.size > 1) {
                // Éviter de perdre la carte après un glissement vers le large.
                val bounds = next.bounds(frame)
                if (departments.any { it.bounds.overlaps(bounds) }) camera.value = next
                event.changes.forEach { it.consume() }
            }
        }
    }
}

private data class MapLabel(val department: DepartmentOutline, val position: Offset, val showName: Boolean)

private fun DepartmentOutline.label(
    view: DepartmentView, frame: Size, density: Float, active: Boolean,
): MapLabel? {
    val position = view.screen(anchor, frame) / density
    val scale = view.scale(frame) / density
    val width = frame.width / density
    val height = frame.height / density
    // Décalages optiques des libellés de la vue Sud-Ouest pour éviter le littoral et les commandes.
    val dx = when (code) {
        "33" -> -1f
        "24" -> 2f
        "19" -> -4f
        "17" -> -7f
        "46" -> if (scale in 62f..105f) -11f else 0f
        "47" -> if (scale in 62f..105f) 2f else 0f
        else -> 0f
    }
    val x = position.x + dx
    val y = position.y + if (code == "87" && position.y in 6f..38f) 5f else 0f
    if (x < 12f || x > width - 12f || y < 12f || y > height - 9f) return null
    if (x > width - 62f && (y < 62f || y > height - 110f)) return null
    if (!active && bounds.width * scale < 21f) return null
    val show = if (active) scale >= 52f else
        scale >= 76f && name.length <= 14 && x in 39f..(width - 38f) && (code != "46" || x <= width - 66f)
    return MapLabel(this, Offset(x, y) * density, show && y in 22f..(height - 20f))
}

/** Les libellés prioritaires sont mesurés en premier. Les autres leur cèdent la place. */
@Composable
private fun DepartmentLabels(
    visible: List<DepartmentOutline>,
    selected: Set<String>,
    view: DepartmentView,
    frame: Size,
    colors: OutlineColors,
    onToggle: (String) -> Unit,
) {
    val density = LocalDensity.current.density
    val labels = visible.mapNotNull { it.label(view, frame, density, it.code in selected) }
    Layout(
        modifier = Modifier.fillMaxSize(),
        content = {
            for (label in labels) {
                val department = label.department
                val active = department.code in selected
                val color = if (active) Color.White else colors.label
                Column(
                    Modifier.clearAndSetSemantics {
                        contentDescription = department.name + " (" + department.code + ")"
                        role = Role.Checkbox
                        toggleableState = if (active) ToggleableState.On else ToggleableState.Off
                        onClick { onToggle(department.code); true }
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(department.code, color = color, fontSize = if (active) 13.6.sp else 13.sp,
                        fontWeight = FontWeight.Bold, lineHeight = 16.sp, letterSpacing = 0.sp, maxLines = 1)
                    if (label.showName) Text(department.name, color = color,
                        fontSize = if (active) 13.5.sp else 11.7.sp, lineHeight = 16.sp, letterSpacing = 0.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                }
            }
        },
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(Constraints()) }
        val occupied = mutableListOf<Rect>()
        val gap = 3.dp.toPx()
        layout(constraints.maxWidth, constraints.maxHeight) {
            occupied.clear()
            for ((i, placeable) in placeables.withIndex()) {
                val position = labels[i].position
                val left = (position.x - placeable.width / 2f).roundToInt()
                val top = (position.y - placeable.height / 2f).roundToInt()
                val box = Rect(left.toFloat(), top.toFloat(),
                    (left + placeable.width).toFloat(), (top + placeable.height).toFloat())
                if (box.left < 0 || box.top < 0 || box.bottom > frame.height || box.right > frame.width) continue
                if (occupied.any { it.overlaps(box) }) continue
                occupied += box.inflate(gap)
                placeable.place(left, top)
            }
        }
    }
}

@Composable
private fun BoxScope.OverseasInsets(
    departments: List<DepartmentOutline>,
    selected: Set<String>,
    colors: OutlineColors,
    onToggle: (String) -> Unit,
) {
    Column(Modifier.align(Alignment.CenterStart).heightIn(max = 300.dp).fillMaxHeight()
        .padding(start = 7.dp, top = 7.dp, bottom = 38.dp).width(46.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        for (department in departments.filter { it.code.length == 3 }) {
            val active = department.code in selected
            val color = if (active) Color.White else colors.label
            Column(
                Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(if (active) colors.active else colors.card.copy(alpha = 0.88f))
                    .toggleable(active, role = Role.Checkbox) { onToggle(department.code) }
                    .semantics { contentDescription = department.name },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CompositionLocalProvider(LocalContentColor provides color) {
                    DepartmentSilhouette(department, Modifier.weight(1f).width(30.dp))
                }
                Text(department.code, color = color, fontSize = 11.sp, lineHeight = 14.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

private const val ZoomStep = 1.38f

@Composable
private fun BoxScope.MapControls(
    frame: Size,
    camera: MutableState<DepartmentView>,
    colors: OutlineColors,
    onExpand: (() -> Unit)?,
) {
    val shape = RoundedCornerShape(15.dp)
    val reset = { camera.value = DepartmentView.Overview }
    val pivot = Offset(frame.width / 2f, frame.height / 2f)
    fun zoom(factor: Float) {
        camera.value = camera.value.transform(frame, pivot, Offset.Zero, factor)
    }
    Surface(
        modifier = Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 11.dp),
        shape = shape, color = colors.card, contentColor = colors.green, shadowElevation = 3.dp,
    ) {
        IconButton(onClick = onExpand ?: reset, modifier = Modifier.size(44.dp)) {
            if (onExpand != null) Icon(Icons.Default.Fullscreen, stringResource(R.string.department_map_expand))
            else Icon(Icons.Default.CenterFocusStrong, stringResource(R.string.department_map_overview))
        }
    }
    Surface(
        modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = 13.dp, end = 11.dp),
        shape = shape, color = colors.card, contentColor = colors.green, shadowElevation = 3.dp,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            IconButton(onClick = { zoom(ZoomStep) }, modifier = Modifier.size(44.dp),
                enabled = camera.value.zoom < DepartmentView.MAX_ZOOM) {
                Icon(Icons.Default.Add, stringResource(R.string.cd_zoom_in))
            }
            HorizontalDivider(modifier = Modifier.width(25.dp), color = colors.line)
            IconButton(onClick = { zoom(1f / ZoomStep) }, modifier = Modifier.size(44.dp),
                enabled = camera.value != DepartmentView.Overview) {
                Icon(Icons.Default.Remove, stringResource(R.string.cd_zoom_out))
            }
        }
    }
    DepartmentMapCredit(colors, Modifier.align(Alignment.BottomStart))
}

@Composable
private fun DepartmentMapCredit(colors: OutlineColors, modifier: Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(R.string.department_map_source)
    Box(modifier.clickable(role = Role.Button, onClickLabel = title) { open = true }
        .padding(start = 12.dp, top = 17.dp, end = 12.dp, bottom = 6.dp)) {
        Row(
            Modifier.clip(RoundedCornerShape(8.dp)).background(colors.card).padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.department_map_credit), fontSize = 11.sp, lineHeight = 14.sp,
                fontWeight = FontWeight.Medium, color = colors.label)
            Icon(Icons.Outlined.Info, title, Modifier.size(13.dp), tint = colors.label)
        }
    }
    if (open) GeoContextDialog(
        kind = GeoDialogKind.INFO, onDismissRequest = { open = false },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.pack_map_embedded_attribution), fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.department_map_source_details))
            }
        },
        confirmButton = { GeoDialogConfirmButton(onClick = { open = false }) { Text(stringResource(R.string.close)) } },
    )
}
