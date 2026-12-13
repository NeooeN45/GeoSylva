package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.forestry.counter.domain.calculation.*
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Calculs en lecture seule. La fermeture du sélecteur ou un changement de relevé invalide le brouillon. */
@Composable
internal fun AdditionalCubageEntry(survey: CubageSurvey, sector: String, enabled: Boolean) {
    var open by remember(survey, enabled) { mutableStateOf(false) }
    TextButton(onClick = { open = true }, enabled = enabled, modifier = Modifier.testTag("extra_open")) {
        Icon(Icons.Default.Calculate, null, tint = cubageAccent())
        Spacer(Modifier.width(9.dp))
        Text("Autres méthodes", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
    if (!open || !enabled) return
    var method by remember { mutableStateOf<ExtraMethod?>(null) }
    var result by remember { mutableStateOf<CubageCheckResult.Total?>(null) }
    val back: () -> Unit = {
        when {
            result != null -> result = null
            method != null -> method = null
            else -> open = false
        }
    }
    val insets = WindowInsets.safeDrawing
    Dialog(onDismissRequest = back, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false
    )) {
        CubageWindow()
        Surface(Modifier.fillMaxSize(), color = cubagePaper, contentColor = MaterialTheme.colorScheme.onSurface) {
            Box(Modifier.fillMaxSize().padding(insets.union(WindowInsets.safeDrawing).asPaddingValues()),
                contentAlignment = Alignment.TopCenter) {
                val catalogScroll = rememberScrollState()
                val active = method
                Column(Modifier.widthIn(max = 610.dp).fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 5.dp).heightIn(min = 56.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = back, modifier = Modifier.testTag("extra_back")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour", tint = cubageAccent())
                        }
                        Text(if (result != null) "Résultat" else active?.title ?: "Autres méthodes",
                            Modifier.weight(1f).padding(horizontal = 6.dp).semantics { heading() },
                            fontSize = if (active == null) 22.sp else 20.sp,
                            fontWeight = FontWeight.SemiBold, lineHeight = 25.sp)
                    }
                    if (active == null) {
                        MethodCatalog(survey, catalogScroll) { method = it }
                    } else key(active, survey) {
                        var lot by remember { mutableStateOf(active.onSurvey) }
                        key(lot) {
                            MethodWorksheet(survey, sector, active, lot, result, { lot = !lot },
                                { if (method == active && open) result = it }, { result = null; method = null })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MethodCatalog(survey: CubageSurvey, scroll: ScrollState, select: (ExtraMethod) -> Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(start = 18.dp, end = 18.dp, bottom = 22.dp)) {
        CubageNote("Calculs complémentaires", "Ces résultats restent séparés de la vente, des PDF et des archives.")
        for (section in CubageSection.entries) {
            Text(section.title, Modifier.padding(top = 22.dp, bottom = 4.dp).semantics { heading() },
                fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = cubageAccent())
            for (method in ExtraMethod.entries.filter { it.section == section }) {
                val available = remember(survey, method) { method.onSurvey && survey.limitation(method) == null }
                Row(Modifier.fillMaxWidth().testTag("extra_method_${method.name}")
                    .clickable(role = Role.Button) { select(method) }.heightIn(min = 60.dp)
                    .padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(method.title, fontWeight = FontWeight.Medium, fontSize = 16.sp)
                        val mode = when {
                            available -> "Relevé ou saisie"
                            section == CubageSection.CHECKS -> "Extrait publié"
                            else -> "Saisie manuelle"
                        }
                        Text("$mode · ${method.quantity.unit}", style = MaterialTheme.typography.bodyMedium,
                            color = if (available) cubageAccent() else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = cubageAccent())
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .55f))
            }
        }
    }
}

@Composable
private fun CubageNote(title: String, text: String) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(cubageTint(CubageFamily.FEUILLUS))
        .padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, fontWeight = FontWeight.SemiBold, color = cubageAccent())
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun MeasureInput(method: ExtraMethod, field: CubageMeasure, value: String, enabled: Boolean,
    change: (String) -> Unit) {
    val options = remember(method, field) { method.options(field) }
    val tag = "extra_field_${field.name}"
    val focus = LocalFocusManager.current
    when {
        options.isEmpty() -> OutlinedTextField(value, change, Modifier.fillMaxWidth().testTag(tag),
            enabled = enabled, label = { Text(field.label) }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = if (field.text) KeyboardType.Text else KeyboardType.Decimal),
            shape = RoundedCornerShape(12.dp))
        options.size == 1 -> {
            val (key, title) = options.entries.single()
            CubageCheck("Je confirme · $title", tag, value == key, enabled) { change(if (it) key else "") }
        }
        else -> {
            var choosing by remember { mutableStateOf(false) }
            val group = if (field == CubageMeasure.N_CONIFER) CubageFamily.RESINEUX else CubageFamily.FEUILLUS
            Row(Modifier.fillMaxWidth().testTag(tag).clip(RoundedCornerShape(12.dp))
                .background(cubageTint(group)).clickable(enabled, role = Role.Button) {
                    focus.clearFocus()
                    choosing = true
                }.heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(field.label, style = MaterialTheme.typography.bodyMedium, color = cubageAccent(group))
                    Text(options[value] ?: "Choisir", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                }
                Icon(Icons.Default.ExpandMore, null, tint = cubageAccent(group))
            }
            if (choosing) AlertDialog(onDismissRequest = { choosing = false }, title = {
                Text(field.label, fontWeight = FontWeight.SemiBold, fontSize = 20.sp)
            }, text = {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                    options.forEach { (key, label) ->
                        Row(Modifier.fillMaxWidth().testTag("extra_option_$key").clickable(role = Role.Button) {
                            change(key)
                            choosing = false
                        }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(label, Modifier.weight(1f), fontSize = 16.sp)
                            if (key == value) Icon(Icons.Default.Check, null, tint = cubageAccent(group))
                        }
                    }
                }
            }, confirmButton = { TextButton(onClick = { choosing = false }) { Text("Annuler") } })
        }
    }
}

@Composable
private fun MethodWorksheet(
    survey: CubageSurvey, sector: String, method: ExtraMethod, lot: Boolean,
    result: CubageCheckResult.Total?, switch: () -> Unit,
    report: (CubageCheckResult.Total?) -> Unit, catalog: () -> Unit,
) {
    val context = if (lot) listOf(sector, stemCount(survey.stems.size)).filter { it.isNotBlank() }.joinToString(" · ")
        else "Saisie manuelle · hors relevé"
    val fields = remember { if (lot) survey.fields(method) else method.fields.toList() }
    val limit = remember { if (lot) survey.limitation(method) else null }
    var values by remember { mutableStateOf(emptyMap<CubageMeasure, String>()) }
    var confirmed by remember { mutableStateOf(false) }
    var heights by remember { mutableStateOf(emptySet<String>()) }
    var refusal by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    if (result != null) {
        WorksheetResult(result, context, values, fields, { report(null) }, catalog)
        return
    }
    Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(start = 18.dp, end = 18.dp, bottom = 22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (method.onSurvey) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer).padding(4.dp)) {
                listOf(true, false).forEach { group ->
                    val label = if (group) "Mon relevé" else "Saisie manuelle"
                    val tag = if (group) "extra_survey" else "extra_manual"
                    val modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag(tag)
                    if (lot == group) {
                        Button({}, modifier, shape = RoundedCornerShape(11.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = cubageAccent()),
                            contentPadding = PaddingValues(6.dp)) {
                            Text(label, color = if (cubageLight) androidx.compose.ui.graphics.Color.White
                                else MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.SemiBold)
                        }
                    } else TextButton(switch, modifier, enabled = !busy, contentPadding = PaddingValues(6.dp)) { Text(label) }
                }
            }
        }
        Text(context, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        CubageNote(method.quantity.title, method.guide)
        if (limit != null) {
            Text(limit, Modifier.testTag("extra_limit"), color = MaterialTheme.colorScheme.error)
            Text("Pour un autre cas, passez en saisie manuelle. Le calcul sera indépendant du relevé.")
        } else {
            fields.forEach { field ->
                key(field) {
                    MeasureInput(method, field, values[field].orEmpty(), !busy) {
                        refusal = null
                        // Ne jamais réinterpréter un diamètre comme un tour ou changer l'écorce après coup.
                        if (values[field] != it) {
                            if (field == CubageMeasure.SECTION || field == CubageMeasure.BARK) {
                                values = values - setOf(CubageMeasure.START, CubageMeasure.MID, CubageMeasure.END, CubageMeasure.D)
                            }
                            if (method == ExtraMethod.FORM && (field == CubageMeasure.BARK || field == CubageMeasure.CUT)) {
                                values = values - CubageMeasure.F
                            }
                        }
                        values = if (it.isEmpty()) values - field else values + (field to it)
                    }
                }
            }
            if (lot) CubageCheck("Je confirme les diamètres à 1,30 m.", "extra_confirmed", confirmed, !busy) {
                refusal = null
                confirmed = it
            }
            val individual = lot && method == ExtraMethod.DOUGLAS_HT
            if (individual) {
                HeightChecks(survey, heights, !busy) { id, checked ->
                    heights = if (checked) heights + id else heights - id
                    refusal = null
                }
            }
            val ready = !busy && (!lot || confirmed) && (!individual || heights.size == survey.stems.size)
            CubageButton(if (busy) "Calcul en cours…" else "Calculer", "extra_compute", ready, arrow = true) {
                if (!busy) {
                    busy = true
                    focus.clearFocus()
                    val inputs = values
                    val verified = heights
                    scope.launch {
                        val outcome = withContext(Dispatchers.Default) {
                            if (lot) survey.calculate(method, inputs, verified)
                            else AdditionalCubage.calculate(method, inputs)
                        }
                        busy = false
                        when (outcome) {
                            is CubageCheckResult.Total -> report(outcome)
                            is CubageCheckResult.Refusal -> refusal = outcome.reason
                        }
                    }
                }
            }
            refusal?.let {
                Text(it, Modifier.testTag("extra_refusal"), color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Medium)
                LaunchedEffect(it) { scroll.animateScrollTo(scroll.maxValue) }
            }
        }
        Text(method.source, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun HeightChecks(survey: CubageSurvey, heights: Set<String>, enabled: Boolean, change: (String, Boolean) -> Unit) {
    var page by remember { mutableIntStateOf(0) }
    val start = page * 10
    val end = minOf(start + 10, survey.stems.size)
    Text("Hauteurs totales vérifiées · ${heights.size} / ${survey.stems.size}", fontWeight = FontWeight.SemiBold)
    for (i in start until end) {
        val stem = survey.stems[i]
        val tree = stem.number?.let { "Tige n° $it" } ?: "Ligne ${i + 1}"
        val size = String.format(Locale.FRANCE, "Ø %.2f cm · %.2f m", stem.diameter, stem.height)
        CubageCheck("$tree · $size", "extra_height_$i", stem.id in heights, enabled) { change(stem.id, it) }
    }
    if (survey.stems.size > 10) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton({ page-- }, enabled = enabled && page > 0) { Text("Précédentes") }
        TextButton({ page++ }, enabled = enabled && end < survey.stems.size) { Text("Suivantes") }
    }
}

private fun figure(number: Double, unit: String): String {
    val format = when {
        number > 0 && number < .000001 -> "%.3e"
        number > 0 && number < .001 -> "%.6f"
        else -> "%.3f"
    }
    return String.format(Locale.FRANCE, format, number) + " " + unit
}

@Composable
private fun WorksheetResult(result: CubageCheckResult.Total, context: String, values: Map<CubageMeasure, String>,
    fields: List<CubageMeasure>, edit: () -> Unit, catalog: () -> Unit) {
    val method = result.method
    val unit = method.quantity.unit
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, bottom = 22.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)) {
        Text(method.title, fontWeight = FontWeight.SemiBold, fontSize = 19.sp)
        Text(context, style = MaterialTheme.typography.bodyMedium)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(cubageTint(CubageFamily.FEUILLUS)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(method.quantity.title, style = MaterialTheme.typography.bodyMedium)
            Text(figure(result.volume, unit), Modifier.testTag("extra_value"),
                fontWeight = FontWeight.Bold, fontSize = 27.sp, lineHeight = 32.sp, color = cubageAccent())
            result.details.forEach { Text(it, color = cubageAccent(), style = MaterialTheme.typography.bodyMedium) }
        }
        for (row in result.breakdown) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(row.species, fontWeight = FontWeight.SemiBold)
                    Text(stemCount(row.count), style = MaterialTheme.typography.bodyMedium)
                }
                Text(figure(row.volume, unit), color = cubageAccent(row.family), fontWeight = FontWeight.SemiBold)
            }
        }
        if (result.breakdown.isNotEmpty()) HorizontalDivider()
        if (result.breakdown.isEmpty() || method != ExtraMethod.ALGAN) {
            fields.forEach { field ->
                val key = values.getValue(field)
                val display = method.options(field)[key] ?: if (field.text) key.trim() else key.replace('.', ',')
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(field.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(display, Modifier.weight(1f, fill = false), fontWeight = FontWeight.Medium,
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Text(method.source, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Calcul complémentaire · hors vente, PDF et archives.", style = MaterialTheme.typography.bodyMedium)
        CubageButton("Modifier les paramètres", "extra_edit", true, arrow = true, onClick = edit)
        TextButton(catalog, modifier = Modifier.fillMaxWidth().testTag("extra_catalog")) { Text("Autres méthodes") }
    }
}
