package com.forestry.counter.presentation.screens.forestry

import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.data.repository.RipisylveVisit
import com.forestry.counter.data.repository.RipisylveVisitStore
import com.forestry.counter.domain.model.station.DiagnosticPhoto
import com.forestry.counter.domain.usecase.ripisylve.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

internal class RipisylveViewModel(private val parcelId: String, private val app: ForestryCounterApplication) : ViewModel() {
    private val identity = app.identityRepository
    private val account = identity.session.value?.accountId
    private var generation by mutableLongStateOf(identity.sessionGeneration.value)
    private var guard = account?.let { identity.captureSessionGuard(it).getOrNull() }
    private fun valid() = generation == identity.sessionGeneration.value &&
        account == identity.session.value?.accountId &&
        (account == null || guard?.let(identity::isSessionGuardCurrent) == true)

    fun visible(epoch: Long) = accessible && epoch == generation

    // Seul le renouvellement prouvé de la session en cours autorise à garder la saisie.
    private suspend fun continueSession(epoch: Long): Boolean {
        // La génération peut être publiée juste avant la preuve du renouvellement.
        // Pendant ce bref délai le contenu reste masqué. Une reconnexion n’est jamais assimilée à un renouvellement.
        val previous = guard
        if (epoch != generation && previous != null) {
            for (attempt in 1..10) {
                if (identity.sessionGeneration.value != epoch || identity.session.value?.accountId != account) return false
                if (identity.isSessionGuardRenewalCurrent(previous)) break
                kotlinx.coroutines.delay(30)
            }
        }
        if (epoch == generation) return valid()
        val parent = guard ?: return false
        if (!identity.isSessionGuardRenewalCurrent(parent)) return false
        val child = identity.captureSessionGuard(parent.accountId).getOrNull() ?: return false
        if (identity.sessionGeneration.value != epoch || !identity.isSessionGuardRenewalCurrent(parent) ||
            !identity.isSessionGuardCurrent(child)) return false
        guard = child
        generation = epoch
        return valid()
    }
    private val store = RipisylveVisitStore(app.database.ripisylveDao(), app.database.placetteDao(), app.businessReadAccess)
    var notice by mutableStateOf("")
    val history = store.history(parcelId).catch { notice = "Historique indisponible." }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    var current by mutableStateOf(RipisylveVisit(parcelId))
        private set
    private var saved by mutableStateOf(current.survey)
    var edit by mutableStateOf(saved)
    val dirty get() = saved != current.survey
    val result by derivedStateOf { RipisylveSurveyEngine.evaluate(current.survey) }
    val preview by derivedStateOf { RipisylveSurveyEngine.evaluate(edit) }
    var title by mutableStateOf("")
    var accessible by mutableStateOf(false)
    var panel by mutableIntStateOf(-1)
    var summary by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var confirm by mutableStateOf("")
    var selected by mutableStateOf<RipisylveVisit?>(null)
    var pendingImage: String? = null
    var imageVisit: String? = null

    init {
        viewModelScope.launch {
            identity.sessionGeneration.collectLatest { epoch ->
                accessible = false
                title = ""
                if (!continueSession(epoch)) {
                    guard = null
                    current = RipisylveVisit(parcelId)
                    edit = current.survey
                    saved = edit
                    panel = -1
                    selected = null
                    pendingImage = null
                    imageVisit = null
                    confirm = ""
                    return@collectLatest
                }
                app.parcelleRepository.getParcelleById(parcelId).collectLatest visit@ { row ->
                    if (row == null || !valid() || !app.businessReadAccess.canReadParcelle(parcelId)) {
                        accessible = false
                        title = ""
                        return@visit
                    }
                    val forest = (row.foretId ?: row.forestId)?.let { app.foretRepository.getById(it)?.nom }
                        .orEmpty().replace(Regex("^Forêt (domaniale )?(de |du |des )?", RegexOption.IGNORE_CASE), "")
                    if (valid() && app.businessReadAccess.canReadParcelle(parcelId)) {
                        title = listOfNotNull(forest.takeIf { it.isNotBlank() }, "Parcelle ${row.name}").joinToString(" · ")
                        accessible = true
                    }
                }
            }
        }
    }

    val editIssue: String? get() {
        if (panel !in 0..6) return null
        if (panel == 6 && listOf(saved, current.survey).any { it.rive.isNotEmpty() && it.rive != edit.rive && it.hasObservations })
            return "Il y a déjà des observations sur cette rive. Ouvrez un nouveau tronçon pour l’autre rive."
        return edit.error(panel)
    }
    fun open(k: Int) {
        if (!accessible || busy) return
        edit = current.survey
        panel = k
    }
    fun importImage(uri: android.net.Uri) {
        if (imageVisit != current.id || current.closed || panel != 5 || busy || !accessible || !valid()) return
        val owner = imageVisit
        perform {
            var imported: java.io.File? = null
            try {
                val file = copyRiverPhoto(app,uri)
                imported = file
                if (owner == current.id && owner == imageVisit && valid() && accessible && panel == 5) {
                    val local = androidx.core.content.FileProvider.getUriForFile(app,"${app.packageName}.fileprovider",file)
                    addImage(DiagnosticPhoto(local.toString(),type = "Berge"))
                    if (edit.photos.any { it.uri == local.toString() }) imported = null
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { notice = "Import impossible. Vérifiez le format de la photo et la limite de 25 Mo." }
            finally {
                imageVisit = null
                imported?.delete()
            }
        }
    }

    fun addImage(photo: DiagnosticPhoto) {
        if (valid() && accessible && panel == 5 && imageVisit == current.id && !current.closed) {
            if (edit.photos.any { it.uri == photo.uri }) notice = "Image déjà liée à la visite."
            else if (edit.photos.size >= 12) notice = "Douze photos au maximum par visite."
            else edit = edit.copy(photos = edit.photos + photo)
        }
        imageVisit = null
        pendingImage = null
    }
    fun dismiss() {
        if (busy) return
        if (!current.closed && panel in 0..6 && edit != current.survey) confirm = "discard" else panel = -1
    }
    fun accept() {
        if (panel !in 0..6 || current.closed || editIssue != null || !accessible || busy) return
        current = current.copy(survey = edit)
        panel = -1
    }
    fun resume(row: RipisylveVisit = RipisylveVisit(parcelId)) {
        if (busy || !accessible || !row.readable || row.parcel != parcelId) return
        if (dirty) {
            notice = "Enregistrez le brouillon avant de changer de fiche."
            return
        }
        current = row
        edit = row.survey
        saved = edit
        panel = -1
        summary = row.closed
    }
    private fun perform(action: suspend () -> Unit) {
        if (busy || !accessible || !valid()) return
        busy = true
        viewModelScope.launch {
            try { action() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { notice = "Opération impossible. Vérifiez la parcelle et la version de la fiche. La saisie est conservée." }
            finally { busy = false }
        }
    }
    fun save(close: Boolean = false) {
        if (current.closed || current.survey.error() != null || close && result.total == null) return
        if (current.survey == RipisylveSurvey()) {
            notice = "Précisez le tronçon ou renseignez une observation avant d’enregistrer."
            return
        }
        perform {
            val row = store.save(current, close, ::valid)
            if (!valid()) return@perform
            current = row
            saved = row.survey
            panel = -1
            if (close) summary = true
            notice = if (close) "Relevé terminé et conservé sur cet appareil." else "Brouillon enregistré sur cet appareil."
        }
    }
    fun remove() {
        val row = selected ?: return
        if (row.id == current.id && dirty) {
            notice = "Enregistrez vos changements avant de retirer cette fiche."
            return
        }
        perform {
            store.remove(row, ::valid)
            if (current.id == row.id) {
                current = RipisylveVisit(parcelId)
                saved = current.survey
                edit = saved
                summary = false
            }
            selected = null
            notice = "Fiche retirée de l’historique."
        }
    }
}
