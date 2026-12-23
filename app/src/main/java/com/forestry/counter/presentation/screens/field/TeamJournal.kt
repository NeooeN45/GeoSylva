package com.forestry.counter.presentation.screens.field

import com.forestry.counter.domain.field.FieldBalance
import com.forestry.counter.domain.field.FieldEntry
import com.forestry.counter.domain.field.FieldEntryForm
import com.forestry.counter.domain.field.FieldEntryKind
import com.forestry.counter.domain.field.FieldPhoto
import com.forestry.counter.domain.field.FieldTarget
import com.forestry.counter.domain.field.FieldTargetKind
import com.forestry.counter.domain.repository.FieldAccess
import com.forestry.counter.domain.repository.FieldRepository
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.serialization.Serializable

/** Liaison fournie par le service d'habilitation. Aucun droit n'est déduit du métier. */
internal data class TeamJournalScope(
    val principal: String,
    val generation: Long,
    val organisation: UUID,
    val workspace: UUID,
    val team: UUID,
    val folder: UUID,
    val target: FieldTarget,
    val label: String,
)

/** Le transport doit contrôler de nouveau les droits et la génération au moment de publier. */
internal interface TeamJournalChannel {
    suspend fun authorized(target: FieldTarget): List<TeamJournalScope>
    suspend fun send(scope: TeamJournalScope, note: TeamJournalNote, photos: Map<String, ByteArray>): UUID
}

@Serializable
internal data class TeamJournalNote(
    val entryId: String,
    val category: String,
    val title: String,
    val text: String,
    val recordedAt: Long,
    val observed: String,
    val zone: String,
    val position: TeamPosition?,
    val photos: List<TeamPhoto>,
    val vehicle: String,
    val restriction: String,
    val activity: String?,
    val minutes: String,
    val equipment: String,
    val template: String?,
)

@Serializable
internal data class TeamPhoto(val id: String, val mime: String, val size: Int, val sha256: String)

@Serializable
internal data class TeamPosition(
    val latitude: Double, val longitude: Double, val source: String, val accuracy: Double?,
)

/** Liste fermée des champs transmis. Ni brouillon, ni version précédente, ni motif de correction. */
internal fun FieldEntry.teamJournalNote(photos: List<FieldPhoto>): TeamJournalNote {
    val value = form.validate(target)
    require(target.kind in setOf(FieldTargetKind.FOREST, FieldTargetKind.PARCEL, FieldTargetKind.PLOT))
    require(UUID.fromString(id).toString() == id && recordedAt >= 0)
    require(photos.map { it.id } == value.photoIds)
    val point = if (value.latitude.isBlank()) null else TeamPosition(
        FieldEntryForm.decimal(value.latitude).toDouble(),
        FieldEntryForm.decimal(value.longitude).toDouble(),
        value.locationSource,
        value.accuracyM.takeIf { it.isNotBlank() }?.let { FieldEntryForm.decimal(it).toDouble() },
    )
    val route = value.takeIf { it.kind == FieldEntryKind.ACCESS }
    val work = value.takeIf { it.kind == FieldEntryKind.ACTIVITY }
    return TeamJournalNote(
        id, value.kind.name, value.title, value.notes, recordedAt, value.observed, value.zone, point,
        photos.map { TeamPhoto(it.id, it.mime, it.bytes, it.sha256) },
        route?.vehicle.orEmpty(), route?.restriction.orEmpty(), work?.activity?.name,
        work?.durationMinutes.orEmpty(), work?.equipment.orEmpty(), value.journalTemplate?.name,
    )
}

internal class TeamJournalClient(private val repo: FieldRepository, private val channel: TeamJournalChannel) {
    private val seal = Any()

    /** Une seule confirmation par aperçu, propre à cette instance et à cette session. */
    class Preview internal constructor(
        private val token: Any,
        internal val access: FieldAccess,
        val scope: TeamJournalScope,
        internal val version: FieldEntry,
    ) {
        private val consumed = AtomicBoolean()
        val title get() = version.form.title
        val photoCount get() = version.form.photoIds.size
        val hasPrecisePoint get() = version.form.latitude.isNotBlank()
        internal fun consume(key: Any) = check(key === token && consumed.compareAndSet(false, true))
    }

    private suspend fun active(access: FieldAccess, scope: TeamJournalScope, id: String): FieldEntry {
        check(repo.isCurrent(access))
        require(scope.target.kind in setOf(FieldTargetKind.FOREST, FieldTargetKind.PARCEL, FieldTargetKind.PLOT))
        require(UUID.fromString(scope.principal).toString() == scope.principal)
        check(scope in channel.authorized(scope.target) && repo.isCurrent(access))
        val entries = repo.entries(scope.target, access).filter { it.target == scope.target }
        val entry = FieldBalance.active(entries).single { it.id == id }
        check(repo.isCurrent(access) && entry.author == scope.principal)
        val form = entry.form.validate(scope.target)
        return entry.copy(form = form.copy(photoIds = form.photoIds.toList()))
    }

    suspend fun preview(access: FieldAccess, scope: TeamJournalScope, entryId: String): Preview =
        Preview(seal, access, scope, active(access, scope, entryId))

    suspend fun confirm(preview: Preview): UUID {
        preview.consume(seal)
        val access = preview.access
        val scope = preview.scope
        val entry = preview.version
        check(active(access, scope, entry.id) == entry)
        val bytes = linkedMapOf<String, ByteArray>()
        val photos = entry.form.photoIds.map { id ->
            check(repo.isCurrent(access))
            val (photo, data) = repo.photo(id, scope.target, access)
            check(repo.isCurrent(access) && photo.id == id && data.size == photo.bytes)
            check(photo.bytes in 1..12 * 1024 * 1024 && photo.mime in setOf("image/jpeg", "image/png", "image/webp"))
            val copy = data.copyOf()
            val hash = MessageDigest.getInstance("SHA-256").digest(copy).joinToString("") { "%02x".format(it) }
            check(hash == photo.sha256)
            bytes[id] = copy
            photo
        }
        val note = entry.teamJournalNote(photos)
        check(active(access, scope, entry.id) == entry)
        return channel.send(scope, note, bytes)
    }
}
