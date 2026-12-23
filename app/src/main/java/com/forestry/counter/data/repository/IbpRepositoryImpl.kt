package com.forestry.counter.data.repository

import com.forestry.counter.data.local.dao.IbpEvaluationDao
import com.forestry.counter.data.local.dao.PlacetteDao
import com.forestry.counter.data.service.MetadataService
import com.forestry.counter.data.sync.hierarchy.BusinessReadAccess
import com.forestry.counter.data.local.entity.IbpEvaluationEntity
import com.forestry.counter.domain.model.IbpAnswers
import com.forestry.counter.domain.model.IbpEvaluation
import com.forestry.counter.domain.model.IbpGrowthConditions
import com.forestry.counter.domain.model.IbpMode
import com.forestry.counter.domain.repository.IbpRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
private val answersSerializer = IbpAnswers.serializer()

private fun IbpEvaluationEntity.toDomain(): IbpEvaluation {
    val rawAnswers = runCatching { json.decodeFromString(answersSerializer, answersJson) }
        .getOrElse { IbpAnswers.unreadableHistory() }
    val answers = rawAnswers.lectureTerrain()
    val conditions = runCatching { IbpGrowthConditions.valueOf(growthConditions) }.getOrElse { IbpGrowthConditions.LOWLAND }
    val mode = runCatching { IbpMode.valueOf(ibpMode) }.getOrElse { IbpMode.COMPLET }
    return IbpEvaluation(
        id = id,
        placetteId = placetteId,
        parcelleId = parcelleId,
        observationDate = observationDate,
        createdAt = createdAt,
        updatedAt = updatedAt,
        evaluatorName = evaluatorName,
        answers = answers,
        globalNote = globalNote,
        growthConditions = conditions,
        ibpMode = mode,
        latitude = latitude,
        longitude = longitude
    )
}

private fun IbpEvaluation.toEntity(): IbpEvaluationEntity = IbpEvaluationEntity(
    id = id,
    placetteId = placetteId,
    parcelleId = parcelleId,
    observationDate = observationDate,
    createdAt = createdAt,
    updatedAt = updatedAt,
    evaluatorName = evaluatorName,
    answersJson = json.encodeToString(answersSerializer, answers),
    globalNote = globalNote,
    growthConditions = growthConditions.name,
    ibpMode = ibpMode.name,
    latitude = latitude,
    longitude = longitude
)

class IbpRepositoryImpl(
    private val dao: IbpEvaluationDao,
    private val placettes: PlacetteDao,
    private val metadata: MetadataService,
    private val access: BusinessReadAccess,
    private val capture: (String?) -> (() -> Boolean)
) : IbpRepository {
    private fun visibles(source: Flow<List<IbpEvaluationEntity>>): Flow<List<IbpEvaluation>> =
        access.observe(source, emptyList()) { liste, droits ->
            liste.filter { access.canReadParcelle(it.parcelleId,droits) }
        }.map { liste -> liste.map { it.toDomain() } }

    override fun getByPlacette(placetteId: String) = visibles(dao.getByPlacette(placetteId))
    override fun getByParcelle(parcelleId: String) = visibles(dao.getByParcelle(parcelleId))
    override fun getAll() = visibles(dao.getAll())

    override fun getById(id: String): Flow<IbpEvaluation?> =
        access.observe(dao.getById(id),null) { ligne,droits ->
            ligne?.takeIf { access.canReadParcelle(it.parcelleId,droits) }
        }.map { it?.toDomain() }

    private suspend fun modifier(placette: String, parcelle: String, valide: () -> Boolean, ecriture: suspend () -> Unit) {
        val compte = metadata.currentAccountId()
        val session = capture(compte)
        check(valide() && session() && access.canReadParcelle(parcelle))
        placettes.withPlacetteCreationTransaction {
            check(placettes.getPlacetteById(placette)?.parcelleOwnerId == parcelle)
            check(placettes.getLiveParentForCreation(parcelle) != null)
            check(placettes.getLinkedAccountsForCreation(parcelle).all { it == compte })
            check(session() && valide())
            ecriture()
            check(metadata.currentAccountId() == compte && session() && valide())
        }
    }

    override suspend fun save(evaluation: IbpEvaluation) = saveChecked(evaluation,null) { true }

    override suspend fun saveChecked(evaluation: IbpEvaluation, version: Long?, valide: () -> Boolean) {
        require(evaluation.answers.isCurrentMethod && evaluation.answers.zone?.structureValide() == true && evaluation.answers.zone.reponses() == evaluation.answers)
        modifier(evaluation.placetteId,evaluation.parcelleId,valide) {
            val ancien = dao.readNow(evaluation.id)
            check(ancien?.updatedAt == version)
            if (ancien != null) {
                check(ancien.parcelleId == evaluation.parcelleId && ancien.placetteId == evaluation.placetteId &&
                    ancien.toDomain().answers.isCurrentMethod && evaluation.updatedAt > ancien.updatedAt)
            }
            dao.upsert(evaluation.toEntity())
        }
    }

    override suspend fun delete(id: String) {
        val ligne = dao.readNow(id) ?: return
        deleteChecked(ligne.toDomain()) { true }
    }

    override suspend fun deleteChecked(original: IbpEvaluation, valide: () -> Boolean) {
        modifier(original.placetteId,original.parcelleId,valide) {
            val actuel = requireNotNull(dao.readNow(original.id))
            check(actuel.updatedAt == original.updatedAt && actuel.placetteId == original.placetteId &&
                actuel.parcelleId == original.parcelleId)
            dao.deleteById(original.id)
        }
    }

    override suspend fun deleteByPlacette(placetteId: String) {
        val parcelle = placettes.getPlacetteById(placetteId)?.parcelleOwnerId ?: return
        modifier(placetteId,parcelle,{ true }) { dao.deleteForPlot(placetteId,parcelle) }
    }
}
