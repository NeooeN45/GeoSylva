package com.forestry.counter.data.repository

import com.forestry.counter.data.local.dao.PlacetteDao
import com.forestry.counter.data.local.dao.RipisylveDao
import com.forestry.counter.data.local.entity.RipisylveVisitEntity
import com.forestry.counter.data.sync.hierarchy.BusinessReadAccess
import com.forestry.counter.domain.usecase.ripisylve.RipisylveSurvey
import com.forestry.counter.domain.usecase.ripisylve.RipisylveSurveyEngine
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

/** L'absence de décodage rend une archive indisponible, jamais modifiable comme fiche vide. */
internal data class RipisylveVisit(
    val parcel: String,
    val id: String = UUID.randomUUID().toString(),
    val survey: RipisylveSurvey = RipisylveSurvey(),
    val version: Long = 0, val updatedAt: Long = 0, val closed: Boolean = false, val readable: Boolean = true
)

internal class RipisylveVisitStore(
    private val dao: RipisylveDao, private val parents: PlacetteDao, private val access: BusinessReadAccess
) {
    private val json = Json { encodeDefaults = true }
    private fun decode(row: RipisylveVisitEntity): RipisylveVisit {
        val s = runCatching { json.decodeFromString<RipisylveSurvey>(row.surveyJson) }.getOrNull()?.takeIf {
            it.error() == null && (!row.closed || RipisylveSurveyEngine.evaluate(it).total != null)
        }
        return RipisylveVisit(row.parcelleId, row.id, s ?: RipisylveSurvey(), row.version, row.updatedAt, row.closed, s != null)
    }

    fun history(parcel: String) = access.observe(dao.visits(parcel), emptyList()) { rows, rights ->
        if (access.canReadParcelle(parcel, rights)) rows else emptyList()
    }.map { rows -> rows.map(::decode) }

    /** Le droit, la fiche d'origine et sa version sont contrôlés dans la transaction d'écriture. */
    private suspend fun write(
        visit: RipisylveVisit, validSession: () -> Boolean, action: suspend (RipisylveVisit?) -> Unit
    ) {
        require(visit.id.isNotBlank() && visit.parcel.isNotBlank() && visit.readable)
        val token = access.capture()
        fun allowed() = validSession() && access.canReadParcelle(visit.parcel, token)
        check(allowed())
        parents.withPlacetteCreationTransaction {
            check(allowed() && access.revalidate(token))
            check(parents.getLiveParentForCreation(visit.parcel) != null)
            check(parents.getLinkedAccountsForCreation(visit.parcel).all { it == token.accountId })
            val row = dao.readVisit(visit.id)
            if (row == null) check(visit.version == 0L)
            else check(row.parcelleId == visit.parcel && row.version == visit.version && row.deletedAt == null)
            val old = row?.let(::decode)
            check(old?.readable != false)
            action(old)
            check(allowed() && access.revalidate(token))
        }
    }

    suspend fun save(visit: RipisylveVisit, close: Boolean, validSession: () -> Boolean): RipisylveVisit {
        val s = visit.survey
        require(!visit.closed && s.error() == null && s != RipisylveSurvey())
        require(!close || RipisylveSurveyEngine.evaluate(s).total != null)
        val next = visit.copy(updatedAt = System.currentTimeMillis(), version = visit.version + 1, closed = close)
        val row = RipisylveVisitEntity(next.id, next.parcel, next.updatedAt, next.closed, next.version, json.encodeToString(s))
        write(visit, validSession) { old ->
            if (old == null) dao.insertVisit(row) else {
                check(!old.closed)
                check(!old.survey.hasObservations || old.survey.rive.isEmpty() || old.survey.rive == s.rive)
                check(dao.updateVisit(row) == 1)
            }
        }
        return next
    }

    suspend fun remove(visit: RipisylveVisit, validSession: () -> Boolean) = write(visit, validSession) { old ->
        check(old != null && dao.archiveVisit(visit.id, System.currentTimeMillis()) == 1)
    }
}
