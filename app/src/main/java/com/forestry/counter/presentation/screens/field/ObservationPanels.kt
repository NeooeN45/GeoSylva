package com.forestry.counter.presentation.screens.field

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.domain.field.*
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextAlign
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable internal fun ObservationModels(
    c: JournalColors, form: FieldEntryForm, place: String, vm: FieldJournalViewModel,
    free: Boolean, toggle: () -> Unit, close: () -> Unit,
) {
    val allowed = JournalPreset.entries.filter { form.withoutSuggestedActivity().allowsPreset(it) }
    val restricted = allowed.size < JournalPreset.entries.size
    JournalSheet(c, if (free) "Saisir sans modèle" else "Modèles de terrain",
        if (restricted) "Videz les champs propres au type actuel pour le changer." else "Le titre et l’heure restent modifiables.",
        close, back = if (free) toggle else null,
        footer = {
            ObservationAction(c, if (free) "Modèles de terrain" else "Saisir sans modèle",
                "observation_toggle", Icons.Outlined.Description, primary = false, action = toggle)
        }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 5.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (free) {
                FieldEntryKind.entries.filter { it !in FieldEntryForm.quantityKinds && it != FieldEntryKind.QUALITY &&
                    form.canSwitchObservation(it) }.forEach { kind ->
                    ChoiceRow(c, kindLabel(kind), kind.journalIcon(), form.kind == kind && form.preset() == null,
                        "free_" + kind.name, "") { vm.change { freeObservation(kind) }; close() }
                }
            } else allowed.forEach { model ->
                val selected = form.preset() == model
                val tone = c.tone(model)
                Surface(onClick = { vm.change { choosePreset(model, place, Instant.now()) }; close() },
                    shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth().testTag("preset_" + model.name),
                    color = if (selected) c.mint else c.ground, contentColor = c.ink,
                    border = BorderStroke(1.dp, if (selected) c.green else c.line)) {
                    Row(Modifier.heightIn(min = 55.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(38.dp).background(tone.first, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                            Icon(model.journalIcon(), null, Modifier.size(21.dp), tint = tone.second)
                        }
                        Text(model.title, Modifier.weight(1f).padding(horizontal = 12.dp), fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        Icon(if (selected) Icons.Outlined.CheckCircleOutline else Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            if (selected) "Modèle choisi" else null, Modifier.size(19.dp), tint = c.sub)
                    }
                }
            }
        }
    }
}

@Composable internal fun ObservationGuideSheet(
    c: JournalColors, vm: FieldJournalViewModel, form: FieldEntryForm, model: JournalPreset, close: () -> Unit,
) {
    val saver = remember(model) {
        androidx.compose.runtime.saveable.listSaver<ObservationGuide, Any>(
            save = { listOf(it.count, it.value, it.answer ?: -1, it.detail) },
            restore = { ObservationGuide(model, it[0] as String, it[1] as String, (it[2] as Int).takeIf { k -> k in 0..2 }, it[3] as String) })
    }
    var guide by androidx.compose.runtime.saveable.rememberSaveable(model, stateSaver = saver) {
        mutableStateOf(ObservationGuide(model))
    }
    val plan = guide.plan
    val text = guide.text
    val tooLong = text.isNotEmpty() && form.addObservationGuide(text) == form
    val focus = LocalFocusManager.current
    JournalSheet(c, "Saisie guidée", model.title + " · Champs facultatifs", close,
        footer = {
            ObservationAction(c, "Ajouter au constat", "observation_append", enabled = guide.valid && text.isNotBlank() && !tooLong) {
                vm.change { addObservationGuide(text) }
                close()
            }
        }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (model == JournalPreset.WINDFALL) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ObservationLabel(c, "Nombre de tiges")
                val n = guide.count.toIntOrNull() ?: 0
                Box(contentAlignment = Alignment.Center) {
                    ObservationInput(c, "Nombre de tiges", guide.count, "guide_count", hint = "—", limit = 5, centered = true,
                        keyboard = KeyboardType.Number, invalid = !guide.valid) { guide = guide.copy(count = it) }
                    IconButton({ guide = guide.copy(count = if (n <= 1) "" else (n - 1).toString()) },
                        Modifier.align(Alignment.CenterStart).padding(start = 2.dp).background(c.ground, CircleShape), enabled = n > 0) {
                        Icon(Icons.Outlined.Remove, "Retirer une tige", tint = c.green)
                    }
                    IconButton({ guide = guide.copy(count = (n.coerceAtLeast(0) + 1).toString()) },
                        Modifier.align(Alignment.CenterEnd).padding(end = 2.dp).background(c.ground, CircleShape).testTag("guide_plus"),
                        enabled = n < 99999) { Icon(Icons.Outlined.Add, "Ajouter une tige", tint = c.green) }
                }
                if (!guide.valid) Text("Indiquez un nombre entier positif.", color = MaterialTheme.colorScheme.error)
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ObservationLabel(c, plan.field)
                ObservationInput(c, plan.field, guide.value, "guide_value", limit = 125,
                    hint = if (plan.field.startsWith("Essence")) "Ex. Chêne pédonculé" else "À préciser") {
                    guide = guide.copy(value = it)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ObservationLabel(c, plan.question)
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    plan.choices.forEachIndexed { index, choice ->
                        val active = guide.answer == index
                        Surface(onClick = { focus.clearFocus(); guide = guide.copy(answer = if (active) null else index) },
                            modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp)
                                .testTag("guide_option_$index").semantics { selected = active },
                            shape = RoundedCornerShape(14.dp), color = if (active) c.mint else c.card,
                            border = BorderStroke(1.dp, if (active) c.green else c.edge)) {
                            Box(Modifier.padding(4.dp), contentAlignment = Alignment.Center) {
                                Text(choice, color = c.ink, fontSize = 14.sp, lineHeight = 17.sp, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ObservationLabel(c, plan.detail)
                ObservationInput(c, plan.detail, guide.detail, "guide_detail", hint = "À préciser", limit = 300) {
                    guide = guide.copy(detail = it)
                }
            }
            if (model == JournalPreset.DECLINE) Text("Le relevé DEPERIS reste indépendant du carnet.", color = c.sub)
            Column(Modifier.fillMaxWidth().background(c.mint, RoundedCornerShape(15.dp)).padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Description, null, Modifier.size(18.dp), tint = c.green)
                    Text("Texte proposé", Modifier.padding(start = 8.dp), color = c.ink, fontWeight = FontWeight.Bold)
                }
                Text(if (tooLong) "Le constat dépasserait 5 000 caractères. Raccourcissez la proposition."
                    else text.ifEmpty { "Renseignez uniquement ce que vous avez constaté." },
                    Modifier.padding(top = 7.dp).testTag("guide_preview").semantics { liveRegion = LiveRegionMode.Polite },
                    color = if (tooLong) MaterialTheme.colorScheme.error else c.ink, fontSize = 15.sp, lineHeight = 21.sp)
            }
            Text("Le texte sera ajouté à la suite de vos notes. Vous pourrez le modifier.", color = c.sub, fontSize = 14.sp, lineHeight = 19.sp)
        }
    }
}

@Composable internal fun ObservationDateSheet(
    c: JournalColors, vm: FieldJournalViewModel, form: FieldEntryForm, close: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalView.current.context
    var zone by remember { mutableStateOf(form.zone) }
    val id = runCatching { ZoneId.of(zone) }.getOrNull()
    val now = LocalDateTime.now(id ?: ZoneId.systemDefault())
    var date by remember { mutableStateOf(runCatching { LocalDateTime.parse(form.observed, FieldEntryForm.dateFormat) }.getOrNull() ?: now) }
    var empty by remember { mutableStateOf(form.observed.isBlank()) }
    val value = if (empty) "" else date.format(FieldEntryForm.dateFormat)
    val valid = id != null && form.copy(zone = zone, observed = value).validObservationDate()
    val zones = remember { (listOf(form.zone, ZoneId.systemDefault().id, "Europe/Paris", "GMT", "America/Cayenne",
        "America/Martinique", "Indian/Reunion") + ZoneId.getAvailableZoneIds().sorted()).distinct() }
    var picker by remember { mutableStateOf<android.app.AlertDialog?>(null) }
    DisposableEffect(Unit) { onDispose { picker?.dismiss() } }
    JournalSheet(c, "Date et heure", "Moment du constat", close, footer = {
        ObservationAction(c, "Appliquer", "date_apply", enabled = valid) {
            id?.let { selected -> vm.change { copy(observed = value, zone = selected.id) }; close() }
        }
    }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (day in listOf(true, false)) Column(Modifier.weight(if (day) 1.15f else 1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    val label = if (day) "Date" else "Heure"
                    ObservationLabel(c, label)
                    Surface(onClick = {
                        picker = if (day) DatePickerDialog(context, { _, y, m, d ->
                            date = LocalDateTime.of(LocalDate.of(y,m + 1,d), date.toLocalTime())
                            empty = false
                        },date.year,date.monthValue - 1,date.dayOfMonth)
                        else TimePickerDialog(context, { _, h, m -> date = date.withHour(h).withMinute(m); empty = false },
                            date.hour,date.minute,true)
                        picker?.show()
                    }, shape = RoundedCornerShape(15.dp), color = c.card, contentColor = c.ink,
                        border = BorderStroke(1.dp,c.edge), modifier = Modifier.testTag(if (day) "date_day" else "date_hour")) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(horizontal = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (empty) "Choisir" else date.format(DateTimeFormatter.ofPattern(if (day) "dd/MM/uuuu" else "HH:mm")),
                                Modifier.weight(1f), fontSize = 15.sp)
                            Icon(if (day) Icons.Outlined.CalendarToday else Icons.Outlined.Schedule, label, Modifier.size(18.dp))
                        }
                    }
                }
            }
            ObservationAction(c, "Maintenant", "date_now", Icons.Outlined.Schedule, primary = false) {
                date = LocalDateTime.now(id ?: ZoneId.systemDefault()); empty = false
            }
            ObservationLabel(c, "Fuseau horaire")
            ObservationSelect(c, "Fuseau horaire", zone, zones, "date_zone") { zone = it }
            if (!valid) Text("Date invalide ou heure ambiguë. Vérifiez le fuseau et l’heure.", color = MaterialTheme.colorScheme.error)
            Text("Sans date de constat, le carnet indique uniquement la date d’enregistrement.", color = c.sub, fontSize = 14.sp)
            TextButton({ empty = true }, Modifier.testTag("date_empty")) { Text("Laisser la date inconnue", color = c.green) }
        }
    }
}
