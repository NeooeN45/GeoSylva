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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import java.math.BigDecimal

internal fun areaLabel(area: Double) = gridNumber(area, if (area % 1.0 == 0.0) 0 else 2) + " m²"

internal fun sizeLabel(form: CreatePlacetteFormState): String? = form.footprintAreaM2?.let {
    if (form.footprintShape == SampleFootprintShape.CIRCLE) "Rayon ${gridNumber(sqrt(it / PI))} m"
    else "Côté ${gridNumber(sqrt(2 * it / (3 * sqrt(3.0))))} m"
}

internal fun gridSizeLabel(form: CreatePlacetteFormState) = listOfNotNull(
    if (form.footprintShape == SampleFootprintShape.CIRCLE) "Cercle" else "Hexagone",
    form.footprintAreaM2?.let(::areaLabel), sizeLabel(form),
).joinToString(" · ")

@Composable
internal fun GridNotice(text: String, t: GridTheme, warn: Boolean = false) {
    val ink = if (warn) t.ochre else t.green
    Row(Modifier.fillMaxWidth().background(if (warn) t.honey else t.pale, RoundedCornerShape(15.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Icon(if (warn) Icons.Default.WarningAmber else Icons.Default.Info, null, tint = ink, modifier = Modifier.size(19.dp))
        Text(text, color = ink, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 19.sp)
    }
}

@Composable
internal fun GridMetric(label: String, value: String, t: GridTheme) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = t.secondary, fontSize = 14.sp, modifier = Modifier.weight(1f).padding(end = 4.dp))
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
    HorizontalDivider(color = t.border)
}

@Composable
private fun Stepper(label: String, input: String, unit: String, increment: Double, range: ClosedFloatingPointRange<Double>,
    t: GridTheme, error: String?, change: (String) -> Unit) {
    val value = input.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
    fun step(sign: Int) {
        val n = (value ?: 0.0) + sign * increment
        val corrected = if (unit == "°") (n % 360 + 360) % 360 else n.coerceIn(range)
        change(BigDecimal.valueOf(corrected).setScale(6, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString().replace('.', ','))
    }
    Text(label, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    Row(Modifier.fillMaxWidth().border(1.dp, if (error == null) t.border else MaterialTheme.colorScheme.error,
        RoundedCornerShape(16.dp)).padding(2.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton({ step(-1) }, Modifier.background(t.soft, RoundedCornerShape(14.dp))) {
            Icon(Icons.Default.Remove, "Diminuer · $label", tint = t.green)
        }
        // La mesure dérivée reste en pleine précision dans le brouillon.
        val display = if (value != null && input.substringAfter('.', "").length > 6) gridNumber(value)
            else input.replace('.', ',')
        BasicTextField(display, onValueChange = { next ->
            if (next.length <= 24 && next.matches(Regex("[0-9]*([,.][0-9]*)?"))) change(next)
        }, singleLine = true, cursorBrush = SolidColor(t.green),
            modifier = Modifier.weight(1f).semantics { contentDescription = label }.padding(vertical = 11.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            textStyle = MaterialTheme.typography.titleMedium.copy(color = t.ink, fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.End, fontSize = 17.sp))
        Text(unit, Modifier.weight(.80f).padding(start = 7.dp), color = t.secondary, fontSize = 14.sp)
        IconButton({ step(1) }, Modifier.background(t.soft, RoundedCornerShape(14.dp))) {
            Icon(Icons.Default.Add, "Augmenter · $label", tint = t.green)
        }
    }
    if (error != null) Text(error, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
}

@Composable
private fun RowScope.Choice(text: String, on: Boolean, t: GridTheme, choose: () -> Unit) {
    Surface(selected = on, onClick = choose, modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        shape = RoundedCornerShape(15.dp), border = BorderStroke(1.dp, if (on) t.green else t.border),
        color = if (on) t.pale else t.soft, contentColor = if (on) t.green else t.ink) {
        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            if (on) Icon(Icons.Default.Check, null, Modifier.size(16.dp))
            Text(text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 3.dp))
        }
    }
}

@Composable
internal fun GridMeshEditor(form: CreatePlacetteFormState, mesh: String, draft: PlotParameterDraft,
    a: GridActions, t: GridTheme) {
    val cell = form.cellAreaHa
    Stepper("Surface par centre", mesh, "ha", .25, .01..10000.0, t,
        if (cell == null) "De 0,01 à 10 000 ha par centre." else null, a.mesh)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(.5, 1.0, 1.5, 2.0).forEach { size ->
            val text = gridNumber(size, if (size % 1.0 == 0.0) 0 else 1)
            Choice("$text ha", cell == size, t) { a.mesh(text) }
        }
    }
    if (cell != null) {
        Row(Modifier.fillMaxWidth().background(t.pale, RoundedCornerShape(15.dp)).padding(11.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Icon(Icons.Default.Straighten, null, tint = t.green, modifier = Modifier.size(19.dp))
            Text("Entre deux centres", color = t.green, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text("≈ ${gridNumber(PlotSamplingGeometry.neighborDistanceM(cell), 1)} m",
                color = t.green, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
    }
    Stepper("Orientation de la grille", draft.rotationInput, "°", 5.0, 0.0..359.999999, t,
        if (form.rotationDeg == null) "Entre 0° inclus et 360° exclus." else null) { a.edit(draft.copy(rotationInput = it)) }
    form.footprintAreaM2?.let { Text("Chaque placette garde sa surface de ${areaLabel(it)}.", color = t.secondary, fontSize = 14.sp) }
}

@Composable
internal fun GridShapeEditor(form: CreatePlacetteFormState, draft: PlotParameterDraft, edit: (PlotParameterDraft) -> Unit, t: GridTheme) {
    val circle = draft.shape == SampleFootprintShape.CIRCLE
    val radius = circle && draft.measure == FootprintSizeMeasure.RADIUS
    val area = form.footprintAreaM2
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Choice("Cercle", circle, t) { edit(draft.copy(shape = SampleFootprintShape.CIRCLE)) }
        Choice("Hexagone", !circle, t) {
            if (circle) edit(draft.withMeasure(FootprintSizeMeasure.AREA).copy(shape = SampleFootprintShape.HEXAGON))
        }
    }
    if (circle) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(if (radius) "Saisie par rayon" else "Saisie par surface", Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        TextButton(onClick = {
            edit(draft.withMeasure(if (radius) FootprintSizeMeasure.AREA else FootprintSizeMeasure.RADIUS))
        }) { Text(if (radius) "Utiliser la surface" else "Utiliser le rayon", color = t.green) }
    }
    val error = if (area == null) "La surface doit être comprise entre 1 et 1 000 000 m²." else null
    if (radius) Stepper("Rayon de la placette", draft.radiusInput, "m", .5, .56419..564.189583, t, error) {
        edit(draft.copy(radiusInput = it))
    } else Stepper("Surface cible", draft.areaInput, "m²", 50.0, 1.0..1000000.0, t, error) {
        edit(draft.copy(areaInput = it))
    }
    if (area != null) GridNotice(if (radius) "Surface cible de ${areaLabel(area)}" else sizeLabel(form).orEmpty(), t)
    if (form.gridPreviewReady) Text("Les centres restent en place. ${form.edgeWarningCount} en bordure.", color = t.secondary, fontSize = 14.sp)
}

@Composable
internal fun GridSummary(form: CreatePlacetteFormState, prefix: String, update: (String) -> Unit, t: GridTheme) {
    OutlinedTextField(prefix, { update(it) }, label = { Text("Nom des relevés") }, singleLine = true,
        placeholder = { Text("Placette") }, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth())
    GridMetric("Placettes prévues", form.points.size.toString(), t)
    form.cellAreaHa?.let { GridMetric("Maille", gridNumber(it) + " ha / centre", t) }
    form.rotationDeg?.let { GridMetric("Orientation", gridNumber(it, if (it % 1.0 == 0.0) 0 else 2) + "°", t) }
    form.footprintAreaM2?.let { GridMetric("Surface cible par placette", areaLabel(it), t) }
    GridMetric("Bordures", if (form.excludeBoundary) "${form.excludedBoundaryCount} exclues" else "${form.edgeWarningCount} conservées", t)
    GridNotice("Les centres sont planifiés sur la carte. Les positions GPS restent à relever sur place.", t)
}
