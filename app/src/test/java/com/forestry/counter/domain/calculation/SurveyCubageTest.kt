package com.forestry.counter.domain.calculation

import com.forestry.counter.domain.calculation.CubageMeasure.*
import com.forestry.counter.domain.calculation.ExtraMethod.*
import com.forestry.counter.domain.model.Essence
import com.forestry.counter.domain.model.MartelageStates
import com.forestry.counter.domain.model.MartelageCalculationSnapshotV1
import com.forestry.counter.domain.model.MartelageSnapshotCodec
import com.forestry.counter.domain.model.MartelageSnapshotFingerprint
import com.forestry.counter.domain.model.MartelageSnapshotV1
import com.forestry.counter.domain.model.Tige
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class SurveyCubageTest {
    private val source = mixedCubageFixture()
    private val params = mapOf(N_BROAD to "9", N_CONIFER to "10")
    private val choice = SurveyChoice(ALGAN, params, true, trial = params + (N_BROAD to "10"))
    private val date = 1797170210000L

    @Test fun comparaisonParCodeEtNonParLibelleEtRelectureDesSeulsParametres() {
        val homonymes = source.copy(species = source.species.map { it.copy(name = "Nom partagé") })
        val result = requireNotNull(SurveyCubage.confirm(homonymes, choice, date))
        assertEquals(20.0, result.retained.volume, 0.0)
        val trial = requireNotNull(result.trial)
        assertEquals(21.0, trial.volume, 0.0)
        assertEquals(mapOf("CH_SESSILE" to 13.0, "PIN_MARITIME" to 7.0),
            result.retained.breakdown.associate { it.speciesCode to it.volume })
        assertEquals(14.0, trial.breakdown.single { it.speciesCode == "CH_SESSILE" }.volume, 0.0)
        assertEquals(mapOf(CubageFamily.FEUILLUS to 9, CubageFamily.RESINEUX to 10), SurveyCubage.defaults(result))
        val encoded = Json.encodeToString(result.decision)
        assertFalse(encoded.contains("volume") || encoded.contains("t17") || encoded.contains("partagé"))
        val again = requireNotNull(SurveyCubage.replay(homonymes.copy(trees = homonymes.trees.reversed()),
            Json.decodeFromString<SurveyDecision>(encoded)))
        assertEquals(result.retained, again.retained)
        assertEquals(result.trial, again.trial)
        assertEquals(date, again.decision.confirmedAt)
        assertEquals(result.stems, SurveyCubage.verify(result).stems)
        assertEquals(again.stems, SurveyCubage.verify(again).stems)
    }

    @Test fun confirmationExpliciteEssaiHomogeneEtAucunTotalPartiel() {
        val foreign = listOf(choice.copy(at130 = false), choice.copy(checked = setOf("t0")),
            choice.copy(values = mapOf(N to "9")), choice.copy(trial = mapOf(HO to "10")),
            choice.copy(trial = params + (N_BROAD to "21")), choice.copy(method = HUBER))
        for (invalid in foreign) assertNull(SurveyCubage.confirm(source, invalid, date))
        val incompatible = source.copy(trees = source.trees.drop(1) + source.trees.first().copy(diamCm = 35.0))
        assertNull(SurveyCubage.confirm(incompatible, choice.copy(trial = params + (N_BROAD to "7")), date))
        assertNull(SurveyCubage.confirm(source, choice, 0))
        assertNull(SurveyCubage.confirm(source.copy(trees = source.trees + source.trees.first()), choice, date))
    }

    @Test fun unChangementDeDonneesDeCatalogueDeVersionOuDeDecisionInvalideLaSynthese() {
        val decision = requireNotNull(SurveyCubage.confirm(source, choice, date)).decision
        val modified = listOf(source.copy(session = source.session.copy(methode = "autre")),
            source.copy(session = source.session.copy(revisionNumber = 2)),
            source.copy(session = source.session.copy(martelageState = MartelageStates.CLOSED)),
            source.copy(parcel = source.parcel.copy(codeInseeCommune = "67271")),
            source.copy(species = source.species.map { it.copy(version = 3) }),
            source.copy(species = source.species.map { it.copy(categorie = "Feuillus") }),
            source.copy(trees = source.trees.dropLast(1)),
            source.copy(trees = source.trees.map { it.copy(hauteurM = 25.0) }))
        for (other in modified) assertNull(SurveyCubage.replay(other, decision))
        for (invalid in listOf(decision.copy(fingerprint = "autre"), decision.copy(version = "autre"),
            decision.copy(values = params + (N_CONIFER to "12")), decision.copy(trial = null),
            decision.copy(confirmedAt = date + 1))) assertNull(SurveyCubage.replay(source, invalid))
    }

    @Test fun unPointGpsNeChangePasLesVolumesEtLaRelectureScelleeResteSansEcriture() {
        val record = requireNotNull(SurveyCubage.confirm(source, choice, 15L))
        val next = source.copy(session = source.session.copy(version = 2, traceJson = "position"))
        assertEquals(record.retained, SurveyCubage.replay(next, record.decision)?.retained)
        val params = SynthesisParameters(selectedPlotId = "W")
        val report = SynthesisReportCalculator.calculate(source.parcel, listOf(source.plot), source.trees,
            emptyMap(), params, "S", "C", 1, 15L)
        val calculation = MartelageCalculationSnapshotV1(report.generatedAt, report.engineVersion,
            Json.encodeToJsonElement(params).jsonObject, Json.encodeToJsonElement(report).jsonObject,
            MartelageSnapshotFingerprint.compute(source.parcel, listOf(source.plot), source.trees))
        val snapshot = MartelageSnapshotV1(schemaVersion = 2, sessionId = "S", parcelleId = "P", placetteId = "W",
            campaignId = "C", revisionNumber = 1, previousSessionId = null, startedAt = 10L, closedAt = 21L,
            activeDurationMs = 11L, auteur = null, parcelle = source.parcel, placettes = listOf(source.plot),
            tiges = source.trees, calculation = calculation)
        fun closedWith(value: MartelageSnapshotV1): FamilyCubageSource = source.copy(
            snapshot = value, session = source.session.copy(martelageState = MartelageStates.CLOSED, dateFin = 21L,
                activeDurationMs = 11L, closedSnapshotJson = MartelageSnapshotCodec.encode(value)),
        )
        val closed = closedWith(snapshot)
        val raw = closed.session.closedSnapshotJson
        assertEquals(record.retained, SurveyCubage.replay(closed, record.decision)?.retained)
        assertNull(SurveyCubage.confirm(closed, choice, 20L))
        assertNull(SurveyCubage.replay(closed.copy(snapshot = snapshot.copy(campaignId = "autre")), record.decision))
        val after = requireNotNull(SurveyCubage.confirm(source, choice, 22L))
        assertNull(SurveyCubage.replay(closed, after.decision))
        assertEquals(raw, closed.session.closedSnapshotJson)
    }

    @Test fun editionsLocalesNonInterchangeablesEtHorsClassesSchaeffer() {
        val lot = source.copy(parcel = source.parcel.copy(codeInseeCommune = "67271"),
            trees = listOf(source.trees.first().copy(diamCm = 130.0)))
        val local = SurveyChoice(LOBSANN, mapOf(ZONE to "LOBSANN"), true)
        val large = requireNotNull(SurveyCubage.confirm(lot, local, date))
        assertEquals(21.4, large.retained.volume, 0.0)
        assertTrue(SurveyCubage.defaults(large).isEmpty())
        assertNull(SurveyCubage.confirm(lot.copy(parcel = source.parcel), local, date))
        assertNull(SurveyCubage.confirm(lot, local.copy(trial = params), date))
        val east = source.copy(parcel = source.parcel.copy(codeInseeCommune = "67388"),
            trees = listOf(source.trees.first(), source.trees.last()).map { it.copy(diamCm = 100.0) })
        assertNull(SurveyCubage.confirm(east, local, date))
        val historical = SurveyChoice(REICHSHOFFEN, mapOf(ZONE to "REICHSHOFFEN"), true)
        assertEquals(24.0, requireNotNull(SurveyCubage.confirm(east, historical, date)).retained.volume, 0.0)
    }

    @Test fun should_rejouer_le_volume_brut_when_controle_de_surface_et_de_localite() {
        val report = requireNotNull(SurveyCubage.confirm(source, choice, date))
        val variants = listOf(
            source.copy(parcel = source.parcel.copy(surfaceHa = 0.5)),
            source.copy(plot = source.plot.copy(surfaceM2 = 5000.0)),
            source.copy(parcel = source.parcel.copy(sampleAreaM2 = 200.0)),
            source.copy(parcel = source.parcel.copy(surfaceHa = null), plot = source.plot.copy(surfaceM2 = null)),
        )
        for (different in variants) {
            assertNull(SurveyCubage.replay(different, report.decision))
            val fresh = requireNotNull(SurveyCubage.confirm(different, choice, date))
            // Le volume observé ne dépend pas d’une surface estimée ou de la surface cadastrale.
            assertEquals(report.retained, fresh.retained)
            assertEquals(report.trial, fresh.trial)
            SurveyCubage.verify(fresh)
            val mixed = SurveyReport(fresh.decision, fresh.retained, fresh.trial, fresh.stems,
                fresh.revision, report.origin)
            assertThrows(IllegalArgumentException::class.java) { SurveyCubage.verify(mixed) }
        }
        val lot = source.copy(parcel = source.parcel.copy(codeInseeCommune = "67271"),
            trees = listOf(source.trees.first().copy(diamCm = 20.0)))
        val local = SurveyChoice(LOBSANN, mapOf(ZONE to "LOBSANN"), true)
        val record = requireNotNull(SurveyCubage.confirm(lot, local, date))
        for (other in listOf("67388", null)) {
            val changed = lot.copy(parcel = lot.parcel.copy(codeInseeCommune = other))
            assertNull(SurveyCubage.replay(changed, record.decision))
            assertNull(SurveyCubage.confirm(changed, local, date))
        }
    }

    @Test fun should_conserver_chaque_hauteur_when_cumul_des_volumes_douglas() {
        val first = source.trees.first().copy(essenceCode = "DOUGLAS_VERT", diamCm = 30.0, hauteurM = 22.0)
        val second = source.trees.last().copy(essenceCode = "DOUGLAS_VERT", diamCm = 40.0, hauteurM = 26.0)
        val lot = source.copy(trees = listOf(first, second),
            species = listOf(Essence("DOUGLAS_VERT", "Douglas", "Résineux", null)))
        fun total(rows: List<Tige>): SurveyReport {
            val selected = SurveyChoice(DOUGLAS_HT, mapOf(ZONE to "DOUGLAS_HT"), true, rows.mapTo(hashSetOf()) { it.id })
            return requireNotNull(SurveyCubage.confirm(lot.copy(trees = rows), selected, date))
        }
        val confirmed = total(lot.trees)
        assertEquals(0.6774704, total(listOf(first)).retained.volume, 1e-12)
        assertEquals(1.3403948, total(listOf(second)).retained.volume, 1e-12)
        assertEquals(2.0178652, confirmed.retained.volume, 1e-12)
        val inverse = listOf(first.copy(hauteurM = 26.0), second.copy(hauteurM = 22.0))
        assertEquals(1.9355188, total(inverse).retained.volume, 1e-12)
        assertNull(SurveyCubage.replay(lot.copy(trees = inverse), confirmed.decision))
    }

    @Test fun douglasPasDeHauteurParDefautNiDeConfirmationPartielle() {
        val lot = source.copy(species = listOf(Essence("DOUGLAS_VERT", "Douglas", "Résineux", null)),
            trees = listOf(source.trees.first().copy(essenceCode = "DOUGLAS_VERT", hauteurM = 20.0)))
        val stand = SurveyChoice(DOUGLAS_HO, mapOf(ZONE to "DOUGLAS_HO", HO to "28,0"), true)
        assertEquals(1.4038584, requireNotNull(SurveyCubage.confirm(lot, stand, date)).retained.volume, 1e-10)
        assertNull(SurveyCubage.confirm(lot, stand.copy(values = stand.values - HO), date))
        val single = SurveyChoice(DOUGLAS_HT, mapOf(ZONE to "DOUGLAS_HT"), true)
        assertNull(SurveyCubage.confirm(lot, single, date))
        val result = requireNotNull(SurveyCubage.confirm(lot, single.copy(checked = setOf("t0")), date))
        assertEquals(1.025366, result.retained.volume, 1e-10)
        assertTrue(SurveyCubage.defaults(result).isEmpty())
        assertEquals(result.retained, requireNotNull(SurveyCubage.replay(lot, result.decision)).retained)
        assertNull(SurveyCubage.replay(lot.copy(trees = lot.trees.map { it.copy(hauteurM = 20.1) }), result.decision))
    }
}
