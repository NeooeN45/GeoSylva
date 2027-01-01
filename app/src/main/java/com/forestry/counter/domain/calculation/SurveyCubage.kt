package com.forestry.counter.domain.calculation

import com.forestry.counter.domain.calculation.CubageMeasure.*
import com.forestry.counter.domain.calculation.ExtraMethod.*
import java.security.MessageDigest
import java.util.Collections
import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Les attestations ne vivent que pendant la saisie de ce relevé. */
internal data class SurveyChoice(
    val method: ExtraMethod,
    val values: Map<CubageMeasure, String>,
    val at130: Boolean,
    val checked: Set<String> = emptySet(),
    val trial: Map<CubageMeasure, String>? = null,
)

/** Décision pour un état exact du relevé. Aucune tige ni aucun volume stocké dans les préférences. */
@Serializable
internal data class SurveyDecision(
    val version: String,
    val fingerprint: String,
    val confirmedAt: Long,
    val method: ExtraMethod,
    val values: Map<CubageMeasure, String>,
    val trial: Map<CubageMeasure, String>?,
    val checksum: String,
)

/** Référence en mémoire de l'état confirmé ou relu. Absente du contrat de stockage. */
internal sealed interface SurveyOrigin

internal class SurveyReport(
    val decision: SurveyDecision,
    val retained: CubageCheckResult.Total,
    val trial: CubageCheckResult.Total?,
    val stems: List<CubageStem>,
    val revision: Int,
    val origin: SurveyOrigin,
)

internal fun CubageSurvey.numberField(family: CubageFamily) = when {
    !mixed -> N
    family == CubageFamily.FEUILLUS -> N_BROAD
    else -> N_CONIFER
}

internal fun CubageSurvey.suggestedNumbers(defaults: Map<CubageFamily, Int>): Map<CubageMeasure, String> =
    families.mapNotNull { family ->
        defaults[family]?.takeIf { it in 1..20 }?.let { numberField(family) to it.toString() }
    }.toMap()

/** La synthèse concerne toutes les tiges de la session sur une placette.
 * Les calculs à l'hectare et les mesures de bois abattu restent des fiches autonomes. */
internal object SurveyCubage {
    const val VERSION = "cubage-releve-1"

    private fun digest(raw: String) = MessageDigest.getInstance("SHA-256")
        .digest(raw.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(Locale.ROOT, it) }

    private class Input(val survey: CubageSurvey, val key: String)

    // Garder les références immuables déjà contrôlées, sans doubler les mesures.
    // La commune reste dans la projection initiale, jamais déduite du nom du tarif.
    private class Confirmed(
        val survey: CubageSurvey,
        val decision: SurveyDecision,
        val revision: Int,
    ) : SurveyOrigin

    private fun input(source: FamilyCubageSource): Input? {
        val session = source.session
        if (session.recoveryRequired) return null
        val opening = FamilyCubage.open(source)
        val survey = opening.survey ?: return null
        val raw = opening.sourceFingerprint ?: return null
        // La projection V2 fige la parcelle, la placette et les tiges, pas le catalogue ni la session.
        val codes = survey.stems.mapTo(hashSetOf()) { it.species }
        val catalog = source.species.filter {
            it.deletedAt == null && it.code.trim().uppercase(Locale.ROOT) in codes
        }.sortedBy { it.code }
        // Les points GPS de suivi modifient traceJson et la version technique sans modifier les mesures.
        // On vérifie séparément le cycle de vie, les droits et la concordance stricte d'une révision scellée.
        val key = digest(Json.encodeToString(listOf(VERSION, raw, Json.encodeToString(listOf(
                session.sessionId, session.campaignId, session.previousSessionId, session.dateDebut.toString(),
                session.revisionNumber.toString(), session.methode, session.objectifSession,
                session.intensiteEchantillonnagePct?.toString(),
            )),
            Json.encodeToString(catalog.map { listOf(it.code, it.name, it.categorie, it.version.toString()) }))))
        return Input(survey, key)
    }

    fun fingerprint(source: FamilyCubageSource): String? = input(source)?.key

    /** Seuls les numéros de la table commune sont transposables à une prochaine saisie. */
    fun defaults(report: SurveyReport): Map<CubageFamily, Int> {
        val decision = report.decision
        if (decision.method != ALGAN) return emptyMap()
        val families = report.stems.map { it.family }.distinct()
        return families.associateWith { family ->
            val field = if (families.size == 1) N else if (family == CubageFamily.FEUILLUS) N_BROAD else N_CONIFER
            decision.values.getValue(field).toInt()
        }
    }

    fun confirm(source: FamilyCubageSource, choice: SurveyChoice, confirmedAt: Long): SurveyReport? {
        if (source.snapshot != null || confirmedAt < source.session.dateDebut) return null
        if (!choice.at130 || !choice.method.onSurvey || confirmedAt <= 0L) return null
        val input = input(source) ?: return null
        return calculate(source, input, choice, confirmedAt)
    }

    /** Recalcul d'une décision existante. Ne fournit aucune attestation pour un nouveau lot. */
    fun replay(source: FamilyCubageSource, decision: SurveyDecision): SurveyReport? {
        if (decision.confirmedAt < source.session.dateDebut ||
            (source.snapshot != null && decision.confirmedAt > source.snapshot.closedAt)) return null
        if (decision.version != VERSION || decision.confirmedAt <= 0L || !decision.method.onSurvey) return null
        val input = input(source) ?: return null
        if (decision.fingerprint != input.key) return null
        val checked = checkedOnReplay(input.survey, decision.method)
        val choice = SurveyChoice(decision.method, decision.values, true, checked, decision.trial)
        return calculate(source, input, choice, decision.confirmedAt)?.takeIf { it.decision == decision }
    }

    /** Réservé à la relecture. Une première confirmation exige les vérifications explicites de la saisie. */
    private fun checkedOnReplay(survey: CubageSurvey, method: ExtraMethod): Set<String> =
        if (method == DOUGLAS_HT) survey.stems.mapTo(hashSetOf()) { it.id } else emptySet()

    /** Rejouer chaque scénario avant toute écriture. La même somme ne suffit pas à valider ses lignes. */
    fun verify(report: SurveyReport): CubageSurvey {
        val origin = report.origin
        require(origin is Confirmed)
        val decision = origin.decision
        require(report.decision == decision && report.revision == origin.revision)
        require(decision.version == VERSION && decision.confirmedAt > 0 && origin.revision > 0)
        val survey = origin.survey
        if (report.stems !== survey.stems) {
            // Un tri différent est permis. Chaque identifiant doit garder toutes ses mesures.
            require(report.stems.size == survey.stems.size)
            val remaining = survey.stems.associateByTo(hashMapOf()) { it.id }
            require(report.stems.all { remaining.remove(it.id) == it } && remaining.isEmpty())
        }
        val method = decision.method
        require(method.onSurvey && survey.confirmationLimit(method) == null)
        val trial = decision.trial
        require((trial == null) == (report.trial == null))
        // Total est une classe de données. Le test porte aussi sur les effectifs, les codes,
        // les ventilations, les paramètres affichés et les volumes avant arrondi.
        require(survey.calculate(method, decision.values, checkedOnReplay(survey, method)) == report.retained)
        if (trial != null) {
            require(method == ALGAN && trial != decision.values)
            require(survey.calculate(method, trial) == report.trial)
        }
        return survey
    }

    private fun calculate(
        source: FamilyCubageSource, input: Input, choice: SurveyChoice, date: Long,
    ): SurveyReport? {
        val method = choice.method
        if (input.survey.confirmationLimit(method) != null) return null
        val values = Collections.unmodifiableMap(choice.values.toSortedMap())
        val retained = input.survey.calculate(method, values, choice.checked) as? CubageCheckResult.Total ?: return null
        val other = choice.trial?.let { Collections.unmodifiableMap(it.toSortedMap()) }
        val trial = if (other != null) {
            // Les deux colonnes portent sur le même compartiment et exactement les mêmes arbres.
            if (method != ALGAN || other == values) return null
            input.survey.calculate(method, other) as? CubageCheckResult.Total ?: return null
        } else null
        val record = SurveyDecision(VERSION, input.key, date, method, values, other, "")
        // Contrôle de cohérence d'un stockage local, sans prétention de signature cryptographique.
        val decision = record.copy(checksum = digest(Json.encodeToString(record)))
        val revision = source.session.revisionNumber
        val origin = Confirmed(input.survey, decision, revision)
        return SurveyReport(decision, retained, trial, input.survey.stems, revision, origin)
    }
}
