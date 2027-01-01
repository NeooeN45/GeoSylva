package com.forestry.counter.presentation.screens.forestry.cartes

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.forestry.counter.R
import com.forestry.counter.presentation.screens.forestry.OuvertureParcelle
import com.forestry.counter.presentation.screens.forestry.noterParcelleCarte
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.forestry.counter.data.packs.*
import com.quintessences.geosylva.cartography.mapbox.*
import java.util.Locale
import androidx.activity.compose.BackHandler
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalLayoutDirection
import kotlinx.coroutines.flow.collectLatest
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forestry.counter.BuildConfig
import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.domain.usecase.pack.PackManager
import com.forestry.counter.presentation.components.maps.MapboxRenderStatusOverlay
import com.mapbox.geojson.MultiPolygon
import com.mapbox.geojson.Polygon
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.*

internal class AtlasPalette(dark: Boolean) {
    val paper = Color(if (dark) 0xFF18231F else 0xFFFCFBF5)
    val ink = Color(if (dark) 0xFFF7F7F2 else 0xFF1D2B24)
    val low = Color(if (dark) 0xFFBAC9BF else 0xFF526359)
    val green = Color(if (dark) 0xFFB3DFBE else 0xFF185539)
    val onGreen = Color(if (dark) 0xFF0A3823 else 0xFFFFFFFF)
    val tint = Color(if (dark) 0xFF2F483A else 0xFFE0EFDE)
    val tray = Color(if (dark) 0xFF2C3A31 else 0xFFE8EEE5)
    val line = Color(if (dark) 0xFF34483E else 0xFFDDE4DA)
}
internal val Palette = staticCompositionLocalOf { AtlasPalette(false) }

@Composable
internal fun CartesScreen(app: ForestryCounterApplication, onBack: () -> Unit, modifier: Modifier = Modifier,
    demande: OuvertureParcelle? = null, surSelection: (OuvertureParcelle) -> Unit = {}) {
    val catalog = rememberAtlasCatalog(app)
    val profession by app.userPreferences.userProfession.collectAsStateWithLifecycle(initialValue = null)
    val manager = remember(app) { PackManager.getInstance(app) }
    val packs by manager.packState.collectAsStateWithLifecycle()
    val pack = packs.activePacks.singleOrNull { it.contentKind == OfflineForestryLayerStore.CONTENT_KIND &&
        it.forestryLayerCounts.keys.containsAll(atlasKeys) }
    val night = MaterialTheme.colorScheme.background.luminance() < .4f
    if (catalog == null) {
        BackHandler(onBack = onBack)
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val droits = requireNotNull(catalog.access)
    val reprise = demande?.resoudre(catalog.targets, droits.sessionGeneration, droits.ownershipEpoch)
    if (demande != null && reprise == null) {
        BackHandler(onBack = onBack)
        Column(modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.carte_mode_unavailable))
            Button(onClick = onBack) { Text(stringResource(R.string.carte_mode_back)) }
        }
        return
    }
    // Garder le cadrage courant lors du suivi. Seule une recréation de l’atlas relit la cible.
    key(catalog, pack, profession, night) {
        val state = remember { AtlasState(catalog, pack, profession == "forestier_onf", night, reprise) }
        LaunchedEffect(state.selected) {
            val cible = state.selected ?: return@LaunchedEffect
            // Une entité publique du pack peut avoir le même identifiant qu’une parcelle privée.
            if (state.people.any { it === cible } && app.businessReadAccess.isCurrent(droits)) {
                surSelection(OuvertureParcelle(cible.item.id, droits.sessionGeneration, droits.ownershipEpoch))
                app.noterParcelleCarte(droits, cible.item.id)
            }
        }
        ReadAtlas(app,state)
        BackHandler {
            when {
                state.sheet == Sheet.LEGEND -> state.open(Sheet.LAYERS)
                state.sheet != null -> state.open(null)
                state.measuring -> state.stopMeasure()
                else -> onBack()
            }
        }
        val palette = remember(state.night) { AtlasPalette(state.night) }
        CompositionLocalProvider(Palette provides palette) { AtlasLayout(state,app,onBack,modifier) }
    }
}

@Composable
private fun AtlasLayout(s: AtlasState, app: ForestryCounterApplication, back: () -> Unit, modifier: Modifier) {
    BoxWithConstraints(modifier.fillMaxSize().testTag("atlas")) {
        val side = maxWidth > maxHeight && maxHeight < 580.dp && s.sheet != null
        val wide = maxWidth > maxHeight && maxHeight < 580.dp
        var size by remember { mutableStateOf(IntSize.Zero) }
        var canvas by remember { mutableStateOf(Rect.Zero) }
        var controls by remember(s.sheet, wide) { mutableStateOf(Rect.Zero) }
        val density = LocalDensity.current
        val bottom = with(density) { size.height.toDp() }
        val right = with(density) { size.width.toDp() }
        val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val margin = if (wide) 10.dp else top + 90.dp
        val padding = PaddingValues(start = 12.dp, top = margin,
            end = if (wide) right + 12.dp else 12.dp, bottom = if (wide) 10.dp else bottom + 6.dp)
        FitAtlas(s,size,wide,maxWidth,maxHeight,top)
        val direction = LocalLayoutDirection.current
        val zone = with(density) {
            val map = Rect(
                canvas.left + padding.calculateLeftPadding(direction).toPx(),
                canvas.top + padding.calculateTopPadding().toPx(),
                canvas.right - padding.calculateRightPadding(direction).toPx(),
                canvas.bottom - padding.calculateBottomPadding().toPx(),
            )
            if (s.sheet == null) ZoomClearance(map, controls, this.density, fontScale) else null
        }
        NativeAtlas(s,padding,zone,Modifier.fillMaxSize().onGloballyPositioned { canvas = it.boundsInRoot() })
        AtlasHeader(s,wide)
        if (s.sheet == null) {
            ZoomTools(s,wide,bottom) { controls = it }
            AtlasDock(s,Modifier.align(if (wide) Alignment.BottomEnd else Alignment.BottomCenter)
                .onSizeChanged { size = it }.then(if (wide) Modifier.widthIn(max = maxWidth*.54f) else Modifier))
        } else {
            AtlasPanel(s,app,back,side,Modifier.align(if (side) Alignment.CenterEnd else Alignment.BottomCenter)
                .onSizeChanged { size = it }.then(if (side) Modifier.width(minOf(390.dp,maxWidth*.58f)).fillMaxHeight()
                    else Modifier.widthIn(max = 570.dp).heightIn(max = maxHeight*.66f)))
        }
    }
}

@Composable
private fun FitAtlas(s: AtlasState, size: IntSize, wide: Boolean, width: Dp, height: Dp, top: Dp) {
    val density = LocalDensity.current
    LaunchedEffect(size,s.focusBounds,s.frameIndex,width,height) {
        val b = s.focusBounds ?: return@LaunchedEffect
        if (!s.frameNeeded || size.height == 0) return@LaunchedEffect
        delay(70)
        with(density) {
            val head = if (wide) 66.dp else top + 68.dp
            val bottom = if (wide) 48.dp else minOf(size.height.toDp()+53.dp, height-head-54.dp)
            val end = if (wide) size.width.toDp()+12.dp else width*.12f
            s.control = null
            s.frame = MapCameraFitCommand(UUID.randomUUID().toString(),
                listOf(MapCoordinate(b.west,b.south),MapCoordinate(b.east,b.north)),
                head.toPx().toDouble(),(width*.12f).toPx().toDouble(),
                bottom.coerceAtLeast(0.dp).toPx().toDouble(),end.toPx().toDouble())
        }
    }
}

@Composable
private fun rememberScene(s: AtlasState, zone: ZoomClearance?): AtlasScene {
    val latestZone by rememberUpdatedState(zone)
    val counter = remember(s) { AtomicLong() }
    val labels = (s.viewport?.camera?.zoom ?: 0.0) >= 15.5
    val choices = s.choices
    val layers = s.layers
    val selection = s.selected
    val points = s.points
    val satellite = s.satellite
    var value by remember(s) { mutableStateOf(AtlasScene(MapOverlayScene(s.scope,0,emptyList()), emptyMap())) }
    LaunchedEffect(choices,layers,selection,points,satellite,labels) {
        delay(48)
        val original = withContext(Dispatchers.Default) {
            atlasScene(s.scope,0L,choices,selection,layers,s.people,satellite,labels,points)
        }
        var last: Map<MapFeatureKey,com.mapbox.geojson.Point?>? = null
        snapshotFlow { s.viewport to latestZone }.collectLatest { (viewport, clearance) ->
            // Grouper les mouvements de caméra sans recharger le pack ni redessiner les couches inchangées.
            if (last != null) delay(50)
            val moves = withContext(Dispatchers.Default) { original.clearZoom(viewport,clearance) }
            if (moves != last) {
                value = withContext(Dispatchers.Default) {
                    original.withLabelPositions(moves,counter.incrementAndGet())
                }
                last = moves
            }
        }
    }
    return value
}

@Composable
private fun BoxScope.NativeAtlas(s: AtlasState, padding: PaddingValues, zone: ZoomClearance?, modifier: Modifier) {
    val scene = rememberScene(s,zone)
    val style = if (s.satellite) MapboxStyles.Satellite else MapboxStyles.Plan
    var status by remember(s.retry,style) { mutableStateOf<MapRenderStatus>(MapRenderStatus.Loading(style.id)) }
    var failed by remember(s.retry,style) { mutableStateOf(false) }
    key(s.retry) {
        SharedMapboxCanvas(BuildConfig.MAPBOX_PUBLIC_ACCESS_TOKEN,style,s.camera,modifier,
            overlays = scene.overlay, cameraCommand = s.control, frameCommand = s.frame, contentPadding = padding,
            statusBarDarkIcons = false,
            onCameraChanged = { s.camera = it; s.bearing = it.bearing.toFloat() },
            onCameraUserGesture = { s.frameNeeded = false; s.frame = null; s.control = null },
            onViewportChanged = { s.viewport = it },
            onFrameCommandConsumed = { if (s.frame?.id == it) s.frame = null },
            onCommandConsumed = { if (s.control?.id == it) s.control = null },
            onOverlayStatusChanged = { failed = it is MapOverlayStatus.Failed },
            onStatusChanged = { status = it },
            onCoordinateTap = { p -> if (s.measuring || s.sheet != null) { s.tap(null,p); true } else false },
            onMapTap = { tap -> s.tap(scene.targets[tap.featureKey],tap.coordinate) })
    }
    MapboxRenderStatusOverlay(if (failed) MapRenderStatus.Failed(MapFailureReason.SOURCE) else status,
        onRetry = { s.retry++ }, modifier = Modifier.align(Alignment.Center))
}

@Composable
internal fun RoundIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    val c = Palette.current
    Surface(color = c.paper, shape = CircleShape, shadowElevation = 5.dp) {
        IconButton(onClick) { Icon(icon,label,tint=c.green) }
    }
}

@Composable
private fun BoxScope.AtlasHeader(s: AtlasState, wide: Boolean) {
    Box(Modifier.fillMaxWidth().height(if (wide) 105.dp else 181.dp)
        .background(Brush.verticalGradient(listOf(Color(0xDB061C12), Color.Transparent))))
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp,vertical = 5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RoundIcon(Icons.Default.Menu,"Options de la carte") { s.open(Sheet.OPTIONS) }
            Column(Modifier.weight(1f)) {
                Text("Cartes",fontSize=24.sp,fontWeight=FontWeight.Bold,color=Color.White)
                if (!wide) Text(s.title.replace("Forêt domaniale de ","Forêt de "),fontSize=14.sp,
                    color=Color.White,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            if (!wide || s.sheet == null) RoundIcon(Icons.Default.Search,"Rechercher sur la carte") { s.open(Sheet.SEARCH) }
        }
        if (s.sheet == null && !wide) AtlasBaseAndNorth(s)
    }
}

@Composable
private fun AtlasBaseAndNorth(s: AtlasState) {
    val c = Palette.current
    Row(Modifier.fillMaxWidth().padding(top=14.dp),verticalAlignment=Alignment.CenterVertically) {
        Surface(onClick = { s.open(Sheet.BASE) },color=c.paper,shape=CircleShape,shadowElevation=4.dp) {
            Row(Modifier.heightIn(min=46.dp).padding(horizontal=14.dp),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                Icon(if (s.satellite) Icons.Default.SatelliteAlt else Icons.Default.Map,null,Modifier.size(20.dp),tint=c.green)
                Text(if (s.satellite) "Satellite" else "Plan",color=c.ink,fontWeight=FontWeight.SemiBold,fontSize=14.sp)
                Icon(Icons.Default.KeyboardArrowDown,null,Modifier.size(17.dp),tint=c.green)
            }
        }
        Spacer(Modifier.weight(1f))
        if (kotlin.math.abs(s.bearing)<.5f) Column(Modifier.width(48.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            Text("N",color=Color.White,fontWeight=FontWeight.Bold,fontSize=12.sp)
            Canvas(Modifier.size(23.dp,26.dp)) {
                val x = size.width; val y = size.height
                drawPath(Path().apply { moveTo(x/2,0f); lineTo(x*.9f,y); lineTo(x/2,y*.8f); lineTo(x*.1f,y);close() },Color.White)
                drawPath(Path().apply { moveTo(x/2,y*.1f); lineTo(x/2,y*.76f); lineTo(x*.16f,y*.92f);close() },Color(0xFFE3664A))
            }
        }
    }
}

@Composable
private fun BoxScope.ZoomTools(s: AtlasState, wide: Boolean, bottom: Dp, onBounds: (Rect) -> Unit) {
    val c = Palette.current
    Box(Modifier.align(if (wide) Alignment.CenterStart else Alignment.BottomEnd)
        .padding(horizontal=14.dp).padding(bottom=if (wide) 0.dp else bottom+69.dp)) {
        Column(Modifier.onGloballyPositioned { onBounds(it.boundsInRoot()) },
            verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Surface(shape=CircleShape, color=c.paper,shadowElevation=5.dp) {
                Column {
                    IconButton({ s.zoom(.65) }) { Icon(Icons.Default.Add,"Zoom avant",tint=c.ink) }
                    Box(Modifier.padding(horizontal=11.dp).width(26.dp).height(1.dp).background(c.line))
                    IconButton({ s.zoom(-.65) }) { Icon(Icons.Default.Remove,"Zoom arrière",tint=c.ink) }
                }
            }
            RoundIcon(Icons.Default.CenterFocusStrong,"Recentrer") { s.recenter() }
        }
    }
}

@Composable
private fun AtlasDock(s: AtlasState, modifier: Modifier) {
    val c = Palette.current
    Surface(modifier.navigationBarsPadding().padding(horizontal = 12.dp, vertical = 7.dp).fillMaxWidth(),
        shape=RoundedCornerShape(27.dp),color=c.paper,contentColor=c.ink,shadowElevation=7.dp) {
        Column(Modifier.padding(horizontal=13.dp,vertical=11.dp)) {
            s.activeSelection?.let { target ->
                ParcelSummary(target,{ s.open(Sheet.DETAIL) },{ s.selected = null })
                HorizontalDivider(Modifier.padding(vertical=9.dp),color=c.line)
            }
            if (s.measuring) MeasureDock(s) else QuickActions(s)
        }
    }
}

@Composable
private fun ParcelSummary(target: AtlasTarget, detail: () -> Unit, close: () -> Unit) {
    val c = Palette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).clickable(onClick=detail),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            OutlineThumbnail(target.item)
            Column(Modifier.weight(1f)) {
                Text(target.title,fontWeight=FontWeight.Bold,fontSize=18.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                val area = target.item.hectares?.let { String.format(Locale.FRANCE,"%.2f ha",it) }
                val subtitle = target.owner?.replace("Forêt domaniale de ","Forêt de ") ?: definitions[target.key]?.label
                Text(listOfNotNull(area,subtitle).joinToString(" · "),fontSize=13.sp,lineHeight=17.sp,color=c.low,
                    maxLines=2,overflow=TextOverflow.Ellipsis)
            }
            Icon(Icons.Default.ChevronRight,null,Modifier.size(18.dp))
        }
        IconButton(close) { Icon(Icons.Default.Close,"Retirer la sélection",Modifier.size(20.dp),tint=c.low) }
    }
}

@Composable
private fun OutlineThumbnail(item: AtlasItem) {
    val c = Palette.current
    val b = item.bounds
    val polygons = remember(item) { when (val g = item.geometry) {
        is MultiPolygon -> g.coordinates()
        is Polygon -> listOf(g.coordinates())
        else -> emptyList()
    } }
    Box(Modifier.size(48.dp).background(c.tint,RoundedCornerShape(16.dp)),contentAlignment=Alignment.Center) {
        if (b == null) Icon(Icons.Default.Place,null,tint=c.green) else Canvas(Modifier.size(37.dp)) {
            val xScale = kotlin.math.cos(Math.toRadians(b.center.latitude))
            val scale = size.width / maxOf((b.east-b.west)*xScale,b.north-b.south,1e-10)
            val path = Path().apply {
                fillType = PathFillType.EvenOdd
                polygons.forEach { polygon -> polygon.forEach { ring ->
                    ring.forEachIndexed { index, p ->
                        val x = center.x + ((p.longitude()-b.center.longitude)*xScale*scale).toFloat()
                        val y = center.y - ((p.latitude()-b.center.latitude)*scale).toFloat()
                        if (index == 0) moveTo(x,y) else lineTo(x,y)
                    }
                    close()
                } }
            }
            drawPath(path,c.green.copy(alpha=.28f));drawPath(path,c.green,style=Stroke(1.45.dp.toPx()))
        }
    }
}

@Composable
private fun QuickActions(s: AtlasState) {
    val c = Palette.current
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Surface(onClick = { s.open(Sheet.LAYERS) },modifier=Modifier.weight(1.85f).testTag("atlas_layers"),
            shape=CircleShape,color=c.green,contentColor=c.onGreen) {
            Row(Modifier.heightIn(min=51.dp),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(7.dp,Alignment.CenterHorizontally)) {
                Icon(Icons.Default.Layers,null,Modifier.size(21.dp))
                Text("Couches",fontSize=15.sp,fontWeight=FontWeight.Bold)
                Text(s.choices.active.size.toString(),Modifier.background(c.tint,CircleShape).padding(horizontal=7.dp,vertical=2.dp),
                    fontSize=13.sp,fontWeight=FontWeight.Bold,color=c.green)
            }
        }
        Tool(Icons.Default.FormatListBulleted,"Légende") { s.open(Sheet.LEGEND) }
        Tool(Icons.Default.Straighten,"Mesurer") { s.measuring = true }
    }
}

@Composable
private fun RowScope.Tool(icon: ImageVector, label: String, click: () -> Unit) {
    val green = Palette.current.green
    Column(Modifier.weight(1f).heightIn(min=50.dp).clickable(onClick=click),
        verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally) {
        Icon(icon,null,Modifier.size(21.dp),tint=green)
        Text(label,fontSize=12.sp,lineHeight=16.sp,fontWeight=FontWeight.SemiBold,color=green)
    }
}

@Composable
private fun MeasureDock(s: AtlasState) {
    val c = Palette.current
    Row(verticalAlignment=Alignment.CenterVertically) {
        val length = distanceMetres(s.points)
        Text(if (length<1000) "%.0f m".format(Locale.FRANCE,length) else "%.2f km".format(Locale.FRANCE,length/1000),
            Modifier.weight(1f),fontSize=21.sp,fontWeight=FontWeight.Bold)
        IconButton({ s.points = s.points.dropLast(1) },enabled=s.points.isNotEmpty()) { Icon(Icons.Default.Undo,"Annuler le dernier point") }
        Button({ s.stopMeasure() },colors=ButtonDefaults.buttonColors(containerColor=c.green,contentColor=c.onGreen)) { Text("Terminer") }
    }
    Text(if (s.points.size < 2) "Touchez deux points sur la carte." else "Distance en plan estimée · ${s.points.size} points",
        color=c.low,fontSize=13.sp)
}
