package com.forestry.counter.domain.calculation

import com.forestry.counter.domain.model.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test

class SurveyBalanceTest {
    private val broad = CubageFamily.FEUILLUS
    private val resin = CubageFamily.RESINEUX
    private val choices = mapOf(
        broad to FamilySelection(FamilyTariff(SchaefferSeries.RAPID, 8), true),
        resin to FamilySelection(FamilyTariff(SchaefferSeries.SLOW, 10), true),
    )
    private val source = mixedCubageFixture()
    private fun confirmed(lot: FamilyCubageSource, rates: Map<CubageFamily, FamilySelection> = choices) =
        requireNotNull(FamilyCubage.confirm(lot, FamilyCubage.open(lot), rates))
    private fun balance(lot: FamilyCubageSource) = requireNotNull(SurveyBalance.read(lot, confirmed(lot)))

    @Test fun bilanParEssenceClasseEtTigesSurLeMemeLot() {
        val summary = balance(source)
        assertEquals(20, summary.total.stems)
        assertEquals(19.5, summary.total.volume, 1e-12)
        assertEquals(1.96349540849, summary.total.basal, 1e-10)
        assertEquals(listOf(30, 40), summary.classes.map { it.diameter })
        assertEquals(10, summary.species.first().part.stems)
        assertEquals("Chêne sessile", summary.species.first().name)
        assertEquals(12.0, summary.species.first().part.volume, 1e-12)
        assertEquals(61.5384615, summary.species.first().part.share(summary.total, BalanceMetric.VOLUME), 1e-6)
        assertEquals(50.0, summary.species.first().part.share(summary.total, BalanceMetric.STEMS), 1e-12)
        assertEquals(summary, balance(source.copy(trees = source.trees.reversed())))
    }

    @Test fun classesMultiplesEtPetitesParts() {
        val changes = source.trees.mapIndexed { i, t ->
            if (i == 0) t.copy(diamCm = 15.0) else if (i == 1) t.copy(diamCm = 30.0) else t
        }
        val s = balance(source.copy(trees = changes))
        assertEquals(listOf(15, 30, 40), s.species.first().classes.map { it.diameter })
        assertEquals(11, s.classes.single { it.diameter == 30 }.part.stems)
        assertEquals(s.total.volume, s.classes.sumOf { it.part.volume }, 1e-12)
        assertEquals(s.total.basal, s.species.sumOf { it.part.basal }, 1e-12)
        val sole = source.copy(trees = source.trees.take(1))
        val one = requireNotNull(SurveyBalance.read(sole, confirmed(sole, choices.filterKeys { it == broad })))
        assertEquals(100.0, one.species.single().part.share(one.total, BalanceMetric.VOLUME), 1e-12)
    }

    @Test fun rejetDesChiffresPerimesOuDesVentilationsIncoherentes() {
        val result = confirmed(source)
        assertNull(SurveyBalance.read(source.copy(trees = source.trees.drop(1)), result))
        assertNull(SurveyBalance.read(source, result.copy(totalM3 = Double.NaN)))
        assertNull(SurveyBalance.read(source, result.copy(byEssence = mapOf("CH_SESSILE" to 12.25, "PIN_MARITIME" to 7.25))))
        assertNull(SurveyBalance.read(source, result.copy(byTreeM3 = result.byTreeM3 + ("t0" to 1.1))))
    }

    @Test fun essaiSimultaneSurLesDeuxFamillesSansModificationDesChoix() {
        val opening = FamilyCubage.open(source)
        val picked = choices.mapValues { it.value.tariff }
        val next = picked.mapValues { it.value.copy(number = it.value.number + 1) }
        val comparison = requireNotNull(compareClassTariffs(opening, picked, next))
        assertEquals(19.5, comparison.current, 1e-12)
        assertEquals(20.666666666667, comparison.trial, 1e-12)
        assertEquals(0.75, comparison.byFamily.getValue(broad).delta, 1e-12)
        assertEquals(1.166666666667, comparison.delta, 1e-12)
        assertNull(compareClassTariffs(opening, picked, next - resin))
        assertNull(compareClassTariffs(opening, picked, next + (broad to next.getValue(broad).copy(number = 0))))
        assertEquals(19.5, requireNotNull(opening.preview(picked)), 1e-12)
    }

    private val marking = source.copy(
        session = source.session.copy(sessionId = "M", campaignId = "CM", dateDebut = 30L),
        trees = listOf(0, 1, 10, 11, 12).map { source.trees[it].copy(id = "m$it", timestamp = 31, sessionId = "M") },
    )
    private val common = SurveyContextDraft(
        populationReference = "Population 23", protocolReference = "Pied à pied", protocolVersion = "1",
        inventoriedHorizontalAreaM2 = 10000.0, areaSourceReference = "Plan 23",
    )
    private fun context(id: String, draft: SurveyContextDraft) =
        SurveyContextRecord(id, 1, draft, 1, "TEST", 1, "TEST", isSealed = id == "S")
    private val before = context("S", common.copy(purpose = SurveyPurpose.INVENTORY,
        populationScope = SurveyPopulationScope.ALL_STEMS, inventoryComplete = true))
    private val after = context("M", common.copy(purpose = SurveyPurpose.MARKING,
        populationScope = SurveyPopulationScope.MARKED_STEMS))

    private fun archive(): FamilyCubageSource {
        val volume = confirmed(source)
        val plan = FamilyTariffPlan(volume.confirmations, volume.families, volume.sourceFingerprint)
        val params = SynthesisParameters(selectedPlotId = "W", familyPlan = plan, sourcePolicy = FamilyTariffPlan.POLICY)
        val report = SynthesisReportCalculator.calculate(source.parcel, listOf(source.plot), source.trees,
            source.species.associate { it.code to it.name }, params, "S", "C", 1, 15L)
        val calculation = MartelageCalculationSnapshotV1(report.generatedAt, report.engineVersion,
            Json.encodeToJsonElement(params).jsonObject, Json.encodeToJsonElement(report).jsonObject,
            MartelageSnapshotFingerprint.compute(source.parcel, listOf(source.plot), source.trees))
        val snapshot = MartelageSnapshotV1(schemaVersion = 2, sessionId = "S", parcelleId = "P", placetteId = "W",
            campaignId = "C", revisionNumber = 1, previousSessionId = null, startedAt = 10L, closedAt = 21L,
            activeDurationMs = 11L, auteur = null, parcelle = source.parcel, placettes = listOf(source.plot),
            tiges = source.trees, calculation = calculation)
        return source.copy(snapshot = snapshot, session = source.session.copy(
            martelageState = MartelageStates.CLOSED, dateFin = 21L, activeDurationMs = 11L,
            closedSnapshotJson = MartelageSnapshotCodec.encode(snapshot)))
    }

    private fun candidate(origin: FamilyCubageSource = archive(), ref: SurveyContextRecord = before,
                          lot: FamilyCubageSource = marking, current: SurveyContextRecord = after,
                          rates: Map<CubageFamily, FamilySelection> = choices) =
        HarvestComparison.match(origin, ref, lot, current, confirmed(lot, rates))

    @Test fun simulationSeulementApresAccordEtConsigneDeCoupe() {
        val match = requireNotNull(candidate())
        assertNull(match.simulate(MarkingIntent.CUT, accepted = false))
        for (intent in MarkingIntent.entries - MarkingIntent.CUT) {
            assertNull(match.simulate(intent, accepted = true))
            assertFalse(intent.allowsSale)
        }
        val p = requireNotNull(match.simulate(MarkingIntent.CUT, accepted = true))
        assertEquals(4.65, p.marked.volume, 1e-12)
        assertEquals(14.85, p.remaining.volume, 1e-12)
        assertEquals(15, p.remaining.stems)
        assertEquals(8, p.remainingBySpecies.getValue("CH_SESSILE").stems)
        assertEquals(9.6, p.remainingBySpecies.getValue("CH_SESSILE").volume, 1e-12)
        assertEquals(5.25, p.remainingBySpecies.getValue("PIN_MARITIME").volume, 1e-12)
        assertEquals(p.remaining.stems, p.remainingBySpecies.values.sumOf { it.stems })
        assertEquals(p.remaining.volume, p.remainingBySpecies.values.sumOf { it.volume }, 1e-12)
        assertEquals(p.remaining.basal, p.remainingBySpecies.values.sumOf { it.basal }, 1e-12)
        assertEquals(1.500110492, p.remaining.basal, 1e-8)
        assertEquals(23.846153846, p.marked.share(p.before, BalanceMetric.VOLUME), 1e-8)
        assertEquals(23.6, p.basalPercent, 1e-9)
        assertEquals(25.0, p.marked.share(p.before, BalanceMetric.STEMS), 1e-12)
    }

    @Test fun lesTroisRepartitionsCalculentLeurPropreDenominateurSansArrondi() {
        for (lot in listOf(source, marking)) {
            val result = balance(lot)
            for (indicator in BalanceMetric.entries) {
                val sum = result.species.sumOf { it.part.share(result.total, indicator) }
                assertEquals(100.0, sum, 1e-10)
            }
            val ratio = result.species.first().part.share(result.total, BalanceMetric.BASAL)
            assertEquals(if (lot == source) 64.0 else 100.0 * 32 / 59, ratio, 1e-10)
        }
        val cut = requireNotNull(candidate()?.simulate(MarkingIntent.CUT, accepted = true))
        assertEquals(23.6, cut.marked.share(cut.before, BalanceMetric.BASAL), 1e-10)
        assertEquals(76.4, cut.remaining.share(cut.before, BalanceMetric.BASAL), 1e-10)
    }

    @Test fun figerChaqueFamilleIsoleSonEffetSurInventaireEtMartelage() {
        val selected = choices.mapValues { it.value.tariff }
        val base = requireNotNull(FamilyTariffTrial.start(selected))
        for (lot in listOf(source, marking)) {
            val opening = FamilyCubage.open(lot)
            val original = balance(lot)
            for (locked in listOf(resin, broad)) {
                val trial = base.toggle(locked)
                val diff = requireNotNull(compareClassTariffs(opening, trial.initial, trial.effective))
                assertEquals(0.0, diff.byFamily.getValue(locked).delta, 0.0)
                val expected = if (lot == source) {
                    if (locked == resin) 20.25 else 19.916666666666668
                } else if (locked == resin) 4.8 else 4.775
                assertEquals(expected, diff.trial, 1e-10)
                val rates = trial.effective.mapValues { FamilySelection(it.value, true) }
                val result = requireNotNull(SurveyBalance.read(lot, confirmed(lot, rates)))
                assertEquals(diff.trial, result.total.volume, 1e-10)
                assertEquals(original.total.basal, result.total.basal, 0.0)
                assertEquals(original.total.stems, result.total.stems)
            }
        }
        assertEquals(selected, base.initial)
    }

    @Test fun deverrouillerRetrouveSerieEtNumeroSansReprendreUneModificationInterdite() {
        val initial = choices.mapValues { it.value.tariff }
        val custom = FamilyTariff(SchaefferSeries.RAPID, 20)
        val trial = requireNotNull(FamilyTariffTrial.start(initial)).edit(resin, custom)
        val both = trial.toggle(broad).toggle(resin)
        assertFalse(both.changed)
        assertEquals(initial, both.effective)
        assertSame(both, both.edit(resin, custom.copy(number = 1)))
        assertEquals(custom, both.toggle(resin).effective[resin])
        assertEquals(trial.effective, both.toggle(resin).toggle(broad).effective)
        assertFalse(trial.edit(broad, initial.getValue(broad)).edit(resin, initial.getValue(resin)).changed)
    }

    @Test fun unTarifSeulResteEditableEtUneFamilleInconnueNePeutPasApparaitre() {
        val end = FamilyTariff(SchaefferSeries.SLOW, 20)
        val trial = requireNotNull(FamilyTariffTrial.start(mapOf(resin to end)))
        assertEquals(19, trial.effective.getValue(resin).number)
        assertSame(trial, trial.toggle(resin))
        assertSame(trial, trial.edit(broad, end))
        assertSame(trial, trial.edit(resin, end.copy(number = 0)))
        assertNull(FamilyTariffTrial.start(mapOf(resin to null)))
        assertNull(FamilyTariffTrial.start(mapOf(resin to end.copy(number = 21))))
        assertNull(FamilyTariffTrial.start(emptyMap()))
    }

    @Test fun lesDeuxVerrousRestituentLesValeursDeDepartPourLes1600Paires() {
        val all = SchaefferSeries.entries.flatMap { series -> (1..20).map { FamilyTariff(series, it) } }
        val opening = FamilyCubage.open(source)
        var cases = 0
        for (a in all) for (b in all) {
            val rates = mapOf(broad to a, resin to b)
            val trial = requireNotNull(FamilyTariffTrial.start(rates))
            val fixed = trial.toggle(resin).toggle(broad)
            assertEquals(rates, fixed.effective)
            assertFalse(fixed.changed)
            for (locked in rates.keys) {
                val isolated = trial.toggle(locked)
                val diff = requireNotNull(compareClassTariffs(opening, rates, isolated.effective))
                assertEquals(0.0, diff.byFamily.getValue(locked).delta, 0.0)
                assertEquals(trial.effective, isolated.toggle(locked).effective)
            }
            cases++
        }
        assertEquals(1600, cases)
    }

    @Test fun jamaisDeSoustractionSurLaSeuleRessemblanceDesDossiers() {
        val saved = archive()
        assertNull(candidate(source))
        assertNull(candidate(saved, before.copy(isSealed = false)))
        assertNull(candidate(saved, before.copy(sessionId = "autre")))
        assertNull(candidate(saved, before.copy(draft = before.draft.copy(inventoryComplete = false))))
        assertNull(candidate(saved, before.copy(draft = before.draft.copy(populationReference = null))))
        assertNull(candidate(saved, before.copy(draft = before.draft.copy(protocolVersion = "2"))))
        assertNull(candidate(saved, before.copy(draft = before.draft.copy(inventoriedHorizontalAreaM2 = 5000.0))))
        assertNull(candidate(saved, current = after.copy(draft = after.draft.copy(populationScope = null))))
        assertNull(candidate(saved, lot = marking.copy(session = marking.session.copy(dateDebut = 18L))))
        assertNull(candidate(saved, lot = marking.copy(plot = marking.plot.copy(surfaceM2 = 50.0))))
        assertNull(candidate(saved, rates = choices + (broad to FamilySelection(FamilyTariff(SchaefferSeries.RAPID, 9), true))))
        val wrongClass = marking.trees.mapIndexed { i, t -> if (i == 0) t.copy(diamCm = 35.0) else t }
        assertNull(candidate(saved, lot = marking.copy(trees = wrongClass)))
        val excess = marking.trees + List(9) { i -> marking.trees.first().copy(id = "trop$i") }
        assertNull(candidate(saved, lot = marking.copy(trees = excess)))
    }

    @Test fun quaranteChoixParFamilleDuSelecteurJusquAuBilan() {
        val opening = FamilyCubage.open(source)
        val current = choices.mapValues { it.value.tariff }
        for (family in listOf(broad, resin)) {
            for (series in SchaefferSeries.entries) for (number in 1..20) {
                val trial = current + (family to FamilyTariff(series, number))
                val test = requireNotNull(compareClassTariffs(opening, current, trial))
                val committed = confirmed(source, trial.mapValues { FamilySelection(it.value, true) })
                val projected = requireNotNull(SurveyBalance.read(source, committed))
                assertEquals(19.5, test.current, 1e-12)
                assertEquals(committed.totalM3, test.trial, 1e-12)
                assertEquals(test.trial, projected.classes.sumOf { it.part.volume }, 1e-12)
                assertEquals(test.delta, test.byFamily.getValue(family).delta, 1e-12)
                assertEquals(0.0, test.byFamily.getValue(if (family == broad) resin else broad).delta, 0.0)
                assertEquals(20, projected.total.stems)
                assertEquals(1.96349540849, projected.total.basal, 1e-10)
            }
        }
    }

    @Test fun uneFamilleMarqueeEtDeuxFamillesDansLinventaire() {
        val oaks = marking.copy(trees = marking.trees.take(2))
        val match = requireNotNull(candidate(lot = oaks, rates = choices - resin))
        val projection = requireNotNull(match.simulate(MarkingIntent.CUT, accepted = true))
        assertEquals(2.4, projection.marked.volume, 1e-12)
        assertEquals(17.1, projection.remaining.volume, 1e-12)
        assertEquals(18, projection.remaining.stems)
        assertEquals(10, projection.remainingBySpecies.getValue("PIN_MARITIME").stems)
        assertEquals(7.5, projection.remainingBySpecies.getValue("PIN_MARITIME").volume, 1e-12)
    }

    @Test fun toutesLesTigesDeLaMemePopulationSontDesignees() {
        val all = marking.copy(trees = source.trees.mapIndexed { i, t ->
            t.copy(id = "m$i", timestamp = 31, sessionId = "M")
        })
        val match = requireNotNull(candidate(lot = all))
        val planned = requireNotNull(match.simulate(MarkingIntent.CUT, accepted = true))
        val empty = LotMeasurements(0, 0.0, 0.0)
        assertEquals(empty, planned.remaining)
        assertEquals(2, planned.remainingBySpecies.size)
        assertTrue(planned.remainingBySpecies.values.all { it == empty })
        assertEquals(100.0, planned.basalPercent, 1e-10)
    }

    @Test fun referencesAbsentesDesDeuxRelevesOuProvenanceDifferente() {
        val saved = archive()
        val a = before.copy(draft = before.draft.copy(areaSourceReference = null))
        val b = after.copy(draft = after.draft.copy(areaSourceReference = null))
        assertNull(candidate(saved, a, current = b))
        assertNull(candidate(saved, current = after.copy(draft = after.draft.copy(protocolReference = "Placettes"))))
        assertNull(candidate(saved, current = after.copy(draft = after.draft.copy(areaSourceReference = "Autre plan"))))
        assertNull(candidate(saved, current = after.copy(draft = after.draft.copy(purpose = SurveyPurpose.INVENTORY))))
        assertNull(candidate(saved, current = after.copy(draft = after.draft.copy(populationReference = "Population 24"))))
        assertNull(candidate(saved, lot = marking.copy(session = marking.session.copy(campaignId = "C"))))
        assertNull(candidate(saved, lot = marking.copy(session = marking.session.copy(campaignId = null))))
        assertNull(candidate(saved.copy(session = saved.session.copy(recoveryRequired = true))))
        val corrupted = saved.copy(session = saved.session.copy(closedSnapshotJson = "{}"))
        assertNull(candidate(corrupted))
    }
}
