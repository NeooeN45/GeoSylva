package com.forestry.counter.presentation.screens.forestry

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.forestry.counter.domain.location.ForestSearchResult
import com.forestry.counter.domain.location.ParcelMapRepository
import com.forestry.counter.domain.model.Foret
import com.forestry.counter.domain.repository.ForetRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

/** Le nom du dossier est privé. Seul le champ de la carte peut lancer une recherche distante. */
class CreateForestViewModel(
    private val foretRepository: ForetRepository,
    private val savedStateHandle: SavedStateHandle,
    private val maps: ParcelMapRepository,
) : ViewModel() {
    private val _formState = MutableStateFlow(
        CreateForestFormState(
            nom = savedStateHandle[NAME] ?: "",
            proprietaireNom = savedStateHandle[OWNER] ?: "",
            proprietaireEmail = savedStateHandle[EMAIL],
            gestionnaireNom = savedStateHandle[MANAGER],
            typeForet = savedStateHandle[TYPE],
            objectifGestion = savedStateHandle[OBJECTIVE],
            psgNumero = savedStateHandle[PLAN],
            departement = savedStateHandle[DEPARTMENT],
            remarques = savedStateHandle[REMARKS],
            currentStep = (savedStateHandle.get<Int>(STEP) ?: 0).coerceIn(0, 2),
        ),
    )
    val formState: StateFlow<CreateForestFormState> = _formState.asStateFlow()

    private val _isSaved = MutableStateFlow(savedStateHandle[SAVED] ?: false)
    val isSaved: StateFlow<Boolean> = _isSaved.asStateFlow()
    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()
    private val _saveError = MutableStateFlow(false)
    val saveError: StateFlow<Boolean> = _saveError.asStateFlow()
    private val _lookupState = MutableStateFlow(
        CreateForestLookupState(
            selected = savedStateHandle.get<String>(LOOKUP_ID)?.let { id ->
                val publicName = savedStateHandle.get<String>(LOOKUP_NAME)?.takeIf { it.isNotBlank() }
                    ?: return@let null
                ForestSearchResult(
                    id = id,
                    name = publicName,
                    department = savedStateHandle[LOOKUP_DEPARTMENT],
                    geometry = null,
                    center = null,
                    sourceLabel = savedStateHandle[LOOKUP_SOURCE] ?: "",
                    sourceDataset = savedStateHandle[LOOKUP_DATASET],
                )
            },
        ),
    )
    val lookupState: StateFlow<CreateForestLookupState> = _lookupState.asStateFlow()
    private val _mapLookupState = MutableStateFlow(
        CreateForestLookupState(query = savedStateHandle[MAP_QUERY] ?: _lookupState.value.selected?.name.orEmpty()),
    )
    val mapLookupState: StateFlow<CreateForestLookupState> = _mapLookupState.asStateFlow()
    private val _selectedForest = MutableStateFlow(_lookupState.value.selected)
    val selectedForest: StateFlow<ForestSearchResult?> = _selectedForest.asStateFlow()
    // Dans un ancien brouillon, tout nom sans sélection attestée reste privé.
    private var manualName = savedStateHandle.get<Boolean>(MANUAL_NAME)
        ?: (_selectedForest.value == null && _formState.value.nom.isNotEmpty())
    private var lookupJob: Job? = null
    private var lookupGeneration = 0L

    // Retries of this draft keep its identity instead of creating another forest.
    private val forestId = savedStateHandle.get<String>(ID) ?: UUID.randomUUID().toString().also {
        savedStateHandle[ID] = it
    }
    val createdForestId: String get() = forestId

    fun updateNom(nom: String) {
        if (_isSaving.value || _isSaved.value || _formState.value.nom == nom) return
        update { copy(nom = nom) }
        manualName = true
        savedStateHandle[MANUAL_NAME] = true
        _mapLookupState.value = CreateForestLookupState(query = _mapLookupState.value.query)
        requestLookup(nom, fromMap = false)
    }

    fun updateMapQuery(text: String) {
        if (_isSaving.value || _isSaved.value || _mapLookupState.value.query == text) return
        savedStateHandle[MAP_QUERY] = text
        _lookupState.value = CreateForestLookupState()
        requestLookup(text, fromMap = true)
    }

    fun beginManualEntry() {
        if (_isSaving.value || _isSaved.value || _selectedForest.value != null) return
        // Une recherche peut amorcer le formulaire. Le nom saisi à la main reste prioritaire.
        val text = _mapLookupState.value.query
        if (!manualName) update { copy(nom = text) }
        _mapLookupState.value = CreateForestLookupState(query = text)
        requestLookup(_formState.value.nom, fromMap = false)
    }

    fun retryLookup() {
        if (_mapLookupState.value.hasError) submitMapQuery()
    }

    fun submitMapQuery() {
        val last = _mapLookupState.value
        if (_isSaving.value || _isSaved.value || last.isLoading || _selectedForest.value != null) return
        if (last.query.trim().length >= 3) requestLookup(last.query, fromMap = true)
    }

    private fun requestLookup(nom: String, fromMap: Boolean) {
        lookupJob?.cancel()
        val generation = ++lookupGeneration
        clearSelectedForest()
        val query = nom.trim()
        val target = if (fromMap) _mapLookupState else _lookupState
        val initial = CreateForestLookupState(query = if (fromMap) nom else query)
        if (query.length < 3) {
            target.value = initial
            return
        }
        target.value = initial.copy(isLoading = true)
        lookupJob = viewModelScope.launch {
            delay(350)
            try {
                val suggestions = if (fromMap) maps.searchForests(query) else maps.searchLocalForests(query)
                ensureActive()
                if (generation != lookupGeneration || _isSaving.value || _isSaved.value) return@launch
                target.value = initial.copy(
                    suggestions = suggestions.filter { it.id.isNotBlank() && it.name.isNotBlank() }.distinctBy { it.id }.take(6),
                    hasSearched = true,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (generation == lookupGeneration && !_isSaving.value && !_isSaved.value) {
                    target.value = initial.copy(hasError = true)
                }
            } finally {
                if (generation == lookupGeneration && target.value.isLoading) {
                    target.value = target.value.copy(isLoading = false)
                }
            }
        }
    }

    fun selectForestSuggestion(candidate: ForestSearchResult) {
        val lookup = _lookupState.value
        if (lookup.query != _formState.value.nom.trim()) return
        val current = lookup.suggestions.firstOrNull { it.id == candidate.id && it.name == candidate.name } ?: return
        selectForest(current, localOnly = true)
    }

    fun selectForest(selected: ForestSearchResult) = selectForest(selected, localOnly = false)

    private fun selectForest(selected: ForestSearchResult, localOnly: Boolean) {
        if (_isSaving.value || _isSaved.value || selected.id.isBlank() || selected.name.isBlank()) return
        lookupJob?.cancel()
        lookupGeneration++
        update {
            copy(
                nom = selected.name,
                departement = selected.department?.takeIf { it.isNotBlank() } ?: departement,
            )
        }
        savedStateHandle[LOOKUP_ID] = selected.id
        manualName = false
        savedStateHandle[MANUAL_NAME] = false
        savedStateHandle[LOCAL_ONLY] = localOnly
        savedStateHandle[LOOKUP_NAME] = selected.name
        savedStateHandle[LOOKUP_DEPARTMENT] = selected.department
        savedStateHandle[LOOKUP_SOURCE] = selected.sourceLabel
        savedStateHandle[LOOKUP_DATASET] = selected.sourceDataset
        _lookupState.value = CreateForestLookupState(query = selected.name, selected = selected)
        savedStateHandle[MAP_QUERY] = selected.name
        _mapLookupState.value = CreateForestLookupState(query = selected.name)
        _selectedForest.value = selected
    }

    /** Retrouver la géométrie par sa référence, sans modifier les champs du dossier. */
    suspend fun restoreContour(mapRetry: Boolean = false): Boolean {
        val candidate = _selectedForest.value ?: return true
        if (candidate.sourceDataset == null || candidate.geometry != null || candidate.center != null) return true
        val generation = lookupGeneration
        val localOnly = savedStateHandle.get<Boolean>(LOCAL_ONLY)
        // Sans indication de provenance, seule la relance sur la carte peut réinterroger
        // le référentiel ONF avec le nom public sauvegardé lors de la sélection.
        val legacyOnf = localOnly == null && mapRetry && candidate.sourceDataset == "onf-public-forest-extents-wfs-2026"
        val results = if (localOnly != false && !legacyOnf) {
            maps.searchLocalForests(candidate.name)
        } else {
            maps.searchForests(candidate.name)
        }
        if (generation != lookupGeneration || candidate !== _selectedForest.value) return true
        val match = results.singleOrNull {
            it.id == candidate.id && it.sourceDataset == candidate.sourceDataset && it.geometry != null
        } ?: return false
        val restored = candidate.copy(geometry = match.geometry, center = match.center)
        _selectedForest.value = restored
        _lookupState.value = _lookupState.value.copy(selected = restored)
        _saveError.value = false
        return true
    }

    private fun clearSelectedForest() {
        _selectedForest.value = null
        savedStateHandle.remove<Boolean>(LOCAL_ONLY)
        savedStateHandle.remove<String>(LOOKUP_ID)
        savedStateHandle.remove<String>(LOOKUP_NAME)
        savedStateHandle.remove<String>(LOOKUP_DEPARTMENT)
        savedStateHandle.remove<String>(LOOKUP_SOURCE)
        savedStateHandle.remove<String>(LOOKUP_DATASET)
    }

    fun updateProprietaireNom(nom: String) = update { copy(proprietaireNom = nom) }
    fun updateProprietaireEmail(email: String) = update { copy(proprietaireEmail = email.ifBlank { null }) }
    fun updateGestionnaireNom(nom: String) = update { copy(gestionnaireNom = nom.ifBlank { null }) }
    fun updateTypeForet(type: String) = update { copy(typeForet = type.ifBlank { null }) }
    fun updateObjectifGestion(objectif: String) = update { copy(objectifGestion = objectif.ifBlank { null }) }
    fun updateDepartement(dept: String) = update { copy(departement = dept.ifBlank { null }) }
    fun updatePsgNumero(numero: String) = update { copy(psgNumero = numero.ifBlank { null }) }
    fun updateRemarques(remarques: String) = update { copy(remarques = remarques.ifBlank { null }) }

    fun nextStep() {
        val form = _formState.value
        if (form.canAdvance && form.currentStep < 2) update { copy(currentStep = currentStep + 1) }
    }

    fun previousStep() {
        if (_formState.value.currentStep > 0) update { copy(currentStep = currentStep - 1) }
    }

    private fun update(change: CreateForestFormState.() -> CreateForestFormState) {
        if (_isSaving.value || _isSaved.value) return
        val form = _formState.value.change()
        _formState.value = form
        _saveError.value = false
        savedStateHandle[NAME] = form.nom
        savedStateHandle[OWNER] = form.proprietaireNom
        savedStateHandle[EMAIL] = form.proprietaireEmail
        savedStateHandle[MANAGER] = form.gestionnaireNom
        savedStateHandle[TYPE] = form.typeForet
        savedStateHandle[OBJECTIVE] = form.objectifGestion
        savedStateHandle[PLAN] = form.psgNumero
        savedStateHandle[DEPARTMENT] = form.departement
        savedStateHandle[REMARKS] = form.remarques
        savedStateHandle[STEP] = form.currentStep
    }

    fun save() {
        val form = _formState.value
        if (_isSaving.value || _isSaved.value || !form.isValid) return
        // Set synchronously: two taps before the coroutine runs still insert once.
        _isSaving.value = true
        _saveError.value = false
        lookupJob?.cancel()
        lookupGeneration++
        _lookupState.value = _lookupState.value.copy(isLoading = false, suggestions = emptyList())
        _mapLookupState.value = _mapLookupState.value.copy(isLoading = false, suggestions = emptyList())
        viewModelScope.launch {
            try {
                // Le pack peut être redevenu disponible depuis le retour dans le formulaire.
                if (!restoreContour()) {
                    _saveError.value = true
                    return@launch
                }
                val selected = _selectedForest.value?.takeIf { it.geometry != null }
                foretRepository.insert(
                    Foret(
                        foretId = forestId,
                        nom = form.nom.trim(),
                        proprietaireNom = form.proprietaireNom.trim(),
                        proprietaireEmail = form.proprietaireEmail?.trim()?.ifBlank { null },
                        gestionnaireNom = form.gestionnaireNom?.trim()?.ifBlank { null },
                        typeForet = form.typeForet?.trim()?.ifBlank { null },
                        objectifGestion = form.objectifGestion?.trim()?.ifBlank { null },
                        psgNumero = form.psgNumero?.trim()?.ifBlank { null },
                        psgDateExpiration = null,
                        departement = form.departement?.trim()?.ifBlank { null },
                        remarques = form.remarques?.trim()?.ifBlank { null },
                        shape = selected?.geometry?.toWkt(),
                        sourceForestId = selected?.id,
                        sourceForestDataset = selected?.sourceDataset,
                    ),
                )
                savedStateHandle[SAVED] = true
                _isSaved.value = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Keep the complete draft; do not expose storage details or personal data.
                _saveError.value = true
            } finally {
                _isSaving.value = false
            }
        }
    }

    private companion object {
        const val NAME = "forest_creation_name"
        const val MAP_QUERY = "forest_creation_map_query"
        const val MANUAL_NAME = "forest_creation_manual_name"
        const val LOCAL_ONLY = "forest_creation_local_selection"
        const val OWNER = "forest_creation_owner"
        const val EMAIL = "forest_creation_email"
        const val MANAGER = "forest_creation_manager"
        const val TYPE = "forest_creation_type"
        const val OBJECTIVE = "forest_creation_objective"
        const val PLAN = "forest_creation_plan"
        const val DEPARTMENT = "forest_creation_department"
        const val REMARKS = "forest_creation_remarks"
        const val STEP = "forest_creation_step"
        const val ID = "forest_creation_id"
        const val SAVED = "forest_creation_saved"
        const val LOOKUP_ID = "forest_creation_lookup_id"
        const val LOOKUP_NAME = "forest_creation_lookup_name"
        const val LOOKUP_DEPARTMENT = "forest_creation_lookup_department"
        const val LOOKUP_SOURCE = "forest_creation_lookup_source"
        const val LOOKUP_DATASET = "forest_creation_lookup_dataset"
    }
}

data class CreateForestFormState(
    val nom: String = "",
    val proprietaireNom: String = "",
    val proprietaireEmail: String? = null,
    val gestionnaireNom: String? = null,
    val typeForet: String? = null,
    val objectifGestion: String? = null,
    val psgNumero: String? = null,
    val departement: String? = null,
    val remarques: String? = null,
    val currentStep: Int = 0,
) {
    val ownerEmailValid: Boolean
        get() = proprietaireEmail.isNullOrBlank() || OPTIONAL_EMAIL.matches(proprietaireEmail.trim())
    val isValid: Boolean get() = nom.isNotBlank() && ownerEmailValid
    val step1Valid: Boolean get() = nom.isNotBlank()
    val step2Valid: Boolean get() = ownerEmailValid
    val step3Valid: Boolean get() = true
    val canAdvance: Boolean
        get() = when (currentStep) {
            0 -> step1Valid
            1 -> step2Valid
            else -> isValid
        }

    private companion object {
        val OPTIONAL_EMAIL = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
    }
}

/** A suggestion is never accepted until the user explicitly selects it. */
data class CreateForestLookupState(
    val query: String = "",
    val isLoading: Boolean = false,
    val suggestions: List<ForestSearchResult> = emptyList(),
    val selected: ForestSearchResult? = null,
    val hasError: Boolean = false,
    val hasSearched: Boolean = false,
)
