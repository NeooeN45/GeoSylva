package com.forestry.counter.presentation.screens.forestry

import android.content.res.Resources
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import com.forestry.counter.R
import com.forestry.counter.data.packs.AtlasItem
import com.mapbox.geojson.MultiPolygon
import com.mapbox.geojson.Point
import com.mapbox.geojson.Polygon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.math.*

// Emprise de la BD ORTHO® locale dans le repère Web Mercator de l’extrait source.
// Aucun rapprochement par nom, numéro de parcelle ou nom de département.
private const val LARGEUR = 2360
private const val HAUTEUR = 2560
private val pas = 1024.0 * 2.0.pow(14.33) / (2 * PI)
private fun mercator(lat: Double) = asinh(tan(Math.toRadians(lat.coerceIn(-89.999999, 89.999999))))
private fun x(lon: Double) = LARGEUR / 2 + Math.toRadians(lon - .82156) * pas
private fun y(lat: Double) = HAUTEUR / 2 - (mercator(lat) - mercator(45.24212)) * pas

internal data class CadrageMenu(val gauche: Double, val haut: Double, val largeur: Double, val hauteur: Double) {
    val couvert get() = gauche >= 0 && haut >= 0 && gauche + largeur <= LARGEUR &&
        haut + hauteur <= HAUTEUR && min(largeur, hauteur) >= 48

    fun position(point: Point) = Offset(((x(point.longitude()) - gauche) / largeur).toFloat(),
        ((y(point.latitude()) - haut) / hauteur).toFloat())
}

internal fun cadrageMenu(item: AtlasItem, largeur: Int, hauteur: Int): CadrageMenu {
    val b = requireNotNull(item.bounds)
    val ratio = largeur.toDouble() / hauteur
    val hauteurSource = max((x(b.east) - x(b.west)) / (.73 * ratio), (y(b.south) - y(b.north)) / .56)
        .coerceAtLeast(1.0)
    val largeurSource = hauteurSource * ratio
    return CadrageMenu((x(b.east) + x(b.west) - largeurSource) / 2,
        (y(b.south) + y(b.north)) / 2 - hauteurSource * .485, largeurSource, hauteurSource)
}

@Suppress("DEPRECATION")
private fun CadrageMenu.photo(resources: Resources, pixels: Int): ImageBitmap? {
    if (!couvert) return null
    return try {
        resources.openRawResource(R.raw.gs_ortho_lanmary).use { flux ->
            val decodeur = BitmapRegionDecoder.newInstance(flux, false) ?: return null
            try {
                if (decodeur.width != LARGEUR || decodeur.height != HAUTEUR) return null
                val zone = Rect(gauche.roundToInt(), haut.roundToInt(),
                    (gauche + largeur).roundToInt(), (haut + hauteur).roundToInt())
                val options = BitmapFactory.Options().apply {
                    inSampleSize = Integer.highestOneBit((zone.width() / pixels.coerceIn(1, 960)).coerceAtLeast(1))
                }
                decodeur.decodeRegion(zone, options)?.asImageBitmap()
            } finally { decodeur.recycle() }
        }
    } catch (_: IOException) { null } catch (_: IllegalArgumentException) { null }
}

private fun CadrageMenu.tracer(item: AtlasItem, dimensions: IntSize): Path {
    val anneaux = when (val geometrie = item.geometry) {
        is Polygon -> geometrie.coordinates()
        is MultiPolygon -> geometrie.coordinates().flatten()
        else -> emptyList()
    }
    return Path().apply {
        fillType = PathFillType.EvenOdd
        for (anneau in anneaux) {
            anneau.forEachIndexed { index, point ->
                val p = position(point)
                val px = p.x * dimensions.width
                val py = p.y * dimensions.height
                if (index == 0) moveTo(px, py) else lineTo(px, py)
            }
            close()
        }
    }
}

@Composable
internal fun FondParcelleMenu(item: AtlasItem, modifier: Modifier) {
    val ressources = LocalContext.current.resources
    var taille by remember { mutableStateOf(IntSize.Zero) }
    Box(modifier.background(Color(0xFF214C42)).onSizeChanged { taille = it }) {
        if (taille.width <= 0 || taille.height <= 0) return@Box
        key(item, taille) {
            val cadre = remember { cadrageMenu(item, taille.width, taille.height) }
            val dessin by produceState<Pair<Path, ImageBitmap?>?>(null) {
                val contour = withContext(Dispatchers.Default) { cadre.tracer(item, taille) }
                value = contour to null
                val photo = withContext(Dispatchers.IO) { cadre.photo(ressources, taille.width) }
                if (photo != null) value = contour to photo
            }
            val photo = dessin?.second
            Canvas(Modifier.matchParentSize()) {
                if (photo != null) {
                    drawImage(photo, dstSize = taille, filterQuality = FilterQuality.High)
                    drawRect(Color(0x3214271E))
                } else {
                    drawRect(Brush.linearGradient(listOf(Color(0xFF3B715F), Color(0xFF12352F))))
                    val pasGrille = 27.dp.toPx().coerceAtLeast(1f)
                    for (n in 0..(size.maxDimension / pasGrille).toInt()) {
                        val v = n * pasGrille
                        drawLine(Color(0x19FFFFFF), Offset(v, 0f), Offset(v, size.height))
                        drawLine(Color(0x19FFFFFF), Offset(0f, v), Offset(size.width, v))
                    }
                }
                dessin?.first?.let { trace ->
                    drawPath(trace, Color(0x491DAA84))
                    drawPath(trace, Color.White, style = Stroke(4.dp.toPx(), join = StrokeJoin.Round))
                    drawPath(trace, Color(0xFF119673), style = Stroke(2.1.dp.toPx(), join = StrokeJoin.Round))
                }
            }
            if (photo != null) Text("© IGN · 2024", Modifier.align(Alignment.TopEnd).padding(14.dp)
                .background(Color(0xC0162B21), RoundedCornerShape(24.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
                color = Color.White, fontSize = 11.sp, lineHeight = 14.sp)
            val ancre = item.anchor?.let { cadre.position(it) }
            if (ancre != null && item.name.length in 1..5 && item.name.all { it.isLetterOrDigit() }) {
                // Le badge est centré sur un point intérieur calculé par l’atlas.
                androidx.compose.ui.layout.Layout(content = {
                    Text(item.name, Modifier.background(Color(0xF5FFFFFF), RoundedCornerShape(7.dp))
                        .padding(horizontal = 7.dp, vertical = 2.dp), color = Color(0xFF124935),
                        fontSize = 14.sp, lineHeight = 18.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                }, modifier = Modifier.matchParentSize()) { enfants, limites ->
                    val badge = enfants.single().measure(limites.copy(minWidth = 0, minHeight = 0))
                    layout(limites.maxWidth, limites.maxHeight) {
                        val x = (ancre.x * limites.maxWidth - badge.width / 2f).roundToInt()
                        val y = (ancre.y * limites.maxHeight - badge.height / 2f).roundToInt()
                        if (y >= limites.maxHeight * .24f && y + badge.height <= limites.maxHeight * .73f)
                            badge.place(x.coerceIn(0, limites.maxWidth - badge.width), y)
                    }
                }
            }
        }
    }
}
