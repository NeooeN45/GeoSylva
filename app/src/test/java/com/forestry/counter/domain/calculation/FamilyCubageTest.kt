package com.forestry.counter.domain.calculation

import com.forestry.counter.domain.calculation.tarifs.TarifCalculator
import com.forestry.counter.domain.calculation.tarifs.TarifMethod
import com.forestry.counter.domain.calculation.tarifs.TarifSelection
import com.forestry.counter.domain.model.Essence
import com.forestry.counter.domain.model.InventaireSession
import com.forestry.counter.domain.model.MartelageCalculationSnapshotV1
import com.forestry.counter.domain.model.MartelageSnapshotCodec
import com.forestry.counter.domain.model.MartelageSnapshotFingerprint
import com.forestry.counter.domain.model.MartelageSnapshotV1
import com.forestry.counter.domain.model.MartelageStates
import com.forestry.counter.domain.model.Parcelle
import com.forestry.counter.domain.model.Placette
import com.forestry.counter.domain.model.Tige
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test

internal fun mixedCubageFixture(): FamilyCubageSource {
    val parcel = Parcelle("P", "F", name = "Test", surfaceHa = 1.0, shape = null, slopePct = null,
        aspect = null, access = null, altitudeM = null, objectifType = null, objectifVal = null,
        tolerancePct = null, samplingMode = null, sampleAreaM2 = null, targetSpeciesCsv = null, srid = null,
        remarks = null)
    val plot = Placette("W", "P", "Test", "ENTIRE_PARCEL", null, 10_000.0, null)
    val session = InventaireSession("S", "P", MartelageStates.TYPE, 10L, null, null, null, null, null, null,
        martelageState = MartelageStates.RUNNING, campaignId = "C", placetteId = "W")
    val species = listOf(Essence("CH_SESSILE", "Chêne sessile", "Feuillus", null),
        Essence("PIN_MARITIME", "Pin maritime", "Résineux", null))
    val trees = List(20) { i ->
        Tige("t$i", "P", "W", if (i < 10) "CH_SESSILE" else "PIN_MARITIME",
            if (i < 10) 40.0 else 30.0, null, null, null, null, 11L, null, null, null, null,
            categorie = "ARBRE_BIO", sessionId = "S")
    }
    return FamilyCubageSource(parcel, plot, session, trees, species)
}

class FamilyCubageTest {
    private val source = mixedCubageFixture()
    private val broad = CubageFamily.FEUILLUS
    private val conifer = CubageFamily.RESINEUX
    private val rapid = FamilyTariff(SchaefferSeries.RAPID, 8)
    private val slow = FamilyTariff(SchaefferSeries.SLOW, 10)
    private val defaults = mapOf(broad to FamilyTariffMemory(last = slow, default = rapid))
    private val choices = mapOf(broad to FamilySelection(rapid, true), conifer to FamilySelection(slow, true))
    private val opening = FamilyCubage.open(source, defaults)

    @Test fun apercuParFamilleEtComparaisonsSansConfirmation() {
        val chenes = opening.groups.getValue(broad)
        val pins = opening.groups.getValue(conifer)
        assertEquals("CH_SESSILE", chenes.speciesCode)
        assertEquals(mapOf(40 to 10), chenes.diameters)
        assertEquals(12.0, requireNotNull(chenes.preview(rapid)), 0.0)
        assertEquals(7.5, requireNotNull(pins.preview(slow)), 0.0)
        val alternate = FamilyTariff(SchaefferSeries.SLOW, 8)
        assertEquals(19.944444444444443, requireNotNull(opening.preview(mapOf(broad to alternate, conifer to slow))), 1e-12)
        assertEquals(12.75, requireNotNull(chenes.preview(rapid.copy(number = 9))), 0.0)
        assertNull(opening.preview(mapOf(broad to rapid)))
        assertNull(opening.preview(mapOf(broad to rapid, conifer to null)))
        assertNull(chenes.preview(rapid.copy(number = 0)))
        assertNull(chenes.preview(rapid.copy(number = 21)))
        assertNull(FamilyCubage.open(source.copy(trees = emptyList())).preview(emptyMap()))
        assertEquals(rapid, chenes.memory.default)
        assertNull(FamilyCubage.confirm(source, opening, choices + (broad to FamilySelection(alternate, false))))
    }

    @Test fun apercuDesQuaranteTarifsSurUnReleveHeterogene() {
        val rows = source.trees.mapIndexed { i, stem -> stem.copy(diamCm = 15.0 + 5.0 * (i % 18)) }
        val single = source.copy(trees = rows, species = source.species.map { it.copy(categorie = "Feuillu") })
        val request = FamilyCubage.open(single)
        val group = request.groups.getValue(broad)
        assertNull(group.speciesCode)
        assertEquals(18, group.diameters.size)
        assertNull(request.preview(mapOf(broad to rapid, conifer to slow)))
        for (series in SchaefferSeries.entries) for (number in 1..20) {
            val tariff = FamilyTariff(series, number)
            val result = FamilyCubage.confirm(single, request, mapOf(broad to FamilySelection(tariff, true)))
            assertEquals(requireNotNull(result).totalM3, requireNotNull(request.preview(mapOf(broad to tariff))), 0.0)
        }
    }

    @Test fun `la simulation partage les séries réelles sans conclure une vente`() {
        assertNull(opening.issue)
        assertEquals(10, opening.groups.getValue(broad).count)
        assertEquals(listOf("Chêne sessile"), opening.groups.getValue(broad).speciesNames)
        assertEquals(10, opening.groups.getValue(conifer).count)
        assertEquals(slow, opening.groups.getValue(broad).memory.last)
        assertEquals(rapid, opening.groups.getValue(broad).memory.suggested)
        assertNull(opening.groups.getValue(conifer).memory.suggested)
        val result = requireNotNull(FamilyCubage.confirm(source, opening, choices))
        assertEquals(19.5, result.totalM3, 1e-12)
        assertEquals(mapOf("CH_SESSILE" to 12.0, "PIN_MARITIME" to 7.5), result.byEssence)
        assertEquals(20, result.byTreeM3.size)
        assertEquals(1.2, result.byTreeM3.getValue("t0"), 1e-12)
        assertEquals(0.75, result.byTreeM3.getValue("t10"), 1e-12)
        assertEquals(8, result.confirmations.getValue(broad).number)
        assertEquals(10, result.confirmations.getValue(conifer).number)
        assertEquals(result, FamilyCubage.confirm(source.copy(trees = source.trees.reversed()), opening, choices))
    }

    @Test fun `une seule catégorie affichée sans présélection inventée et sans catégorie hors relevé`() {
        val single = source.copy(trees = source.trees.takeLast(1))
        val question = FamilyCubage.open(single, defaults)
        assertEquals(setOf(conifer), question.groups.keys)
        assertNull(question.groups.getValue(conifer).memory.suggested)
        assertNull(FamilyCubage.confirm(single, question, choices))
        assertEquals(0.75, requireNotNull(FamilyCubage.confirm(single, question, choices - broad)).totalM3, 1e-12)
    }

    @Test fun `une préférence ne dispense ni du numéro ni de la confirmation D130 pour chaque famille`() {
        assertNull(FamilyCubage.confirm(source, opening, emptyMap()))
        assertNull(FamilyCubage.confirm(source, opening, choices - broad))
        assertNull(FamilyCubage.confirm(source, opening, choices + (conifer to FamilySelection(slow, false))))
        listOf(-1, 0, 21, Int.MAX_VALUE).forEach {
            assertNull(FamilyCubage.confirm(source, opening, choices + (broad to FamilySelection(rapid.copy(number = it), true))))
        }
    }

    @Test fun `l'état figé ou hors périmètre et les entrées partielles interdisent tout total`() {
        val tree = source.trees.first()
        val session = source.session
        val oak = source.species.first()
        val invalidSources = listOf(
            source.copy(trees = emptyList()), source.copy(trees = source.trees + tree),
            source.copy(trees = source.trees + tree.copy(id = "x", placetteId = "Z")),
            source.copy(trees = source.trees + tree.copy(id = "x", sessionId = "T")),
            source.copy(trees = source.trees + tree.copy(id = "x", deletedAt = 12L)),
            source.copy(session = session.copy(martelageState = MartelageStates.CLOSED)),
            source.copy(session = session.copy(martelageState = null)),
            source.copy(session = session.copy(closedSnapshotJson = "{}")),
            source.copy(session = session.copy(dateFin = 22L)),
            source.copy(session = session.copy(placetteId = null)),
            source.copy(session = session.copy(deletedAt = 12L)),
            source.copy(species = source.species.drop(1)),
            source.copy(species = source.species + oak.copy(code = " ch_sessile ")),
            source.copy(species = listOf(oak.copy(categorie = "Inconnu"), source.species.last())),
            source.copy(species = listOf(oak.copy(deletedAt = 12L), source.species.last())),
        )
        invalidSources.forEach {
            assertNotNull(FamilyCubage.open(it).issue)
            assertNull(FamilyCubage.confirm(it, opening, choices))
        }
        for (d in listOf(14.9, 17.5, 105.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            val invalid = source.copy(trees = source.trees + tree.copy(id = "x", diamCm = d))
            assertEquals(FamilyCubageIssue.DIAMETER_OUTSIDE_CLASSES, FamilyCubage.open(invalid).issue)
            assertNull(FamilyCubage.confirm(invalid, opening, choices))
        }
    }

    @Test fun `le consentement expire après correction de terrain du périmètre ou du référentiel`() {
        for (changed in listOf(
            source.copy(trees = source.trees.drop(1)),
            source.copy(trees = source.trees.map { it.copy(diamCm = 45.0) }),
            source.copy(trees = source.trees.map { it.copy(qualite = 1) }),
            source.copy(species = source.species.map { it.copy(version = 2) }),
            source.copy(species = source.species.map { it.copy(categorie =
                if (it.categorie == "Résineux") "Feuillus" else "Résineux") }),
            source.copy(session = source.session.copy(revisionNumber = 2)),
            source.copy(session = source.session.copy(campaignId = "C2")),
            source.copy(parcel = source.parcel.copy(version = 2)),
            source.copy(plot = source.plot.copy(version = 2)),
        )) {
            assertNull(FamilyCubage.open(changed).issue)
            assertNull(FamilyCubage.confirm(changed, opening, choices))
        }
    }

    @Test fun `une nouvelle simulation sur les tiges de la révision scellée ne remplace jamais son résultat`() {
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
        val question = FamilyCubage.open(closed)
        assertNull(question.issue)
        assertNull(FamilyCubage.confirm(closed, opening, choices))
        val result = requireNotNull(FamilyCubage.confirm(closed, question, choices))
        assertTrue(result.isArchivedAnalysis)
        assertEquals(19.5, result.totalM3, 1e-12)
        assertEquals(raw, closed.session.closedSnapshotJson)
        assertNull(report.volumeM3)
        assertEquals(snapshot, MartelageSnapshotCodec.decode(requireNotNull(raw)))
        for (invalid in listOf(
            closed.copy(snapshot = null),
            closed.copy(session = closed.session.copy(closedSnapshotJson = "{}")),
            closed.copy(snapshot = snapshot.copy(campaignId = "autre")),
            closed.copy(trees = closed.trees.drop(1)),
            closed.copy(parcel = source.parcel.copy(version = 3)),
            closedWith(snapshot.copy(calculation = null)),
            closedWith(snapshot.copy(calculation = calculation.copy(sourceFingerprint = "0".repeat(64)))),
            closedWith(snapshot.copy(calculation = calculation.copy(generatedAt = 9999L))),
            closedWith(snapshot.copy(revisionNumber = 2)),
            closedWith(snapshot.copy(tiges = source.trees.drop(1))),
            source.copy(snapshot = snapshot),
        )) {
            assertNotNull(FamilyCubage.open(invalid).issue)
            assertNull(FamilyCubage.confirm(invalid, question, choices))
        }
    }

    @Test fun `chaque numéro et classe des deux séries est transmis au moteur sans arrondir`() {
        val tree = source.trees.first()
        for (d in 15..100 step 5) {
            val single = source.copy(trees = listOf(tree.copy(diamCm = d.toDouble())))
            val question = FamilyCubage.open(single)
            for (series in SchaefferSeries.entries) for (number in 1..20) {
                val selected = mapOf(broad to FamilySelection(FamilyTariff(series, number), true))
                val volume = requireNotNull(FamilyCubage.confirm(single, question, selected)).totalM3
                val expected = when (series) {
                    SchaefferSeries.RAPID -> (8 + number) * (d - 5) * (d - 10) / 14_000.0
                    SchaefferSeries.SLOW -> (8 + number) * (d - 5) * d / 18_000.0
                }
                assertEquals(expected, volume, 1e-12)
            }
        }
    }

    @Test fun `les méthodes historiques ne débloquent aucun volume en synthèse même avec hauteur brute`() {
        for (method in TarifMethod.entries) {
            val historical = TarifSelection(method.code, schaefferNumero = 8, ifnNumero = 4)
            val report = SynthesisReportCalculator.calculate(source.parcel, listOf(source.plot),
                source.trees.map { it.copy(hauteurM = 22.0) }, emptyMap(),
                SynthesisParameters(tarifSelection = historical, selectedPlotId = "W"), "S", "C", 1, 20L)
            assertNull(method.code, report.volumeM3)
            assertEquals(mapOf("UNQUALIFIED_TARIF" to 20), report.uncomputedReasons)
            if (TarifCalculator.requiresHeight(method)) {
                assertNull(TarifCalculator.computeVolume(method, "CH_SESSILE", 40.0, null, tarifNumero = 4))
            }
        }
    }
}
