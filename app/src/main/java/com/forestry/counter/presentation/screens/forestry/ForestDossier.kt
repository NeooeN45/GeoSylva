package com.forestry.counter.presentation.screens.forestry

import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.domain.geo.NormalesClimatiques
import com.forestry.counter.domain.location.ParcelFootprint
import com.forestry.counter.domain.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale
import kotlin.math.abs

internal fun Long.forestDate(format: String = "d MMMM uuuu") =
    Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern(format, Locale.FRANCE))

internal fun parseDeadline(text: String): Long? = runCatching {
    LocalDate.parse(text.trim(), DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT))
        .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
}.getOrNull()

internal fun forestDepartment(value: String?) = NormalesClimatiques.ALL.firstOrNull {
    it.numDept.equals(value?.trim(), true) || it.nomDept.equals(value?.trim(), true) ||
        "${it.nomDept} (${it.numDept})".equals(value?.trim(), true)
}

internal fun Foret.departmentTitle(): String = forestDepartment(departement)?.let { "${it.nomDept} (${it.numDept})" }
    ?: departement?.takeIf { it.isNotBlank() } ?: "Département à préciser"

internal fun Foret.originTitle() = when (source?.lowercase()) {
    "manual", "manuel" -> "Saisie manuelle"
    null, "" -> "Non renseignée"
    else -> source.orEmpty()
}
internal fun Int.forestCount(noun: String) = "$this $noun" + if (this > 1) "s" else ""
internal fun Double?.forestArea() = this?.takeIf { it.isFinite() && it >= 0 }?.let {
    String.format(Locale.FRANCE, "%.2f", it)
} ?: "—"

internal val Parcelle.forestLabel get() = if (name.startsWith("Parcelle ", true)) name else "Parcelle $name"
internal val Placette.wholeForestParcel get() = type == "ENTIRE_PARCEL"
internal val Placette.forestLabel get() = when {
    wholeForestParcel -> "Toute la parcelle"
    name.isNullOrBlank() -> "Placette sans nom"
    name.orEmpty().all { it.isDigit() } -> "Placette $name"
    else -> name.orEmpty()
}

/** La fiche reste en lecture seule. La reprise sur la placette réconcilie le chronomètre en base. */
internal fun InventaireSession.forForestDisplay(clock: MartelageClockReading): InventaireSession =
    if (needsClockRecovery(clock)) copy(martelageState = MartelageStates.PAUSED, recoveryRequired = true) else this

internal data class ForestSurvey(
    val session: InventaireSession,
    val purpose: SurveyPurpose?,
    val location: String,
    val stemCount: Int?,
) {
    val active get() = session.martelageState in MartelageStates.ACTIVE
    val title get() = when (purpose) {
        SurveyPurpose.INVENTORY -> "Inventaire"
        SurveyPurpose.MARKING -> "Martelage"
        else -> "Relevé"
    }
    val status get() = when (session.martelageState) {
        MartelageStates.PAUSED -> "en pause"
        MartelageStates.RUNNING -> "en cours"
        MartelageStates.CLOSED -> "terminé"
        else -> if (session.dateFin != null) "terminé" else "enregistré"
    }
}

internal data class ForestParcel(
    val parcel: Parcelle,
    val plots: List<Placette> = emptyList(),
    val surveys: List<ForestSurvey> = emptyList(),
) {
    val count = plots.count { !it.wholeForestParcel }
    val detail = listOfNotNull(parcel.surfaceHa?.let { it.forestArea() + " ha" },
        count.forestCount("placette"), "Parcelle entière".takeIf { plots.size > count }).joinToString(" · ")
}

internal fun trackedForestArea(parcels: List<Parcelle>): Double? {
    if (parcels.isEmpty() || parcels.any { it.surfaceHa?.let { v -> v.isFinite() && v >= 0 } != true }) return null
    return parcels.sumOf { it.surfaceHa ?: 0.0 }
}

internal data class ForestDossier(
    val parcels: List<ForestParcel>,
    val management: ForestManagementReference?,
) {
    val plots = parcels.sumOf { it.count }
    val surveys = parcels.flatMap { it.surveys }.sortedByDescending { it.session.dateFin ?: it.session.dateDebut }
    val openSurveys = surveys.filter { it.active }
    val area = trackedForestArea(parcels.map { it.parcel })
}

/** Seules les références vérifiées sont proposées. Elles ne modifient pas les champs saisis. */
internal data class ForestManagementReference(
    val label: String, val period: String, val area: String, val url: String,
    val dates: String, val approved: String, val approval: String,
)

internal fun forestReference(forest: Foret, parcels: List<Parcelle>): ForestManagementReference? {
    // ONF, aménagement A042370P. Pour les anciens imports sans identifiant,
    // contrôler aussi l'emprise de la parcelle ONF 23, et non le seul nom du dossier.
    val match = forest.sourceForestId?.let { it == "F17273I" } ?: (
        forest.nom.trim().equals("Forêt domaniale de Lanmary", true) &&
            forestDepartment(forest.departement)?.numDept == "24" && parcels.any {
                it.name.trim() == "23" && ParcelFootprint.read(it)?.let { shape ->
                    shape.contains(0.822179, 45.243125) && abs(shape.area - 169892.16) < 400
                } == true
            })
    return if (match) ForestManagementReference(
        "Lanmary", "2023 – 2042", "795 ha", "https://www.onf.fr/%2Ba/A042370P",
        "1er janvier 2023 – 31 décembre 2042", "2 juin 2026",
        "https://info.agriculture.gouv.fr/boagri/document_administratif-4e0f453e-09e8-46e9-a786-3527b89ca4ca",
    ) else null
}

private fun ForestryCounterApplication.forestParcel(parcel: Parcelle): Flow<ForestParcel> {
    val id = parcel.id
    return combine(placetteRepository.getPlacettesByParcelle(id), inventaireSessionRepository.getByParcelle(id),
        database.tigeDao().observeSessionStemCounts(id).distinctUntilChanged()) { points, sessions, stems ->
        val plots = points.filter { it.deletedAt == null && it.parcelleId == id }.sortedWith(
            compareBy<Placette> { it.wholeForestParcel }.thenBy {
                it.name?.trim()?.takeLastWhile(Char::isDigit)?.toIntOrNull() ?: Int.MAX_VALUE
            }.thenBy { it.name }.thenBy { it.createdAt }
        )
        val byId = plots.associateBy { it.id }
        val surveys = sessions.filter {
            it.deletedAt == null && it.parcelleId == id && (it.placetteId == null || it.placetteId in byId)
        }
        val counts = stems.associate { it.sessionId to it.total }
        val clock = if (surveys.any { it.martelageState == MartelageStates.RUNNING })
            inventaireSessionRepository.currentClockReading() else null
        ForestParcel(parcel, plots, surveys.map { session ->
            val where = listOfNotNull(parcel.forestLabel, byId[session.placetteId]?.forestLabel).joinToString(" · ")
            // Une ancienne session clôturée peut être dépourvue de contexte scellé.
            val purpose = try { surveyContextRepository.getContext(session.sessionId)?.draft?.purpose }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: IllegalStateException) { null }
            ForestSurvey(clock?.let { session.forForestDisplay(it) } ?: session, purpose, where, counts[session.sessionId] ?: 0)
        })
    }
}

internal fun ForestryCounterApplication.observeForestDossier(state: ForestDetailUiState.Success): Flow<ForestDossier> = flow {
    val access = requireNotNull(state.accessSnapshot)
    val id = state.foret.foretId
    fun allowed() = businessReadAccess.isCurrent(access) && businessReadAccess.canReadForest(id, access) &&
        state.parcelles.all { businessReadAccess.canReadParcelle(it.id, access) }
    check(allowed() && businessReadAccess.revalidate(access))
    val reference = forestReference(state.foret, state.parcelles)
    val flows = state.parcelles.map { forestParcel(it) }
    val parcels = if (flows.isEmpty()) flowOf(emptyList()) else combine(flows) { it.toList() }
    emitAll(parcels.map {
        check(allowed() && businessReadAccess.revalidate(access))
        ForestDossier(it, reference)
    })
}.flowOn(Dispatchers.IO)
