package com.forestry.counter.presentation.screens.forestry

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.forestry.counter.BuildConfig
import com.forestry.counter.R
import com.forestry.counter.domain.location.MapSourcePolicy
import com.forestry.counter.domain.location.ParcelBounds
import com.forestry.counter.domain.location.WktUtils
import com.forestry.counter.domain.location.ParcelGeometry
import com.forestry.counter.domain.model.Placette
import com.mapbox.geojson.Point
import kotlin.math.cos
import com.forestry.counter.domain.model.Tige
import com.forestry.counter.domain.usecase.maps.*
import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.presentation.components.maps.rememberMapNetworkAvailable
import com.forestry.counter.presentation.components.maps.MapboxRenderStatusOverlay
import com.forestry.counter.presentation.screens.forestry.cartes.Palette
import com.forestry.counter.presentation.screens.forestry.cartes.RoundIcon
import com.quintessences.geosylva.cartography.mapbox.*
import com.quintessences.geosylva.cartography.ui.MapTask
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

internal fun searchBounds(parcels: List<SearchParcel>): ParcelBounds? {
    val boxes = parcels.mapNotNull { it.shape?.bounds }
    return if (boxes.isEmpty()) null else ParcelBounds(boxes.minOf { it.west }, boxes.minOf { it.south },
        boxes.maxOf { it.east }, boxes.maxOf { it.north })
}

internal fun plotCenter(plot: Placette?): MapCoordinate? {
    if (plot == null || plot.type == "ENTIRE_PARCEL") return null
    val (x,y) = WktUtils.parsePointZ(plot.centerWkt)
    if (x==null || y==null || x !in -180.0..180.0 || y !in -90.0..90.0) return null
    return MapCoordinate(x,y)
}

/** Marge d'affichage uniquement. Aucun point ou cercle n'est ajouté au relevé. */
internal fun plotFocus(plot:Placette?,trees:List<Tige>): ParcelBounds? {
    if (plot==null || plot.type=="ENTIRE_PARCEL") return null
    val area=plot.footprintGeoJson?.let {
        try { ParcelGeometry.fromGeoJson(it).bounds } catch (_: IllegalArgumentException) { null }
    }
    val center=plotCenter(plot)
    val points=when {
        area!=null -> listOf(MapCoordinate(area.west,area.south),MapCoordinate(area.east,area.north))
        center!=null -> listOf(center)
        else -> trees.filter { it.placetteId==plot.id && it.parcelleId==plot.parcelleId }.mapNotNull { tree ->
            val (x,y)=WktUtils.parsePointZ(tree.gpsWkt)
            if (x!=null && y!=null && x in -180.0..180.0 && y in -90.0..90.0) MapCoordinate(x,y) else null
        }
    }
    if(points.isEmpty())return null
    val dy=((plot.rayonM?.takeIf { it.isFinite() } ?: 0.0)+25.0).coerceIn(35.0,500.0)/111320.0
    val dx=dy/cos(Math.toRadians(points.first().latitude)).coerceAtLeast(.1)
    return ParcelBounds((points.minOf { it.longitude }-dx).coerceAtLeast(-180.0),
        (points.minOf { it.latitude }-dy).coerceAtLeast(-90.0),
        (points.maxOf { it.longitude }+dx).coerceAtMost(180.0),
        (points.maxOf { it.latitude }+dy).coerceAtMost(90.0))
}

internal fun searchMapStyle(contour: Boolean, dark: Boolean): MapboxStyleSpec {
    if (!contour) return MapboxStyles.Satellite
    val color = if (dark) "#14271F" else "#E6EEE8"
    val plain = """{"version":8,"sources":{},"layers":[{"id":"fond-local","type":"background","paint":{"background-color":"$color"}}]}"""
    return MapboxStyleSpec("recherche-contours",plain,demSourceUrl=null,backgroundIsDark=dark)
}

internal fun SearchSession.firstCamera(): MapCameraPosition = bounds?.center?.let {
    MapCameraPosition(it.longitude,it.latitude,14.0)
} ?: MapCameraPosition(2.5,46.6,5.0)

/** Une défaillance de la photo n'efface ni la géométrie ni les relevés. Un seul repli par essai. */
internal fun SearchBase.needsContour(status: MapRenderStatus) =
    this == SearchBase.SATELLITE && status.panneDeFond(false)

internal fun SearchSession.onMapStatus(status: MapRenderStatus, source: FondCarte = fonds.choix.fond) {
    if (base.needsContour(status)) fonds.incident = fonds.etat.echouer(source).echec
}

internal const val SEARCH_AREA = "recherche-parcelles"
internal const val SEARCH_LABEL = "recherche-numeros"

@Composable
internal fun searchFeatures(s: SearchSession, plain: Boolean): List<MapOverlayFeature> {
    val dark = Palette.current.ink.luminance() > .5f
    val parcels = s.parcels
    val selectable=s.route==null
    val plot=s.selected?.plot
    return remember(parcels,plain,dark,selectable,plot) {
        val shape = MapOverlayStyle(if (plain && !dark) "#18644C" else "#62F2BB",lineWidth=2.6,
            fillOpacity=.13,strokeColorHex="#FFFFFF",strokeWidth=1.0,foreground=true)
        val label = MapOverlayStyle("#FFFFFF",pointRadius=0.0,lineWidth=0.0,labelColorHex="#123A2B",
            labelSize=16.0,foreground=true,labelBadge=MapOverlayLabelBadge.PILL)
        buildList {
            val pin = plotCenter(plot)
            pin?.let { center ->
                add(MapOverlayFeature(MapFeatureKey("recherche-placette",requireNotNull(plot).id),
                    Point.fromLngLat(center.longitude,center.latitude),
                    MapOverlayStyle("#22604A",pointRadius=7.0,strokeWidth=2.0),selectable=false))
            }
            for (p in parcels) {
                val area = p.shape ?: continue
                add(MapOverlayFeature(MapFeatureKey(SEARCH_AREA,p.parcel.id),area.geometry,shape,selectable=selectable))
                if (pin == null) area.anchor?.let { anchor ->
                    val name=p.parcel.name.trim().ifBlank { "Parcelle" }.take(22)
                    add(MapOverlayFeature(MapFeatureKey(SEARCH_LABEL,p.parcel.id),anchor,label,name,selectable=selectable))
                }
            }
        }
    }
}

internal data class SearchWork(
    val counts: MapTreeDisplayCounts?, val trees: List<Tige>, val showTrees: Boolean,
    val task: (MapTask) -> Unit, val locate: () -> Unit, val legacy: () -> Unit,
)

@Composable
internal fun RecherchePreview(app: ForestryCounterApplication, s: SearchSession, back: () -> Unit) {
    val dark = MaterialTheme.colorScheme.background.luminance() < .4f
    val carte = utiliserFonds(app,s.fonds,rememberMapNetworkAvailable(),s.atlas.viewport)
    val source = carte.fond
    val local = s.fonds.historique
    fun signalerEchec() {
        android.widget.Toast.makeText(app,R.string.workspace_basemap_failed,android.widget.Toast.LENGTH_SHORT).show()
    }
    val style = carte.styleAffiche(dark,app.offlineTileManager,s.atlas.retry,echec = ::signalerEchec)
    val couches = couchesDuFond(carte,dark,s.atlas.camera.zoom)
    val features = searchFeatures(s,!carte.contrasteFort)
    val revision = remember { AtomicLong() }
    val scene = remember(couches,features) {
        MapOverlayScene(s.atlas.scope,revision.incrementAndGet(),couches.formes + features,prioriteCarte(features))
    }
    var status by remember(style) { mutableStateOf<MapRenderStatus>(MapRenderStatus.Loading(style.id)) }
    var overlayFailed by remember(style,s.atlas.retry) { mutableStateOf(false) }
    LaunchedEffect(style,s.atlas.retry) {
        if (style.id != MapSourcePolicy.LOCAL_LAYER_KEY) return@LaunchedEffect
        delay(25_000)
        if ((status as? MapRenderStatus.Ready)?.styleId != style.id && s.fonds.historique) {
            s.fonds.echecLocal()
            signalerEchec()
        }
    }
    var margins by remember { mutableStateOf(PaddingValues(12.dp)) }
    val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    BoxWithConstraints(Modifier.fillMaxSize().imePadding().testTag("recherche_apercu")) {
        val a = s.atlas
        val initial = remember(a.retry) { if (a.retry == 0) s.firstCamera() else a.camera }
        val dessin = protegerNumeros(carte,couches,scene,a.viewport,margins,revision)
        key(a.retry) {
            SharedMapboxCanvas(BuildConfig.MAPBOX_PUBLIC_ACCESS_TOKEN,style,initial,Modifier.fillMaxSize().empriseCarte(carte),
                cameraCommand=a.control,frameCommand=a.frame,overlays=dessin,statusBarDarkIcons=false,
                // Pendant la saisie, le bandeau d'échelle recouvrirait les plus petits îlots.
                scaleBarVisible = !keyboardVisible,
                contentPadding=margins,
                onCameraChanged={ a.camera=it }, onViewportChanged={ a.viewport=it },
                onCameraUserGesture={ s.manualView=true; a.control=null; a.frame=null },
                onFrameCommandConsumed={ if (a.frame?.id==it) a.frame=null },
                onCommandConsumed={ if (a.control?.id==it) a.control=null },
                onCoordinateTap={
                    if (s.fonds.panneau == null) false else { s.fonds.afficher(null); true }
                },
                onMapTap={ tap -> tap.featureKey?.takeIf { it.layerId==SEARCH_AREA || it.layerId==SEARCH_LABEL }
                    ?.let { s.choose(MapDataScope.Parcel(it.featureId)) } },
                onOverlayStatusChanged={ overlayFailed=it is MapOverlayStatus.Failed },
                onStatusChanged={
                    status = it
                    if (local && s.fonds.historique && it.panneDeFond(overlayFailed)) {
                        s.fonds.echecLocal()
                        signalerEchec()
                    } else if (!local && carte.enLigne && !overlayFailed) s.onMapStatus(it,source)
                })
        }
        RechercheChrome(s,carte,back,status,overlayFailed, { margins=it },a::zoom,
            { a.control=null; a.frame=it },{ a.retry++ })
    }
}

@Composable
internal fun BoxWithConstraintsScope.RechercheChrome(
    s: SearchSession, carte: DonneesFonds, back: () -> Unit, status: MapRenderStatus, failed: Boolean,
    padding: (PaddingValues) -> Unit, zoom: (Double) -> Unit, frame: (MapCameraFitCommand) -> Unit,
    retry: () -> Unit, work: SearchWork? = null,
) {
    val c = Palette.current
    val preview = work==null
    val density = LocalDensity.current
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val insets = WindowInsets.navigationBars.asPaddingValues()
    val ouverture = s.fonds.panneau != null
    val side = if (ouverture) panneauLateral(maxWidth,maxHeight,WindowInsets.ime.getBottom(density) > 0)
        else maxWidth > maxHeight && maxHeight < 580.dp
    val sheetWidth = if (side) minOf(maxWidth*.48f,390.dp) else maxWidth
    val mapWidth = maxWidth - if (side) sheetWidth else 0.dp
    val head = top + if (preview && !ouverture) 126.dp else 80.dp
    var foot by remember { mutableStateOf(0.dp) }
    var recenter by remember { mutableIntStateOf(0) }
    val focusPlot=s.selected?.plot
    val detail=remember(focusPlot,work?.trees) { plotFocus(focusPlot,work?.trees.orEmpty()) }
    val bounds = detail ?: s.bounds
    val viewHeight = maxHeight
    val endSpace = if (side) sheetWidth+8.dp else 12.dp
    val bottomSpace = if (side) insets.calculateBottomPadding()+6.dp else foot+7.dp
    val currentPadding by rememberUpdatedState(padding)
    LaunchedEffect(endSpace,bottomSpace,head) {
        currentPadding(PaddingValues(start=12.dp,top=head,end=endSpace,bottom=bottomSpace))
    }
    val currentFrame by rememberUpdatedState(frame)
    val currentStatus by rememberUpdatedState(status)
    BackHandler(enabled=s.panel!=null) { s.panel=null }
    LaunchedEffect(bounds,foot,mapWidth,viewHeight,recenter,side,head,carte.fond) {
        if (bounds==null || foot<=0.dp) return@LaunchedEffect
        delay(100)
        // Le fond peut être peint avant que le moteur natif n'accepte les commandes de cadrage.
        // Attendre sa disponibilité sans bloquer la consultation du dossier ni la navigation au doigt.
        if (currentStatus is MapRenderStatus.Loading) {
            withTimeoutOrNull(3000L) {
                snapshotFlow { currentStatus }.first { it !is MapRenderStatus.Loading }
            }
        }
        if (s.manualView || currentStatus is MapRenderStatus.Failed) return@LaunchedEffect
        cadrageFonds(bounds,mapWidth + if (side) sheetWidth else 0.dp,viewHeight,head,foot,
            if (side) sheetWidth else 0.dp,insets.calculateBottomPadding(),density.density)?.let(currentFrame)
    }
    if (ouverture) {
        CadreDeCarte(carte,s,{ s.manualView = true; zoom(it) },
            if (bounds == null) null else { { s.manualView = false; recenter++ } },
            { foot = it },outils = work?.let { { s.fonds.afficher(null); it.legacy() } })
        return
    }
    val visible = if (side) maxHeight else maxHeight-foot
    val tight = visible-head < 175.dp
    Box(Modifier.fillMaxWidth().height(head+42.dp)
        .background(Brush.verticalGradient(listOf(Color(0xBE061912),Color.Transparent))))
    Column(Modifier.width(mapWidth).statusBarsPadding().padding(start=12.dp,end=12.dp,top=6.dp),
        verticalArrangement=Arrangement.spacedBy(9.dp)) {
        if (preview) RechercheBar(s,back) else SelectedBar(s,back)
        if (visible>head+62.dp) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            if (s.panel == null) CommandeFonds(carte,tight || mapWidth < 351.dp || density.fontScale > 1.15f)
            else Spacer(Modifier.size(1.dp))
            Surface(modifier = Modifier.empriseZoom(carte),color=c.paper,shape=CircleShape,shadowElevation=5.dp) {
                Column {
                    if (!tight) {
                        IconButton({ s.manualView=true;zoom(1.0) }) { Icon(Icons.Default.Add,"Zoomer",tint=c.ink) }
                        IconButton({ s.manualView=true;zoom(-1.0) }) { Icon(Icons.Default.Remove,"Dézoomer",tint=c.ink) }
                    }
                    IconButton({ s.manualView=false;recenter++ },enabled=bounds!=null) {
                        Icon(Icons.Default.CenterFocusStrong,"Recentrer",tint=if(bounds!=null)c.ink else c.low)
                    }
                }
            }
        }
    }
    val localisation = work != null && visible > head + 237.dp
    val horsLigne = !carte.enLigne && !side
    if (s.panel == null && (localisation || horsLigne)) {
        Column(Modifier.align(Alignment.BottomEnd).padding(end=(if(side) sheetWidth else 0.dp)+12.dp,
            bottom=(if(side) insets.calculateBottomPadding() else foot)+(if (horsLigne) 56.dp else 68.dp)),
            horizontalAlignment = Alignment.End,verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (localisation && work != null) RoundIcon(Icons.Default.MyLocation,"Ma position",work.locate)
            if (horsLigne) Text("Hors ligne · " + carte.titreFond,
                Modifier.background(c.paper,RoundedCornerShape(12.dp)).padding(horizontal=10.dp,vertical=5.dp),
                fontSize=12.sp,color=c.ink)
        }
    }
    if (failed || status is MapRenderStatus.ConfigurationRequired || status is MapRenderStatus.Failed) {
        MapboxRenderStatusOverlay(if(failed) MapRenderStatus.Failed(MapFailureReason.SOURCE) else status,retry,
            Modifier.align(Alignment.Center).padding(horizontal=14.dp).padding(bottom=if(side)0.dp else foot))
    } else if (status is MapRenderStatus.Loading) {
        LinearProgressIndicator(Modifier.align(Alignment.TopCenter).padding(top=head-5.dp).width(mapWidth*.35f).height(3.dp),color=c.green)
    }
    SearchSheet(s,work,Modifier.align(if(side) Alignment.CenterEnd else Alignment.BottomCenter)
        .width(sheetWidth).heightIn(max=if(side) maxHeight else maxHeight*.55f)
        .onSizeChanged {
            val value=with(density){it.height.toDp()}
            foot=value
            // Le cadrage emploie la dimension effectivement mesurée.
        },side)
}


@Composable
private fun SelectedBar(s: SearchSession,back: () -> Unit) {
    val c=Palette.current
    val choice=s.selected ?: return
    val forest=s.current.singleOrNull()
    val parcel=s.parcels.singleOrNull()
    val name=choice.plot?.searchTitle() ?: choice.parcel?.let { "Parcelle "+it.name }
        ?: choice.forest?.name ?: "Toutes les forêts"
    val detail=when {
        choice.plot!=null -> listOfNotNull(choice.forest?.name?.substringAfterLast(" de "),choice.parcel?.let { "Parcelle "+it.name })
        choice.parcel!=null -> listOfNotNull(choice.forest?.name?.substringAfterLast(" de "),parcel?.hectaresText())
        else -> listOfNotNull(forest?.department,s.parcels.size.forestCount("parcelle"))
    }.joinToString(" · ")
    Surface(color=c.paper,shape=CircleShape,shadowElevation=6.dp) {
        Row(Modifier.fillMaxWidth().padding(4.dp),verticalAlignment=Alignment.CenterVertically) {
            IconButton(back) { Icon(Icons.AutoMirrored.Filled.ArrowBack,"Retour",tint=c.ink) }
            Column(Modifier.weight(1f)) {
                Text(name,fontSize=17.sp,lineHeight=20.sp,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis,color=c.ink)
                Text(detail,fontSize=13.sp,lineHeight=18.sp,maxLines=1,overflow=TextOverflow.Ellipsis,color=c.low)
            }
            IconButton(back) { Icon(Icons.Default.Search,"Rechercher une autre zone",tint=c.green) }
        }
    }
}
