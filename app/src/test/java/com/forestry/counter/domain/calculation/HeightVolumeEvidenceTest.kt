package com.forestry.counter.domain.calculation

import com.forestry.counter.domain.calculation.HeightVolumeEvidence.EmergeRow
import com.forestry.counter.domain.calculation.HeightVolumeEvidence.SchumacherHallFit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeightVolumeEvidenceTest {
    private val engine = HeightVolumeEvidence

    @Test fun `EMERGE confronte les deux equations ONF et refuse les sept lignes insuffisantes`() {
        // Annexe 13 du 14/02/2025, p. 110-111. Témoins recalculés séparément pour C = 0,90 m.
        // La racine porte sur la circonférence seule. Les valeurs ne sont pas des arbres mesurés.
        val expected = mapOf(
            EmergeRow.FEUILLUS to (0.88134597449944 to 0.88936526843933),
            EmergeRow.BETULA_PENDULA to (0.82934679549795 to 0.84633146512775),
            EmergeRow.CARPINUS_BETULUS to (0.95087744373898 to 0.90191679440521),
            EmergeRow.FAGUS_SYLVATICA to (0.91720747725909 to 0.92343369606100),
            EmergeRow.FRAXINUS_EXCELSIOR to (0.90784364042740 to 0.89115834357731),
            EmergeRow.QUERCUS_PALUSTRIS to (0.86520829825760 to 0.85888299109363),
            EmergeRow.QUERCUS_ROBUR_PETRAEA to (0.95127590488076 to 0.91805447064705),
            EmergeRow.QUERCUS_RUBRA to (0.86162214798163 to 0.85529684081766),
            EmergeRow.RESINEUX to (0.85743251955854 to 0.88936526843933),
            EmergeRow.ABIES_ALBA to (0.93274167535380 to 0.93239907175091),
            EmergeRow.ABIES_NORDMANNIANA to (0.89150094718020 to 0.95570904854468),
            EmergeRow.ABIES_SP to (0.91441246283220 to 0.94853674799275),
            EmergeRow.CEDRUS_ATLANTICA_LIBANI to (0.82874331735082 to 0.86605529164556),
            EmergeRow.LARIX_DECIDUA to (0.84527945473443 to 0.87502066733547),
            EmergeRow.PICEA_ABIES to (0.86201482268894 to 0.87143451705950),
            EmergeRow.PINUS_HALEPENSIS to (0.89189940832198 to 0.93598522202687),
            EmergeRow.PINUS_LARICIO to (0.81758640538115 to 0.81584918778205),
            EmergeRow.PINUS_NIGRA to (0.81579333024317 to 0.89295141871529),
            EmergeRow.PINUS_PINASTER to (0.72992495419089 to 0.87681374247345),
            EmergeRow.PINUS_STROBUS to (0.80762487683680 to 0.86964144192152),
            EmergeRow.PINUS_SYLVESTRIS to (0.83631407904452 to 0.84812454026573),
            EmergeRow.PINUS_UNCINATA to (0.86400712839781 to 0.97005364964854),
            EmergeRow.PSEUDOTSUGA_MENZIESII to (0.74008571330613 to 0.80150458667819),
        )
        // Sept lignes en italique dans le tableau 1, p. 28 du n°44 des Rendez-vous techniques ONF.
        val insufficient = setOf(
            EmergeRow.ACER_CAMPESTRE,
            EmergeRow.ACER_PSEUDOPLATANUS,
            EmergeRow.PRUNUS_AVIUM,
            EmergeRow.PICEA_SITCHENSIS,
            EmergeRow.PINUS_MUGO,
            EmergeRow.PINUS_NIGRA_SSP_PALLASIANA,
            EmergeRow.PINUS_SP,
        )
        assertEquals(EmergeRow.entries.toSet(), expected.keys + insufficient)
        assertEquals(23, expected.size)
        expected.forEach { (row, values) ->
            assertEquals(row.name, values.first, requireNotNull(engine.emergeTotalM3(90.0, 25.0, row)), 1e-12)
            assertEquals(row.name, values.second, requireNotNull(engine.emergeOnfSimpleTotalM3(90.0, 25.0, row)), 1e-12)
        }
        insufficient.forEach { row ->
            assertNull(engine.emergeTotalM3(90.0, 25.0, row))
            assertNull(engine.emergeOnfSimpleTotalM3(90.0, 25.0, row))
        }
        assertEquals(4783, EmergeRow.FEUILLUS.sampleSize)
        assertEquals(7433, EmergeRow.RESINEUX.sampleSize)
        assertEquals(12216, EmergeRow.entries.filterNot { it == EmergeRow.FEUILLUS || it == EmergeRow.RESINEUX }
            .sumOf { it.sampleSize })
    }

    @Test fun `EMERGE simplifie est un choix explicite sans substitution aux lignes absentes`() {
        assertEquals(0.7992761242074985, requireNotNull(engine.emergeLbcSimpleTotalM3(90.0, 25.0)), 1e-12)
        assertNull(engine.emergeTotalM3(90.0, 25.0, null))
        assertNull(engine.emergeOnfSimpleTotalM3(90.0, 25.0, null))
        assertNull(engine.emergeTotalM3(5.0, 25.0, EmergeRow.FAGUS_SYLVATICA))
    }

    @Test fun `le bois d oeuvre CNPF est calcule avec la hauteur de decoupe et un facteur explicite`() {
        // Forêts privées de Bourgogne-Franche-Comté n°10. Le chiffre imprimé est compatible avec π = 3,14.
        val volume = requireNotNull(engine.merchantableM3(70.0, 28.0, 0.5))
        assertEquals(5.385, volume, 0.003)
        assertEquals(5.387831400906495, volume, 1e-12)
        assertEquals(0.9047786842338604, requireNotNull(engine.merchantableM3(40.0, 12.0, 0.6)), 1e-12)
        for (f in listOf(null, 0.0, -0.5, 1.01, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertNull(engine.merchantableM3(70.0, 28.0, f))
        }
    }

    // Monárrez-González et coll. (2024), équation 2, tableaux 2 et 4. Tige entière sur écorce.
    // Paramètres confinés aux tests. Aucun de ces coefficients n’est attribué à une essence française.
    private val pine = "Pinus ayacahuite"
    private val region = "MX-PUE, zone étudiée"
    private val study = SchumacherHallFit(
        reference = "Monárrez-González et coll., 2024, tableau 4",
        species = pine, territory = region,
        dbhCm = 8.3..97.4, totalHeightM = 8.58..49.3,
        scale = 0.00011, diameterPower = 1.81574, heightPower = 0.84786,
    )

    @Test fun `Schumacher Hall utilise une echelle multiplicative en centimetres et metres`() {
        val volume = study.stemM3(pine, region, 30.0, 25.0)
        assertEquals(0.8104351109579063, requireNotNull(volume), 1e-12)
        assertEquals(0.031744323220812255, requireNotNull(study.stemM3(pine, region, 8.3, 8.58)), 1e-12)
        assertEquals(12.229139933599706, requireNotNull(study.stemM3(pine, region, 97.4, 49.3)), 1e-12)
    }

    @Test fun `aucun transfert de modele hors de son domaine ni coefficient de secours`() {
        assertNull(study.stemM3("Pinus sylvestris", region, 30.0, 25.0))
        assertNull(study.stemM3(pine, "FR", 30.0, 25.0))
        for (d in listOf(8.29, 97.41)) assertNull(study.stemM3(pine, region, d, 25.0))
        for (h in listOf(8.57, 49.31)) assertNull(study.stemM3(pine, region, 30.0, h))
        for (unusable in listOf(
            study.copy(reference = " "), study.copy(scale = -2.0), study.copy(scale = Double.NaN),
            study.copy(diameterPower = 0.0), study.copy(heightPower = Double.POSITIVE_INFINITY),
            study.copy(dbhCm = 0.0..Double.POSITIVE_INFINITY), study.copy(totalHeightM = 30.0..20.0),
            study.copy(heightPower = 1000.0),
        )) assertNull(unusable.stemM3(pine, region, 30.0, 25.0))
    }

    @Test fun `les dimensions incoherentes ou non finies ne produisent aucun volume`() {
        for (x in listOf(0.0, -1.0, Double.NaN, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, Double.MAX_VALUE)) {
            assertNull(engine.emergeTotalM3(x, 25.0, EmergeRow.QUERCUS_ROBUR_PETRAEA))
            assertNull(engine.emergeLbcSimpleTotalM3(x, 25.0))
            assertNull(engine.merchantableM3(x, 15.0, 0.5))
            assertNull(study.stemM3(pine, region, x, 25.0))
        }
        for (h in listOf(0.0, -1.0, 1.0, 1.3, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertNull(engine.emergeTotalM3(90.0, h, EmergeRow.PICEA_ABIES))
            assertNull(engine.emergeLbcSimpleTotalM3(90.0, h))
            assertNull(engine.merchantableM3(30.0, h, 0.5))
            assertNull(study.stemM3(pine, region, 30.0, h))
        }
    }
}
