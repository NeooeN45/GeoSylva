package com.forestry.counter.presentation.screens.forestry

import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.data.packs.*
import com.forestry.counter.domain.model.station.*
import com.forestry.counter.domain.usecase.station.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/** L'édition d'un volet reste réversible. Les points ne partagent jamais leurs observations. */
internal class StationDiagnosticViewModel(
    private val parcelId: String, private val app: ForestryCounterApplication
) : ViewModel() {
    private val account = app.identityRepository.session.value?.accountId
    private val generation = app.identityRepository.sessionGeneration.value
    private val sessionValid get() = generation == app.identityRepository.sessionGeneration.value &&
        account == app.identityRepository.session.value?.accountId
    private val repository = app.stationRepository
    val history = repository.getByParcelle(parcelId).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    var parcel by mutableStateOf("")
    var forest by mutableStateOf("")
    var footprint by mutableStateOf<com.forestry.counter.domain.location.ParcelFootprint?>(null)
    var grid by mutableStateOf<StationGrid?>(null)
    var loading by mutableStateOf(true)
    var accessible by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var panel by mutableStateOf("")
    var soilTab by mutableIntStateOf(0)
    var summary by mutableStateOf(false)
    var notice by mutableStateOf("")
    var confirm by mutableStateOf("")
    var selected by mutableStateOf<StationObservation?>(null)
    var current by mutableStateOf(blank(null))
        private set
    val survey get() = requireNotNull(current.survey)
    var edit by mutableStateOf(survey)
    private var before = survey
    var pendingPdf: StationObservation? = null
    fun dismiss() {
        if (busy) return
        if (panel in stationSections && before != edit) confirm = "discard"
        else panel = ""
    }
    fun writePdf(uri: android.net.Uri?) {
        val row = pendingPdf ?: return
        pendingPdf = null
        if (uri == null) return
        perform {
            val access = app.businessReadAccess
            val token = access.capture()
            val title = contextTitle
            check(sessionValid && access.canReadParcelle(parcelId,token) && access.revalidate(token))
            withContext(Dispatchers.IO) {
                check(sessionValid && access.isCurrent(token))
                com.forestry.counter.domain.usecase.export.StationPdfExporter.export(app,uri,row,title)
            }
            notice = "PDF enregistré."
        }
    }
    val contextTitle get() = listOfNotNull(forest.takeIf { it.isNotBlank() }, "Parcelle $parcel").joinToString("  ·  ")
    private val sessions = mutableMapOf<String?,StationObservation>()
    private val dirty = mutableStateListOf<String>()
    private var gridJob: Job? = null
    val hasChanges get() = dirty.isNotEmpty()
    val modified get() = current.id in dirty

    init {
        viewModelScope.launch {
            app.parcelleRepository.getParcelleById(parcelId).collect { row ->
                if (row == null || !sessionValid) {
                    gridJob?.cancel()
                    accessible = false
                    grid = null
                    footprint = null
                    panel = ""
                    forest = ""
                    parcel = ""
                    if (sessionValid) return@collect
                    pendingPdf = null
                    sessions.clear()
                    dirty.clear()
                    current = blank(null)
                    edit = survey
                    selected = null
                    confirm = ""
                    return@collect
                }
                if (!app.businessReadAccess.canReadParcelle(parcelId) || !sessionValid) return@collect
                accessible = true
                parcel = row.name
                forest = (row.foretId ?: row.forestId)?.let { app.foretRepository.getById(it)?.nom }
                    .orEmpty().replace(Regex("^Forêt (domaniale )?(de |du |des )?", RegexOption.IGNORE_CASE),"")
                gridJob?.cancel()
                gridJob = launch {
                    loading = true
                    footprint = withContext(Dispatchers.IO) {
                        runCatching { com.forestry.counter.domain.location.ParcelFootprint.read(row) }.getOrNull()
                    }
                    grid = try { StationGridSource(app).load(row) }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { null }
                    loading = false
                    if (survey == StationSurvey() && current.auteur == null && panel.isEmpty() && !modified) {
                        current = blank(grid?.points?.firstOrNull())
                    }
                }
            }
        }
    }

    private fun blank(point: StationPoint?) = StationObservation(
        id = UUID.randomUUID().toString(), parcelleId = parcelId, survey = StationSurvey(point = point),
        testHcl = TestHCl.NON_REALISE, drainage = Drainage.INCONNU, pierrosite = Pierrosite.INCONNUE,
        gradientHydrique = 0, gradientTrophique = 0, gradientHumique = 0, gradientLumineux = 0
    )

    fun open(section: String) {
        if (busy) return
        edit = survey
        soilTab = when (section) { "toucher" -> 1; "humus" -> 2; else -> 0 }
        panel = if (section in listOf("toucher","humus")) "sol" else section
        if (section == "site" && !edit.fields.has("date")) change("date", LocalDate.now().toString())
        before = edit
    }

    fun change(key: String, value: String, suggestion: Boolean = false) {
        edit = edit.copy(fields = StationRules.change(edit.fields,key,value,suggestion))
    }

    fun applyEdit() {
        if (edit.error(panel) != null || edit.point != survey.point) return
        if (edit != survey) {
            if (!modified) dirty.add(current.id)
            current = current.copy(survey = edit)
        }
        panel = ""
    }

    fun choose(point: StationPoint?) {
        if (survey.point?.key != point?.key) {
            sessions[survey.point?.key] = current
            current = sessions.remove(point?.key) ?: blank(point)
        }
        panel = ""
        summary = false
    }

    fun resume(row: StationObservation) {
        if (!row.isDraft || row.survey == null || row.surveyUnreadable) return
        if (hasChanges) {
            notice = "Enregistre les saisies en cours avant de reprendre une autre fiche."
            return
        }
        sessions.clear()
        current = row
        panel = ""
        summary = false
    }

    private fun perform(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                check(accessible && sessionValid && app.businessReadAccess.canReadParcelle(parcelId))
                action()
            }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { notice = "Opération impossible. Vérifie le dossier et sa version. Ta saisie est conservée." }
            finally { busy = false }
        }
    }

    fun save(final: Boolean = false) {
        if (survey.error() != null || final && !survey.ready) return
        perform {
            if (final) {
                val readable = withContext(Dispatchers.IO) {
                    survey.photos.filter { photo ->
                        runCatching {
                            val uri = android.net.Uri.parse(photo.uri)
                            check(uri.scheme == "content")
                            val options = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            app.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it,null,options) }
                            options.outWidth > 0 && options.outHeight > 0
                        }.getOrDefault(false)
                    }.distinctBy { it.uri }
                }
                if (readable.size < 2) {
                    notice = "Vérifie que deux photos du dossier restent accessibles."
                    return@perform
                }
            }
            // Les autres points modifiés restent des brouillons, même si ce point est finalisé.
            for ((key,row) in sessions.toMap()) if (row.id in dirty) {
                check(sessionValid && accessible)
                sessions[key] = repository.save(row.forStorage(false))
                dirty.remove(row.id)
            }
            check(sessionValid && accessible)
            val saved = repository.save(current.forStorage(final))
            dirty.remove(saved.id)
            current = if (final) blank(survey.point) else saved
            panel = ""
            if (final) {
                selected = saved
                panel = "detail"
                summary = false
            }
            notice = if (final) "Fiche finalisée et conservée dans l’historique." else "Brouillon enregistré sur cet appareil."
        }
    }

    fun remove(row: StationObservation) = perform {
        repository.delete(row)
        sessions.entries.removeAll { it.value.id == row.id }
        dirty.remove(row.id)
        if (current.id == row.id) current = blank(survey.point)
        selected = null
        panel = "history"
        notice = "Fiche supprimée."
    }
}

internal fun StationObservation.forStorage(final: Boolean): StationObservation {
    val s = requireNotNull(survey)
    val f = s.fields
    val date = f["date"]?.let { LocalDate.parse(it).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }
    // Ne jamais substituer une cote de carte aux mesures ou un fond de sondage à la profondeur utile.
    return copy(
        isDraft = !final, observationDate = date ?: observationDate, photos = s.photos, notes = s.notes,
        latitude = s.point?.latitude, longitude = s.point?.longitude, commune = s.point?.commune.orEmpty(),
        altitudeM = f.number("alt"), pentePct = f.number("pente"), distanceCourseauM = f.number("distanceEau"),
        texture = TextureSol.entries.firstOrNull { it.labelFr == f["tex"] } ?: TextureSol.INCONNUE,
        drainage = Drainage.entries.firstOrNull { it.labelFr == f["drainage"] } ?: Drainage.INCONNU,
        phEstime = f.number("ph"), testHcl = when (f["hcl"]) {
            "Positive" -> TestHCl.POSITIF
            "Négative" -> TestHCl.NEGATIF
            "Incertain" -> TestHCl.INCERTAIN
            else -> TestHCl.NON_REALISE
        },
        especesIndicatrices = s.confirmed.map { it.latin.ifBlank { it.name } }.distinct()
    )
}
