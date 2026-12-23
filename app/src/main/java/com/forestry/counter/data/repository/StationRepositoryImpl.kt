package com.forestry.counter.data.repository

import com.forestry.counter.data.local.dao.PlacetteDao
import com.forestry.counter.data.local.dao.StationDao
import com.forestry.counter.data.local.entity.StationEntity
import com.forestry.counter.data.service.MetadataService
import com.forestry.counter.data.sync.hierarchy.BusinessReadAccess
import com.forestry.counter.domain.model.station.StationObservation
import com.forestry.counter.domain.repository.StationRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class StationRepositoryImpl(
    private val dao: StationDao,
    private val metadataService: MetadataService,
    private val parents: PlacetteDao,
    private val access: BusinessReadAccess,
    private val capture: (String?) -> (() -> Boolean)
) : StationRepository {
    private fun visible(source: Flow<List<StationEntity>>) =
        access.observe(source, emptyList()) { rows, rights ->
            rows.filter { access.canReadParcelle(it.parcelleId,rights) }
        }.map { rows -> rows.map { it.toDomain() } }

    override fun getByParcelle(parcelleId: String) = visible(dao.getByParcelle(parcelleId))
    override fun getAll() = visible(dao.getAll())
    override fun getById(id: String): Flow<StationObservation?> =
        access.observe(dao.getById(id),null) { row, rights ->
            row?.takeIf { access.canReadParcelle(it.parcelleId,rights) }
        }.map { it?.toDomain() }

    private suspend fun write(obs: StationObservation, block: suspend (StationEntity?) -> Unit) {
        val account = metadataService.currentAccountId()
        val current = capture(account)
        check(current() && access.canReadParcelle(obs.parcelleId))
        parents.withPlacetteCreationTransaction {
            check(parents.getLiveParentForCreation(obs.parcelleId) != null)
            check(parents.getLinkedAccountsForCreation(obs.parcelleId).all { it == account })
            val old = dao.readNow(obs.id)
            check(old == null || (old.parcelleId == obs.parcelleId && old.deletedAt == null && old.version == obs.version))
            check(current())
            block(old)
            check(current() && account == metadataService.currentAccountId())
        }
    }

    override suspend fun save(obs: StationObservation): StationObservation {
        var saved = obs
        require(obs.id.isNotBlank() && obs.deletedAt == null && !obs.surveyUnreadable)
        val survey = requireNotNull(obs.survey)
        require(survey.schema == 2 && survey.error() == null && (obs.isDraft || survey.ready))
        write(obs) { old ->
            val enriched = if (old == null) {
                check(obs.auteur == null)
                metadataService.enrichForCreate(obs)
            } else {
                val previous = old.toDomain()
                check(old.isDraft && previous.survey != null && previous.survey.point?.key == survey.point?.key)
                check(obs.auteur != null)
                metadataService.enrichForUpdate(obs, old.version)
            }
            dao.insert(StationEntity.fromDomain(enriched))
            saved = enriched
        }
        return saved
    }

    override suspend fun delete(obs: StationObservation) = write(obs) {
        check(it != null)
        dao.deleteById(obs.id,System.currentTimeMillis())
    }

    override suspend fun deleteById(id: String) {
        dao.readNow(id)?.takeIf { it.deletedAt == null }?.let { delete(it.toDomain()) }
    }
}
