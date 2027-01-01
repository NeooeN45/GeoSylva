package com.forestry.counter.domain.calculation

import com.forestry.counter.domain.model.SurveyContextRecord
import com.forestry.counter.domain.model.SurveyPopulationScope
import com.forestry.counter.domain.model.SurveyPurpose
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement

/** La peinture et l’ordre de saisie n’identifient ni la destination, ni le même arbre. */
internal enum class MarkingIntent { UNKNOWN, CUT, KEEP, MIXED;
    val allowsSale get() = this == CUT
}

internal data class PlannedHarvest(
    val before: LotMeasurements,
    val marked: LotMeasurements,
    val remaining: LotMeasurements,
    val remainingBySpecies: Map<String, LotMeasurements>,
) {
    val basalPercent get() = marked.share(before, BalanceMetric.BASAL)
}

/** Rapprochement local de classes, soumis à une confirmation d’inclusion par l’opérateur. */
internal data class HarvestComparison private constructor(
    val sessionId: String,
    val revision: Int,
    val closedAt: Long,
    val before: LotMeasurements,
    private val marked: LotMeasurements,
    private val inventoryTotals: Map<String, LotMeasurements>,
    private val markingTotals: Map<String, LotMeasurements>,
    private val fingerprint: String,
    private val inventoryRevision: Int,
    private val markingRevision: Int,
) {
    fun simulate(intent: MarkingIntent, accepted: Boolean): PlannedHarvest? {
        if (intent != MarkingIntent.CUT || !accepted) return null
        fun LotMeasurements.after(part: LotMeasurements?): LotMeasurements = when {
            part == null -> this
            part.stems == stems -> LotMeasurements(0, 0.0, 0.0)
            else -> LotMeasurements(stems - part.stems, (volume - part.volume).coerceAtLeast(0.0),
                (basal - part.basal).coerceAtLeast(0.0))
        }
        // Les effectifs de chaque classe ont été rapprochés avant cette soustraction.
        return PlannedHarvest(before, marked, before.after(marked), inventoryTotals.mapValues { (code, total) ->
            total.after(markingTotals[code])
        })
    }

    companion object {
        private fun compatible(inventory: SurveyContextRecord, marking: SurveyContextRecord): Boolean {
            val a = inventory.draft
            val b = marking.draft
            return inventory.isSealed && a.purpose == SurveyPurpose.INVENTORY && a.inventoryComplete == true &&
                a.populationScope == SurveyPopulationScope.ALL_STEMS && b.purpose == SurveyPurpose.MARKING &&
                b.populationScope == SurveyPopulationScope.MARKED_STEMS &&
                a.populationReference != null && a.populationReference == b.populationReference &&
                a.protocolReference != null && a.protocolReference == b.protocolReference &&
                a.protocolVersion != null && a.protocolVersion == b.protocolVersion &&
                a.inventoriedHorizontalAreaM2 != null && a.inventoriedHorizontalAreaM2 == b.inventoriedHorizontalAreaM2 &&
                a.areaSourceReference != null && a.areaSourceReference == b.areaSourceReference
        }

        /** Le tarif d’origine doit exister dans les paramètres scellés et reproduire le volume archivé. */
        private fun initial(source: FamilyCubageSource): FamilyCubageResult? {
            val stored = source.snapshot?.calculation ?: return null
            val params = Json.decodeFromJsonElement<SynthesisParameters>(stored.parameters)
            val report = Json.decodeFromJsonElement<SynthesisReport>(stored.results)
            val opening = FamilyCubage.open(source)
            val plan = params.familyPlan
            val single = params.classTariff
            val confirmations = when {
                plan != null && single == null && params.sourcePolicy == FamilyTariffPlan.POLICY &&
                    plan.fingerprint == opening.sourceFingerprint && plan.families == opening.stamp?.families -> plan.confirmations
                single != null && plan == null && params.sourcePolicy == SchaefferClassCubage.POLICY ->
                    mapOf((opening.groups.keys.singleOrNull() ?: return null) to single)
                else -> return null
            }
            val replay = FamilyCubage.confirm(source, opening, confirmations.mapValues { (_, method) ->
                FamilySelection(FamilyTariff(method.series, method.number), true)
            }) ?: return null
            return replay.takeIf { it.confirmations == confirmations && it.totalM3 == report.volumeM3 &&
                params.selectedPlotId == source.plot.id }
        }

        fun match(
            inventory: FamilyCubageSource,
            reference: SurveyContextRecord,
            marking: FamilyCubageSource,
            context: SurveyContextRecord,
            selected: FamilyCubageResult,
        ): HarvestComparison? {
            val origin = inventory.session
            val current = marking.session
            val end = origin.dateFin ?: return null
            if (inventory.snapshot == null || reference.sessionId != origin.sessionId || context.sessionId != current.sessionId ||
                !compatible(reference, context) || origin.sessionId == current.sessionId ||
                origin.recoveryRequired || current.recoveryRequired ||
                origin.campaignId.isNullOrBlank() || current.campaignId.isNullOrBlank() ||
                origin.campaignId == current.campaignId || origin.dateDebut > end || end >= current.dateDebut ||
                inventory.parcel != marking.parcel || inventory.plot != marking.plot) return null
            val original = try { initial(inventory) } catch (_: IllegalArgumentException) { null } ?: return null
            if (selected.confirmations.any { (family, actual) ->
                val expected = original.confirmations[family]
                expected == null || actual.series != expected.series || actual.number != expected.number ||
                    actual.methodVersion != expected.methodVersion || actual.diameterHeightCm != expected.diameterHeightCm
            }) return null
            val before = SurveyBalance.read(inventory, original) ?: return null
            val cut = SurveyBalance.read(marking, selected) ?: return null
            val species = before.species.associateBy { it.code }
            for (row in cut.species) {
                val previous = species[row.code]?.takeIf { it.family == row.family } ?: return null
                val counts = previous.classes.associate { it.diameter to it.part.stems }
                if (row.classes.any { (counts[it.diameter] ?: 0) < it.part.stems }) return null
            }
            return HarvestComparison(origin.sessionId, origin.revisionNumber, end, before.total, cut.total,
                species.mapValues { it.value.part }, cut.species.associate { it.code to it.part },
                original.sourceFingerprint, reference.revision, context.revision)
        }
    }
}
