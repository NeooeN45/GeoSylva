package com.forestry.counter.domain.calculation

import java.util.Locale
import kotlin.math.PI

internal enum class BalanceMetric { VOLUME, STEMS, BASAL }

/** Chiffres sur les tiges observées. Les arrondis interviennent uniquement à l’affichage. */
internal data class LotMeasurements(val stems: Int, val volume: Double, val basal: Double) {
    /** Le dénominateur est le lot pour la répartition, l’inventaire initial pour le prélèvement. */
    fun share(total: LotMeasurements, metric: BalanceMetric): Double = when (metric) {
        BalanceMetric.VOLUME -> 100.0 * volume / total.volume
        BalanceMetric.STEMS -> 100.0 * stems / total.stems
        BalanceMetric.BASAL -> 100.0 * basal / total.basal
    }
}

internal data class DiameterBalance(val diameter: Int, val part: LotMeasurements)

internal data class SpeciesBalance(
    val code: String,
    val name: String,
    val family: CubageFamily,
    val part: LotMeasurements,
    val classes: List<DiameterBalance>,
)

internal data class SurveyBalance(
    val total: LotMeasurements,
    val species: List<SpeciesBalance>,
    val classes: List<DiameterBalance>,
) {
    companion object {
        /** Rejoue le lot et les confirmations. Aucune tige non qualifiée ne participe au bilan. */
        fun read(source: FamilyCubageSource, result: FamilyCubageResult): SurveyBalance? {
            val opening = FamilyCubage.open(source)
            val stamp = opening.stamp ?: return null
            val confirmed = result.confirmations.mapValues { (_, c) ->
                FamilySelection(FamilyTariff(c.series, c.number), true)
            }
            if (FamilyCubage.confirm(source, opening, confirmed) != result) return null
            val bySpecies = source.trees.groupBy { it.essenceCode.trim().uppercase(Locale.ROOT) }
            val species = bySpecies.toSortedMap().map { (code, rows) ->
                val family = result.families.getValue(code)
                val rate = result.confirmations.getValue(family)
                val classes = rows.groupingBy { it.diamCm.toInt() }.eachCount().toSortedMap().map { (d, n) ->
                    val volume = rate.series.totalByClass(rate.number, mapOf(d to n)) ?: return null
                    DiameterBalance(d, LotMeasurements(n, volume, PI * d * d * n / 40_000.0))
                }
                val totals = LotMeasurements(rows.size, result.byEssence.getValue(code), classes.sumOf { it.part.basal })
                SpeciesBalance(code, stamp.names.getValue(code), family, totals, classes)
            }.sortedWith(compareBy<SpeciesBalance> { it.family }.thenByDescending { it.part.volume }.thenBy { it.code })
            val classes = species.flatMap { it.classes }.groupBy { it.diameter }.toSortedMap().map { (d, rows) ->
                DiameterBalance(d, LotMeasurements(rows.sumOf { it.part.stems }, rows.sumOf { it.part.volume },
                    rows.sumOf { it.part.basal }))
            }
            return SurveyBalance(LotMeasurements(source.trees.size, result.totalM3, classes.sumOf { it.part.basal }),
                species, classes)
        }
    }
}

internal data class TariffDifference(val current: Double, val trial: Double) {
    val delta get() = trial - current
}

internal data class ClassTariffComparison(
    val current: Double, val trial: Double, val byFamily: Map<CubageFamily, TariffDifference>,
) {
    val delta get() = trial - current
}

internal fun compareClassTariffs(
    opening: FamilyCubageOpening,
    current: Map<CubageFamily, FamilyTariff?>,
    trial: Map<CubageFamily, FamilyTariff?>,
): ClassTariffComparison? {
    val ref = opening.preview(current) ?: return null
    val test = opening.preview(trial) ?: return null
    val rows = opening.groups.mapValues { (family, group) ->
        TariffDifference(group.preview(current[family]) ?: return null, group.preview(trial[family]) ?: return null)
    }
    return ClassTariffComparison(ref, test, rows)
}

/** Le verrou projette le tarif de départ sans écraser la saisie en cours.
 * Un essai ne vit que dans le panneau ouvert pour ce relevé. */
internal class FamilyTariffTrial private constructor(
    val initial: Map<CubageFamily, FamilyTariff>,
    val edits: Map<CubageFamily, FamilyTariff>,
    val frozen: Set<CubageFamily>,
) {
    val effective = edits.mapValues { (family, value) ->
        if (family in frozen) initial.getValue(family) else value
    }
    val changed get() = effective != initial

    fun toggle(family: CubageFamily): FamilyTariffTrial {
        if (initial.size < 2 || family !in initial) return this
        return FamilyTariffTrial(initial, edits, if (family in frozen) frozen - family else frozen + family)
    }

    fun edit(family: CubageFamily, rate: FamilyTariff): FamilyTariffTrial {
        if (family in frozen || family !in initial || !rate.valid) return this
        return FamilyTariffTrial(initial, edits + (family to rate), frozen)
    }

    companion object {
        fun start(rates: Map<CubageFamily, FamilyTariff?>): FamilyTariffTrial? {
            if (rates.isEmpty()) return null
            val initial = rates.mapValues { (_, rate) -> rate?.takeIf { it.valid } ?: return null }
            val edits = initial.mapValues { (_, rate) ->
                rate.copy(number = if (rate.number == 20) 19 else rate.number + 1)
            }
            return FamilyTariffTrial(initial, edits, emptySet())
        }
    }
}
