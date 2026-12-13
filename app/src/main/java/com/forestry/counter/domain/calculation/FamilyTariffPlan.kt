package com.forestry.counter.domain.calculation

import com.forestry.counter.domain.model.MartelageSnapshotFingerprint
import com.forestry.counter.domain.model.Parcelle
import com.forestry.counter.domain.model.Placette
import com.forestry.counter.domain.model.Tige
import kotlinx.serialization.Serializable
import java.util.Locale

/** Répartition immuable d'un calcul mixte. Les confirmations portent sur deux sous-ensembles disjoints. */
@Serializable
data class FamilyTariffPlan(
    val confirmations: Map<CubageFamily, ClassTariffConfirmation>,
    val families: Map<String, CubageFamily>,
    val fingerprint: String,
) {
    companion object {
        const val ENGINE = "geosylva-observation-synthesis-5"
        const val POLICY = "explicit-schaeffer-families-d130-v1;all-stems-required;no-commercial-volume"
    }

    internal fun calculate(parcel: Parcelle, plots: List<Placette>, plotId: String?, sessionId: String?,
                           rows: List<Tige>): ClassCubageResult? {
        val plot = plots.singleOrNull { it.id == plotId } ?: return null
        if (sessionId == null || rows.isEmpty() || confirmations.keys != CubageFamily.entries.toSet() ||
            rows.map { it.id }.distinct().size != rows.size ||
            rows.map { it.essenceCode.trim().uppercase(Locale.ROOT) }.toSet() != families.keys ||
            families.values.toSet() != confirmations.keys) return null
        val current = try {
            MartelageSnapshotFingerprint.compute(parcel, listOf(plot), rows)
        } catch (_: IllegalArgumentException) { return null }
        if (current != fingerprint) return null
        val results = confirmations.toSortedMap().map { (family, confirmation) ->
            val subset = rows.filter { families[it.essenceCode.trim().uppercase(Locale.ROOT)] == family }
            val result = SchaefferClassCubage.calculate(confirmation, parcel, plots, plotId, sessionId, subset)
                ?: return null
            val label = if (family == CubageFamily.FEUILLUS) "Feuillus" else "Résineux"
            result.copy(method = "$label · ${result.method}")
        }
        return ClassCubageResult(results.sumOf { it.totalM3 },
            results.flatMap { it.byEssence.toList() }.toMap(), results.joinToString(" / ") { it.method },
            results.map { it.reference }.distinct().joinToString(" / "))
    }
}
