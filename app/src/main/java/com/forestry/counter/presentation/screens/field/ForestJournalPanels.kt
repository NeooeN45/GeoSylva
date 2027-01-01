@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.forestry.counter.presentation.screens.field

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalConfiguration
import com.forestry.counter.presentation.utils.NumberFormatter

import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.R
import com.forestry.counter.domain.field.*
import com.forestry.counter.domain.repository.*
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import android.graphics.BitmapFactory
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun JournalSheet(
    c: JournalColors, title: String, subtitle: String, dismiss: () -> Unit, back: (() -> Unit)? = null,
    footer: (@Composable RowScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit,
) {
    val barPolicy = com.forestry.counter.presentation.components.maps.rememberMapModalStatusBarPolicy()
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier.statusBarsPadding(),
        containerColor = c.card, contentColor = c.ink, dragHandle = null, contentWindowInsets = { WindowInsets(0) },
        scrimColor = Color(0x7505140d), shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)) {
        com.forestry.counter.presentation.components.maps.MapModalStatusBarEffect(barPolicy)
        Spacer(Modifier.padding(top = 11.dp, bottom = 5.dp).align(Alignment.CenterHorizontally)
            .size(40.dp, 4.dp).background(c.line, CircleShape))
        Row(Modifier.fillMaxWidth().padding(start = if (back == null) 19.dp else 8.dp, end = 10.dp, bottom = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (back != null) IconButton(back) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Retour au constat") }
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 24.sp)
                if (subtitle.isNotBlank()) Text(subtitle, color = c.sub, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
            }
            IconButton(dismiss, Modifier.background(c.ground, CircleShape).testTag("journal_close")) {
                Icon(Icons.Outlined.Close, "Fermer")
            }
        }
        Column(Modifier.weight(1f, fill = false).fillMaxWidth()
            .then(if (footer == null) Modifier.navigationBarsPadding() else Modifier).padding(horizontal = 18.dp)) {
            content()
        }
        if (footer != null) JournalFooter(c, footer)
    }
}

@Composable internal fun Guidance(c: JournalColors, text: String) {
    Row(Modifier.fillMaxWidth().background(c.mint, RoundedCornerShape(15.dp)).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Icon(Icons.Outlined.Info, null, Modifier.size(20.dp), c.green)
        Text(text, fontSize = 14.sp, lineHeight = 20.sp, color = c.green)
    }
}

@Composable internal fun LocalPanel(c: JournalColors, dismiss: () -> Unit) {
    JournalSheet(c, "Carnet hors ligne", "", dismiss, footer = {
        JournalButton(c, "Compris", null, Modifier.fillMaxWidth(), onClick = dismiss)
    }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Guidance(c, "Les observations de ce carnet restent accessibles sur cet appareil, même en forêt sans réseau.")
            Text("Le statut hors ligne ne confirme aucune sauvegarde sur un autre appareil.", color = c.sub)
        }
    }
}

@Composable internal fun PlacesPanel(vm: FieldJournalViewModel, c: JournalColors, dismiss: () -> Unit, choose: (JournalPlace) -> Unit) {
    var failed by remember(vm) { mutableStateOf(false) }
    val places by produceState<List<JournalPlace>?>(null, vm) {
        try { value = vm.places() }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { failed = true }
    }
    JournalSheet(c, "Choisir un carnet", "", dismiss) {
        LazyColumn(Modifier.fillMaxWidth().testTag("journal_places"), contentPadding = PaddingValues(vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when {
                failed || places?.isEmpty() == true -> item { Text("Aucun autre carnet accessible. Fermez puis réessayez.") }
                places == null -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                else -> items(places.orEmpty(), key = { it.target.kind.name + ":" + it.target.id }) { place ->
                    val parent = when (place.target.kind) {
                        FieldTargetKind.FOREST -> "Forêt"
                        FieldTargetKind.PLOT -> if (place.parent.startsWith("Parcelle ", true)) place.parent else "Parcelle " + place.parent
                        else -> place.parent
                    }
                    val count = when (place.count) { 0 -> "Aucune observation"; 1 -> "1 observation"; else -> "${place.count} observations" }
                    val subtitle = listOf(parent, count).filter(String::isNotBlank).joinToString(" · ")
                    ChoiceRow(c, place.target.caption(place.label), place.target.journalIcon(), place.target == vm.target,
                        "place_" + place.target.kind.name + "_" + place.target.id, subtitle) { choose(place) }
                }
            }
            item { Guidance(c, "Chaque observation reste dans le carnet où elle a été ajoutée. Changer de lieu ne déplace aucune note.") }
        }
    }
}

@Composable internal fun ChoiceRow(
    c: JournalColors, label: String, image: ImageVector, active: Boolean, tag: String, subtitle: String = "",
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(15.dp)
    val fg = if (active) c.green else c.ink
    Row(Modifier.fillMaxWidth().heightIn(min = if (subtitle.isEmpty()) 52.dp else 74.dp)
        .background(if (active) c.mint else c.ground, shape).border(1.dp, if (active) c.green else c.line, shape)
        .clip(shape).testTag(tag).semantics { selected = active }.clickable(role = Role.Button, onClick = onClick)
        .padding(11.dp), horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
        if (subtitle.isEmpty()) Icon(image, null, Modifier.size(22.dp), fg)
        else Box(Modifier.size(44.dp).background(if (active) c.green else c.mint, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center) {
            Icon(image, null, Modifier.size(24.dp), if (active) c.onGreen else c.green)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = fg, lineHeight = 19.sp)
            if (subtitle.isNotBlank()) Text(subtitle, fontSize = 13.sp, lineHeight = 17.sp, color = c.sub)
        }
        Icon(when {
            active -> Icons.Outlined.CheckCircle
            subtitle.isEmpty() -> Icons.Outlined.RadioButtonUnchecked
            else -> Icons.AutoMirrored.Outlined.KeyboardArrowRight
        }, null, Modifier.size(20.dp), if (active) c.green else c.sub)
    }
}

@Composable private fun BinaryChoice(
    c: JournalColors, title: String, first: String, second: String, active: Boolean, set: (Boolean) -> Unit,
) {
    Text(title, Modifier.padding(top = 6.dp), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(first, second).forEachIndexed { index, text ->
            val selected = (index == 1) == active
            OutlinedButton({ set(index == 1) }, Modifier.weight(1f).heightIn(min = 48.dp).semantics { this.selected = selected },
                contentPadding = PaddingValues(6.dp), border = BorderStroke(1.dp, if (selected) c.green else c.line),
                colors = ButtonDefaults.outlinedButtonColors(if (selected) c.mint else c.ground, if (selected) c.green else c.ink),
                shape = RoundedCornerShape(14.dp)) { Text(text, fontSize = 14.sp, lineHeight = 17.sp) }
        }
    }
}

@Composable internal fun FiltersPanel(
    c: JournalColors, rows: List<FieldEntry>, target: FieldTarget, now: Instant, query: JournalQuery,
    dismiss: () -> Unit, apply: (JournalQuery) -> Unit,
) {
    var pending by remember { mutableStateOf(query) }
    val n = remember(pending, rows, now) { journalResults(rows, target, pending, now).size }
    val kinds = remember(rows) { FieldBalance.active(rows).map { it.form.kind }.distinct() }
    JournalSheet(c, "Filtres et tri", "", dismiss, footer = {
        JournalButton(c, "Réinitialiser", null, Modifier.weight(.85f), primary = false) {
            pending = pending.copy(kind = null, today = false, oldest = false)
        }
        val label = when (n) { 0 -> "Afficher la liste"; 1 -> "Voir 1 résultat"; else -> "Voir $n résultats" }
        JournalButton(c, label, null, Modifier.weight(1.15f).testTag("journal_apply")) { apply(pending) }
    }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Type de constat", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            ChoiceRow(c, "Tous les types", Icons.Outlined.Layers, pending.kind == null, "kind_all") {
                pending = pending.copy(kind = null)
            }
            kinds.forEach { kind ->
                ChoiceRow(c, kind.shortTitle(), kind.journalIcon(), pending.kind == kind, "kind_" + kind.name) {
                    pending = pending.copy(kind = kind)
                }
            }
            BinaryChoice(c, "Date du constat", "Toutes les dates", "Aujourd’hui", pending.today) { pending = pending.copy(today = it) }
            BinaryChoice(c, "Ordre", "Plus récents", "Plus anciens", pending.oldest) { pending = pending.copy(oldest = it) }
            if (n == 0) Text("Aucun résultat avec ces critères. Changez de type ou élargissez la période.", color = c.sub)
        }
    }
}


private fun observedText(entry: FieldEntry): String {
    val date = journalEntryDate(entry)
    return journalDate.format(Instant.ofEpochMilli(date.millis).atZone(date.zone)) + " · " + date.zone.id
}

private fun recordedText(entry: FieldEntry): String {
    val zone = journalEntryDate(entry).zone
    return journalDate.format(Instant.ofEpochMilli(entry.recordedAt).atZone(zone)) + " · " + zone.id
}

@Composable private fun InfoLine(c: JournalColors, image: ImageVector, label: String, value: String) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(image, null, Modifier.size(22.dp), c.green)
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, color = c.sub, fontSize = 13.sp, lineHeight = 17.sp)
            Text(value, color = c.ink, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable private fun JournalTimes(c: JournalColors, entry: FieldEntry, explanations: Boolean) {
    if (journalEntryDate(entry).observed) {
        InfoLine(c, Icons.Outlined.CalendarToday, "Constaté le", observedText(entry))
        if (explanations) Text("Le moment de l’observation sur le terrain.", Modifier.padding(bottom = 14.dp), color = c.sub)
    } else Text("Date de constat non renseignée", Modifier.padding(vertical = 10.dp), color = c.sub)
    InfoLine(c, Icons.Outlined.Schedule, "Enregistré le", recordedText(entry))
    if (explanations) {
        Text("Le moment de la sauvegarde de cette version dans GeoSylva.", Modifier.padding(bottom = 16.dp), color = c.sub)
        Guidance(c, "Le carnet se classe par date de constat. Si elle manque, la date d’enregistrement est utilisée et signalée.")
    }
}

@Composable private fun ObservationFacts(c: JournalColors, entry: FieldEntry) {
    val f = entry.form
    if (f.notes.isNotBlank()) Text(f.notes, Modifier.padding(vertical = 8.dp), color = c.sub, fontSize = 15.sp, lineHeight = 21.sp)
    if (f.vehicle.isNotBlank()) InfoLine(c, Icons.Outlined.DirectionsCar, "Véhicule", f.vehicle)
    if (f.restriction.isNotBlank()) InfoLine(c, Icons.Outlined.Block, "Restrictions", f.restriction)
    if (f.equipment.isNotBlank()) InfoLine(c, Icons.Outlined.Build, "Matériel", f.equipment)
    f.activity?.let { InfoLine(c, Icons.Outlined.Timer, activityLabel(it), f.durationMinutes + " min") }
}

@Composable private fun JournalPoint(c: JournalColors, entry: FieldEntry) {
    val f = entry.form
    if (!f.hasPoint()) return
    val manual = f.locationSource != "GPS"
    val coordinateLocale = LocalConfiguration.current.locales[0]
    val quality = if (manual || f.accuracyM.isBlank()) "" else " · précision ${NumberFormatter.decimalText(f.accuracyM, coordinateLocale)} m"
    InfoLine(c, Icons.Outlined.LocationOn, if (manual) "Coordonnées saisies manuellement" else "Point GPS$quality",
        "Lat. ${NumberFormatter.decimalText(f.latitude, coordinateLocale)} · Lon. ${NumberFormatter.decimalText(f.longitude, coordinateLocale)}")
}

@Composable internal fun JournalObservation(
    c: JournalColors, vm: FieldJournalViewModel, state: FieldJournalState, entry: FieldEntry, panel: JournalPanel?,
    open: (JournalPanel?) -> Unit, close: () -> Unit, enlarge: (Int, JournalPanel) -> Unit,
) {
    val history = remember(state.entries, entry.id) {
        journalHistoryForDisplay(journalCorrectionHistory(state.entries, entry.id), setOf(entry.id))
    }
    val detail = panel == JournalPanel.DETAIL
    val place = vm.target.caption(state.title)
    val title = when (panel) {
        JournalPanel.HISTORY -> "Historique"
        JournalPanel.DATES -> "Les deux dates"
        else -> "Observation"
    }
    JournalSheet(c, title, if (panel == JournalPanel.DATES) entry.form.title else place,
        { open(null) }, if (detail) null else close, footer = {
            if (detail) {
                val label = if (history.size > 1) "Historique (${history.size})" else "Historique"
                JournalButton(c, label, Icons.Outlined.History, Modifier.weight(1f).testTag("journal_history"), primary = false) {
                    open(JournalPanel.HISTORY)
                }
                if (state.writable && entry.id !in state.protectedEntryIds) {
                    JournalButton(c, "Corriger", Icons.Outlined.Edit, Modifier.weight(1f).testTag("journal_correct"), enabled = !state.busy) {
                        open(null); vm.start(entry)
                    }
                }
            } else JournalButton(c, "Voir l’observation", null, Modifier.fillMaxWidth(), onClick = close)
        }) {
        when (panel) {
            JournalPanel.HISTORY -> HistoryList(c, vm, entry, history)
            JournalPanel.DATES -> Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp)) { JournalTimes(c, entry, true) }
            else -> Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    JournalBadge(entry.form, c)
                    TextButton({ open(JournalPanel.DATES) }) {
                        Icon(Icons.Outlined.Info, null, Modifier.size(18.dp), c.green)
                        Text("Dates", Modifier.padding(start = 6.dp), color = c.green)
                    }
                }
                Text(entry.form.title, fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 25.sp)
                ObservationFacts(c, entry)
                if (entry.form.photoIds.isNotEmpty()) JournalGallery(vm, entry.form.photoIds) { enlarge(it, JournalPanel.DETAIL) }
                JournalTimes(c, entry, false)
                JournalPoint(c, entry)
                if (entry.form.correctionReason.isNotBlank()) Guidance(c, "Correction · " + entry.form.correctionReason)
            }
        }
    }
}

@Composable private fun HistoryList(c: JournalColors, vm: FieldJournalViewModel, selected: FieldEntry, versions: List<FieldEntry>) {
    LazyColumn(Modifier.testTag("journal_versions"), contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text(selected.form.title, fontSize = 19.sp, fontWeight = FontWeight.SemiBold) }
        items(versions.size, key = { versions[it].id }) { i ->
            val entry = versions[i]
            val active = entry.id == selected.id
            var expanded by remember(entry.id) { mutableStateOf(false) }
            Column(Modifier.fillMaxWidth().background(c.ground, RoundedCornerShape(15.dp))
                .border(1.dp, c.line, RoundedCornerShape(15.dp)).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Version " + (versions.size - i), Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(if (active) "En vigueur" else "Remplacée",
                        Modifier.background(if (active) c.mint else c.sand, RoundedCornerShape(9.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
                        fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, color = if (active) c.green else c.gold)
                }
                if (entry.form.title != selected.form.title) Text(entry.form.title, fontWeight = FontWeight.SemiBold)
                if (journalEntryDate(entry).observed) Text("Constaté le " + observedText(entry), color = c.sub, fontSize = 13.sp, lineHeight = 17.sp)
                Text("Enregistré le " + recordedText(entry), color = c.sub, fontSize = 13.sp, lineHeight = 17.sp)
                ObservationFacts(c, entry)
                if (entry.form.correctionReason.isNotBlank()) Text("Motif · " + entry.form.correctionReason, fontSize = 14.sp)
                if (entry.form.hasPoint() || entry.form.photoIds.isNotEmpty()) {
                    TextButton({ expanded = !expanded }) { Text(if (expanded) "Réduire" else "Voir les pièces de cette version", color = c.green) }
                    if (expanded) {
                        JournalPoint(c, entry)
                        if (entry.form.photoIds.isNotEmpty()) FieldPhotos(vm, entry.form.photoIds, false)
                    }
                }
            }
        }
        item { Text(if (versions.size > 1) "Une seule observation apparaît dans le carnet. Les versions antérieures restent consultables."
            else "Cette observation n’a pas été corrigée.", fontSize = 14.sp, lineHeight = 19.sp, color = c.sub) }
    }
}

@Composable internal fun JournalImage(
    vm: FieldJournalViewModel, id: String, limit: Int, modifier: Modifier, scale: ContentScale = ContentScale.Crop,
    remoteKey: Any? = null, load: suspend () -> ByteArray = { vm.photo(id) },
) {
    key(vm, id, limit, remoteKey) {
        var failed by remember { mutableStateOf(false) }
        val bitmap by produceState<ImageBitmap?>(null) {
            try {
                value = withContext(Dispatchers.IO) {
                    val bytes = load()
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                    val longest = maxOf(opts.outWidth, opts.outHeight)
                    check(longest > 0)
                    opts.inSampleSize = generateSequence(1) { it * 2 }.first { longest / it <= limit }
                    opts.inJustDecodeBounds = false
                    checkNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)).asImageBitmap()
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { failed = true }
        }
        Box(modifier.background(Color(0x15185639)), contentAlignment = Alignment.Center) {
            val value = bitmap
            if (value != null) Image(value, "Photo du constat", Modifier.fillMaxSize().testTag("journal_bitmap"), contentScale = scale)
            else if (failed) Text("Photo indisponible", fontSize = 13.sp, lineHeight = 15.sp)
            else CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
        }
    }
}

@Composable internal fun PhotoLabel(text: String, modifier: Modifier) {
    Row(modifier.padding(7.dp).background(Color(0xbb091813), RoundedCornerShape(9.dp)).padding(horizontal = 7.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.PhotoCamera, null, Modifier.size(15.dp), Color.White)
        Text(text, color = Color.White, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp)
    }
}

@Composable private fun JournalGallery(vm: FieldJournalViewModel, ids: List<String>, enlarge: (Int) -> Unit) {
    val pager = rememberPagerState(pageCount = { ids.size })
    Box(Modifier.fillMaxWidth().padding(vertical = 10.dp).aspectRatio(1.55f).clip(RoundedCornerShape(16.dp))) {
        HorizontalPager(pager) { i ->
            JournalImage(vm, ids[i], 1280, Modifier.fillMaxSize().clickable(role = Role.Button, onClickLabel = "Agrandir") { enlarge(i) })
        }
        val text = if (ids.size == 1) "Agrandir" else "${pager.currentPage + 1} / ${ids.size} · Agrandir"
        PhotoLabel(text, Modifier.align(Alignment.BottomEnd))
    }
}

@Composable internal fun JournalViewer(vm: FieldJournalViewModel, entry: FieldEntry, start: Int, close: () -> Unit) {
    val ids = entry.form.photoIds
    if (ids.isEmpty()) return
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val pager = rememberPagerState(initialPage = start.coerceIn(ids.indices), pageCount = { ids.size })
        var zoom by remember(pager.currentPage) { mutableFloatStateOf(1f) }
        var offset by remember(pager.currentPage) { mutableStateOf(Offset.Zero) }
        Column(Modifier.fillMaxSize().background(Color(0xff08150f)).systemBarsPadding().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(close) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Retour", tint = Color.White) }
                Text("Photo du constat", Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.SemiBold)
                Text("${pager.currentPage + 1} / ${ids.size}", color = Color.White)
            }
            HorizontalPager(pager, Modifier.weight(1f), userScrollEnabled = zoom <= 1f) { i ->
                BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
                    val w = constraints.maxWidth
                    val h = constraints.maxHeight
                    val gesture = rememberTransformableState { factor, pan, _ ->
                        zoom = (zoom * factor).coerceIn(1f, 4f)
                        val x = w * (zoom - 1f) / 2f
                        val y = h * (zoom - 1f) / 2f
                        offset = Offset((offset.x + pan.x).coerceIn(-x, x), (offset.y + pan.y).coerceIn(-y, y))
                    }
                    JournalImage(vm, ids[i], 2048, Modifier.fillMaxSize().transformable(gesture, canPan = { zoom > 1f })
                        .graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = offset.x; translationY = offset.y }, ContentScale.Fit)
                }
            }
            Text(entry.form.title, Modifier.fillMaxWidth().padding(vertical = 12.dp), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            JournalButton(journalColors(), if (zoom > 1f) "Vue entière" else "Agrandir", Icons.Outlined.ZoomIn, primary = false) {
                zoom = if (zoom > 1f) 1f else 2f; offset = Offset.Zero
            }
        }
    }
}
