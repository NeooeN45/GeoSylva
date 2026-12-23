package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.forestry.counter.R
import com.forestry.counter.domain.model.station.*
import com.forestry.counter.domain.usecase.station.*
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.forestry.counter.data.packs.StationGrid
import kotlinx.coroutines.delay
import kotlin.math.*

/** Projection locale commune au tracé, aux repères et au test de position du doigt. */
private class StationPlan(private val grid: StationGrid, size: IntSize, margin: Float) {
    private val bounds = grid.parcel.bounds
    private val center = bounds.center
    private val cosLat = cos(Math.toRadians(center.latitude))
    private val span = max((bounds.east-bounds.west)*cosLat,bounds.north-bounds.south)
    private val scale = min((size.width-2*margin)/((bounds.east-bounds.west)*cosLat),
        (size.height-2*margin)/(bounds.north-bounds.south)).coerceAtLeast(1.0)
    private val origin = Offset(size.width/2f,size.height/2f)
    val nodes = grid.points.map { point ->
        origin + Offset(((point.longitude-center.longitude)*cosLat*scale).toFloat(),
            ((center.latitude-point.latitude)*scale).toFloat())
    }
    val shape = Path().apply {
        fillType = PathFillType.EvenOdd
        grid.parcel.source.normalizedOutline().forEach { ring ->
            ring.forEachIndexed { index, p ->
                val x = origin.x + ((p.x-.5)*scale*span).toFloat()
                val y = origin.y + ((p.y-.5)*scale*span).toFloat()
                if (index == 0) moveTo(x,y) else lineTo(x,y)
            }
            close()
        }
    }

    fun pick(pos: Offset): StationPoint? {
        val delta = pos-origin
        if (!grid.parcel.contains(center.longitude+delta.x/(scale*cosLat),center.latitude-delta.y/scale)) return null
        return nodes.indices.minByOrNull { (nodes[it]-pos).getDistanceSquared() }?.let { grid.points[it] }
    }
}

@Composable private fun StationForm.GridMap(g: StationGrid) {
    val p = stationInk
    val current = edit.point
    val b = g.points.take(3)
    var size by remember { mutableStateOf(IntSize.Zero) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val plan = remember(g,size,density) { StationPlan(g,size,with(density) { 16.dp.toPx() }) }
    fun select(point: StationPoint) { edit = edit.copy(point = point) }
    Column(Modifier.fillMaxWidth().clip(stationShape).background(p.dim).padding(6.dp)) {
        Box(Modifier.fillMaxWidth().height(180.dp).onSizeChanged { size = it }
            .pointerInput(plan) { detectTapGestures { pos -> plan.pick(pos)?.let { select(it) } } }) {
            Canvas(Modifier.fillMaxSize()) {
                drawPath(plan.shape,p.brand.copy(.09f))
                plan.nodes.forEach { drawCircle(p.brand.copy(.45f),1.5.dp.toPx(),it) }
                drawPath(plan.shape,p.brand,style = Stroke(1.5.dp.toPx()))
            }
            val index = g.points.indexOfFirst { it.key == current?.key }
            ((b.indices.toList()-index) + listOfNotNull(index.takeIf { it >= 0 })).forEach { i ->
                val pos = plan.nodes[i]
                val active = i == index
                val radius = if (active) 15 else 12
                Box(Modifier.offset { IntOffset(pos.x.roundToInt()-radius.dp.roundToPx(),pos.y.roundToInt()-radius.dp.roundToPx()) }
                    .size((2*radius).dp).clip(CircleShape).background(if (active) p.brand else p.card)
                    .border(1.dp,p.card,CircleShape).clickable { select(g.points[i]) },contentAlignment = Alignment.Center) {
                    StText(g.points[i].name,if (i > 98) 10 else 13,true,if (active) p.onBrand else p.brand)
                }
            }
            StText("N\n↑",14,true,p.brand,Modifier.align(Alignment.TopEnd).padding(8.dp),align = TextAlign.Center)
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            b.forEach { point ->
                val active = current?.key == point.key
                Box(Modifier.weight(1f).clip(stationShape).background(if (active) p.brand else p.card)
                    .clickable { select(point) }.heightIn(min = 48.dp),contentAlignment = Alignment.Center) {
                    StText("${point.name} · ${point.altitude} m",14,true,if (active) p.onBrand else p.text)
                }
            }
        }
    }
    fun label(point: StationPoint) = "Point ${point.name} · ${point.altitude} m · ${point.slope?.stationText()} %"
    var expand by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.fillMaxWidth().clip(stationShape).background(p.sky).clickable { expand = true }.heightIn(min = 48.dp)
            .padding(horizontal = 12.dp),verticalAlignment = Alignment.CenterVertically) {
            StText(current?.takeIf { it.pack != null }?.let(::label) ?: "Sélectionner un point",14,true,p.blue,Modifier.weight(1f))
            Icon(Icons.Outlined.KeyboardArrowDown,"Liste des points",tint = p.blue)
        }
        if (expand) androidx.compose.ui.window.Dialog(onDismissRequest = { expand = false }) {
            Column(Modifier.clip(stationShape).background(p.card).padding(14.dp)) {
                StText("Points de la grille",18,true)
                var query by remember { mutableStateOf("") }
                StField("recherche","Numéro ou lettre",query,numeric = false) { query = it }
                val options = remember(g,query) { g.points.filter { it.name.startsWith(query.trim(),true) } }
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    itemsIndexed(options) { _,item ->
                        StEntry(label(item)) { select(item); expand = false }
                    }
                }
                StButton("Fermer",modifier = Modifier.fillMaxWidth()) { expand = false }
            }
        }
    }
}

@Composable internal fun StationForm.PointForm() {
    val g = grid
    val pt = edit.point
    if (g != null && g.points.isNotEmpty()) GridMap(g)
    else StInfo(if (loading) "Lecture du pack local…" else "Aucun point de grille disponible",
        "Tu peux saisir le relevé manuellement ou demander une position GPS. Le contour et le pack du département sont nécessaires à la grille.")
    if (pt?.pack != null) {
        StCard(inset = true) {
            StLine("Commune",pt.commune ?: "Non déterminée")
            StLine("Sylvoécorégion",pt.ser ?: "Non renseignée")
            StLine("Vers le bas",pt.bearing)
            StLine("Voie cartographiée",pt.road?.let { "${it.stationText()} m · ${pt.roadType.orEmpty()}" }
                ?: if (pt.roadChecked) "Aucune à 100 m" else "Non renseignée")
        }
        if ((pt.road ?: 100.0) < 20) StInfo("Voie à proximité","Vérifie sur place le recul de 20 m et l’homogénéité de la zone.",true,Icons.Outlined.Flag)
        StHelp("Source et précision",buildString {
            append("Pack ${pt.edition} · WGS84 · ${pt.latitude.stationText(6)}° N, ${pt.longitude.stationText(6)}° E\n")
            append("Grille de 1 seconde d’arc. Altitude EGM96, pente de Horn sur neuf cellules. Exposition masquée sous 5 %. Les lettres sont des raccourcis d’exploration. Confirme la position sur le terrain.\n")
            pt.cover?.let { append("Couverture · $it\n") }
            append(pt.sources.distinct().joinToString("\n"))
        })
    }
    if (pt?.gpsAccuracy != null) StInfo("Position GPS ± ${pt.gpsAccuracy.toInt()} m","${pt.latitude.stationText(6)}°, ${pt.longitude.stationText(6)}° · localisation du téléphone")
    if (!loading && footprint == null) StText("Contour absent. La position GPS ne pourra pas être vérifiée.",color = stationInk.gold)
    GpsButton()
    if (edit.point != null) StButton("Saisie sans point",modifier = Modifier.fillMaxWidth(),primary = false) { edit = edit.copy(point = null) }
    if (modified && edit.point?.key != survey.point?.key) StText("Les mesures restent sur leur point d’origine. Enregistrer sauvegardera aussi les autres brouillons modifiés.",color = stationInk.muted)
}

@Composable private fun StationForm.GpsButton() {
    val context = LocalContext.current
    var request by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf("") }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (it[Manifest.permission.ACCESS_FINE_LOCATION] == true) request = true
        else problem = "La position précise n’est pas autorisée."
    }
    if (request) {
        val signal = remember { android.os.CancellationSignal() }
        DisposableEffect(Unit) {
            val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            try {
                check(ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)
                LocationManagerCompat.getCurrentLocation(manager,LocationManager.GPS_PROVIDER,signal,ContextCompat.getMainExecutor(context)) { location ->
                    if (!signal.isCanceled) {
                        request = false
                        if (location == null || !location.hasAccuracy()) problem = "Position indisponible."
                        else if (loading) problem = "Attends la lecture du contour."
                        else if (footprint?.contains(location.longitude,location.latitude) == false) problem = "Position GPS hors du contour."
                        else edit = edit.copy(point = StationPoint(location.longitude,location.latitude,"GPS",gpsAccuracy = location.accuracy))
                    }
                }
            } catch (_: Exception) { request = false; problem = "GPS indisponible." }
            onDispose { signal.cancel() }
        }
        LaunchedEffect(Unit) { delay(30000); request = false; problem = "Aucun point GPS reçu en 30 secondes." }
    }
    StButton(if (request) "Annuler la recherche GPS" else "Relever ma position GPS",Icons.Outlined.MyLocation,Modifier.fillMaxWidth(),false) {
        problem = ""
        if (request) request = false else permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION))
    }
    if (problem.isNotEmpty()) StText(problem,color = stationInk.red)
}
