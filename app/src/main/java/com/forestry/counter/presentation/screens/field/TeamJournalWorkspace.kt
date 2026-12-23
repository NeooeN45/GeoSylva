package com.forestry.counter.presentation.screens.field

import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forestry.counter.domain.field.*
import com.quintessences.geosylva.cartography.mapbox.MapCoordinate
import com.quintessences.geosylva.cartography.mapbox.MapOverlayScene
import java.util.UUID
import kotlinx.coroutines.flow.StateFlow

internal data class PendingJournalShare(val client: TeamJournalClient, val preview: TeamJournalClient.Preview)

internal enum class Treatment(val title: String) {
    OPEN("À traiter"), DOING("En cours"), DONE("Traité")
}

internal data class TeamMember(val id: UUID, val name: String)
internal data class JournalGrant(
    val scope: TeamJournalScope, val publish: Boolean, val contribute: Boolean, val assign: Boolean,
    val members: List<TeamMember>,
)
internal data class TeamComment(val by: String, val text: String)
internal data class TeamRecord(
    val scope: TeamJournalScope, val id: UUID, val revision: Int, val note: TeamJournalNote,
    val author: String, val status: Treatment = Treatment.OPEN, val assigned: UUID? = null,
    val comments: List<TeamComment> = emptyList(),
)
internal sealed interface TeamAction {
    data class Assign(val member: UUID?) : TeamAction
    data class Comment(val message: String) : TeamAction
    data class Treat(val status: Treatment) : TeamAction
}

internal data class JournalBoard(
    val principal: String, val generation: Long, val grants: List<JournalGrant>, val records: List<TeamRecord>,
    val outline: MapOverlayScene = MapOverlayScene.Empty,
) {
    fun forTarget(account: String?, target: FieldTarget): JournalBoard? {
        if (account == null || principal != account || grants.isEmpty()) return null
        // Une seule liaison canonique pour ce lieu. Une réponse ambiguë est refusée en bloc.
        if (grants.any { it.scope.target != target || it.scope.principal != principal || it.scope.generation != generation }) return null
        val first = grants.first().scope
        if (grants.any { it.scope.organisation != first.organisation || it.scope.workspace != first.workspace ||
                it.scope.folder != first.folder || it.members.distinctBy { m -> m.id }.size != it.members.size }) return null
        val allowed = grants.map { it.scope }.toSet()
        if (grants.distinctBy { it.scope.team }.size != grants.size ||
            records.any { it.scope !in allowed } || records.distinctBy { it.id }.size != records.size) return null
        return this
    }
}

/** L'adaptateur doit émettre null dès révocation ou expiration. Jamais de repli sur le carnet personnel. */
internal interface TeamJournalWorkspace : TeamJournalChannel {
    fun board(target: FieldTarget): StateFlow<JournalBoard?>
    suspend fun update(scope: TeamJournalScope, id: UUID, expected: Int, change: TeamAction)
    suspend fun attachment(scope: TeamJournalScope, id: UUID, photoId: String): ByteArray
}

// Aucun compte local ni choix de métier n'active cette capacité.
internal val LocalTeamJournal = staticCompositionLocalOf<TeamJournalWorkspace?> { null }

@Composable internal fun journalBoard(service: TeamJournalWorkspace, vm: FieldJournalViewModel): JournalBoard? {
    val flow = remember(service, vm.target) { service.board(vm.target) }
    val current by flow.collectAsStateWithLifecycle()
    return current?.forTarget(vm.journalAccount(), vm.target)
}

internal data class JournalPoint(
    val id: String, val title: String, val text: String, val kind: FieldEntryKind, val preset: JournalPreset?,
    val location: MapCoordinate?, val photos: List<String>, val observation: String,
    val local: FieldEntry? = null, val shared: TeamRecord? = null,
) {
    val team get() = shared?.scope?.label ?: "Mes notes privées"
    val status get() = shared?.status?.title ?: "Privé"
    val label get() = preset?.title ?: kind.shortTitle()
}

internal fun JournalBoard.points(entries: List<FieldEntry>): List<JournalPoint> {
    val remote = records.map { item ->
        val n = item.note
        JournalPoint(item.id.toString(), n.title, n.text, FieldEntryKind.valueOf(n.category),
            JournalPreset.entries.firstOrNull { it.name == n.template },
            n.position?.let { MapCoordinate(it.longitude, it.latitude) }, n.photos.map { it.id }, n.observed, shared = item)
    }
    val sent = records.filter { it.author == principal }.map { it.note.entryId }.toSet()
    val own = FieldBalance.active(entries.filter { it.target == grants.first().scope.target })
        .filter { it.author == principal && it.id !in sent }
        .map { row ->
            val f = row.form
            val point = if (!f.hasPoint()) null else MapCoordinate(
                FieldEntryForm.decimal(f.longitude).toDouble(), FieldEntryForm.decimal(f.latitude).toDouble())
            JournalPoint("local-" + row.id, f.title, f.notes, f.kind, f.preset(), point,
                f.photoIds, f.observed, local = row)
        }
    return remote + own
}

internal data class TeamFilter(val team: UUID? = null, val privateOnly: Boolean = false, val status: Treatment? = null) {
    fun matches(point: JournalPoint) = (team == null || point.shared?.scope?.team == team) &&
        (!privateOnly || point.shared == null) && (status == null || point.shared?.status == status)
}

internal fun JournalBoard.authorize(record: TeamRecord, action: TeamAction): Boolean {
    if (records.none { it == record }) return false
    val grant = grants.singleOrNull { it.scope == record.scope } ?: return false
    return when (action) {
        is TeamAction.Assign -> grant.assign && (action.member == null || grant.members.any { it.id == action.member })
        is TeamAction.Comment -> grant.contribute && action.message.isNotBlank() && action.message.length <= 800
        is TeamAction.Treat -> grant.contribute && action.status != record.status
    }
}
