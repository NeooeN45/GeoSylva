package com.forestry.counter.presentation.screens.field

import com.forestry.counter.domain.field.*
import java.math.BigDecimal
import java.util.Locale

internal data class ObservationPoint(val lat: Double, val lon: Double, val accuracy: Double? = null)

internal fun observationPoint(lat: String, lon: String): ObservationPoint? = try {
    val y = FieldEntryForm.decimal(lat)
    val x = FieldEntryForm.decimal(lon)
    if (y.abs() <= BigDecimal("90") && x.abs() <= BigDecimal("180"))
        ObservationPoint(y.toDouble(), x.toDouble()) else null
} catch (_: IllegalArgumentException) { null }

internal fun observationFixValid(lat: Double, lon: Double, accuracy: Double, ageMs: Long) =
    lat in -90.0..90.0 && lon in -180.0..180.0 && accuracy.isFinite() && accuracy > 0 && ageMs in 0L..15_000L

internal fun Double.observationNumber(): String = BigDecimal.valueOf(this).stripTrailingZeros().toPlainString()

internal fun FieldEntryForm.withObservationPoint(point: ObservationPoint?): FieldEntryForm {
    if (point == null) return copy(latitude = "", longitude = "", accuracyM = "", locationSource = "MANUAL")
    if (!observationFixValid(point.lat, point.lon, point.accuracy ?: 1.0, 0)) return this
    val y = point.lat.observationNumber()
    val x = point.lon.observationNumber()
    val precision = point.accuracy?.observationNumber().orEmpty()
    if (maxOf(y.length, x.length, precision.length) > 64) return this
    return copy(latitude = y, longitude = x, accuracyM = precision,
        locationSource = if (point.accuracy == null) "MANUAL" else "GPS")
}

internal fun FieldEntryForm.validObservationDate() = runCatching { observedInstant() }.isSuccess

internal fun FieldEntryForm.addObservationGuide(text: String): FieldEntryForm {
    if (text.isBlank()) return this
    val joined = if (notes.isEmpty()) text else "$notes\n$text"
    return if (joined.length <= 5000) copy(notes = joined) else this
}

// La visite propose « Relevé ». Ce seul choix automatique ne doit pas bloquer le changement de modèle.
internal fun FieldEntryForm.withoutSuggestedActivity() =
    if (preset() == JournalPreset.SURVEY && activity == FieldActivity.SURVEY &&
        durationMinutes.isBlank() && equipment.isBlank()) copy(activity = null) else this

internal fun FieldEntryForm.canSwitchObservation(next: FieldEntryKind): Boolean =
    correctionOf == null && (kind == next || withoutSuggestedActivity().let {
        it.activity == null && listOf(it.durationMinutes, it.equipment, it.restriction, it.vehicle).all(String::isBlank)
    })

internal fun FieldEntryForm.freeObservation(next: FieldEntryKind) =
    if (canSwitchObservation(next)) selectFieldEntryKind(next).copy(journalTemplate = null) else this

internal data class ObservationPlan(
    val field: String, val question: String, val choices: List<String>, val detail: String,
)

private fun JournalPreset.plan() = when (this) {
    JournalPreset.WINDFALL -> ObservationPlan("Essences", "État du passage", listOf("Libre", "Partiel", "Bloqué"), "Intervention à prévoir")
    JournalPreset.DECLINE -> ObservationPlan("Essences", "Symptômes", listOf("Cime claire", "Bois mort", "Jaunissement"), "Étendue observée")
    JournalPreset.REGENERATION -> ObservationPlan("Essences", "Concurrence", listOf("Faible", "Moyenne", "Forte"), "Hauteur et densité des semis")
    JournalPreset.GAME -> ObservationPlan("Essences", "Dégât principal", listOf("Abroutissement", "Frottis", "Écorçage"), "Proportion touchée")
    JournalPreset.ACCESS -> ObservationPlan("Itinéraire", "Portance du sol", listOf("Bonne", "Limitée", "Faible"), "Points de vigilance")
    JournalPreset.BEFORE -> ObservationPlan("Secteur", "État du sol", listOf("Sec", "Humide", "Détrempé"), "Éléments à préserver")
    JournalPreset.AFTER -> ObservationPlan("Zone parcourue", "État du sol", listOf("Intact", "Tassé", "Orniéré"), "Remise en état")
    JournalPreset.HABITAT -> ObservationPlan("Essence", "Indice observé", listOf("Cavité", "Fente", "Bois mort"), "Diamètre et autres indices")
    JournalPreset.SURVEY -> ObservationPlan("Objectif", "Secteur parcouru", listOf("Forêt", "Parcelle", "Placette"), "Opérations réalisées")
}

internal data class ObservationGuide(
    val model: JournalPreset, val count: String = "", val value: String = "",
    val answer: Int? = null, val detail: String = "",
) {
    val plan = model.plan()
    val valid = count.isEmpty() || (model == JournalPreset.WINDFALL && count.matches(Regex("[1-9][0-9]{0,4}")))
    val text: String get() = buildList {
        val subject = value.trim().trimEnd('.')
        if (count.isNotEmpty() && valid) {
            val suffix = if (subject.isEmpty()) "" else " ($subject)"
            add("$count " + (if (count == "1") "tige" else "tiges") + " au sol$suffix.")
        } else if (subject.isNotEmpty()) {
            val label = if (plan.field == "Essences" && ',' !in subject) "Essence" else plan.field
            add("$label — $subject.")
        }
        answer?.let { plan.choices.getOrNull(it) }?.let {
            val choice = it.lowercase(Locale.FRENCH)
            add(when (model) {
                JournalPreset.WINDFALL -> "Passage $choice."
                JournalPreset.REGENERATION, JournalPreset.ACCESS, JournalPreset.BEFORE, JournalPreset.AFTER -> "${plan.question} $choice."
                else -> "${plan.question} — $choice."
            })
        }
        detail.trim().takeIf { it.isNotBlank() }?.let { add(if (it.last() in ".?!…") it else "$it.") }
    }.joinToString(" ")
}
