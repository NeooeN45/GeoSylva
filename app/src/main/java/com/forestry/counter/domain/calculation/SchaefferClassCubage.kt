package com.forestry.counter.domain.calculation

import com.forestry.counter.domain.model.MartelageSnapshotFingerprint
import com.forestry.counter.domain.model.Parcelle
import com.forestry.counter.domain.model.Placette
import com.forestry.counter.domain.model.Tige
import kotlinx.serialization.Serializable
import java.util.Locale

/**
 * J.-Y. Massenet, Tarifs de cubage, chap. 6, 21/11/2010, p. 17 à 21, tableaux 3 et 5.
 * Diamètre en cm à 1,30 m. Le facteur V45 vaut (8 + n) / 10 m³.
 * Estimation par classes exclusivement, sans tarif par défaut, interpolation ni extrapolation.
 * La qualification d'une mesure individuelle reste du ressort de CubageInputAdmissibility.
 */
@Serializable
enum class SchaefferSeries(val methodId: String, val label: String, private val denominator: Long) {
    RAPID("SCHAEFFER_RAPID_CLASS", "Schaeffer rapide", 14_000L),
    SLOW("SCHAEFFER_SLOW_CLASS", "Schaeffer lent", 18_000L);

    private fun numerator(number: Int, diameterCm: Double): Long? {
        if (number !in 1..20 || !accepts(diameterCm)) return null
        val d = diameterCm.toLong()
        return (8L + number) * (d - 5) * when (this) {
            RAPID -> d - 10
            SLOW -> d
        }
    }

    fun volumeM3(number: Int, diameterCm: Double): Double? =
        numerator(number, diameterCm)?.toDouble()?.div(denominator)

    // Les numérateurs entiers rendent les sommes indépendantes de l'ordre des tiges.
    internal fun total(number: Int, trees: List<Tige>): Double? {
        if (trees.isEmpty()) return null
        var sum = 0L
        for (tree in trees) sum += numerator(number, tree.diamCm) ?: return null
        return sum.toDouble() / denominator
    }

    /** Même calcul entier que pour les tiges, en au plus 18 classes pour chaque essai. */
    internal fun totalByClass(number: Int, classes: Map<Int, Int>): Double? {
        if (classes.isEmpty()) return null
        var sum = 0L
        for ((diameter, count) in classes) {
            if (count < 1) return null
            sum += (numerator(number, diameter.toDouble()) ?: return null) * count
        }
        return sum.toDouble() / denominator
    }

    companion object {
        fun accepts(diameterCm: Double) = diameterCm in 15.0..100.0 && diameterCm % 5.0 == 0.0
    }
}

/** Confirmation limitée au relevé affiché et à ses entrées exactes. Jamais un réglage global. */
@Serializable
data class ClassTariffConfirmation(
    val series: SchaefferSeries,
    val number: Int,
    val methodVersion: String,
    val diameterHeightCm: Int,
    val sessionId: String,
    val plotId: String,
    val sourceFingerprint: String,
)

internal data class ClassCubageResult(
    val totalM3: Double,
    val byEssence: Map<String, Double>,
    val method: String,
    val reference: String,
)

object SchaefferClassCubage {
    const val VERSION = "1.0.0"
    const val ENGINE = "geosylva-observation-synthesis-4"
    const val POLICY = "explicit-schaeffer-classes-d130-v1;all-stems-required;no-commercial-volume"

    fun confirm(
        series: SchaefferSeries, number: Int, parcel: Parcelle, plot: Placette, sessionId: String, rows: List<Tige>,
    ): ClassTariffConfirmation? {
        if (number !in 1..20 || parcel.deletedAt != null || plot.deletedAt != null || parcel.id.isBlank() ||
            plot.parcelleId != parcel.id || plot.id.isBlank() || sessionId.isBlank() || rows.isEmpty()) return null
        val ids = HashSet<String>()
        if (rows.any { t ->
                t.id.isBlank() || !ids.add(t.id) || t.deletedAt != null || t.version < 1 ||
                    t.parcelleId != parcel.id || t.placetteId != plot.id || t.sessionId != sessionId ||
                    t.essenceCode.isBlank() || !SchaefferSeries.accepts(t.diamCm)
            }) return null
        val fingerprint = try {
            MartelageSnapshotFingerprint.compute(parcel, listOf(plot), rows)
        } catch (_: IllegalArgumentException) {
            return null
        }
        return ClassTariffConfirmation(series, number, VERSION, 130, sessionId, plot.id, fingerprint)
    }

    internal fun calculate(
        confirmed: ClassTariffConfirmation, parcel: Parcelle, plots: List<Placette>,
        plotId: String?, sessionId: String?, rows: List<Tige>,
    ): ClassCubageResult? {
        val plot = plots.singleOrNull { it.id == plotId } ?: return null
        val series = confirmed.series
        val number = confirmed.number
        if (sessionId == null || confirm(series, number, parcel, plot, sessionId, rows) != confirmed) return null
        val totals = rows.groupBy { it.essenceCode.trim().uppercase(Locale.ROOT) }
            .mapValues { (_, trees) -> series.total(number, trees) ?: return null }
        return ClassCubageResult(
            series.total(number, rows) ?: return null, totals, "${series.label} n° $number",
            "J.-Y. Massenet (2010), Tarifs de cubage, chap. 6, p. 17–21 · ${series.methodId} v$VERSION · D à 1,30 m",
        )
    }
}
