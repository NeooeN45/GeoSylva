package com.forestry.counter.presentation.screens.field

import com.forestry.counter.domain.field.*
import com.forestry.counter.domain.model.PlotNumbering
import java.text.Normalizer
import java.util.Locale
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// La date de saisie n'est utilisée que si la date du constat est indisponible.
internal data class JournalEntryDate(val millis: Long, val observed: Boolean, val zone: ZoneId) {
    val day: LocalDate get() = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
}
internal fun journalEntryDate(entry: FieldEntry): JournalEntryDate {
    val zone = runCatching { ZoneId.of(entry.form.zone) }.getOrDefault(ZoneId.of("UTC"))
    val observed = runCatching { entry.form.observedInstant() }.getOrNull()
    return JournalEntryDate(observed ?: entry.recordedAt, observed != null, zone)
}
/** Only entries already returned for the authorized target participate in a history. */
internal fun journalCorrectionHistory(entries: List<FieldEntry>, selectedId: String): List<FieldEntry> {
    val selected = entries.firstOrNull { it.id == selectedId } ?: return emptyList()
    val sameTarget = entries.filter { it.target == selected.target }
    val connected = mutableSetOf(selected.id)
    do {
        val previousSize = connected.size
        sameTarget.forEach { entry ->
            if (entry.id in connected) entry.form.correctionOf?.let { connected += it }
            if (entry.form.correctionOf in connected) connected += entry.id
        }
    } while (connected.size != previousSize)
    return sameTarget.filter { it.id in connected }.sortedWith(compareByDescending<FieldEntry> { it.recordedAt }.thenBy { it.id })
}

/** L'ordre des corrections suit les liens, même si deux saisies partagent la même heure. */
internal fun journalHistoryForDisplay(history: List<FieldEntry>, activeIds: Set<String>): List<FieldEntry> {
    val byId = history.associateBy { it.id }
    val ordered = linkedMapOf<String, FieldEntry>()
    for (active in history.filter { it.id in activeIds }) {
        var entry: FieldEntry? = active
        while (entry != null && entry.target == active.target && !ordered.containsKey(entry.id)) {
            ordered[entry.id] = entry
            entry = entry.form.correctionOf?.let(byId::get)
        }
    }
    return ordered.values.toList() + history.filterNot { it.id in ordered }
}

internal fun joinedObservedDate(date: String, time: String): String =
    if (date.isEmpty() && time.isEmpty()) "" else "$date $time"

internal val FieldTarget.isForestJournal: Boolean
    get() = kind == FieldTargetKind.FOREST || kind == FieldTargetKind.PARCEL || kind == FieldTargetKind.PLOT

internal fun FieldTarget.caption(label: String): String {
    val name = label.trim()
    return when (kind) {
        FieldTargetKind.PARCEL -> if (name.startsWith("Parcelle ", true)) name else "Parcelle $name"
        FieldTargetKind.PLOT -> if (PlotNumbering.isStandard(name)) "Placette ${PlotNumbering.number(name)}" else name
        else -> name
    }
}

internal enum class JournalQuick { ALL, PHOTO, LOCATION }
internal data class JournalQuery(
    val text: String = "",
    val quick: JournalQuick = JournalQuick.ALL,
    val kind: FieldEntryKind? = null,
    val today: Boolean = false,
    val oldest: Boolean = false,
) {
    val hasFilters get() = kind != null || today || oldest
}

internal fun FieldEntryKind.shortTitle(): String = when (this) {
    FieldEntryKind.NOTE -> "Note terrain"
    FieldEntryKind.ACCESS -> "Accès"
    FieldEntryKind.INCIDENT -> "Incident"
    FieldEntryKind.BEFORE -> "Avant travaux"
    FieldEntryKind.AFTER -> "Après travaux"
    FieldEntryKind.ACTIVITY -> "Activité"
    else -> "Autre"
}

private val accents = Regex("\\p{M}+")
private val spaces = Regex("\\s+")
private fun String.searchable() = Normalizer.normalize(lowercase(Locale.FRENCH), Normalizer.Form.NFD)
    .replace(accents, "").replace('’', ' ').replace('\'', ' ').trim()

internal fun FieldEntryForm.hasPoint() = latitude.isNotBlank() && longitude.isNotBlank()

private fun FieldEntryForm.searchText(): String {
    val keywords = when (kind) {
        FieldEntryKind.INCIDENT -> "dégât"
        FieldEntryKind.ACCESS -> "restrictions"
        FieldEntryKind.BEFORE, FieldEntryKind.AFTER -> "état"
        FieldEntryKind.ACTIVITY -> "temps"
        else -> ""
    }
    return listOf(title, notes, keywords, preset()?.title.orEmpty(), kind.shortTitle(), vehicle, restriction, equipment, observed,
        latitude, longitude, product, defects, correctionReason).joinToString(" ").searchable()
}

internal fun journalResults(
    rows: List<FieldEntry>, target: FieldTarget, query: JournalQuery, now: Instant,
): List<FieldEntry> {
    val terms = query.text.searchable().split(spaces).filter(String::isNotBlank)
    val matched = FieldBalance.active(rows.filter { it.target == target }).asSequence().filter { entry ->
        val form = entry.form
        (query.kind == null || form.kind == query.kind) &&
            (query.quick != JournalQuick.PHOTO || form.photoIds.isNotEmpty()) &&
            (query.quick != JournalQuick.LOCATION || form.hasPoint()) &&
            (terms.isEmpty() || form.searchText().let { full -> terms.all { full.contains(it) } })
    }.map { it to journalEntryDate(it) }
        .filter { (_, date) -> !query.today || date.day == now.atZone(date.zone).toLocalDate() }
    val order = compareBy<Pair<FieldEntry, JournalEntryDate>> { it.second.millis }
        .thenBy { it.first.recordedAt }.thenBy { it.first.id }
    return matched.sortedWith(if (query.oldest) order else order.reversed()).map { it.first }.toList()
}

/** Les indications restent hors du compte rendu. Aucune valeur terrain ne vient du modèle. */
internal enum class JournalPreset(val title: String, val kind: FieldEntryKind, val prompt: String) {
    WINDFALL("Chablis", FieldEntryKind.INCIDENT, "Nombre de tiges, essences, passage possible et intervention à prévoir."),
    DECLINE("Dépérissement", FieldEntryKind.INCIDENT, "Essences, symptômes observés et étendue. Un relevé DEPERIS reste distinct."),
    REGENERATION("Régénération", FieldEntryKind.NOTE, "Essences, densité, hauteur des semis et concurrence."),
    GAME("Dégâts de gibier", FieldEntryKind.INCIDENT, "Abroutissement, frottis ou écorçage, essences et proportion touchée."),
    ACCESS("Accès à la parcelle", FieldEntryKind.ACCESS, "Itinéraire et portance. Indiquez le véhicule et les restrictions constatées."),
    BEFORE("Avant travaux", FieldEntryKind.BEFORE, "État initial, zones sensibles et points à photographier."),
    AFTER("Après travaux", FieldEntryKind.AFTER, "État du sol, dégâts éventuels et remises en état à vérifier."),
    HABITAT("Arbre habitat", FieldEntryKind.NOTE, "Essence, diamètre et dendromicrohabitats réellement observés."),
    SURVEY("Visite de terrain", FieldEntryKind.ACTIVITY, "Précisez la durée réelle, le matériel et les opérations réalisées."),
}

internal fun FieldEntryForm.preset() = journalTemplate?.let { code ->
    JournalPreset.entries.firstOrNull { it.name == code.name && it.kind == kind }
}

/** L'utilisateur a explicitement choisi le modèle. Le titre reste modifiable indépendamment. */
internal fun FieldEntryForm.choosePreset(preset: JournalPreset, place: String, now: Instant): FieldEntryForm {
    if (preset != JournalPreset.SURVEY && withoutSuggestedActivity() != this)
        return withoutSuggestedActivity().choosePreset(preset, place, now)
    if (!allowsPreset(preset)) return this
    val generated = this.preset()?.let { it.generatedTitle(place) }
    val base = if (generated != null && title == generated) copy(title = "") else this
    return base.withPreset(preset, place, now).copy(journalTemplate = FieldJournalTemplate.valueOf(preset.name))
}

private fun JournalPreset.generatedTitle(place: String) =
    listOf(title, place.trim()).filter(String::isNotEmpty).joinToString(" · ").take(200).dropLastWhile { it.isHighSurrogate() }

internal fun FieldEntryForm.allowsPreset(preset: JournalPreset): Boolean {
    if (preset == JournalPreset.SURVEY && activity != null && activity != FieldActivity.SURVEY) return false
    if (correctionOf != null || kind in FieldEntryForm.quantityKinds || kind == FieldEntryKind.QUALITY) return false
    if (kind == preset.kind) return true
    return listOf(vehicle, restriction, equipment, durationMinutes, product, defects, quantity, convention, counterparty,
        destination, documentReference, passageReference).all(String::isBlank) && activity == null && unit == null && remainder == null
}

internal fun FieldEntryForm.observationAt(now: Instant): String? = runCatching {
    val value = now.atZone(ZoneId.of(zone)).format(FieldEntryForm.dateFormat)
    copy(observed = value).observedInstant()
    value
}.getOrNull()

internal fun FieldEntryForm.withPreset(preset: JournalPreset, place: String, now: Instant): FieldEntryForm {
    if (!allowsPreset(preset)) return this
    val date = observed.ifBlank { observationAt(now).orEmpty() }
    return copy(
        kind = preset.kind,
        title = title.ifBlank { preset.generatedTitle(place) },
        observed = date,
        activity = activity ?: FieldActivity.SURVEY.takeIf { preset.kind == FieldEntryKind.ACTIVITY },
    )
}
