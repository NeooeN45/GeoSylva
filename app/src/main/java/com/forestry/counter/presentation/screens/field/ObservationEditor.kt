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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.domain.field.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.forestry.counter.R
import com.forestry.counter.domain.repository.FieldError
import com.forestry.counter.presentation.utils.NumberFormatter
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class ObservationPanel { MODELS, FREE, DATE, GUIDE, PHOTO, MAP, PRIVATE }

@Composable internal fun ObservationEditor(
    vm: FieldJournalViewModel, state: FieldJournalState, form: FieldEntryForm, back: () -> Unit, discard: () -> Unit,
) {
    val c = journalColors()
    JournalSystemBars(darkIcons = false)
    val place = vm.target.caption(state.title)
    val model = form.preset()
    val editable = !state.busy && !state.retry && state.writable
    val correction = form.correctionOf != null
    val focus = LocalFocusManager.current
    val list = rememberLazyListState()
    var panel by remember { mutableStateOf<ObservationPanel?>(null) }
    // La galerie peut recréer l'activité. La carte et le GPS ne se rouvrent jamais seuls.
    val draftId = vm.currentPhotoDraftId()
    var photos by rememberSaveable(draftId) { mutableStateOf(false) }
    var guidedDraft by rememberSaveable { mutableStateOf<String?>(null) }
    fun open(value: ObservationPanel?) {
        focus.clearFocus()
        photos = value == ObservationPanel.PHOTO
        guidedDraft = draftId.takeIf { value == ObservationPanel.GUIDE }
        panel = value
    }
    val close = { open(null) }
    if (panel == ObservationPanel.MAP && draftId != null) {
        BackHandler(onBack = close)
        key(draftId) { ObservationMap(vm, draftId, form, place, c, close) }
        return
    }
    LaunchedEffect(state.error) { if (state.error != null) list.scrollToItem(0) }
    val specific = form.kind == FieldEntryKind.ACCESS || form.kind == FieldEntryKind.ACTIVITY
    val quick = model == null && !correction && form.kind == FieldEntryKind.NOTE
    val gap = if (specific) 11.dp else if (quick) 15.dp else 21.dp
    Column(Modifier.fillMaxSize().background(c.ground).imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        LazyColumn(Modifier.widthIn(max = 760.dp).weight(1f).fillMaxWidth().testTag("field_content"),
            state = list, contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
            item("hero") {
                ObservationHero(c, form, place, back, discard, enabled = !state.busy, editable, { open(ObservationPanel.PRIVATE) }) {
                    open(ObservationPanel.MODELS)
                }
            }
            if (state.error != null) item("error") { Box(Modifier.padding(horizontal = 16.dp)) { FieldErrorCard(state.error) } }
            if (quick) item("quick") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(JournalPreset.WINDFALL to "Chablis", JournalPreset.ACCESS to "Accès", JournalPreset.SURVEY to "Visite").forEach { (p, label) ->
                        val tone = c.tone(p)
                        Surface(onClick = { focus.clearFocus(); vm.change { choosePreset(p, place, Instant.now()) } },
                            modifier = Modifier.weight(if (p == JournalPreset.WINDFALL) 1.1f else 1f).testTag("quick_" + p.name),
                            color = tone.first, contentColor = tone.second, shape = RoundedCornerShape(16.dp), enabled = editable) {
                            Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                Icon(p.journalIcon(), null, Modifier.size(19.dp))
                                Text(label, Modifier.padding(start = 6.dp), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
            item("title") {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ObservationLabel(c, "Titre", Modifier.weight(1f))
                        Text("Obligatoire", color = c.sub, fontSize = 13.sp, lineHeight = 17.sp)
                    }
                    ObservationInput(c, "Titre", form.title, "field_name", hint = "Nommer l’observation", limit = 200, enabled = editable,
                        invalid = state.error == FieldError.INVALID && form.title.isBlank()) { vm.change { copy(title = it) } }
                }
            }
            item("date") {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    ObservationLabel(c, "Date du constat")
                    val date = remember(form.observed) { runCatching { LocalDateTime.parse(form.observed, FieldEntryForm.dateFormat) }.getOrNull() }
                    Surface(onClick = { open(ObservationPanel.DATE) }, enabled = editable, modifier = Modifier.testTag("field_date"),
                        color = c.card, contentColor = c.ink, shape = RoundedCornerShape(15.dp), border = BorderStroke(1.dp, c.line), shadowElevation = 1.dp) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(horizontal = 15.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.CalendarToday, null, Modifier.size(18.dp), tint = c.green)
                            if (date == null || !form.validObservationDate()) {
                                Text(if (form.observed.isBlank()) "Ajouter la date et l’heure" else "Date à vérifier",
                                    Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            } else {
                                Text(date.format(DateTimeFormatter.ofPattern("d MMM uuuu", Locale.FRANCE)), Modifier.weight(1.35f),
                                    fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Box(Modifier.width(1.dp).height(21.dp).background(c.line))
                                Icon(Icons.Outlined.Schedule, null, Modifier.size(18.dp), tint = c.green)
                                Text(date.format(DateTimeFormatter.ofPattern("HH 'h' mm")), Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            }
                            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(18.dp), tint = c.sub)
                        }
                    }
                }
            }
            if (specific) item("specific") { ObservationDetails(vm, c, form, editable, state.error == FieldError.INVALID) }
            item("notes") {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.heightIn(min = 30.dp), verticalAlignment = Alignment.CenterVertically) {
                        ObservationLabel(c, "Constat", Modifier.weight(1f))
                        if (model == null) Text("Facultatif", color = c.sub, fontSize = 13.sp)
                        else Surface(onClick = { open(ObservationPanel.GUIDE) }, shape = CircleShape, enabled = editable,
                            modifier = Modifier.testTag("observation_guide"), color = c.mint, contentColor = c.green) {
                            Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Assignment, null, Modifier.size(16.dp))
                                Text("Saisie guidée", Modifier.padding(start = 6.dp), fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                    ObservationInput(c, "Constat", form.notes, "field_notes",
                        Modifier.heightIn(min = if (specific) 74.dp else if (quick) 118.dp else 136.dp),
                        hint = when (model) {
                            null -> "Décrire la situation et les consignes…"
                            JournalPreset.WINDFALL -> "Tiges, essences, état du passage…"
                            JournalPreset.SURVEY -> "Déroulement de la visite…"
                            else -> model.prompt
                        }, limit = 5000, enabled = editable, multiline = true) { vm.change { copy(notes = it) } }
                    if (form.notes.length > 4700) Text("${form.notes.length} / 5 000", color = c.sub, fontSize = 13.sp)
                }
            }
            if (correction) item("reason") {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ObservationLabel(c, "Motif de la correction · Obligatoire")
                    ObservationInput(c, "Motif de la correction", form.correctionReason, "journal_reason", enabled = editable,
                        invalid = state.error == FieldError.INVALID && form.correctionReason.isBlank()) { vm.change { copy(correctionReason = it) } }
                }
            }
            item("attachments") {
                val height = if (specific && form.photoIds.isEmpty() && !form.hasPoint()) 78.dp else if (quick) 120.dp else 141.dp
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ObservationTile(vm, c, form, true, height, editable) { open(ObservationPanel.PHOTO) }
                    ObservationTile(vm, c, form, false, height, editable) { open(ObservationPanel.MAP) }
                }
            }
        }
        HorizontalDivider(color = c.line)
        Column(Modifier.widthIn(max = 760.dp).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 9.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 3.dp).padding(bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                val saved = state.draftSaved && state.error == null
                Icon(if (saved) Icons.Outlined.CheckCircleOutline else Icons.Outlined.Schedule, null, Modifier.size(15.dp), tint = c.green)
                Text(when {
                    state.error != null -> "Vérifiez le brouillon"
                    saved -> "Brouillon sauvegardé"
                    else -> "Sauvegarde en cours…"
                }, Modifier.weight(1f).padding(start = 6.dp).testTag("observation_draft"), color = c.sub, fontSize = 13.sp, lineHeight = 18.sp)
                Icon(Icons.Outlined.Lock, null, Modifier.size(14.dp), tint = c.sub)
                Text("Privé", Modifier.padding(start = 6.dp), color = c.sub, fontSize = 13.sp, lineHeight = 18.sp)
            }
            ObservationAction(c, if (state.retry) stringResource(R.string.field_retry) else "Enregistrer", "field_save",
                Icons.Outlined.Check, enabled = state.writable && !state.busy) { focus.clearFocus(); vm.save() }
        }
    }
    when {
        guidedDraft != null && guidedDraft == draftId && model != null -> key(draftId, model) {
            ObservationGuideSheet(c, vm, form, model, close)
        }
        else -> when (if (photos) ObservationPanel.PHOTO else panel) {
        ObservationPanel.FREE, ObservationPanel.MODELS -> ObservationModels(c, form, place, vm,
            panel == ObservationPanel.FREE, { open(if (panel == ObservationPanel.FREE) ObservationPanel.MODELS else ObservationPanel.FREE) }, close)
        ObservationPanel.DATE -> ObservationDateSheet(c, vm, form, close)
        ObservationPanel.PRIVATE -> LocalPanel(c, close)
        ObservationPanel.PHOTO -> JournalSheet(c, "Photos du constat", "Appareil ou galerie · 6 photos maximum", close) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp)) {
                if (state.error != null) FieldErrorCard(state.error)
                FieldPhotos(vm, form.photoIds, editable)
            }
        }
        else -> Unit
        }
    }
}

@Composable private fun ObservationDetails(
    vm: FieldJournalViewModel, c: JournalColors, form: FieldEntryForm, editable: Boolean, validation: Boolean,
) {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (form.kind == FieldEntryKind.ACCESS) {
            ObservationLabel(c, "Véhicule")
            ObservationInput(c, "Véhicule", form.vehicle, "observation_vehicle", hint = "Ex. Grumier", enabled = editable) { vm.change { copy(vehicle = it) } }
            ObservationLabel(c, "Restrictions")
            ObservationInput(c, "Restrictions", form.restriction, "observation_restriction", hint = "Ex. Barrière fermée", enabled = editable) { vm.change { copy(restriction = it) } }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val labels = FieldActivity.entries.map { activityLabel(it) }
                    ObservationLabel(c, "Activité")
                    ObservationSelect(c, "Activité", form.activity?.let { activityLabel(it) }.orEmpty(), labels + "Effacer l’activité", "observation_activity", editable) { value ->
                        val choice = FieldActivity.entries.getOrNull(labels.indexOf(value))
                        vm.change { copy(activity = choice, journalTemplate = journalTemplate.takeIf { choice == FieldActivity.SURVEY }) }
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ObservationLabel(c, "Durée en min *")
                    ObservationInput(c, "Durée en minutes", form.durationMinutes, "observation_duration", limit = 64,
                        enabled = editable, keyboard = KeyboardType.Decimal,
                        invalid = validation && runCatching { FieldEntryForm.decimal(form.durationMinutes).signum() }.getOrNull() != 1) {
                        vm.change { copy(durationMinutes = it) }
                    }
                }
            }
            ObservationLabel(c, "Matériel")
            ObservationInput(c, "Matériel", form.equipment, "observation_equipment", hint = "Ex. Compas et télémètre", enabled = editable) {
                vm.change { copy(equipment = it) }
            }
        }
    }
}

@Composable private fun ObservationHero(
    c: JournalColors, form: FieldEntryForm, place: String, back: () -> Unit, discard: () -> Unit,
    enabled: Boolean, editable: Boolean, privacy: () -> Unit, models: () -> Unit,
) {
    val model = form.preset()
    val tone = c.tone(model)
    val correction = form.correctionOf != null
    var menu by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().statusBarsPadding().height(114.dp))
        Box(Modifier.matchParentSize().padding(bottom = 50.dp)) {
            Image(painterResource(R.drawable.diagnostics_foret_perigord), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            val shade = if (c.dark) Color(0xff061711) else Color(0xff08281c)
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(shade.copy(alpha = .94f), shade.copy(alpha = .64f)))))
        }
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 8.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(back, enabled = enabled) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Retour", tint = Color.White) }
                Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                    Text(if (correction) "Corriger l’observation" else "Nouvelle observation", color = Color.White,
                        fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
                    Text(place, color = Color.White, fontSize = 14.sp, lineHeight = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Box {
                    IconButton({ menu = true }, Modifier.testTag("observation_menu")) { Icon(Icons.Outlined.MoreVert, "Options du constat", tint = Color.White) }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text("Confidentialité") }, leadingIcon = { Icon(Icons.Outlined.Lock, null) },
                            onClick = { menu = false; privacy() })
                        if (editable) DropdownMenuItem(text = { Text(stringResource(R.string.field_discard)) },
                            modifier = Modifier.testTag("observation_discard"), leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null) },
                            onClick = { menu = false; discard() })
                    }
                }
            }
            Surface(onClick = models, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp).fillMaxWidth().testTag("journal_presets"),
                shape = RoundedCornerShape(20.dp), color = c.card, contentColor = c.ink, enabled = editable && !correction,
                shadowElevation = 4.dp, border = BorderStroke(1.dp, c.line)) {
                Row(Modifier.heightIn(min = 82.dp).padding(horizontal = 15.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(51.dp).background(tone.first, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                        Icon(model?.journalIcon() ?: form.kind.journalIcon(), null, Modifier.size(27.dp), tint = tone.second)
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(model?.title ?: form.kind.shortTitle(), fontWeight = FontWeight.Bold, color = c.ink, fontSize = 18.sp, lineHeight = 23.sp)
                        Text(if (model == null) "Saisie libre" else if (form.kind == FieldEntryKind.INCIDENT) "Dégât ou incident" else form.kind.shortTitle(),
                            Modifier.padding(top = 3.dp), color = c.sub, fontSize = 14.sp, lineHeight = 18.sp)
                    }
                    if (!correction && editable) {
                        Text(if (model == null) "9 modèles" else "Changer", fontWeight = FontWeight.Medium, color = c.green, fontSize = 14.sp)
                        Icon(Icons.Outlined.ExpandMore, null, Modifier.padding(start = 5.dp).size(17.dp), tint = c.green)
                    }
                }
            }
        }
    }
}

@Composable private fun RowScope.ObservationTile(
    vm: FieldJournalViewModel, c: JournalColors, form: FieldEntryForm, photo: Boolean, height: Dp,
    enabled: Boolean, click: () -> Unit,
) {
    val ids = form.photoIds
    val point = remember(form.latitude, form.longitude) { observationPoint(form.latitude, form.longitude) }
    val filled = if (photo) ids.isNotEmpty() else point != null
    val icon = if (photo) Icons.Outlined.PhotoCamera else Icons.Outlined.Map
    val compact = height < 90.dp
    Surface(onClick = click, enabled = enabled, shape = RoundedCornerShape(19.dp), shadowElevation = 2.dp,
        color = c.card, contentColor = c.ink, border = BorderStroke(1.dp, c.line),
        modifier = Modifier.weight(1f).heightIn(min = height).fillMaxHeight().testTag(if (photo) "observation_photo" else "observation_map")) {
        if (filled) Column {
            if (photo) JournalImage(vm, ids.first(), 640, Modifier.height(height - 42.dp).fillMaxWidth())
            else if (point != null) ObservationMiniMap(vm, point, Modifier.height(height - 42.dp).fillMaxWidth()) {
                if (enabled) click()
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 42.dp).padding(horizontal = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (photo) icon else Icons.Outlined.Place, null, Modifier.size(17.dp), tint = c.green)
                val label = when {
                    photo -> if (ids.size == 1) "1 photo" else "${ids.size} photos"
                    form.locationSource != "GPS" -> "Point placé"
                    form.accuracyM.isBlank() -> "Point GPS"
                    else -> "GPS · ± ${NumberFormatter.decimalText(form.accuracyM, LocalConfiguration.current.locales[0])} m"
                }
                Text(label, Modifier.weight(1f).padding(start = 5.dp), color = c.green, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(17.dp), tint = c.sub)
            }
        } else Box(contentAlignment = Alignment.Center) {
            if (!compact) Icon(Icons.Outlined.Add, null, Modifier.align(Alignment.TopEnd).padding(14.dp).size(15.dp), tint = c.sub)
            Column(Modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(if (compact) 30.dp else 42.dp).background(if (photo) c.mint else c.sky, RoundedCornerShape(15.dp)),
                    contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(23.dp), tint = if (photo) c.green else c.blue) }
                Text(if (photo) "Ajouter une photo" else "Localiser", Modifier.padding(top = if (compact) 2.dp else 8.dp),
                    fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 20.sp)
                if (!compact) Text(if (photo) "Appareil ou galerie" else "Carte ou GPS en direct", Modifier.padding(top = 4.dp),
                    color = c.sub, fontSize = 13.sp, lineHeight = 16.sp)
            }
        }
    }
}
