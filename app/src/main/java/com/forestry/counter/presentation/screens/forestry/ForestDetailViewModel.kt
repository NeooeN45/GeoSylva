package com.forestry.counter.presentation.screens.forestry

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.forestry.counter.data.sync.hierarchy.BusinessReadAccess
import com.forestry.counter.domain.model.Foret
import com.forestry.counter.domain.model.Parcelle
import com.forestry.counter.domain.repository.ForetRepository
import com.forestry.counter.domain.repository.CheckedForestWrites
import com.forestry.counter.domain.repository.ParcelleRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

/**
 * ViewModel pour ForestDetailScreen — spec GEOSYLVA-003 §29.5.
 *
 * Charge une forêt et ses parcelles associées.
 */
class ForestDetailViewModel(
    private val foretRepository: ForetRepository,
    private val parcelleRepository: ParcelleRepository,
    private val foretId: String,
    private val businessReadAccess: BusinessReadAccess? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow<ForestDetailUiState>(ForestDetailUiState.Loading)
    val uiState: StateFlow<ForestDetailUiState> = _uiState.asStateFlow()
    private val currentAccess: BusinessReadAccess.AccessSnapshot?
        get() = (_uiState.value as? ForestDetailUiState.Success)?.accessSnapshot

    init {
        loadForest()
    }

    private fun loadForest() {
        viewModelScope.launch {
            val source: Flow<ForestDetailUiState> = combine(foretRepository.getAll(), parcelleRepository.getParcellesByForest(foretId)) { forests, parcels ->
                forests.firstOrNull { it.foretId == foretId && it.deletedAt == null }?.let {
                    ForestDetailUiState.Success(it, parcels.filter { parcel ->
                        parcel.deletedAt == null && (parcel.foretId == foretId || parcel.forestId == foretId)
                    })
                } ?: ForestDetailUiState.NotFound
            }
            val guarded = businessReadAccess?.observe(source, ForestDetailUiState.NotFound) { state, access ->
                val policy = checkNotNull(businessReadAccess)
                if (!policy.canReadForest(foretId, access)) ForestDetailUiState.NotFound
                else if (state is ForestDetailUiState.Success) state.copy(
                    parcelles = state.parcelles.filter { policy.canReadParcelle(it.id, access) },
                    accessSnapshot = access,
                )
                else state
            } ?: source
            guarded.collect { state ->
                // Authority travels with its result. An earlier queued denial cannot erase the
                // permission of a later result while both are crossing the Flow buffer.
                _uiState.value = if (state is ForestDetailUiState.Success && !isReadable(state.accessSnapshot))
                    ForestDetailUiState.NotFound else state
            }
        }
    }

    /** Also closes the small window before the access observer gets a coroutine turn. */
    fun isCurrentState(state: ForestDetailUiState = _uiState.value): Boolean =
        if (state is ForestDetailUiState.Success) isReadable(state.accessSnapshot) else businessReadAccess == null

    private fun isReadable(snapshot: BusinessReadAccess.AccessSnapshot?): Boolean = businessReadAccess?.let { access ->
        snapshot?.let { access.isCurrent(it) && access.canReadForest(foretId, it) } == true
    } ?: true

    private suspend fun validateCapturedAccess(snapshot: BusinessReadAccess.AccessSnapshot?): Boolean =
        businessReadAccess?.let { access -> snapshot != null && access.canReadForest(foretId, snapshot) && access.revalidate(snapshot) } ?: true

    suspend fun stillAvailable(snapshot: ForestDetailUiState.Success): Boolean =
        snapshot.foret.foretId == foretId && validateCapturedAccess(snapshot.accessSnapshot) &&
            foretRepository.getById(foretId)?.let { it.deletedAt == null && it.version == snapshot.foret.version } == true &&
            isCurrentState(snapshot)

    suspend fun saveDetails(snapshot: ForestDetailUiState.Success, edited: Foret): ForestSaveResult {
        if (edited.foretId != foretId || edited.nom.isBlank()) return ForestSaveResult.INVALID
        if (edited.version != snapshot.foret.version) return ForestSaveResult.STALE
        return writeDetails(snapshot) { current ->
            val next = current.copy(
                nom = edited.nom.trim(),
                departement = edited.departement.clean(),
                typeForet = edited.typeForet.clean(),
                proprietaireNom = edited.proprietaireNom.trim(),
                proprietaireEmail = edited.proprietaireEmail.clean(),
                gestionnaireNom = edited.gestionnaireNom.clean(),
                objectifGestion = edited.objectifGestion.clean(),
                psgNumero = edited.psgNumero.clean(),
                psgDateExpiration = edited.psgDateExpiration,
                remarques = edited.remarques.clean(),
            )
            if (foretRepository is CheckedForestWrites) foretRepository.updateChecked(next) { isCurrentState(snapshot) }
            else foretRepository.update(next)
        }
    }

    suspend fun removeDetails(snapshot: ForestDetailUiState.Success) =
        writeDetails(snapshot) {
            if (foretRepository is CheckedForestWrites) foretRepository.deleteChecked(foretId, it.version) { isCurrentState(snapshot) }
            else foretRepository.deleteById(foretId)
        }

    private fun String?.clean() = this?.trim()?.takeIf(String::isNotEmpty)

    private suspend fun writeDetails(
        snapshot: ForestDetailUiState.Success,
        write: suspend (Foret) -> Unit,
    ): ForestSaveResult {
        return try {
            if (snapshot.foret.foretId != foretId || !validateCapturedAccess(snapshot.accessSnapshot)) return ForestSaveResult.DENIED
            val current = foretRepository.getById(foretId) ?: return ForestSaveResult.DENIED
            if (current.deletedAt != null || current.foretId != foretId) return ForestSaveResult.DENIED
            if (current.version != snapshot.foret.version || current != snapshot.foret) return ForestSaveResult.STALE
            if (!validateCapturedAccess(snapshot.accessSnapshot)) return ForestSaveResult.DENIED
            write(current)
            ForestSaveResult.OK
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            when (error.message) {
                "MARTELAGE_ACTIVE_FOREST_DELETE_REFUSED" -> ForestSaveResult.ACTIVE
                "FOREST_VERSION_CONFLICT" -> ForestSaveResult.STALE
                "FOREST_LINKED_TO_ANOTHER_ACCOUNT", "MUTATION_SESSION_CHANGED", "FOREST_NOT_AVAILABLE" -> ForestSaveResult.DENIED
                else -> ForestSaveResult.ERROR
            }
        }
    }

    fun updateForet(foret: Foret) {
        val access = currentAccess
        viewModelScope.launch {
            if (foret.foretId != foretId || !validateCapturedAccess(access)) return@launch
            foretRepository.update(foret)
        }
    }

    fun deleteForet() {
        val access = currentAccess
        viewModelScope.launch {
            if (!validateCapturedAccess(access)) return@launch
            foretRepository.deleteById(foretId)
        }
    }
}

enum class ForestSaveResult { OK, DENIED, STALE, ACTIVE, INVALID, ERROR }

sealed interface ForestDetailUiState {
    data object Loading : ForestDetailUiState
    data object NotFound : ForestDetailUiState
    data class Success(
        val foret: Foret,
        val parcelles: List<Parcelle>,
        val accessSnapshot: BusinessReadAccess.AccessSnapshot? = null,
    ) : ForestDetailUiState
}
