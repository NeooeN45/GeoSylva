package com.forestry.counter.domain.calculation

import com.forestry.counter.domain.calculation.tarifs.TarifSelection
import com.forestry.counter.domain.model.Parcelle
import com.forestry.counter.domain.model.Placette
import com.forestry.counter.domain.model.Tige
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal
import java.math.RoundingMode

class SchaefferClassCubageTest {
    private val parcel = Parcelle("P", "F", name = "Test", surfaceHa = 1.0, shape = null,
        slopePct = null, aspect = null, access = null, altitudeM = null, objectifType = null,
        objectifVal = null, tolerancePct = null, samplingMode = null, sampleAreaM2 = null,
        targetSpeciesCsv = null, srid = null, remarks = null)
    private val plot = Placette("W", "P", "Test", "ENTIRE_PARCEL", null, 10_000.0, null)
    private val trees = listOf(20, 20, 30, 30, 30, 40).mapIndexed { i, d ->
        Tige("t$i", "P", "W", if (i < 2) "ALISIER_BLANC" else "CH_SESSILE",
            d.toDouble(), null, null, null, null, 10L, null, null, null, null, sessionId = "S")
    }
    private val rapid = SchaefferSeries.RAPID
    private val slow = SchaefferSeries.SLOW
    private fun choice(rows: List<Tige> = trees, series: SchaefferSeries = rapid, number: Int = 9) =
        SchaefferClassCubage.confirm(series, number, parcel, plot, "S", rows)
    private fun report(rows: List<Tige>, choice: ClassTariffConfirmation?) =
        SynthesisReportCalculator.calculate(parcel, listOf(plot), rows, emptyMap(),
            SynthesisParameters(selectedPlotId = "W", classTariff = choice), "S", "C", 1, 2000L)

    @Test fun `les valeurs du rapide 9 retrouvent la table ONF Cuzieu annexe 7 1 5`() {
        val centiemes = listOf(18, 36, 61, 91, 128, 170, 219, 273, 334, 401, 474, 553, 638, 729, 826, 929, 1038)
        centiemes.forEachIndexed { index, expected ->
            val volume = requireNotNull(rapid.volumeM3(9, 20.0 + index * 5))
            assertEquals(expected, BigDecimal.valueOf(volume).setScale(2, RoundingMode.HALF_UP).movePointRight(2).intValueExact())
        }
    }

    @Test fun `les deux séries respectent le pivot à 45 cm et divergent hors pivot`() {
        for (n in 1..20) for (series in SchaefferSeries.entries) {
            assertEquals((n + 8) / 10.0, requireNotNull(series.volumeM3(n, 45.0)), 1e-12)
        }
        assertEquals(17.0 / 28, requireNotNull(rapid.volumeM3(9, 30.0)), 1e-12)
        assertEquals(17.0 / 24, requireNotNull(slow.volumeM3(9, 30.0)), 1e-12)
    }

    @Test fun `aucun numéro implicite ni arrondi de classe ni extrapolation`() {
        for (series in SchaefferSeries.entries) {
            for (d in listOf(0.0, 10.0, 14.999, 27.5, 105.0, Double.NaN, Double.POSITIVE_INFINITY)) {
                assertNull(series.volumeM3(9, d))
            }
            assertNotNull(series.volumeM3(1, 15.0))
            assertNotNull(series.volumeM3(20, 100.0))
            assertNull(series.volumeM3(0, 45.0))
            assertNull(series.volumeM3(21, 45.0))
        }
        assertNull(choice(emptyList()))
        assertNull(choice(number = 0))
        assertNull(choice(trees + trees.first().copy(diamCm = 45.0)))
        assertNull(choice(trees + trees.last().copy(id = "s", diamCm = 10.0)))
        assertNull(choice(trees.map { it.copy(essenceCode = "") }))
        assertNull(choice(trees.map { it.copy(sessionId = "autre") }))
    }

    @Test fun `les totaux par essence et campagne ne cumulent aucun arrondi par arbre`() {
        val extra = listOf(trees.first().copy(id = "x", sessionId = "autre"),
            trees.last().copy(id = "y", deletedAt = 1234L), trees.first().copy(id = "z", placetteId = "Z"))
        val result = report(trees.reversed() + extra, choice())
        assertEquals(969.0 / 280, requireNotNull(result.volumeM3), 1e-12)
        assertEquals(6, result.volumeComputedCount)
        assertTrue(result.isVolumeComplete)
        assertTrue(result.uncomputedReasons.isEmpty())
        assertNull(result.volumePerHa)
        assertEquals(51.0 / 140, requireNotNull(result.perEssence.first { it.code == "ALISIER_BLANC" }.volumeM3), 1e-12)
        assertEquals(4, result.perEssence.first { it.code == "CH_SESSILE" }.volumeComputedCount)
        assertEquals("Schaeffer rapide n° 9", result.methods.single())
        assertTrue(result.sourceReferences.any { "Massenet" in it })
        assertEquals(result, Json.decodeFromString(SynthesisReport.serializer(), Json.encodeToString(result)))
        val one = listOf(trees[2])
        assertEquals(17.0 / 28, requireNotNull(report(one, choice(one)).volumeM3), 1e-12)
        assertEquals(17.0 * 4250 / 18_000, requireNotNull(report(trees, choice(series = slow)).volumeM3), 1e-12)
    }

    @Test fun `un changement de mesure ou de contexte invalide la confirmation sans volume partiel`() {
        val saved = requireNotNull(choice())
        for (edit in listOf(trees.drop(1), trees + trees[1].copy(id = "nouvelle"),
            trees.map { it.copy(diamCm = 45.0) }, trees.map { it.copy(essenceCode = "HETRE") },
            trees.map { it.copy(version = 2) }, trees + trees.first().copy(diamCm = 45.0))) {
            val result = report(edit, saved)
            assertNull(result.volumeM3)
            assertEquals(0, result.volumeComputedCount)
            assertTrue(result.perEssence.all { it.volumeM3 == null })
            assertTrue(result.methods.isEmpty())
        }
        assertNull(report(trees, saved.copy(number = 21)).volumeM3)
        assertNull(report(trees, saved.copy(methodVersion = "0.0.0")).volumeM3)
        val old = SynthesisParameters(TarifSelection("SCHAEFFER_1E", schaefferNumero = 9), selectedPlotId = "W")
        assertFalse(Json { encodeDefaults = true }.encodeToString(old).contains("classTariff"))
        assertNull(report(trees, null).volumeM3)
    }
}
