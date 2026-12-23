package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.R
import com.forestry.counter.domain.calculation.*
import com.quintessences.geosylva.cartography.ui.dialog.GeoContextDialog
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogConfirmButton
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val round = RoundedCornerShape(13.dp)

@Composable
private fun VolumeHeader(total: CubageCheckResult.Total) {
    val light = cubageLight
    val accent = cubageAccent()
    val bg = if (light) Color(0xFFE7F5E9) else MaterialTheme.colorScheme.surfaceContainerHigh
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(bg)) {
        if (light) {
            Image(painterResource(R.drawable.diagnostics_foret_perigord), null,
                Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
                0f to bg, .55f to bg, .75f to bg.copy(alpha = .80f), 1f to bg.copy(alpha = .08f))))
        }
        Column(Modifier.fillMaxWidth(.82f).padding(horizontal = 16.dp, vertical = 13.dp)) {
            Text(total.method.title, fontWeight = FontWeight.Medium)
            Text(figure(total.volume, "m³"), Modifier.testTag("extra_value"), fontWeight = FontWeight.Bold,
                color = accent, fontSize = 30.sp, lineHeight = 38.sp)
            Text(if (total.method == ExtraMethod.ALGAN) "Houppier compris" else total.method.quantity.title,
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SurveyTable(retained: CubageCheckResult.Total, trial: CubageCheckResult.Total?, compare: Boolean) {
    val accent = cubageAccent()
    val line = MaterialTheme.colorScheme.outlineVariant
    val tint = if (cubageLight) Color(0xFFE6F5E4) else MaterialTheme.colorScheme.surfaceContainerHighest
    val labels = if (cubageLight) Color(0xFFEFF3F1) else MaterialTheme.colorScheme.surfaceContainerHigh
    val alternative = trial?.breakdown?.associateBy { it.speciesCode }
    fun number(value: Double?) = value?.let { figure(it, "m³").removeSuffix(" m³") } ?: "—"
    val names = retained.breakdown.groupingBy { it.species }.eachCount()
    BoxWithConstraints(Modifier.fillMaxWidth().clip(round).border(1.dp, line, round)) {
        val small = maxWidth < 326.dp || LocalDensity.current.fontScale > 1.18f ||
            number(maxOf(retained.volume, trial?.volume ?: 0.0)).length > 8
        val first = if (compare) .50f else .68f
        val value = if (compare) .25f else .32f
        Column {
            if (!small) Row(Modifier.fillMaxWidth().background(labels).padding(vertical = 11.dp)) {
                Text("Essence", Modifier.weight(first).padding(start = 12.dp), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text("Retenu", Modifier.weight(value), textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                if (compare) Text("Essai", Modifier.weight(value), textAlign = TextAlign.Center,
                    fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            }
            for (row in retained.breakdown) {
                HorizontalDivider(color = line)
                val code = row.speciesCode
                val other = alternative?.get(code)
                Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(first).padding(start = 9.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!small) {
                            Box(Modifier.size(42.dp).clip(RoundedCornerShape(9.dp)).background(cubageTint(row.family)),
                                contentAlignment = Alignment.Center) {
                                ForestIllustration(code, Modifier.fillMaxSize()) { Icon(Icons.Default.Park, null, tint = accent) }
                            }
                            Spacer(Modifier.width(8.dp))
                        }
                        Column {
                            Text(row.species, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 18.sp)
                            if (names[row.species] != 1) Text(code, style = MaterialTheme.typography.bodySmall)
                            Text(stemCount(row.count), style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (small) Column(Modifier.weight(1f - first).padding(end = 9.dp), horizontalAlignment = Alignment.End) {
                        Text("Retenu · " + number(row.volume))
                        if (compare) Text("Essai · " + number(other?.volume), Modifier.testTag("extra_trial_$code"))
                    } else {
                        Text(number(row.volume), Modifier.weight(value), textAlign = TextAlign.Center)
                        if (compare) Text(number(other?.volume), Modifier.weight(value).testTag("extra_trial_$code"),
                            textAlign = TextAlign.Center)
                    }
                }
            }
            HorizontalDivider(color = line)
            Row(Modifier.fillMaxWidth().background(tint).padding(vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("Total (m³)", Modifier.weight(first).padding(start = 12.dp), fontWeight = FontWeight.Bold, color = accent)
                if (small) Column(Modifier.weight(1f - first).padding(end = 9.dp), horizontalAlignment = Alignment.End) {
                    Text("Retenu · " + number(retained.volume), color = accent, fontWeight = FontWeight.Bold)
                    if (compare) Text("Essai · " + number(trial?.volume), Modifier.testTag("extra_trial_total"),
                        color = accent, fontWeight = FontWeight.Bold)
                } else {
                    Text(number(retained.volume), Modifier.weight(value), textAlign = TextAlign.Center, color = accent,
                        fontWeight = FontWeight.Bold)
                    if (compare) Text(number(trial?.volume), Modifier.weight(value).testTag("extra_trial_total"),
                        textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, color = accent)
                }
            }
        }
    }
}

@Composable
private fun NumberPicker(family: CubageFamily, field: CubageMeasure, test: Boolean, number: String,
    enabled: Boolean, modifier: Modifier, select: (String) -> Unit) {
    val label = familyTitle(family) + if (test) " · essai" else " · retenu"
    val tint = when {
        !cubageLight -> cubageTint(family)
        family == CubageFamily.FEUILLUS -> Color(0xFFDEF3DF)
        else -> Color(0xFFDCEFF9)
    }
    var open by remember { mutableStateOf(false) }
    val tag = if (test) "extra_trial_" else "extra_retained_"
    Box(modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).testTag(tag + field.name)
        .clickable(enabled, role = Role.Button) { open = true }.semantics { contentDescription = label },
        contentAlignment = Alignment.Center) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).background(tint).padding(7.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Text("N° $number", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = cubageAccent(family))
            Icon(Icons.Default.ExpandMore, null, Modifier.size(19.dp), tint = cubageAccent(family))
        }
    }
    if (open) GeoContextDialog(
        kind = GeoDialogKind.EDIT,
        bodyOwnsScroll = true,
        onDismissRequest = { open = false }, title = {
        Text(label, fontWeight = FontWeight.SemiBold, fontSize = 19.sp)
    }, text = {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            ExtraMethod.ALGAN.options(field).keys.chunked(4).forEach { group ->
                Row(Modifier.fillMaxWidth()) {
                    for (n in group) Box(Modifier.weight(1f).heightIn(min = 54.dp).padding(3.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (n == number) tint else MaterialTheme.colorScheme.surface)
                        .clickable(role = Role.Button) { open = false; select(n) }
                        .testTag("extra_option_$n"), contentAlignment = Alignment.Center) {
                        Text(n, fontWeight = if (n == number) FontWeight.Bold else FontWeight.Medium)
                    }
                }
            }
        }
    }, confirmButton = { GeoDialogConfirmButton({ open = false }) { Text("Annuler") } })
}

@Composable
private fun calculateColumn(
    survey: CubageSurvey, fields: Map<CubageMeasure, String>, initial: CubageCheckResult.Total?,
): CubageCheckResult? = key(survey, fields) {
    produceState<CubageCheckResult?>(initial) {
        if (initial == null) value = withContext(Dispatchers.Default) { survey.calculate(ExtraMethod.ALGAN, fields) }
    }.value
}

@Composable
internal fun SurveyWorksheet(
    actions: SurveyActions,
    survey: CubageSurvey,
    result: CubageCheckResult.Total,
    choice: SurveyChoice,
    adopt: (Map<CubageMeasure, String>, CubageCheckResult.Total) -> Unit,
    edit: () -> Unit,
    catalog: () -> Unit,
    saved: (SurveyReport) -> Unit,
) {
    val compare = choice.method == ExtraMethod.ALGAN
    var selected by remember { mutableStateOf(choice.values) }
    var other by remember { mutableStateOf(choice.values) }
    var keep by remember { mutableStateOf(actions.defaults.isNotEmpty()) }
    val retained = calculateColumn(survey, selected, result.takeIf { selected == choice.values })
    val trial = if (compare && selected != other) calculateColumn(survey, other, null) else null
    val current = retained as? CubageCheckResult.Total
    val test = trial as? CubageCheckResult.Total
    val limit = survey.confirmationLimit(choice.method)
    val ready = current != null && (other == selected || test != null) && limit == null && !actions.busy
    LaunchedEffect(current, selected) { if (current != null && selected != choice.values) adopt(selected, current) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp,
        top = 7.dp, bottom = 22.dp)) {
        when (retained) {
            is CubageCheckResult.Total -> {
                VolumeHeader(retained)
                SurveyHeading("Par essence")
                SurveyTable(retained, test, compare)
            }
            is CubageCheckResult.Refusal -> Text(retained.reason, color = MaterialTheme.colorScheme.error)
            null -> LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        if (compare) {
            SurveyHeading("Tarifs à comparer")
            Column(Modifier.fillMaxWidth().clip(round).border(1.dp, MaterialTheme.colorScheme.outlineVariant, round)) {
                survey.families.forEachIndexed { index, family ->
                    if (index > 0) HorizontalDivider()
                    val field = survey.numberField(family)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        Text(familyTitle(family), Modifier.weight(1.48f), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        NumberPicker(family, field, false, selected.getValue(field), !actions.busy, Modifier.weight(1f)) {
                            selected = selected + (field to it)
                        }
                        NumberPicker(family, field, true, other.getValue(field), !actions.busy, Modifier.weight(1f)) {
                            other = other + (field to it)
                        }
                    }
                }
            }
            if (trial is CubageCheckResult.Refusal) Text(trial.reason, color = MaterialTheme.colorScheme.error)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (other != selected) {
                    TextButton({ other = selected }, enabled = !actions.busy, modifier = Modifier.testTag("extra_cancel_trial")) {
                        Text("Écarter l’essai")
                    }
                    Spacer(Modifier.weight(1f))
                    if (test != null) TextButton({
                        val previous = selected
                        selected = other
                        other = previous
                        adopt(selected, test)
                    }, enabled = !actions.busy, modifier = Modifier.testTag("extra_adopt")) {
                        Text("Retenir l’essai", textDecoration = TextDecoration.Underline, fontWeight = FontWeight.SemiBold)
                    }
                } else Text("Modifiez un numéro pour comparer.", Modifier.padding(vertical = 12.dp),
                    style = MaterialTheme.typography.bodyMedium)
            }
            CubageCheck("Mémoriser mes tarifs", "extra_remember", keep, !actions.busy) { keep = it }
        } else {
            SurveyHeading("Paramètres")
            Parameters(choice.method, choice.values, result)
        }
        limit?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (actions.saved != null) Text("Cette confirmation remplacera la synthèse de cubage du relevé.",
            style = MaterialTheme.typography.bodySmall)
        actions.message?.takeUnless { it == "PDF enregistré." }?.let { Text(it, Modifier.testTag("extra_notice")) }
        Spacer(Modifier.height(9.dp))
        CubageButton("Confirmer la synthèse", "extra_save", ready) {
            actions.save(choice.copy(values = selected, trial = other.takeIf { it != selected }), keep, saved)
        }
        TextButton(edit, enabled = !actions.busy, modifier = Modifier.fillMaxWidth().testTag("extra_edit")) {
            Text("Modifier les paramètres")
        }
        Text(choice.method.source + " · Hors vente et clôture.", style = MaterialTheme.typography.bodySmall)
        TextButton(catalog, modifier = Modifier.fillMaxWidth().testTag("extra_catalog")) { Text("Autres méthodes") }
    }
}

@Composable
private fun Parameters(method: ExtraMethod, fields: Map<CubageMeasure, String>, total: CubageCheckResult.Total) {
    total.details.forEach { Text(it) }
    if (method != ExtraMethod.ALGAN) fields.forEach { (field, raw) ->
        Text(method.options(field)[raw] ?: "${field.label} · ${raw.replace('.', ',')}")
    }
}

@Composable
internal fun SavedSurveyResult(report: SurveyReport, sector: String, catalog: () -> Unit) {
    val actions = LocalSurveyActions.current ?: return
    val d = report.decision
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        VolumeHeader(report.retained)
        SurveyHeading("Par essence")
        SurveyTable(report.retained, report.trial, report.trial != null)
        SurveyHeading("Synthèse confirmée · révision ${report.revision}")
        Parameters(d.method, d.values, report.retained)
        report.trial?.let {
            Text("Essai · " + it.details.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
        }
        Text(d.method.source + " · Hors vente et clôture.", Modifier.padding(vertical = 12.dp),
            style = MaterialTheme.typography.bodySmall)
        actions.message?.let { Text(it, Modifier.testTag("extra_notice")) }
        CubageButton("Enregistrer le PDF", "extra_pdf", !actions.busy && actions.saved?.decision == d, arrow = true) {
            actions.print(report, sector)
        }
        TextButton(catalog, modifier = Modifier.fillMaxWidth().testTag("extra_catalog")) { Text("Autres méthodes") }
    }
}
