package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.R
import com.forestry.counter.domain.location.PlotOutsidePreview
import com.forestry.counter.domain.location.PlotSamplingGeometry
import com.forestry.counter.domain.location.SampleFootprintShape
import com.forestry.counter.presentation.components.PlotMarkerEditor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.sqrt
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.forestry.counter.presentation.components.PlotMarkerButton
import com.forestry.counter.data.preferences.PlotMarkerColor

internal fun gridColor(editor: PlotMarkerEditor): Color = if (editor.color == PlotMarkerColor.SAGE) Color(0xFF24634C)
    else Color(android.graphics.Color.parseColor(editor.color.hex))

@Composable
internal fun GridSheet(
    page: GridPage, origin: GridPage, form: CreatePlacetteFormState, selected: String?,
    outside: PlotOutsidePreview, draft: PlotParameterDraft, mesh: String, exclude: Boolean?,
    prefix: String, setPrefix: (String) -> Unit, cells: Boolean, toggleCells: () -> Unit,
    markers: PlotMarkerEditor, t: GridTheme, action: GridActions, hasRemovals: Boolean,
) {
    val n = form.points.size
    val accent = gridColor(markers)
    val index = form.pointIds.indexOf(selected)
    val plan = page == GridPage.PLAN
    val title = when (page) {
        GridPage.PLAN -> when {
            form.isGenerating || form.isLoading -> "Calcul de la grille…"
            !form.gridPreviewReady -> "Grille automatique"
            n == 0 -> "Aucune placette"
            else -> gridCount(n) + if (n > 1) " prévues" else " prévue"
        }
        GridPage.MESH -> "Répartition des centres"
        GridPage.SHAPE -> "Forme de la placette"
        GridPage.BOUNDARY -> gridCount(form.edgeWarningCount) + " en bordure"
        GridPage.LIST -> "Liste des placettes"
        GridPage.DETAIL -> if (index >= 0) "Placette ${form.pointNumber(index)}" else "Centre indisponible"
        GridPage.HELP -> "Lire la grille"
        GridPage.SUMMARY -> "Vérifier le plan"
        GridPage.DISPLAY -> "Affichage de la carte"
    }
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 17.dp)) {
        Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp, bottom = 6.dp)
            .size(39.dp, 4.dp).background(t.secondary.copy(alpha = .30f), CircleShape))
        Row(Modifier.fillMaxWidth().padding(top = if (plan) 4.dp else 0.dp, bottom = if (plan) 13.dp else 7.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = if (plan) 21.sp else 20.sp, lineHeight = 24.sp,
                    fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
                GridSubtitle(page, form, accent, t)
            }
            if (plan) {
                TextButton(onClick = { action.open(GridPage.LIST) }, enabled = form.gridSites.isNotEmpty() && !form.isSaving,
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.textButtonColors(containerColor = t.soft, contentColor = t.green)) {
                    Icon(Icons.AutoMirrored.Filled.List, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Liste", fontWeight = FontWeight.SemiBold)
                }
            } else IconButton(action.back, enabled = !form.isSaving) { Icon(Icons.Default.Close, "Fermer") }
        }
        if (form.isGenerating || form.isSaving) LinearProgressIndicator(Modifier.fillMaxWidth(), color = t.green)
        val body = Modifier.weight(1f, fill = false).fillMaxWidth()
        if (page == GridPage.LIST) GridList(body, form, t, accent, action)
        else key(page) {
            Column(body.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                if (!form.isLoading && form.geometry == null) GridNotice(stringResource(R.string.plot_missing_boundary), t, true)
                form.error?.let { GridNotice(stringResource(errorLabel(it)), t, true) }
                when (page) {
                    GridPage.PLAN -> GridSettings(form, t, action)
                    GridPage.BOUNDARY -> GridBoundaries(form, exclude, action, t)
                    GridPage.DETAIL -> GridDetail(form, index, outside, t)
                    GridPage.MESH -> {
                        if (hasRemovals) GridNotice("Déplacer les centres en changeant la maille ou l’orientation rétablit les centres retirés.", t, true)
                        GridMeshEditor(form, mesh, draft, action, t)
                    }
                    GridPage.SHAPE -> GridShapeEditor(form, draft, action.edit, t)
                    GridPage.SUMMARY -> GridSummary(form, prefix, setPrefix, t)
                    GridPage.HELP -> {
                        Text("Un cercle indique une placette intérieure. Un carré ambré signale une placette qui touche une limite. Touchez un numéro pour voir le détail.")
                        Text(stringResource(R.string.fc_planning_help), color = t.secondary)
                        Text("Si des numéros se chevauchent, zoomez ou ouvrez la liste des placettes.", color = t.secondary)
                    }
                    GridPage.DISPLAY -> {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Afficher la maille hexagonale", Modifier.weight(1f))
                            Switch(checked = cells, onCheckedChange = { toggleCells() })
                        }
                        PlotMarkerButton(markers, true, Modifier.fillMaxWidth())
                        GridNotice("Les bordures restent signalées par des carrés ambrés.", t)
                    }
                    GridPage.LIST -> Unit
                }
            }
        }
        GridFooter(page, origin, form, exclude, t, action)
    }
}

@Composable
private fun GridSubtitle(page: GridPage, form: CreatePlacetteFormState, accent: Color, t: GridTheme) {
    val n = form.points.size
    val edges = form.edgeWarningCount
    val excluded = form.excludedBoundaryCount
    if (page == GridPage.PLAN && form.gridPreviewReady && excluded == 0 && n > 0) {
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(if (t.paper.luminance() < .4f) t.green else accent, CircleShape))
            Text("${n - edges} à l’intérieur", Modifier.padding(start = 5.dp).weight(1f, false), fontSize = 13.sp, color = t.secondary, lineHeight = 16.sp)
            Spacer(Modifier.width(13.dp))
            Box(Modifier.size(10.dp).background(Color(0xFFFBD489), RoundedCornerShape(3.dp))
                .border(1.dp, Color(0xFFB77929), RoundedCornerShape(3.dp)))
            Text("$edges en bordure", Modifier.padding(start = 5.dp).weight(1f, false), fontSize = 13.sp, color = t.ochre, lineHeight = 16.sp)
        }
        return
    }
    val caption = when (page) {
        GridPage.MESH -> if (form.gridPreviewReady) "Maille hexagonale · $n centre" + if (n > 1) "s" else "" else "Maille hexagonale"
        GridPage.SHAPE -> "Réglage commun à toutes les placettes"
        GridPage.LIST -> gridCount(n) + " dans le plan"
        GridPage.BOUNDARY -> gridCount(n) + if (n > 1) " proposées" else " proposée"
        GridPage.DETAIL -> gridSizeLabel(form)
        GridPage.PLAN -> if (excluded > 0) "$excluded en bordure " + if (excluded > 1) "exclues" else "exclue" else null
        else -> null
    }
    if (caption != null) Text(caption, Modifier.padding(top = 3.dp), fontSize = 13.sp, lineHeight = 17.sp, color = t.secondary)
}

@Composable
private fun GridSettings(form: CreatePlacetteFormState, t: GridTheme, a: GridActions) {
    val gap = form.cellAreaHa?.let(PlotSamplingGeometry::neighborDistanceM)
    val surface = form.footprintAreaM2
    val mesh: @Composable (Modifier) -> Unit = { m -> GridCard(m, true, t, "Maille",
        form.cellAreaHa?.let { gridNumber(it) + " ha / centre" } ?: "À renseigner",
        gap?.let { "Écart ≈ " + gridNumber(it, 1) + " m" } ?: "Régler la maille", !form.isSaving && !form.isGenerating)
        { a.open(GridPage.MESH) } }
    val shape: @Composable (Modifier) -> Unit = { m -> GridCard(m, false, t, "Placette",
        surface?.let { areaLabel(it) } ?: "À renseigner", sizeLabel(form) ?: "Régler la surface",
        !form.isSaving && !form.isGenerating) { a.open(GridPage.SHAPE) } }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 270.dp * LocalDensity.current.fontScale) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { mesh(Modifier.fillMaxWidth()); shape(Modifier.fillMaxWidth()) }
        } else Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
            mesh(Modifier.weight(1f).fillMaxHeight())
            shape(Modifier.weight(1f).fillMaxHeight())
        }
    }
    if (form.gridSites.any { it.removed }) {
        TextButton(a.restore) {
            Icon(Icons.Default.RestartAlt, null)
            Text("Rétablir les centres retirés")
        }
    }
    if (form.excludedBoundaryCount > 0 || form.edgeWarningCount > 0 && form.boundaryReviewConfirmed) {
        TextButton({ a.open(GridPage.BOUNDARY) }) {
            Icon(Icons.Default.RestartAlt, null)
            Text(if (form.excludedBoundaryCount > 0) "Revoir les exclusions" else "Modifier le choix des bordures")
        }
    }
}

@Composable
private fun GridCard(m: Modifier, mesh: Boolean, t: GridTheme, label: String, value: String, sub: String,
    enabled: Boolean, action: () -> Unit) {
    val ink = if (mesh) t.green else t.blue
    Surface(onClick = action, modifier = m, enabled = enabled, shape = RoundedCornerShape(19.dp),
        color = t.soft, border = BorderStroke(1.dp, t.border), contentColor = t.ink) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(28.dp).background(if (mesh) t.pale else t.ice, RoundedCornerShape(9.dp)),
                    contentAlignment = Alignment.Center) {
                    Icon(if (mesh) Icons.Default.Hive else Icons.Default.Adjust, null, Modifier.size(19.dp), tint = ink)
                }
                Text(label, Modifier.padding(start = 7.dp).weight(1f), color = ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(18.dp), tint = t.secondary)
            }
            Text(value, Modifier.padding(top = 8.dp), fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 21.sp)
            Text(sub, Modifier.padding(top = 4.dp), fontSize = 13.sp, lineHeight = 17.sp, color = t.secondary)
        }
    }
}

@Composable
private fun GridBoundaries(form: CreatePlacetteFormState, exclude: Boolean?, a: GridActions, t: GridTheme) {
    val edges = form.footprints.indices.filter { form.footprints[it].crossesBoundary }
    val interior = form.points.size - edges.size
    Text("Touchez un numéro pour voir la limite.", color = t.secondary, fontSize = 14.sp)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = (maxWidth.value / (79 * LocalDensity.current.fontScale)).toInt().coerceIn(1, 5)
        val width = (maxWidth - 8.dp * (columns - 1)) / columns
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            edges.chunked(columns).forEach { group ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    group.forEach { index ->
                        val number = form.pointNumber(index)
                        Surface(onClick = { a.detail(form.pointIds[index]) },
                            modifier = Modifier.width(width).heightIn(min = 50.dp), color = t.honey, shape = RoundedCornerShape(15.dp)) {
                            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                GridLabel(number, true, t.green)
                                Icon(Icons.Default.OpenInFull, "Examiner la placette $number", Modifier.padding(start = 6.dp).size(16.dp), tint = t.ochre)
                            }
                        }
                    }
                }
            }
        }
    }
    GridChoice(if (edges.size == 1) "La conserver" else "Les conserver", "Surface à vérifier sur place.",
        form.points.size, exclude == false, true, t) { a.decision(false) }
    GridChoice(if (edges.size == 1) "L’exclure" else "Les exclure", "La répartition sera modifiée.",
        interior, exclude == true, interior > 0, t) { a.decision(true) }
    Text("Le choix dépend de votre protocole.", color = t.secondary, fontSize = 14.sp)
}

@Composable
private fun GridChoice(title: String, sub: String, n: Int, on: Boolean, enabled: Boolean, t: GridTheme, select: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(Modifier.fillMaxWidth().background(if (on) t.pale else t.paper, shape)
        .border(1.dp, if (on) t.green else t.border, shape).selectable(on, enabled, Role.RadioButton, select)
        .padding(12.dp), horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(on, onClick = null, enabled = enabled)
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(sub, fontSize = 13.sp, lineHeight = 17.sp, color = t.secondary)
        }
        Text(n.toString(), fontWeight = FontWeight.Bold, fontSize = 18.sp)
    }
}

@Composable
private fun GridLabel(n: Long, edge: Boolean, accent: Color) {
    Surface(shape = if (edge) RoundedCornerShape(9.dp) else CircleShape,
        color = if (edge) Color(0xFFFBD489) else accent, contentColor = if (edge) Color(0xFF4B2900) else Color.White) {
        Box(Modifier.defaultMinSize(minWidth = 31.dp, minHeight = 31.dp).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
            Text(n.toString(), fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
    }
}

@Composable
private fun GridList(modifier: Modifier, form: CreatePlacetteFormState, t: GridTheme, accent: Color, a: GridActions) {
    val indexed = remember(form.pointIds) { form.pointIds.withIndex().associate { it.value to it.index } }
    LazyColumn(modifier) {
        items(form.gridSites.filter { !form.excludeBoundary || !it.footprint.crossesBoundary }, key = { it.id }) { p ->
            val idx = indexed[p.id]
            val n = idx?.let(form::pointNumber)
            val edge = p.footprint.crossesBoundary
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).heightIn(min = 48.dp).clickable(enabled = n != null) { a.detail(p.id) },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (n != null) GridLabel(n, edge, accent)
                    Text(if (n == null) "Centre retiré · ex-n° ${p.removedNumber}" else "Placette $n", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                }
                Text(if (n == null) "Hors plan" else if (edge) "Bordure" else "Intérieur", color = if (edge) t.ochre else t.green,
                    modifier = Modifier.background(if (edge) t.honey else t.pale, CircleShape).padding(10.dp, 6.dp), fontSize = 13.sp)
                IconButton({ a.toggle(p.id) }) {
                    Icon(if (n == null) Icons.Default.RestartAlt else Icons.Default.RemoveCircleOutline,
                        if (n == null) "Rétablir le centre retiré sous le n° ${p.removedNumber}" else "Retirer la placette $n", tint = t.secondary)
                }
            }
            HorizontalDivider(color = t.border)
        }
    }
}

@Composable
private fun GridDetail(form: CreatePlacetteFormState, index: Int, outside: PlotOutsidePreview, t: GridTheme) {
    val footprint = form.footprints.getOrNull(index) ?: return
    val parcel = form.geometry ?: return
    val result by produceState<Pair<Int, Double>?>(null, index, parcel, footprint) {
        value = null
        value = index to withContext(Dispatchers.Default) { PlotSamplingGeometry.distanceToBoundaryM(parcel, footprint.center) }
    }
    val edge = footprint.crossesBoundary
    GridNotice(if (edge) "L’empreinte touche la limite de parcelle." else "L’empreinte reste dans la parcelle.", t, edge)
    val distance = result?.takeIf { it.first == index }?.second
    GridMetric("Distance du centre à la limite", distance?.let { "≈ ${gridNumber(it, 1)} m" } ?: "…", t)
    GridMetric("Surface effective", if (edge) "À vérifier" else "Non mesurée", t)
    if (edge) Text(when (outside) {
        is PlotOutsidePreview.Available -> "La partie hachurée sort du contour. La surface cible reste inchangée."
        PlotOutsidePreview.Empty -> "La limite est touchée. Aucune partie extérieure visible à cette précision."
        is PlotOutsidePreview.Unavailable -> "Hachures indisponibles. Vérifiez le contour sur place."
        else -> "Calcul de la partie hors parcelle…"
    }, color = t.secondary, fontSize = 14.sp)
}

@Composable
private fun GridFooter(page: GridPage, origin: GridPage, form: CreatePlacetteFormState, exclude: Boolean?, t: GridTheme, a: GridActions) {
    val n = form.points.size
    val edges = form.edgeWarningCount
    var enabled = !form.isSaving
    val (label, click) = when (page) {
        GridPage.PLAN -> when {
            !form.gridPreviewReady -> {
                enabled = enabled && !form.isGenerating && form.canGenerate
                "Prévisualiser" to a.retry
            }
            form.requiresBoundaryReview -> (if (edges == 1) "Vérifier la bordure" else "Vérifier les $edges bordures") to { a.open(GridPage.BOUNDARY) }
            else -> {
                enabled = enabled && form.isValid
                "Vérifier le plan" to { a.open(GridPage.SUMMARY) }
            }
        }
        GridPage.MESH, GridPage.SHAPE -> {
            enabled = enabled && form.isValid
            (if (page == GridPage.MESH) "Appliquer · ${gridCount(n)}" else "Appliquer au plan") to a.apply
        }
        GridPage.BOUNDARY -> {
            val kept = if (exclude == true) n - edges else n
            enabled = enabled && exclude != null && kept > 0
            (if (exclude == null) "Valider le choix" else "Valider · ${gridCount(kept)}") to a.review
        }
        GridPage.SUMMARY -> {
            enabled = enabled && form.isValid && !form.requiresBoundaryReview
            "Créer ${gridCount(n)}" to a.save
        }
        GridPage.DETAIL -> when (origin) {
            GridPage.BOUNDARY -> "Retour aux bordures" to a.back
            GridPage.LIST -> "Retour à la liste" to a.back
            else -> "Retour à la carte" to a.back
        }
        else -> "Retour à la carte" to a.back
    }
    Button(onClick = click, enabled = enabled, shape = CircleShape,
        modifier = Modifier.fillMaxWidth().padding(top = 13.dp, bottom = 11.dp).heightIn(min = 52.dp),
        colors = ButtonDefaults.buttonColors(containerColor = t.action, contentColor = t.onAction,
            disabledContainerColor = t.border, disabledContentColor = t.secondary)) {
        Text(label, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        Spacer(Modifier.width(11.dp))
        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(20.dp))
    }
}
