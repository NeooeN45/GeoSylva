package com.forestry.counter.domain.calculation

import org.junit.Assert.*
import org.junit.Test
import com.forestry.counter.domain.calculation.CubageMeasure.*
import com.forestry.counter.domain.calculation.ExtraMethod.*

class AdditionalCubageTest {
    private fun volume(expected: Double, method: ExtraMethod, vararg fields: Pair<CubageMeasure, String>) {
        val result = AdditionalCubage.calculate(method, mapOf(*fields))
        assertTrue("$method $result", result is CubageCheckResult.Total)
        assertEquals(method.name, expected, (result as CubageCheckResult.Total).volume, 1e-8)
    }

    private fun blocked(method: ExtraMethod, vararg fields: Pair<CubageMeasure, String>) {
        val result = AdditionalCubage.calculate(method, mapOf(*fields))
        assertTrue("$method $result", result is CubageCheckResult.Refusal)
    }

    @Test fun alganCommunEtDeuxAmenagementsSeDistinguent() {
        volume(1.3, ALGAN, D to "40", N to "9")
        volume(11.4, ALGAN, D to "100", N to "11")
        volume(0.25, LOBSANN, D to "20", ZONE to "LOBSANN")
        volume(11.0, REICHSHOFFEN, D to "100", ZONE to "REICHSHOFFEN", FAMILY to "RESINEUX")
        volume(13.0, REICHSHOFFEN, D to "100", ZONE to "REICHSHOFFEN", FAMILY to "FEUILLUS")
        blocked(ALGAN, D to "20", N to "12")
        blocked(ALGAN, D to "85", N to "8")
        blocked(ALGAN, D to "39,999", N to "9")
        blocked(LOBSANN, D to "20")
        blocked(REICHSHOFFEN, D to "100", ZONE to "LOBSANN", FAMILY to "FEUILLUS")
        blocked(LOBSANN, D to "20", ZONE to "LOBSANN", N to "13")
    }

    @Test fun schaefferTourMesureEtNumeroObligatoires() {
        volume(1.386257381, C_RAPID, C to "130", N to "9")
        volume(1.421791768, C_SLOW, C to "130", N to "9")
        blocked(C_SLOW, C to "131", N to "9")
        blocked(C_RAPID, C to "40", N to "9")
        blocked(C_RAPID, D to "40", N to "9")
        blocked(C_RAPID, C to "130", N to "9.5")
    }

    @Test fun douglasFrancaisMesuresNonInterchangeables() {
        volume(1.4038584, DOUGLAS_HO, ZONE to "DOUGLAS_HO", D to "40", HO to "28")
        volume(1.025366, DOUGLAS_HT, ZONE to "DOUGLAS_HT", D to "40", H to "20")
        blocked(DOUGLAS_HT, ZONE to "DOUGLAS_HT", D to "40", HO to "20")
        blocked(DOUGLAS_HO, D to "40", HO to "28")
        blocked(DOUGLAS_HT, ZONE to "DOUGLAS_HT", D to "76", H to "25")
        blocked(DOUGLAS_HT, ZONE to "DOUGLAS_HT", D to "40", H to "1,3")
    }

    @Test fun decroissanceEtFacteurExplicite() {
        volume(5.0, CALIBRATION, C to "170", C_MID to "125", LENGTH to "20")
        volume(1.7904931098, TAPER, C to "170", LENGTH to "10", LOSS to "5")
        volume(5.3878314, FORM, D to "70", CUT to "28", F to "0,5", BARK to "OVER_BARK")
        blocked(CALIBRATION, C to "170", C_MID to "125", LENGTH to "2")
        blocked(TAPER, C to "100", LENGTH to "22", LOSS to "11")
        blocked(FORM, D to "70", H to "28", F to "0,5", BARK to "OVER_BARK")
        blocked(FORM, D to "70", CUT to "28", F to "1,01", BARK to "OVER_BARK")
        blocked(FORM, D to "70", CUT to "28", F to "0,5")
        volume(5.353, CHAUDE_16, D to "70", CUT to "28")
        blocked(CHAUDE_16, D to "70", CUT to "27")
    }

    @Test fun arbreEntierTroisEquationsEtEffectifsInsuffisants() {
        val oak = arrayOf(C to "90", H to "25", ROW to "QUERCUS_ROBUR_PETRAEA")
        volume(0.9512759049, EMERGE, *oak)
        volume(0.9180544706, EMERGE_ONF, *oak)
        volume(0.8893652684, EMERGE_ONF, C to "90", H to "25", ROW to "FEUILLUS")
        volume(0.7992761242, EMERGE_31, C to "90", H to "25")
        blocked(EMERGE_31, *oak)
        blocked(EMERGE_ONF, C to "90", H to "25", ROW to "ACER_CAMPESTRE")
        blocked(EMERGE, C to "90", H to "1,3", ROW to "QUERCUS_ROBUR_PETRAEA")
        blocked(EMERGE, C to "90", H to "25")
    }

    @Test fun ajustementSchumacherHallSansCoefficientDeSecours() {
        val model = mapOf(REF to "Monárrez-González 2024", SPECIES to "Pinus ayacahuite", REGION to "MX-PUE",
            TREE_SPECIES to "Pinus ayacahuite", AREA to "MX-PUE", D_MIN to "8.3", D_MAX to "97,4",
            H_MIN to "8,58", H_MAX to "49,3", A to "0,00011", B to "1.81574", E to "0.84786", D to "30", H to "25")
        volume(0.81043511096, SCHUMACHER, *model.toList().toTypedArray())
        for (invalid in listOf(model - REF, model + (TREE_SPECIES to "Chêne"), model + (AREA to "FR"),
            model + (D to "98"), model + (H_MIN to "28"), model + (A to "-1"))) {
            blocked(SCHUMACHER, *invalid.toList().toTypedArray())
        }
    }

    @Test fun collinesAlsaciennesParHauteurEtParCategorie() {
        val scope = ZONE to "ALSACE"
        volume(227.0, ALSACE_HEIGHT, scope, G to "20", HM to "25", ROW to "CHENE_SESSILE")
        blocked(ALSACE_HEIGHT, scope, G to "20", HM to "25", ROW to "AULNE")
        blocked(ALSACE_HEIGHT, G to "20", HM to "25", ROW to "CHENE_SESSILE")
        val classes = arrayOf(scope, PB to "5", BM to "9", GB to "8", TGB to "4", N to "10")
        volume(284.31, ALSACE_GROUP, *classes, SERIES to "ALGAN")
        volume(284.31, ALSACE_GROUP, *classes, SERIES to "RAPID")
        volume(284.24, ALSACE_GROUP, *classes, SERIES to "SLOW")
        blocked(ALSACE_GROUP, *classes)
        blocked(ALSACE_GROUP, scope, PB to "5", BM to "9", GB to "8", N to "10", SERIES to "ALGAN")
    }

    @Test fun grumesDuTableauFaoEtSectionsIndispensables() {
        val scope = arrayOf(LENGTH to "5,70", BARK to "OVER_BARK", SECTION to "TOUR")
        volume(0.444565115, HUBER, *scope, MID to "99")
        volume(0.557055829, SMALIAN, *scope, START to "129", END to "89")
        volume(0.482062020, NEWTON, *scope, START to "129", MID to "99", END to "89")
        val diam = arrayOf(LENGTH to "4", BARK to "UNDER_BARK", SECTION to "DIAM")
        volume(0.282743339, HUBER, *diam, MID to "30")
        volume(0.314159265, SMALIAN, *diam, START to "40", END to "20")
        volume(0.293215314, NEWTON, *diam, START to "40", MID to "30", END to "20")
        blocked(HUBER, *scope, MID to "99", START to "129")
        blocked(NEWTON, *scope, START to "129", END to "89")
        blocked(SMALIAN, *scope, START to "129")
        blocked(HUBER, LENGTH to "4", MID to "30", SECTION to "DIAM")
    }

    @Test fun pileApparenteEtProtocole() {
        volume(26.0, STACK, LENGTH to "4", WIDTH to "2.6", MEAN to "2,5", PROTOCOL to "Manitoba 2025")
        volume(24.0, STACK, LENGTH to "5", WIDTH to "2,4", MEAN to "2", PROTOCOL to "Nouvelle-Écosse")
        assertEquals("m³ apparents", STACK.quantity.unit)
        blocked(STACK, LENGTH to "4", WIDTH to "2.6", MEAN to "2,5", PROTOCOL to " ")
        blocked(STACK, LENGTH to "4", MEAN to "2,5", PROTOCOL to "Essai")
    }

    private fun data(source: FamilyCubageSource) = requireNotNull(FamilyCubage.open(source).survey)
    private fun surveyTotal(expected: Double, survey: CubageSurvey, method: ExtraMethod,
        values: Map<CubageMeasure, String>, checked: Set<String> = emptySet()): CubageCheckResult.Total {
        val result = survey.calculate(method, values, checked)
        assertTrue("$method $result", result is CubageCheckResult.Total)
        val total = result as CubageCheckResult.Total
        assertEquals(expected, total.volume, 1e-8)
        assertEquals(survey.stems.size, total.breakdown.sumOf { it.count })
        assertEquals(expected, total.breakdown.sumOf { it.volume }, 1e-8)
        return total
    }

    @Test fun deuxFamillesUneClasseRefuseeBloqueLeReleveEntier() {
        val original = mixedCubageFixture()
        val survey = data(original)
        val numbers = mapOf(N_BROAD to "9", N_CONIFER to "10")
        val total = surveyTotal(20.0, survey, ALGAN, numbers)
        assertEquals(listOf(13.0, 7.0), total.breakdown.map { it.volume })
        assertTrue(survey.calculate(ALGAN, numbers - N_BROAD) is CubageCheckResult.Refusal)
        assertTrue(survey.calculate(C_SLOW, mapOf(N to "9")) is CubageCheckResult.Refusal)
        val ambiguous = original.copy(trees = original.trees.dropLast(1) + original.trees.last().copy(diamCm = 20.0))
        assertTrue(data(ambiguous).calculate(ALGAN, numbers + (N_CONIFER to "12")) is CubageCheckResult.Refusal)
        assertEquals(19.5, requireNotNull(FamilyCubage.open(original).preview(mapOf(
            CubageFamily.FEUILLUS to FamilyTariff(SchaefferSeries.RAPID, 8),
            CubageFamily.RESINEUX to FamilyTariff(SchaefferSeries.SLOW, 10)))), 0.0)
    }

    @Test fun chaqueAmenagementExigeSonContexteEtSaProprePortee() {
        val src = mixedCubageFixture()
        val large = src.copy(parcel = src.parcel.copy(codeInseeCommune = "67271"),
            trees = listOf(src.trees.first().copy(diamCm = 130.0)))
        val open = FamilyCubage.open(large)
        assertEquals(FamilyCubageIssue.DIAMETER_OUTSIDE_CLASSES, open.issue)
        assertNull(open.preview(emptyMap()))
        val values = mapOf(ZONE to "LOBSANN")
        surveyTotal(21.4, data(large), LOBSANN, values)
        assertTrue(data(large.copy(parcel = src.parcel.copy(codeInseeCommune = "24001")))
            .calculate(LOBSANN, values) is CubageCheckResult.Refusal)
        assertTrue(data(large.copy(trees = src.trees)).calculate(LOBSANN, values) is CubageCheckResult.Refusal)
        val east = src.copy(parcel = src.parcel.copy(codeInseeCommune = "67388"),
            trees = listOf(src.trees.first().copy(diamCm = 100.0), src.trees.last().copy(diamCm = 100.0)))
        surveyTotal(24.0, data(east), REICHSHOFFEN, mapOf(ZONE to "REICHSHOFFEN"))
        assertNull(FamilyCubage.open(large.copy(trees = large.trees + large.trees)).survey)
        assertNull(FamilyCubage.open(large.copy(species = emptyList())).survey)
        assertNull(FamilyCubage.open(large.copy(session = large.session.copy(martelageState = "CLOSED"))).survey)
    }

    @Test fun douglasReleveDe59TigesEtHauteursTotalesConfirmeesIndividuellement() {
        val src = mixedCubageFixture()
        val rows = listOf(20 to 2, 30 to 12, 40 to 30, 50 to 15).flatMap { (diameter, n) ->
            List(n) { i -> src.trees.first().copy(id = "$diameter-$i", essenceCode = "DOUGLAS_VERT",
                diamCm = diameter.toDouble(), hauteurM = 20.0) }
        }
        val douglas = src.copy(trees = rows, species = listOf(src.species.last().copy(code = "DOUGLAS_VERT", name = "Douglas")))
        val stand = mapOf(ZONE to "DOUGLAS_HO", HO to "28")
        surveyTotal(85.20819915, data(douglas), DOUGLAS_HO, stand)
        val one = douglas.copy(trees = listOf(rows.first { it.diamCm == 40.0 }))
        val individual = mapOf(ZONE to "DOUGLAS_HT")
        surveyTotal(1.025366, data(one), DOUGLAS_HT, individual, setOf("40-0"))
        assertTrue(data(one).calculate(DOUGLAS_HT, individual) is CubageCheckResult.Refusal)
        assertTrue(data(one).calculate(DOUGLAS_HT, individual, setOf("20-0")) is CubageCheckResult.Refusal)
        val missing = data(one.copy(trees = listOf(one.trees.first().copy(hauteurM = null))))
        assertTrue(missing.calculate(DOUGLAS_HT, individual, setOf("40-0")) is CubageCheckResult.Refusal)
        assertTrue(data(src).calculate(DOUGLAS_HO, stand) is CubageCheckResult.Refusal)
    }

    @Test fun pasDeResultatAberrantPresDeLaSingulariteNiDeFamilleContradictoire() {
        for (method in listOf(EMERGE, EMERGE_ONF)) {
            blocked(method, C to "90", H to "1,31", ROW to "QUERCUS_ROBUR_PETRAEA")
        }
        val src = mixedCubageFixture()
        val invalid = src.copy(trees = listOf(src.trees.first().copy(essenceCode = "DOUGLAS_VERT")),
            species = listOf(src.species.first().copy(code = "DOUGLAS_VERT", name = "Douglas")))
        assertNull(FamilyCubage.open(invalid).survey)
    }

    @Test fun chaqueFicheExigeChacunDeSesParametresSansValeurDeRepli() {
        for (method in ExtraMethod.entries) {
            assertEquals(method.fields.size, method.fields.distinct().size)
            val inputs = method.fields.associateWith { method.options(it).keys.firstOrNull() ?: "10" }
            for (field in method.fields) {
                val outcome = AdditionalCubage.calculate(method, inputs - field)
                assertTrue("$method $field", outcome is CubageCheckResult.Refusal && outcome.reason.contains(field.label))
                if (method.options(field).isNotEmpty()) {
                    assertTrue(AdditionalCubage.calculate(method, inputs + (field to "INCONNU")) is CubageCheckResult.Refusal)
                }
            }
        }
        assertEquals(23, EMERGE.options(ROW).size)
        assertEquals(19, ALSACE_HEIGHT.options(ROW).size)
    }

    @Test fun uniteDesHauteursEtSurfacesVerifieeAvantLeCumul() {
        blocked(DOUGLAS_HO, ZONE to "DOUGLAS_HO", HO to "2800", D to "40")
        blocked(DOUGLAS_HT, ZONE to "DOUGLAS_HT", H to "200", D to "25")
        blocked(FORM, D to "70", CUT to "2800", F to "0,5", BARK to "OVER_BARK")
        blocked(FORM, D to "700", CUT to "2", F to "0,01", BARK to "OVER_BARK")
        blocked(EMERGE_31, C to "90", H to "250")
        blocked(ALSACE_HEIGHT, ZONE to "ALSACE", ROW to "CHENE_SESSILE", G to "200", HM to "25")
        blocked(ALSACE_GROUP, ZONE to "ALSACE", SERIES to "SLOW", N to "10",
            PB to "50", BM to "90", GB to "80", TGB to "40")
        val src = mixedCubageFixture()
        val stem = src.trees.first().copy(essenceCode = "DOUGLAS_VERT", hauteurM = 200.0)
        val survey = data(src.copy(trees = listOf(stem),
            species = listOf(src.species.last().copy(code = "DOUGLAS_VERT", name = "Douglas"))))
        assertTrue(survey.calculate(DOUGLAS_HT, mapOf(ZONE to "DOUGLAS_HT"), setOf(stem.id))
            is CubageCheckResult.Refusal)
        for (height in listOf("2800", "", "abc", "1.30", "66")) {
            val result = survey.calculate(DOUGLAS_HO, mapOf(ZONE to "DOUGLAS_HO", HO to height))
            assertTrue(result is CubageCheckResult.Refusal && result.reason.contains("hauteur"))
        }
        // Un problème sur la hauteur individuelle n'empêche pas un calcul avec la hauteur dominante mesurée.
        surveyTotal(1.4038584, survey, DOUGLAS_HO, mapOf(ZONE to "DOUGLAS_HO", HO to "28"))
    }

    // Les empreintes des tables et les témoins publiés sont contrôlés par StandingReferenceTest
    // et HeightVolumeEvidenceTest. Ici on vérifie la transmission de chaque paramètre depuis
    // les fiches Android, y compris les refus. Ce ne sont pas des témoins indépendants en plus.
    private fun sameCase(reference: Double?, method: ExtraMethod, vararg params: Pair<CubageMeasure, String>) {
        if (reference == null) blocked(method, *params) else volume(reference, method, *params)
    }

    @Test fun toutesLesClassesDeTourEtToutesLesEditionsAlganUtilisentLeBonBareme() {
        for (number in 1..20) {
            val tariff = N to number.toString()
            for (tour in 50..300 step 10) {
                val measure = C to tour.toString()
                sameCase(SchaefferSeries.RAPID.volumeFromClassCircumferenceM3(number, tour.toDouble()),
                    C_RAPID, tariff, measure)
                sameCase(SchaefferSeries.SLOW.volumeFromClassCircumferenceM3(number, tour.toDouble()),
                    C_SLOW, tariff, measure)
            }
            for (diameter in 20..100 step 5) {
                sameCase(AlganTable.COMMON.volumeM3(number, diameter.toDouble()),
                    ALGAN, tariff, D to diameter.toString())
            }
        }
        for (diameter in 15..130 step 5) {
            val measure = D to diameter.toString()
            sameCase(AlganTable.LOBSANN.volumeM3(12, diameter.toDouble()), LOBSANN, ZONE to "LOBSANN", measure)
            if (diameter <= 120) {
                for ((family, number) in mapOf("RESINEUX" to 11, "FEUILLUS" to 13)) {
                    sameCase(AlganTable.REICHSHOFFEN.volumeM3(number, diameter.toDouble()),
                        REICHSHOFFEN, ZONE to "REICHSHOFFEN", FAMILY to family, measure)
                }
            }
        }
    }

    @Test fun toutesLesCellulesAlsaciennesRestentSepareesParEssenceHauteurSerieEtCategorie() {
        for (species in AlsaceStand.Species.entries) {
            for (height in 10..40 step 5) {
                sameCase(species.volumePerHa(1.0, height.toDouble()), ALSACE_HEIGHT,
                    ZONE to "ALSACE", ROW to species.name, HM to height.toString(), G to "1")
            }
        }
        val fields = listOf(PB, BM, GB, TGB)
        val vectors = listOf(
            AlsaceStand.BasalAreas(1.0, 0.0, 0.0, 0.0), AlsaceStand.BasalAreas(0.0, 1.0, 0.0, 0.0),
            AlsaceStand.BasalAreas(0.0, 0.0, 1.0, 0.0), AlsaceStand.BasalAreas(0.0, 0.0, 0.0, 1.0)
        )
        for (series in AlsaceStand.Series.entries) for (number in 1..20) {
            fields.forEachIndexed { index, selected ->
                val areas = fields.map { it to if (it == selected) "1" else "0" }
                sameCase(vectors[index].volumePerHa(series, number), ALSACE_GROUP,
                    ZONE to "ALSACE", SERIES to series.name, N to number.toString(), *areas.toTypedArray())
            }
        }
    }

    @Test fun lesDeuxListesEmergeEtLesDouzeReperesChaudeRestentFideles() {
        val options = EMERGE.options(ROW)
        assertEquals(options, EMERGE_ONF.options(ROW))
        assertEquals(options.size, options.values.toSet().size)
        for (row in HeightVolumeEvidence.EmergeRow.entries) {
            assertEquals(!row.insufficient, options.containsKey(row.name))
            val params = arrayOf(ROW to row.name, C to "90", H to "25")
            sameCase(HeightVolumeEvidence.emergeTotalM3(90.0, 25.0, row), EMERGE, *params)
            sameCase(HeightVolumeEvidence.emergeOnfSimpleTotalM3(90.0, 25.0, row), EMERGE_ONF, *params)
        }
        val heights = listOf(13, 18, 20, 22, 24, 24, 26, 26, 28, 28, 30, 32)
        val litres = listOf(406, 702, 1096, 1418, 1760, 2353, 3080, 3551, 4061, 5353, 6227, 7144)
        heights.forEachIndexed { index, h ->
            volume(litres[index] / 1000.0, CHAUDE_16, D to (25 + index * 5).toString(), CUT to h.toString())
        }
    }
}
