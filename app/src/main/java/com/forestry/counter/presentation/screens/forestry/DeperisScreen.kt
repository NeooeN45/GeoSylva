package com.forestry.counter.presentation.screens.forestry

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.forestry.counter.R
import com.forestry.counter.data.local.ForestryDatabase
import com.forestry.counter.data.repository.DeperisRepository
import com.forestry.counter.data.repository.DeperisSpecies
import com.forestry.counter.data.repository.DeperisSurvey
import com.forestry.counter.data.sync.hierarchy.BusinessReadAccess
import com.forestry.counter.domain.diagnostic.*
import com.forestry.counter.domain.model.Essence
import com.forestry.counter.presentation.components.SurveyTone
import com.forestry.counter.presentation.components.colors
import com.quintessences.geosylva.cartography.ui.dialog.GeoContextDialog
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogConfirmButton
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogDismissButton
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogKind
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

@Composable
internal fun DeperisScreen(
    parcelId: String, plotId: String, database: ForestryDatabase,
    access: BusinessReadAccess, back: () -> Unit,
) {
    val repository = remember(parcelId, plotId, database, access) { DeperisRepository(database, access, parcelId, plotId) }
    val stream = remember(repository) { repository.survey.catch { emit(DeperisSurvey()) } }
    val state by stream.collectAsStateWithLifecycle(initialValue = null)
    val data = state
    val token = data?.access
    if (data == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    else if (token == null || !repository.readable(token)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            TextButton(onClick = back) { Text(stringResource(R.string.deperis_unavailable)) }
        }
    } else key(parcelId, plotId, token.accountId, token.sessionGeneration, token.ownershipEpoch) {
        DeperisVisit(data, back, { repository.photo(token, it) },
            { seal, close -> repository.verifiedVisit(token, seal, close) }, { repository.readable(token) }
        ) { visit, tag, species, mb, loss, prior, picture, position ->
            repository.record(token, visit, tag, species, mb, loss, prior, picture, position)
        }
    }
}

internal typealias SaveCrown = suspend (String, String, DeperisSpecies, Int, Int, DeperisRecord?, ByteArray?, CrownPosition?) -> Unit

internal val forestGreen: Color @Composable get() = if (MaterialTheme.colorScheme.surface.luminance() > 0.5f)
    Color(0xFF10523F) else MaterialTheme.colorScheme.primary

@Composable
internal fun DeperisVisit(
    data: DeperisSurvey, back: () -> Unit, loadPhoto: suspend (DeperisRecord) -> ByteArray,
    verify: suspend (DeperisSeal, Boolean) -> Unit, readable: () -> Boolean, save: SaveCrown,
) {
    var page by rememberSaveable { mutableStateOf("entry") }
    var guide by remember { mutableStateOf(false) }
    var visit by rememberSaveable { mutableStateOf(data.records.firstOrNull()?.tree?.visitId ?: UUID.randomUUID().toString()) }
    val visits = remember(data.records) { data.records.groupBy { it.tree.visitId } }
    val current = visits[visit].orEmpty()
    val snackbar = remember { SnackbarHostState() }
    var selected by remember(visit) { mutableStateOf<DeperisRecord?>(null) }
    val stateHolder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val seal = data.closed[visit]
    val summary = page == "summary" || (page == "entry" && seal != null)
    fun goBack() {
        when {
            page == "map" -> { selected = null; page = "summary" }
            page == "entry" || (summary && seal != null) -> back()
            else -> page = "entry"
        }
    }
    fun openMap() {
        selected = current.firstOrNull { it.position != null }
        page = "map"
    }
    BackHandler(enabled = page != "entry") { goBack() }
    if (page == "map") {
        DeperisMap(current, data.shape, seal?.scope ?: data.scope, loadPhoto, selected,
            { selected = it }, { page = "summary" }, ::goBack)
        return
    }
    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).imePadding().padding(horizontal = 10.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = ::goBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.deperis_back))
                }
                Text(if (summary) stringResource(R.string.dep_visit) else "DEPERIS",
                    Modifier.weight(1f), fontSize = if (summary) 22.sp else 26.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = { page = if (page == "history") "entry" else "history" }) {
                    Icon(Icons.Outlined.History, stringResource(R.string.deperis_previous), Modifier.size(27.dp))
                }
                IconButton(onClick = { if (summary) openMap() else guide = true }) {
                    if (summary) Icon(Icons.Outlined.Map, stringResource(R.string.dep_map))
                    else Icon(Icons.AutoMirrored.Outlined.HelpOutline, stringResource(R.string.deperis_scale), Modifier.size(26.dp))
                }
            }
            if (summary || page == "history") Text(seal?.scope ?: data.scope, Modifier.padding(6.dp), fontWeight = FontWeight.Medium)
            if (data.unreadable > 0) Text(stringResource(R.string.deperis_incomplete), color = MaterialTheme.colorScheme.error)
            if (summary) {
                DeperisSummaryPage(current, seal, data.scope, data.unreadable == 0, snackbar,
                    verify, readable, loadPhoto, selected, { selected = it }, ::openMap,
                    { page = "entry" }, { visit = UUID.randomUUID().toString(); page = "entry" })
            } else if (page == "entry") {
                stateHolder.SaveableStateProvider(visit) {
                    DeperisTreeForm(data, visit, current, snackbar, save, { guide = true }, { page = "summary" })
                }
            } else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item {
                    Text(stringResource(R.string.deperis_previous),
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                item {
                    OutlinedButton(onClick = { visit = UUID.randomUUID().toString(); page = "entry" },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text(stringResource(R.string.deperis_visit)) }
                }
                items(visits.keys.toList(), key = { it }) { id ->
                    DeperisVisitSummary(visits.getValue(id), id in data.closed) {
                        visit = id
                        page = if (id in data.closed) "summary" else "entry"
                    }
                }
                item { Text(stringResource(R.string.deperis_source), style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
    if (guide) GeoContextDialog(
        kind = GeoDialogKind.INFO,
        bodyOwnsScroll = true,
        onDismissRequest = { guide = false },
        title = { Text(stringResource(R.string.deperis_scale)) },
        text = { Text(stringResource(R.string.deperis_scope) + "\n\n" + stringResource(R.string.deperis_instructions) +
            "\n\n" + stringResource(R.string.deperis_source), Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { GeoDialogConfirmButton(onClick = { guide = false }) { Text(stringResource(R.string.close)) } })
}

@Composable
private fun DeperisTreeForm(
    data: DeperisSurvey, visit: String, current: List<DeperisRecord>,
    snackbar: SnackbarHostState, save: SaveCrown, guide: () -> Unit, summary: () -> Unit,
) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    var picker by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf(false) }
    var code by rememberSaveable { mutableStateOf(current.firstOrNull()?.speciesCode) }
    var tag by rememberSaveable { mutableStateOf(current.firstOrNull()?.tree?.tag?.let(::nextTreeTag).orEmpty()) }
    val species = data.species.singleOrNull { it.code == code }
    val prior = data.records.firstOrNull { it.tree.visitId != visit && it.speciesCode == code &&
        it.tree.tag.equals(tag.trim(), true) }?.takeUnless { it.tree.grade == DeperisGrade.MORT }
    var link by remember(prior) { mutableStateOf(false) }
    var mb by rememberSaveable(code) { mutableStateOf<Int?>(null) }
    var loss by rememberSaveable(code) { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    var photo by rememberSaveable { mutableStateOf<String?>(null) }
    var position by remember { mutableStateOf<CrownPosition?>(null) }
    val grade = Deperis.grade(mb, loss)
    var deadConfirmed by remember(grade) { mutableStateOf(false) }
    val duplicate = current.any { it.tree.tag.equals(tag.trim(), ignoreCase = true) }
    val images by produceState<Map<String, EssencePhoto>>(emptyMap(), context.assets) {
        value = chargerPhotosEssences(context.assets)
    }
    val light = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val panel = if (light) Color.White else MaterialTheme.colorScheme.surfaceContainer
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.fillMaxSize().verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CrownLocation(data.scope, position, !busy) { position = it }
        DeperisPhoto(photo, current.size, !busy) { photo = it }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(onClick = { edit = true }, enabled = !busy, color = panel, shadowElevation = 3.dp, shape = shape,
                modifier = Modifier.weight(0.31f).heightIn(min = 70.dp).fillMaxHeight()) {
                Column(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalArrangement = Arrangement.Center) {
                    Text(stringResource(R.string.dep_tag), style = MaterialTheme.typography.bodyMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tag.ifEmpty { "—" }, Modifier.weight(1f), fontSize = 21.sp, fontWeight = FontWeight.Bold)
                        Icon(Icons.Outlined.Edit, null, Modifier.size(19.dp), tint = forestGreen)
                    }
                }
            }
            Surface(onClick = { picker = true }, enabled = !busy, color = panel, shadowElevation = 3.dp, shape = shape,
                modifier = Modifier.weight(0.69f).heightIn(min = 70.dp).fillMaxHeight()) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalArrangement = Arrangement.Center) {
                    Text(stringResource(R.string.dep_species), style = MaterialTheme.typography.bodyMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        code?.let(images::get)?.let {
                            AsyncImage(it.uri, null, modifier = Modifier.size(34.dp))
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(species?.name ?: stringResource(R.string.deperis_species), Modifier.weight(1f),
                            fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Icon(Icons.Outlined.ExpandMore, null, tint = forestGreen)
                    }
                }
            }
        }
        if (duplicate) Text(stringResource(R.string.deperis_duplicate), color = MaterialTheme.colorScheme.error)
        if (prior != null && !duplicate) Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(link, { link = it }, enabled = !busy)
            Text(stringResource(R.string.dep_link, formatSynthesisDate(prior.observedAt)))
        }
        Surface(color = panel, shape = shape, shadowElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                CrownScore(stringResource(R.string.dep_mb), "MB", mb, !busy && species != null) { mb = it }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val needles = species?.criterion == DeperisCriterion.MA
                CrownScore(stringResource(if (needles) R.string.dep_ma else R.string.dep_mr),
                    species?.criterion?.name ?: "MR / MA", loss, !busy && species != null) { loss = it }
                CrownResult(grade, guide)
                if (grade == DeperisGrade.MORT) Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(deadConfirmed, { deadConfirmed = it })
                    Text(stringResource(R.string.deperis_confirm_dead))
                }
            }
        }
        Button(onClick = {
            if (busy || species == null || grade == null) return@Button
            val branches = mb ?: return@Button
            val deficit = loss ?: return@Button
            val id = tag.trim()
            val file = photo?.let { crownFile(context.cacheDir, it) }
            val previous = prior?.takeIf { link }
            busy = true
            focus.clearFocus()
            scope.launch {
                val message = try {
                    save(visit, id, species, branches, deficit, previous, file?.let { readCrown(it) }, position)
                    file?.delete()
                    photo = null
                    position = null
                    tag = nextTreeTag(id).orEmpty()
                    mb = null
                    loss = null
                    link = false
                    scroll.scrollTo(0)
                    R.string.deperis_saved
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    if (file != null && !file.exists()) photo = null
                    R.string.deperis_error
                } finally {
                    busy = false
                }
                snackbar.currentSnackbarData?.dismiss()
                snackbar.showSnackbar(context.getString(message))
            }
        }, enabled = !busy && !duplicate && tag.isNotBlank() && grade != null && species != null &&
            (grade != DeperisGrade.MORT || deadConfirmed), modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
            shape = shape, colors = ButtonDefaults.buttonColors(containerColor = forestGreen),
            contentPadding = PaddingValues(horizontal = 13.dp, vertical = 8.dp)) {
            Text(stringResource(R.string.dep_save), fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f, false))
            Spacer(Modifier.width(8.dp))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null)
        }
        TextButton(summary, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !busy) {
            Icon(Icons.AutoMirrored.Filled.List, null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.dep_summary), fontWeight = FontWeight.Bold, fontSize = 17.sp)
        }
    }
    if (edit) {
        var input by remember { mutableStateOf(tag) }
        GeoContextDialog(
            kind = GeoDialogKind.EDIT,
            onDismissRequest = { edit = false }, title = { Text(stringResource(R.string.deperis_reference)) },
            text = { OutlinedTextField(input, { if (it.length <= 48) input = it }, singleLine = true) },
            confirmButton = { GeoDialogConfirmButton({ tag = input.trim(); edit = false }, enabled = input.isNotBlank()) { Text(stringResource(R.string.validate)) } },
            dismissButton = { GeoDialogDismissButton({ edit = false }) { Text(stringResource(R.string.cancel)) } })
    }
    if (picker) EssenceSelectionSheet(stringResource(R.string.deperis_species),
        candidates = remember(data.species) { data.species.map {
            Essence(it.code, it.name, if (it.criterion == DeperisCriterion.MA) "Résineux" else "Feuillu", null)
        } },
        onDismiss = { picker = false }, onSelect = { code = it; picker = false })
}

@Composable
private fun CrownScore(title: String, abbreviation: String, value: Int?, enabled: Boolean, onChoose: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(abbreviation, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = if (maxWidth < 318.dp || LocalDensity.current.fontScale > 1.4f) 3 else 6
            val light = MaterialTheme.colorScheme.surface.luminance() > 0.5f
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                (0..5).chunked(columns).forEach { group ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        group.forEach { score ->
                            val active = score == value
                            val description = stringResource(R.string.deperis_select_score, "$title · $abbreviation", score)
                            Surface(modifier = Modifier.weight(1f).heightIn(min = 50.dp)
                                .selectable(active, enabled, Role.RadioButton) { onChoose(score) }
                                .semantics { contentDescription = description },
                                color = if (active) forestGreen else if (light) Color(0xFFE7EAE1) else MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                shape = RoundedCornerShape(14.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(score.toString(), fontSize = 22.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CrownResult(grade: DeperisGrade?, guide: () -> Unit) {
    val light = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val tone = when (grade) {
        null -> SurveyTone.INVENTORY
        DeperisGrade.A, DeperisGrade.B -> SurveyTone.FOREST
        DeperisGrade.C, DeperisGrade.D -> SurveyTone.AMBER
        else -> SurveyTone.DANGER
    }
    val colors = tone.colors()
    val amber = light && grade == DeperisGrade.D
    val accent = if (amber) Color(0xFFA84608) else colors.second
    val label = when (grade) {
        null -> R.string.dep_wait
        DeperisGrade.A, DeperisGrade.B -> R.string.dep_low
        DeperisGrade.C -> R.string.dep_mid
        DeperisGrade.D -> R.string.dep_degraded
        DeperisGrade.E, DeperisGrade.F -> R.string.dep_severe
        DeperisGrade.MORT -> R.string.deperis_dead
    }
    Surface(shape = RoundedCornerShape(15.dp), color = if (amber) Color(0xFFFFE7CC) else colors.first,
        contentColor = if (amber) Color(0xFF582100) else colors.second) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (grade != null) {
                Surface(shape = CircleShape, color = accent, contentColor = if (light) Color.White else Color.Black) {
                    Box(Modifier.sizeIn(minWidth = 40.dp, minHeight = 40.dp), contentAlignment = Alignment.Center) {
                        Text(grade.name.take(1), fontWeight = FontWeight.Bold, fontSize = 23.sp)
                    }
                }
                Spacer(Modifier.width(8.dp))
            }
            Text(stringResource(label), Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            OutlinedButton(onClick = guide, shape = RoundedCornerShape(13.dp),
                border = BorderStroke(1.dp, forestGreen), colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = MaterialTheme.colorScheme.surface, contentColor = forestGreen),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)) {
                Icon(Icons.AutoMirrored.Outlined.MenuBook, null, Modifier.size(19.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.dep_scale), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
internal fun gradeLabel(grade: DeperisGrade) = if (grade == DeperisGrade.MORT) stringResource(R.string.deperis_dead)
    else stringResource(R.string.deperis_grade, grade.name)

@Composable
private fun DeperisVisitSummary(rows: List<DeperisRecord>, closed: Boolean, resume: () -> Unit) {
    val summary = Deperis.summary(rows.map { it.tree.grade })
    val colors = SurveyTone.INVENTORY.colors()
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = colors.first, contentColor = colors.second) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.deperis_visit_detail, formatSynthesisDate(rows.last().observedAt)), fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.deperis_summary, summary.living, summary.dead))
            summary.degradedPercent?.let { percent ->
                Text(stringResource(R.string.deperis_degraded, summary.degraded, summary.living, formatSynthesisNumber(percent, 1)))
                Text(stringResource(R.string.deperis_severe, summary.severelyDegraded))
            }
            Text(stringResource(R.string.deperis_scope_limit), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = resume) { Text(stringResource(if (closed) R.string.dep_closed else R.string.deperis_resume)) }
        }
    }
}
