package com.forestry.counter.domain.calculation

import com.forestry.counter.domain.calculation.CubageMeasure.N
import com.forestry.counter.domain.calculation.CubageMeasure.N_BROAD
import com.forestry.counter.domain.calculation.CubageMeasure.N_CONIFER
import com.forestry.counter.domain.calculation.ExtraMethod.ALGAN
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AlganProofTest {
    private val source = mixedCubageFixture()
    private val numbers = mapOf(N_BROAD to "9", N_CONIFER to "10")
    private val choice = SurveyChoice(ALGAN, numbers, true, trial = numbers + (N_BROAD to "10"))
    private val report = requireNotNull(SurveyCubage.confirm(source, choice, 100L))

    /** Seules les données fictives des tests sont écrites. */
    private fun saveSample(name: String, json: String) {
        val directory = File("build/reports/algan")
        check(directory.mkdirs() || directory.isDirectory)
        File(directory, name).writeText(json, Charsets.UTF_8)
    }

    private fun altered(
        decision: SurveyDecision = report.decision,
        retained: CubageCheckResult.Total = report.retained,
        trial: CubageCheckResult.Total? = report.trial,
        stems: List<CubageStem> = report.stems,
    ) = SurveyReport(decision, retained, trial, stems, report.revision, report.origin)

    @Test fun should_exporter_le_temoin_gsie_when_deux_familles_et_un_essai() {
        val expected = """{"schema":"geosylva.algan.commun.1","hauteurCm":130,"effectif":20,"lignes":[{"famille":"FEUILLUS","diametreCm":40,"nombre":10},{"famille":"RESINEUX","diametreCm":30,"nombre":10}],"retenu":{"numeros":{"FEUILLUS":9,"RESINEUX":10},"dixiemesM3":200},"essai":{"numeros":{"FEUILLUS":10,"RESINEUX":10},"dixiemesM3":210}}"""
        val json = AlganProof.encode(report)
        assertEquals(expected, json)
        assertEquals(json, AlganProof.encode(altered(stems = report.stems.reversed())))
        saveSample("temoin.json", json)

        val second = source.copy(trees = source.trees.mapIndexed { i, stem ->
            if (i == 8 || i == 9) source.trees.last().copy(id = stem.id) else stem
        })
        val alternative = AlganProof.encode(requireNotNull(SurveyCubage.confirm(second, choice, 100L)))
        assertEquals(
            """{"schema":"geosylva.algan.commun.1","hauteurCm":130,"effectif":20,"lignes":[{"famille":"FEUILLUS","diametreCm":40,"nombre":8},{"famille":"RESINEUX","diametreCm":30,"nombre":12}],"retenu":{"numeros":{"FEUILLUS":9,"RESINEUX":10},"dixiemesM3":188},"essai":{"numeros":{"FEUILLUS":10,"RESINEUX":10},"dixiemesM3":196}}""",
            alternative,
        )
        saveSample("temoin-b.json", alternative)
    }

    @Test fun should_rejouer_la_table_when_toutes_les_classes_et_tous_les_numeros() {
        var refusals = 0
        val grid = mutableListOf<String>()
        for (d in 20..100 step 5) {
            val sample = source.copy(trees = listOf(source.trees.first().copy(diamCm = d.toDouble())))
            for (n in 1..20) {
                val selection = SurveyChoice(ALGAN, mapOf(N to n.toString()), true)
                val confirmed = SurveyCubage.confirm(sample, selection, 100L)
                val volume = AlganTable.COMMON.volumeM3(n, d.toDouble())
                if (volume == null) {
                    refusals++
                    assertEquals(null, confirmed)
                } else {
                    val tenths = java.math.BigDecimal.valueOf(volume).movePointRight(1).intValueExact()
                    val json = AlganProof.encode(requireNotNull(confirmed))
                    assertEquals(
                        """{"schema":"geosylva.algan.commun.1","hauteurCm":130,"effectif":1,"lignes":[{"famille":"FEUILLUS","diametreCm":$d,"nombre":1}],"retenu":{"numeros":{"FEUILLUS":$n},"dixiemesM3":$tenths},"essai":null}""",
                        json,
                    )
                    grid.add(json)
                }
            }
        }
        assertEquals(10, refusals)
        assertEquals(330, grid.size)
        saveSample("grille.jsonl", grid.joinToString("\n", postfix = "\n"))
    }

    @Test fun should_agreger_les_essences_et_trier_les_classes_when_une_seule_famille() {
        val pin = source.trees.last()
        val subset = source.copy(
            trees = listOf(pin.copy(id = "c", diamCm = 45.0), pin, pin.copy(id = "b", essenceCode = "AUTRE")),
            species = source.species + source.species.last().copy(code = "AUTRE", name = "Libellé privé"),
        )
        val mono = requireNotNull(SurveyCubage.confirm(subset, SurveyChoice(ALGAN, mapOf(N to "10"), true), 100L))
        assertEquals(
            """{"schema":"geosylva.algan.commun.1","hauteurCm":130,"effectif":3,"lignes":[{"famille":"RESINEUX","diametreCm":30,"nombre":2},{"famille":"RESINEUX","diametreCm":45,"nombre":1}],"retenu":{"numeros":{"RESINEUX":10},"dixiemesM3":32},"essai":null}""",
            AlganProof.encode(mono),
        )
    }

    @Test fun should_refuser_la_preuve_et_le_pdf_when_calculs_incoherents() {
        val first = report.stems.first()
        val rows = report.retained.breakdown
        val shifted = listOf(rows[0].copy(volume = 12.0), rows[1].copy(volume = 8.0))
        val decision = report.decision
        val invalid = listOf(
            altered(retained = report.retained.copy(volume = 20.000001)),
            altered(retained = report.retained.copy(breakdown = shifted)),
            altered(trial = requireNotNull(report.trial).copy(volume = 20.0)),
            altered(trial = null),
            altered(decision = decision.copy(trial = null)),
            altered(decision = decision.copy(version = "autre")),
            altered(decision = decision.copy(method = ExtraMethod.LOBSANN)),
            altered(decision = decision.copy(trial = numbers), trial = report.retained),
            altered(decision = decision.copy(values = numbers + (N to "9"))),
            altered(decision = decision.copy(values = numbers + (N_BROAD to "21"))),
            altered(decision = decision.copy(values = numbers - N_BROAD)),
            altered(stems = emptyList()),
            altered(stems = report.stems.dropLast(1)),
            altered(stems = report.stems.drop(1) + report.stems[1]),
            altered(stems = report.stems.drop(1) + first.copy(diameter = 40.1)),
            altered(stems = report.stems.drop(1) + first.copy(diameter = 45.0)),
            altered(stems = report.stems.drop(1) + first.copy(diameter = Double.NaN)),
            altered(stems = report.stems.drop(1) + first.copy(diameter = 20.0),
                decision = decision.copy(values = numbers + (N_BROAD to "4"))),
        )
        for (invalidReport in invalid) {
            assertThrows(IllegalArgumentException::class.java) { AlganProof.encode(invalidReport) }
            assertThrows(IllegalArgumentException::class.java) { AlganProof.verify(invalidReport) }
        }
    }

    @Test fun should_refuser_la_permutation_when_memes_classes_et_memes_sous_totaux() {
        val first = report.stems.first()
        val last = report.stems.last()
        val crossed = report.stems.map { stem ->
            when (stem.id) {
                first.id -> stem.copy(id = last.id)
                last.id -> stem.copy(id = first.id)
                else -> stem
            }
        }
        // Les deux calculs restent justes par famille, mais les arbres n'ont plus les mêmes mesures.
        val replay = CubageSurvey(null, crossed)
        assertEquals(report.retained, replay.calculate(ALGAN, numbers))
        assertEquals(report.trial, replay.calculate(ALGAN, requireNotNull(report.decision.trial)))
        assertThrows(IllegalArgumentException::class.java) { AlganProof.encode(altered(stems = crossed)) }
    }

    @Test fun should_refuser_la_decision_when_date_ou_preuve_d_un_autre_releve() {
        val decision = report.decision
        val invalid = listOf(
            decision.copy(confirmedAt = decision.confirmedAt + 1),
            decision.copy(fingerprint = "0".repeat(64)),
            decision.copy(checksum = "0".repeat(64)),
        )
        for (change in invalid) {
            assertThrows(IllegalArgumentException::class.java) { AlganProof.verify(altered(decision = change)) }
        }
    }

    @Test fun should_limiter_seulement_la_preuve_when_plus_de_dix_mille_tiges() {
        fun lot(count: Int): SurveyReport {
            val stems = List(count) { source.trees.first().copy(id = "t$it", diamCm = 100.0) }
            val values = mapOf(N to "20")
            return requireNotNull(SurveyCubage.confirm(source.copy(trees = stems), SurveyChoice(ALGAN, values, true), 100L))
        }
        assertEquals(
            """{"schema":"geosylva.algan.commun.1","hauteurCm":130,"effectif":10000,"lignes":[{"famille":"FEUILLUS","diametreCm":100,"nombre":10000}],"retenu":{"numeros":{"FEUILLUS":20},"dixiemesM3":1680000},"essai":null}""",
            AlganProof.encode(lot(10_000)),
        )
        val large = lot(10_001)
        AlganProof.verify(large)
        assertThrows(IllegalArgumentException::class.java) { AlganProof.encode(large) }
    }
}
