package com.forestry.counter.presentation.screens.field

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.UUID

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardCapitalization

@Composable private fun Label(c: JournalColors, text: String) {
    Text(text, color = c.ink, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 5.dp))
}

@Composable internal fun PointSummary(
    vm: FieldJournalViewModel, workspace: TeamJournalWorkspace, c: JournalColors, point: JournalPoint, enlarge: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(point.symbol(), point.label, Modifier.background(point.color(), RoundedCornerShape(10.dp))
                    .padding(6.dp).size(20.dp), tint = Color.White)
                val status = point.shared?.status
                val fg = if (c.dark) c.ink else status.color()
                Row(Modifier.background(status.color().copy(alpha = if (c.dark) .45f else .10f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(status.icon(), null, Modifier.size(15.dp), tint = fg)
                    Text(point.status, color = fg, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 16.sp)
                }
            }
            Text(point.title, color = c.ink, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 21.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(point.team + if (point.location == null) " · Sans position" else " · " + point.label,
                color = c.sub, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        point.photos.firstOrNull()?.let { id ->
            TeamPhotoView(vm, workspace, point, id, Modifier.size(78.dp).clip(RoundedCornerShape(15.dp))
                .testTag("team_photo").clickable(onClick = enlarge), false)
        }
    }
}

@Composable private fun TeamPhotoView(
    vm: FieldJournalViewModel, workspace: TeamJournalWorkspace, point: JournalPoint, id: String,
    modifier: Modifier, large: Boolean,
) {
    val record = point.shared
    JournalImage(vm, id, if (large) 1600 else 340, modifier, scale = if (large)
        androidx.compose.ui.layout.ContentScale.Fit else androidx.compose.ui.layout.ContentScale.Crop,
        remoteKey = record?.let { it.scope to it.id }) {
        if (record == null) vm.photo(id) else workspace.attachment(record.scope, record.id, id)
    }
}

@Composable private fun StatusRow(
    c: JournalColors, active: Treatment?, all: Boolean, enabled: Boolean,
    onChange: (Treatment?) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        val choices = if (all) listOf(null) + Treatment.entries else Treatment.entries
        choices.forEach { status ->
            val selected = status == active
            Surface(onClick = { onChange(status) }, enabled = enabled, shape = RoundedCornerShape(13.dp),
                color = if (selected) c.mint else c.ground, contentColor = if (selected) c.green else c.ink,
                border = BorderStroke(1.dp, if (selected) c.green else c.line),
                modifier = Modifier.weight(1f).testTag("team_status_" + (status?.name ?: "ALL"))) {
                Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 3.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    if (!all) Icon(status.icon(), null, Modifier.padding(end = 4.dp).size(16.dp))
                    Text(status?.title ?: "Tous", fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable internal fun TeamJournalSheet(
    vm: FieldJournalViewModel, c: JournalColors, workspace: TeamJournalWorkspace, board: JournalBoard, title: String,
    panel: TeamPanel, point: JournalPoint?, points: List<JournalPoint>, filter: TeamFilter, busy: Boolean, failure: Boolean,
    apply: (TeamFilter) -> Unit, select: (JournalPoint) -> Unit, open: (TeamPanel?) -> Unit, close: () -> Unit,
    update: (TeamRecord, TeamAction) -> Unit, share: (JournalPoint, JournalGrant) -> Unit,
) {
    val record = point?.shared
    val grant = board.grants.singleOrNull { it.scope == record?.scope }
    val destinations = board.grants.filter { it.publish }
    var candidate by remember(board.grants) { mutableStateOf<UUID?>(null) }
    val destination = destinations.singleOrNull { it.scope.team == candidate }
    var applied by remember { mutableStateOf(filter) }
    var message by remember { mutableStateOf("") }
    val back = panel in listOf(TeamPanel.ASSIGN, TeamPanel.COMMENT, TeamPanel.PHOTO)
    val subtitle = when (panel) {
        TeamPanel.ASSIGN, TeamPanel.COMMENT, TeamPanel.PHOTO -> point?.title.orEmpty()
        TeamPanel.FOLLOW -> point?.team.orEmpty()
        else -> title
    }
    JournalSheet(c, panel.title, subtitle, { if (!busy) open(null) }, if (back) close else null,
        footer = if (panel in listOf(TeamPanel.ASSIGN, TeamPanel.PHOTO)) null else ({
            when (panel) {
                TeamPanel.FILTER -> {
                    JournalButton(c, "Réinitialiser", null, Modifier.weight(1f), false) { applied = TeamFilter() }
                    JournalButton(c, "Voir la carte", Icons.Outlined.Map, Modifier.weight(1f).testTag("team_apply")) { apply(applied) }
                }
                TeamPanel.SHARE -> {
                    JournalButton(c, "Annuler", null, Modifier.weight(1f), false, !busy) { close() }
                    JournalButton(c, "Partager", Icons.Outlined.Share, Modifier.weight(1f).testTag("team_send"),
                        enabled = !busy && destination != null && point?.local != null) {
                        if (destination != null && point != null) share(point, destination)
                    }
                }
                TeamPanel.FOLLOW -> {
                    JournalButton(c, "Carte", Icons.Outlined.Map, Modifier.weight(1f), false, !busy) { open(null) }
                    if (grant?.contribute == true) JournalButton(c, "Commenter", Icons.Outlined.Forum,
                        Modifier.weight(1f).testTag("team_comment"), enabled = !busy) { open(TeamPanel.COMMENT) }
                }
                TeamPanel.COMMENT -> {
                    JournalButton(c, "Annuler", null, Modifier.weight(1f), false, !busy) { close() }
                    JournalButton(c, "Ajouter", Icons.Outlined.Check, Modifier.weight(1f).testTag("team_submit"),
                        enabled = !busy && message.isNotBlank() && grant?.contribute == true) {
                        if (record != null) update(record, TeamAction.Comment(message.trim()))
                    }
                }
                TeamPanel.LEGEND -> JournalButton(c, "Compris", Icons.Outlined.Check, Modifier.fillMaxWidth()) { close() }
                TeamPanel.LIST -> JournalButton(c, "Filtres", Icons.Outlined.Tune, Modifier.fillMaxWidth()) { open(TeamPanel.FILTER) }
                else -> Unit
            }
        })) {
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (failure) Text("Action non confirmée. Vérifiez le suivi et les droits du dossier.", color = c.rust)
        if (panel == TeamPanel.LIST) {
            val available = points.filter(filter::matches)
            if (available.isEmpty()) Guidance(c, "Aucun constat pour ces critères.")
            androidx.compose.foundation.lazy.LazyColumn(verticalArrangement = Arrangement.spacedBy(7.dp),
                contentPadding = PaddingValues(vertical = 10.dp)) {
                items(available.size, key = { available[it].id }) { i ->
                    val item = available[i]
                    ChoiceRow(c, item.title, item.symbol(), item.id == point?.id, "team_item_" + item.id,
                        item.team + " · " + item.status + if (item.location == null) " · Sans position" else "") { select(item) }
                }
            }
        } else Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)) {
            when (panel) {
                TeamPanel.FILTER -> {
                    ChoiceRow(c, "Toutes les observations", Icons.Outlined.Layers, !applied.privateOnly && applied.team == null,
                        "team_all", "Mes notes et les dossiers autorisés") { applied = TeamFilter(status = applied.status) }
                    fun count(n: Int) = if (n == 1) "1 constat" else "$n constats"
                    ChoiceRow(c, "Mes notes privées", Icons.Outlined.Lock, applied.privateOnly,
                        "team_private", count(points.count { it.local != null })) { applied = TeamFilter(privateOnly = true) }
                    board.grants.forEach { g ->
                        ChoiceRow(c, g.scope.label, Icons.Outlined.Groups, applied.team == g.scope.team,
                            "team_scope_" + g.scope.team, count(points.count { it.shared?.scope == g.scope })) {
                            applied = applied.copy(team = g.scope.team, privateOnly = false)
                        }
                    }
                    Label(c, "Traitement")
                    StatusRow(c, applied.status, true, !applied.privateOnly) { applied = applied.copy(status = it) }
                }
                TeamPanel.FOLLOW, TeamPanel.SHARE -> if (point != null) {
                    PointSummary(vm, workspace, c, point) { open(TeamPanel.PHOTO) }
                    if (point.text.isNotBlank()) Text(point.text, color = c.ink)
                    if (point.observation.isNotBlank()) Text(point.observation, color = c.sub, fontSize = 13.sp)
                    if (panel == TeamPanel.SHARE) {
                        Label(c, "Équipe du dossier")
                        destinations.forEach { g ->
                            ChoiceRow(c, g.scope.label, Icons.Outlined.Groups, destination == g, "team_dest_" + g.scope.team,
                                "Membres habilités uniquement") { if (!busy) candidate = g.scope.team }
                        }
                        Label(c, "Éléments partagés")
                        Text("Texte, catégorie et dates du constat", color = c.ink, fontSize = 14.sp)
                        val form = point.local?.form
                        if (form != null) {
                            listOf(form.vehicle, form.restriction, form.activity?.name.orEmpty(), form.durationMinutes, form.equipment)
                                .filter(String::isNotBlank).forEach { Text(it, color = c.sub, fontSize = 14.sp) }
                        }
                        if (point.photos.isNotEmpty()) Text(if (point.photos.size == 1) "1 photo jointe" else
                            point.photos.size.toString() + " photos jointes", color = c.ink, fontSize = 14.sp)
                        point.location?.let {
                            Text("Position précise · " + it.latitude + " / " + it.longitude, color = c.ink, fontSize = 14.sp)
                        }
                        Guidance(c, "Seule cette version sera visible. Les corrections suivantes resteront privées jusqu’à un nouveau partage.")
                    } else if (record != null && grant != null) {
                        val person = grant.members.firstOrNull { it.id == record.assigned }
                        Label(c, "Responsable")
                        if (grant.assign) ChoiceRow(c, person?.name ?: "Non attribué", Icons.Outlined.Person, false,
                            "team_assign", grant.scope.label) { open(TeamPanel.ASSIGN) }
                        else Text(person?.name ?: "Non attribué")
                        Label(c, "Traitement")
                        StatusRow(c, record.status, false, grant.contribute && !busy) {
                            if (it != null && it != record.status) update(record, TeamAction.Treat(it))
                        }
                        Label(c, "Commentaires · " + record.comments.size)
                        record.comments.asReversed().forEach { comment ->
                            Column(Modifier.fillMaxWidth().background(c.ground, RoundedCornerShape(16.dp)).padding(14.dp)) {
                                Text(comment.by, fontWeight = FontWeight.Bold, color = c.green, fontSize = 14.sp)
                                Text(comment.text, color = c.ink, fontSize = 15.sp)
                            }
                        }
                    }
                }
                TeamPanel.ASSIGN -> if (record != null && grant?.assign == true) {
                    grant.members.forEach { person ->
                        ChoiceRow(c, person.name, Icons.Outlined.Person, record.assigned == person.id, "team_person_" + person.id,
                            grant.scope.label) { if (!busy) update(record, TeamAction.Assign(person.id)) }
                    }
                    ChoiceRow(c, "Non attribué", Icons.Outlined.Groups, record.assigned == null, "team_unassign",
                        "Disponible pour l’équipe") { if (!busy) update(record, TeamAction.Assign(null)) }
                    Guidance(c, "Seuls les membres autorisés du dossier sont proposés.")
                }
                TeamPanel.COMMENT -> {
                    Label(c, "Message à l’équipe")
                    OutlinedTextField(message, { message = it.take(800) }, Modifier.fillMaxWidth().testTag("team_message"),
                        minLines = 3, maxLines = 5, enabled = !busy && grant?.contribute == true, shape = RoundedCornerShape(16.dp),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        placeholder = { Text("Indiquer l’intervention ou une difficulté…") })
                    Guidance(c, "Le commentaire s’ajoute au suivi sans modifier le constat initial.")
                }
                TeamPanel.PHOTO -> if (point != null) point.photos.forEach { id ->
                    TeamPhotoView(vm, workspace, point, id, Modifier.fillMaxWidth().height(330.dp), true)
                }
                TeamPanel.LEGEND -> {
                    Label(c, "Type de constat")
                    JournalPreset.entries.forEach { preset ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(preset.journalIcon(), null, Modifier.size(23.dp), c.green)
                            Text(preset.title, color = c.ink)
                        }
                    }
                    Label(c, "État du traitement")
                    (Treatment.entries + null).forEach { t ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(t.icon(), null, tint = if (c.dark) c.green else t.color())
                            Text(t?.title ?: "Privé")
                        }
                    }
                    Guidance(c, "Le cadenas désigne une note privée. Les constats sans position restent dans la liste.")
                }
                else -> Unit
            }
        }
    }
}
