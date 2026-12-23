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
import androidx.compose.runtime.saveable.rememberSaveable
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
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

internal class JournalColors(val dark: Boolean) {
    private fun tone(day: Long, night: Long) = Color(if (dark) night else day)
    val ground = tone(0xfff4f6f1, 0xff101b16)
    val card = tone(0xffffffff, 0xff1d2b24)
    val ink = tone(0xff172e24, 0xfff2f7f1)
    val sub = tone(0xff506259, 0xffbdcec3)
    val line = tone(0xffdbe4dc, 0xff34473a)
    val green = tone(0xff145b3e, 0xff9fdfbc)
    val onGreen = tone(0xffffffff, 0xff093823)
    val mint = tone(0xffe1f1e7, 0xff283f34)
    val rust = tone(0xff974227, 0xffffbea1)
    val peach = tone(0xffffebe1, 0xff432d27)
    val gold = tone(0xff805213, 0xfff2d29a)
    val sand = tone(0xfffff0d6, 0xff40382a)
}

@Composable internal fun journalColors(): JournalColors {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.4f
    return remember(dark) { JournalColors(dark) }
}

internal fun FieldEntryKind.journalIcon() = when (this) {
    FieldEntryKind.INCIDENT -> Icons.Outlined.WarningAmber
    FieldEntryKind.BEFORE, FieldEntryKind.AFTER -> Icons.Outlined.Engineering
    FieldEntryKind.ACCESS -> Icons.Outlined.DirectionsCar
    FieldEntryKind.ACTIVITY -> Icons.Outlined.Schedule
    else -> Icons.Outlined.Description
}

internal fun FieldTarget.journalIcon() = when (kind) {
    FieldTargetKind.FOREST -> Icons.Outlined.Forest
    FieldTargetKind.PARCEL -> Icons.Outlined.Layers
    else -> Icons.Outlined.Adjust
}

internal fun JournalPreset.journalIcon(): ImageVector = when (this) {
    JournalPreset.WINDFALL -> Icons.Outlined.Air
    JournalPreset.DECLINE -> Icons.Outlined.PestControl
    JournalPreset.REGENERATION -> Icons.Outlined.Grass
    JournalPreset.GAME -> Icons.Outlined.Pets
    JournalPreset.ACCESS -> Icons.Outlined.Route
    JournalPreset.BEFORE -> Icons.Outlined.Construction
    JournalPreset.AFTER -> Icons.AutoMirrored.Outlined.FactCheck
    JournalPreset.HABITAT -> Icons.Outlined.Park
    JournalPreset.SURVEY -> Icons.Outlined.NaturePeople
}

@Composable internal fun JournalBadge(form: FieldEntryForm, c: JournalColors) {
    val kind = form.kind
    val preset = form.preset()
    val (bg, fg) = when (kind) {
        FieldEntryKind.INCIDENT -> c.peach to c.rust
        FieldEntryKind.BEFORE, FieldEntryKind.AFTER -> c.sand to c.gold
        else -> c.mint to c.green
    }
    Row(Modifier.background(bg, RoundedCornerShape(9.dp)).padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(preset?.journalIcon() ?: kind.journalIcon(), null, Modifier.size(16.dp), fg)
        Text(preset?.title ?: kind.shortTitle(), color = fg, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

internal enum class JournalPanel { PLACES, FILTERS, DETAIL, HISTORY, DATES, PHOTO, LOCAL }

@Composable internal fun ForestJournal(
    vm: FieldJournalViewModel, state: FieldJournalState, back: () -> Unit, onPlace: ((FieldTarget) -> Unit)?,
) {
    val c = journalColors()
    JournalSystemBars(darkIcons = false)
    val workspace = LocalTeamJournal.current
    val board = workspace?.let { journalBoard(it, vm) }
    var onMap by remember(vm, workspace, board?.generation) { mutableStateOf(false) }
    if (onMap && workspace != null && board != null) {
        key(board.generation, board.principal, vm.target) {
            TeamJournalMap(vm, state, c, workspace, board) { onMap = false }
        }
        return
    }
    var query by remember(vm) { mutableStateOf(JournalQuery()) }
    var panel by remember(vm) { mutableStateOf<JournalPanel?>(null) }
    var selectedId by remember(vm) { mutableStateOf<String?>(null) }
    var photoBack by remember(vm) { mutableStateOf<JournalPanel?>(null) }
    var pic by remember(vm) { mutableIntStateOf(0) }
    val now by produceState(Instant.now()) { while (true) { delay(60000); value = Instant.now() } }
    val rows = remember(state.entries, vm) { state.entries.filter { it.target == vm.target } }
    val active = remember(rows) { FieldBalance.active(rows) }
    val selected = active.firstOrNull { it.id == selectedId }
    val results = remember(rows, query, now) { journalResults(rows, vm.target, query, now) }
    val focus = LocalFocusManager.current
    fun open(value: JournalPanel?) { focus.clearFocus(); panel = value }
    fun close() {
        open(when (panel) {
            JournalPanel.PHOTO -> photoBack
            JournalPanel.HISTORY, JournalPanel.DATES -> JournalPanel.DETAIL
            else -> null
        })
    }
    BackHandler(enabled = panel == null && query != JournalQuery()) { focus.clearFocus(); query = JournalQuery() }
    Column(Modifier.fillMaxSize().background(c.ground).imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        JournalHeader(c, vm.target, state.title, !state.busy, back, onPlace != null, ::open,
            if (board == null) null else ({ onMap = true }))
        Column(Modifier.widthIn(max = 760.dp).weight(1f).fillMaxWidth()) {
            if (active.isNotEmpty()) JournalSearch(c, query, active.size, { query = it }, { open(JournalPanel.FILTERS) })
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.error?.let { FieldErrorCard(it) }
            if (!state.busy && !state.writable && state.error == null) FieldErrorCard(FieldError.UNAVAILABLE)
            if (!state.busy && state.error == null && results.isEmpty()) {
                EmptyJournal(c, active.isNotEmpty()) { query = JournalQuery() }
            } else {
                JournalRows(c, vm, now, results, query, { query = query.copy(kind = null, today = false, oldest = false) }) { entry, image ->
                    selectedId = entry.id
                    if (image) { photoBack = null; pic = 0 }
                    open(if (image) JournalPanel.PHOTO else JournalPanel.DETAIL)
                }
            }
        }
        if (state.writable) JournalFooter(c) {
            JournalButton(c, "Ajouter une observation", Icons.Outlined.Add, Modifier.fillMaxWidth().testTag("field_add"),
                enabled = !state.busy) { focus.clearFocus(); vm.start() }
        }
    }
    when (panel) {
        JournalPanel.LOCAL -> LocalPanel(c) { open(null) }
        JournalPanel.PLACES -> PlacesPanel(vm, c, { open(null) }) { chosen ->
            open(null)
            if (chosen.target != vm.target && onPlace != null) vm.openPlace(chosen, onPlace)
        }
        JournalPanel.FILTERS -> FiltersPanel(c, rows, vm.target, now, query, { open(null) }) { query = it; open(null) }
        JournalPanel.PHOTO -> selected?.let { JournalViewer(vm, it, pic, ::close) }
        JournalPanel.DETAIL, JournalPanel.HISTORY, JournalPanel.DATES -> selected?.let { entry ->
            JournalObservation(c, vm, state, entry, panel, ::open, ::close) { index, source ->
                pic = index; photoBack = source; open(JournalPanel.PHOTO)
            }
        }
        null -> Unit
    }
}

@Composable private fun JournalHeader(
    c: JournalColors, target: FieldTarget, label: String, enabled: Boolean, back: () -> Unit,
    canChoose: Boolean, open: (JournalPanel?) -> Unit, teamMap: (() -> Unit)?,
) {
    Box(Modifier.fillMaxWidth()) {
        Image(painterResource(R.drawable.diagnostics_foret_perigord), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        val shade = if (c.dark) Color(0xff061711) else Color(0xff08281c)
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(
            shade.copy(alpha = .97f), shade.copy(alpha = if (c.dark) .76f else .62f)))))
        Column(Modifier.widthIn(max = 760.dp).fillMaxWidth().align(Alignment.TopCenter).statusBarsPadding()
            .padding(start = 7.dp, end = 12.dp, top = 2.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(back, enabled = enabled) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Retour", tint = Color.White) }
                Text("Carnet terrain", Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.Bold,
                    fontSize = 22.sp, lineHeight = 26.sp)
                if (teamMap != null) {
                    FilledTonalButton(teamMap, Modifier.heightIn(min = 48.dp).testTag("journal_team_map")) {
                        Icon(Icons.Outlined.Map, null, Modifier.size(19.dp))
                        Text("Carte", Modifier.padding(start = 6.dp))
                    }
                } else Box(Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable { open(JournalPanel.LOCAL) }, contentAlignment = Alignment.Center) {
                    Row(Modifier.background(Color(0x70072117), CircleShape).border(1.dp, Color(0x50ffffff), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.CloudOff, null, Modifier.size(16.dp), Color.White)
                        Text("Hors ligne", Modifier.padding(start = 6.dp), color = Color.White,
                            fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
            Row(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).testTag("journal_place")
                .clickable(enabled && canChoose, role = Role.Button) { open(JournalPanel.PLACES) }.padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(target.journalIcon(), null, Modifier.size(22.dp), Color(0xffd8f6dd))
                Text(target.caption(label), Modifier.weight(1f, fill = false), color = Color.White, fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp, lineHeight = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (canChoose) Icon(Icons.Outlined.ExpandMore, "Choisir un carnet", Modifier.size(19.dp), Color.White)
            }
        }
    }
}

@Composable private fun JournalSearch(
    c: JournalColors, query: JournalQuery, count: Int, set: (JournalQuery) -> Unit, filters: () -> Unit,
) {
    val shape = RoundedCornerShape(17.dp)
    Box(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(24.dp).background(Brush.horizontalGradient(
            listOf(if (c.dark) Color(0xff071b13) else Color(0xff0f3325), if (c.dark) Color(0xff122a1d) else Color(0xff214331)))))
        Row(Modifier.padding(horizontal = 15.dp).fillMaxWidth().heightIn(min = 52.dp)
            .shadow(3.dp, shape).background(c.card, shape).border(1.dp, c.line, shape).padding(start = 14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Search, null, Modifier.size(22.dp), c.sub)
            BasicTextField(query.text, { set(query.copy(text = it.take(160))) },
                Modifier.weight(1f).padding(start = 8.dp).heightIn(min = 46.dp).testTag("journal_search")
                    .semantics { contentDescription = "Rechercher dans le carnet" },
                singleLine = true, textStyle = MaterialTheme.typography.bodyMedium.copy(color = c.ink, fontSize = 15.sp),
                cursorBrush = SolidColor(c.green), decorationBox = { input ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.text.isEmpty()) Text("Rechercher dans le carnet", color = c.sub, fontSize = 15.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                        input()
                    }
                })
            if (query.text.isNotEmpty()) IconButton({ set(query.copy(text = "")) }) { Icon(Icons.Outlined.Close, "Effacer", tint = c.sub) }
            Box(Modifier.width(1.dp).height(25.dp).background(c.line))
            IconButton(filters, Modifier.testTag("journal_filters")) {
                BadgedBox(badge = { if (query.hasFilters) Badge(containerColor = c.green) }) {
                    Icon(Icons.Outlined.Tune, "Filtres et tri", tint = c.green)
                }
            }
        }
    }
    Row(Modifier.padding(horizontal = 14.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (choice in JournalQuick.entries) {
            val selected = query.quick == choice
            val fg = if (selected) c.onGreen else c.sub
            val bg = if (selected) c.green else c.card
            val name = when (choice) { JournalQuick.ALL -> "Toutes"; JournalQuick.PHOTO -> "Photos"; JournalQuick.LOCATION -> "Localisées" }
            Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(shape).testTag("quick_" + choice.name)
                .semantics { this.selected = selected }
                .clickable(role = Role.Button) { set(query.copy(quick = if (selected) JournalQuick.ALL else choice)) },
                contentAlignment = Alignment.Center) {
                Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).background(bg, shape)
                    .border(1.dp, if (selected) bg else c.line, shape).padding(horizontal = 3.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (choice != JournalQuick.ALL) Icon(if (choice == JournalQuick.PHOTO) Icons.Outlined.PhotoCamera else Icons.Outlined.LocationOn,
                        null, Modifier.size(17.dp), fg)
                    Text(name, Modifier.weight(1f, false), fontWeight = FontWeight.SemiBold, color = fg, fontSize = 13.sp, lineHeight = 16.sp)
                    if (choice == JournalQuick.ALL) Text(count.toString(), Modifier.background(fg.copy(.15f), CircleShape)
                        .padding(horizontal = 6.dp, vertical = 1.dp), fontSize = 12.sp, lineHeight = 17.sp, color = fg)
                }
            }
        }
    }
}

internal val journalTime: DateTimeFormatter = DateTimeFormatter.ofPattern("HH 'h' mm", Locale.FRANCE)
internal val journalDate: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM uuuu 'à' HH 'h' mm", Locale.FRANCE)
private val dayFormat = DateTimeFormatter.ofPattern("d MMMM", Locale.FRANCE)

@Composable private fun JournalDay(c: JournalColors, date: JournalEntryDate, now: Instant) {
    val today = now.atZone(date.zone).toLocalDate()
    val relative = when (date.day) { today -> "Aujourd’hui"; today.minusDays(1) -> "Hier"; else -> null }
    Row(Modifier.fillMaxWidth().padding(start = 3.dp, top = 7.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (relative != null) Text(relative, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.sub)
        val day = date.day.format(dayFormat) + if (today.year != date.day.year) " " + date.day.year else ""
        Text(if (relative == null) day else "· $day", color = c.sub, fontSize = 14.sp, lineHeight = 18.sp)
        Box(Modifier.weight(1f).height(1.dp).background(c.line))
    }
}

@Composable private fun JournalRows(
    c: JournalColors, vm: FieldJournalViewModel, now: Instant, results: List<FieldEntry>, query: JournalQuery,
    clear: () -> Unit, select: (FieldEntry, Boolean) -> Unit,
) {
    val scroll = rememberLazyListState()
    LaunchedEffect(query) { scroll.scrollToItem(0) }
    val dates = remember(results) { results.map(::journalEntryDate) }
    LazyColumn(Modifier.fillMaxSize().testTag("field_content"), state = scroll,
        contentPadding = PaddingValues(start = 15.dp, end = 15.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (query.hasFilters) item(key = "criteria") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val summary = listOfNotNull(query.kind?.shortTitle(), "Aujourd’hui".takeIf { query.today },
                    "Plus anciens d’abord".takeIf { query.oldest }).joinToString(" · ")
                Text(summary, Modifier.weight(1f), color = c.green, fontSize = 14.sp, lineHeight = 17.sp)
                TextButton(clear) { Text("Effacer", color = c.green) }
            }
        }
        items(results.size, key = { results[it].id }) { i ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (dates.getOrNull(i - 1)?.day != dates[i].day) JournalDay(c, dates[i], now)
                JournalRow(c, vm, results[i], dates[i], select)
            }
        }
    }
}

@Composable private fun JournalRow(
    c: JournalColors, vm: FieldJournalViewModel, entry: FieldEntry, date: JournalEntryDate,
    select: (FieldEntry, Boolean) -> Unit,
) {
    val form = entry.form
    val hasPhoto = form.photoIds.isNotEmpty()
    val shape = RoundedCornerShape(20.dp)
    Row(Modifier.fillMaxWidth().shadow(if (c.dark) 0.dp else 1.dp, shape).background(c.card, shape)
        .border(1.dp, c.line, shape).clip(shape).testTag("journal_note_" + entry.id)
        .clickable(role = Role.Button, onClickLabel = "Lire le constat") { select(entry, false) }.padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { JournalBadge(form, c) }
                Text(journalTime.format(Instant.ofEpochMilli(date.millis).atZone(date.zone)), fontSize = 14.sp,
                    lineHeight = 17.sp, fontWeight = FontWeight.Medium, color = c.sub)
            }
            Text(form.title, color = c.ink, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 22.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (form.notes.isNotBlank()) Text(form.notes, color = c.sub, fontSize = 15.sp, lineHeight = 20.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!date.observed) SmallMark(c, Icons.Outlined.Schedule, "Date d’enregistrement")
            if (form.hasPoint()) SmallMark(c, Icons.Outlined.LocationOn, if (form.locationSource == "GPS") "Point GPS" else "Point manuel")
            if (form.correctionOf != null) {
                val state by vm.state.collectAsState()
                val count = remember(state.entries, entry.id) { journalCorrectionHistory(state.entries, entry.id).size }
                SmallMark(c, Icons.Outlined.History, "Corrigée · $count versions")
            }
        }
        if (hasPhoto) {
            Box(Modifier.widthIn(min = 70.dp, max = 96.dp).width(92.dp).height(112.dp)
                .clip(RoundedCornerShape(14.dp)).testTag("journal_thumb").clickable(role = Role.Button,
                    onClickLabel = "Agrandir la photo") { select(entry, true) }) {
                JournalImage(vm, form.photoIds.first(), 320, Modifier.fillMaxSize())
                PhotoLabel("1 / " + form.photoIds.size, Modifier.align(Alignment.BottomEnd))
            }
        } else Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(19.dp), tint = c.sub)
    }
}

@Composable private fun SmallMark(c: JournalColors, icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, null, Modifier.size(16.dp), c.green)
        Text(text, color = c.green, fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 17.sp)
    }
}

@Composable private fun EmptyJournal(c: JournalColors, filtered: Boolean, clear: () -> Unit) {
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(26.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(13.dp)) {
            Box(Modifier.size(if (filtered) 72.dp else 104.dp).background(c.mint, RoundedCornerShape(32.dp)), contentAlignment = Alignment.Center) {
                Icon(if (filtered) Icons.Outlined.Search else Icons.AutoMirrored.Outlined.MenuBook, null, Modifier.size(if (filtered) 34.dp else 56.dp), c.green)
                if (!filtered) Icon(Icons.Outlined.Forest, null, Modifier.align(Alignment.BottomEnd).size(36.dp)
                    .background(c.card, CircleShape).padding(5.dp), c.green)
            }
            Text(if (filtered) "Aucun résultat" else "Carnet prêt pour le terrain", color = c.ink, fontWeight = FontWeight.SemiBold, fontSize = 20.sp)
            Text(if (filtered) "Modifiez la recherche ou retrouvez toutes les observations de ce carnet."
                else "Ajoutez une première observation pour retrouver ici vos notes, photos et points de terrain.",
                color = c.sub, fontSize = 15.sp, lineHeight = 22.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            if (filtered) JournalButton(c, "Tout afficher", null, primary = false, onClick = clear)
        }
    }
}

@Composable internal fun JournalFooter(c: JournalColors, content: @Composable RowScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), color = c.card, shadowElevation = 4.dp) {
        Box(contentAlignment = Alignment.Center) {
            Row(Modifier.widthIn(max = 760.dp).fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically, content = content)
        }
    }
}

@Composable internal fun JournalButton(
    c: JournalColors, text: String, icon: ImageVector?, modifier: Modifier = Modifier,
    primary: Boolean = true, enabled: Boolean = true, onClick: () -> Unit,
) {
    Button(onClick, modifier.heightIn(min = 54.dp), enabled = enabled, shape = RoundedCornerShape(17.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp), colors = ButtonDefaults.buttonColors(
            containerColor = if (primary) c.green else c.mint, contentColor = if (primary) c.onGreen else c.green)) {
        icon?.let { Icon(it, null, Modifier.size(22.dp)); Spacer(Modifier.width(6.dp)) }
        Text(text, fontSize = if (primary) 16.sp else 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 19.sp)
    }
}
