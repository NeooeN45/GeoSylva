package com.forestry.counter.domain.calculation

import java.math.BigDecimal
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Contrôle local de la table commune Algan. Le document ne contient que les classes,
 * effectifs et calculs à rejouer. Il n'atteste ni l'origine ni la justesse des mesures.
 */
internal object AlganProof {
    @Serializable
    private data class Line(val famille: String, val diametreCm: Int, val nombre: Int)

    @Serializable
    private data class Scenario(val numeros: Map<String, Int>, val dixiemesM3: Int)

    @Serializable
    private data class Proof(
        val schema: String,
        val hauteurCm: Int,
        val effectif: Int,
        val lignes: List<Line>,
        val retenu: Scenario,
        val essai: Scenario?,
    )

    /** Les PDF doivent aussi pouvoir traiter les grands lots hors du contrat d'échange. */
    fun verify(report: SurveyReport): CubageSurvey {
        require(report.decision.method == ExtraMethod.ALGAN)
        return SurveyCubage.verify(report)
    }

    /** Sérialisation en mémoire uniquement, sans écriture sur disque ni synchronisation. */
    fun encode(report: SurveyReport): String {
        require(report.stems.size in 1..10_000)
        val survey = verify(report)
        // Le moteur a déjà refusé toute classe absente, litigieuse ou non entière.
        val lines = survey.stems.groupingBy { it.family to it.diameter.toInt() }.eachCount()
            .toSortedMap(compareBy({ it.first }, { it.second }))
            .map { (key, count) -> Line(key.first.name, key.second, count) }

        fun scenario(values: Map<CubageMeasure, String>, volume: Double): Scenario {
            val numbers = survey.families.associate { it.name to values.getValue(survey.numberField(it)).toInt() }
            val tenths = BigDecimal.valueOf(volume).movePointRight(1).intValueExact()
            return Scenario(numbers, tenths)
        }
        return Json.encodeToString(Proof(
            schema = "geosylva.algan.commun.1",
            hauteurCm = 130,
            effectif = survey.stems.size,
            lignes = lines,
            retenu = scenario(report.decision.values, report.retained.volume),
            essai = report.decision.trial?.let { scenario(it, requireNotNull(report.trial).volume) },
        ))
    }
}
