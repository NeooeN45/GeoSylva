package com.forestry.counter.domain.calculation

import com.forestry.counter.domain.calculation.reception.BarkConvention
import com.forestry.counter.domain.calculation.reception.HarvestedWoodCalculator
import com.forestry.counter.domain.calculation.reception.HarvestedWoodVolumeKind
import com.forestry.counter.domain.calculation.reception.LogMeasurement
import com.forestry.counter.domain.calculation.reception.RectangularStackMeasurement
import com.forestry.counter.domain.calculation.reception.RoundwoodVolumeMethod
import com.forestry.counter.domain.calculation.tarifs.TarifCalculator
import com.forestry.counter.domain.calculation.tarifs.TarifMethod
import com.forestry.counter.domain.calculation.tarifs.TarifSelection
import com.forestry.counter.domain.model.Parcelle
import com.forestry.counter.domain.model.Placette
import com.forestry.counter.domain.model.Tige
import java.math.BigDecimal
import java.math.RoundingMode
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.PI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sources et protocole de reproduction dans VERIFICATION_TARIFS_TERRAIN_2026-12-13.md. */
class ControleTarifsTerrainTest {
    // Les empreintes proviennent des deux tableaux imprimés et non d'une autre
    // implémentation de la formule. L'arrondi sert uniquement à lire ces tableaux.
    private fun empreinteTable(serie: SchaefferSeries): String {
        val cellules = (15..100 step 5).flatMap { diametre ->
            (1..20).map { numero ->
                val volume = requireNotNull(serie.volumeM3(numero, diametre.toDouble()))
                val decimales = if (diametre == 15) 2 else 1
                BigDecimal.valueOf(volume).setScale(decimales, RoundingMode.HALF_UP).unscaledValue()
            }
        }
        assertEquals(360, cellules.size)
        val octets = cellules.joinToString(",").toByteArray(Charsets.US_ASCII)
        return MessageDigest.getInstance("SHA-256").digest(octets).joinToString("") {
            String.format(Locale.ROOT, "%02x", it.toInt() and 255)
        }
    }

    @Test fun `les 360 valeurs du rapide concordent avec le tableau 3 de Massenet`() {
        assertEquals(
            "dc5507702df6f52b71269489c9e5efd150eb094825ab1bed27cae3c169b4b0a9",
            empreinteTable(SchaefferSeries.RAPID),
        )
    }

    @Test fun `les 360 valeurs du lent concordent avec le tableau 5 de Massenet`() {
        assertEquals(
            "50984572c559a80e9e28dd868dc5aae985de36491bee7405321324274e283e15",
            empreinteTable(SchaefferSeries.SLOW),
        )
    }

    @Test fun `le lent 11 concorde aussi avec les centiemes du document ONF Ohlungen`() {
        // Diamètres 60 à 100 cm. Le document va au-delà du domaine retenu dans GeoSylva.
        val centiemes = listOf(348, 412, 480, 554, 633, 718, 808, 903, 1003)
        centiemes.forEachIndexed { index, attendu ->
            val diametre = 60.0 + 5.0 * index
            val volume = requireNotNull(SchaefferSeries.SLOW.volumeM3(11, diametre))
            val arrondi = BigDecimal.valueOf(volume).setScale(2, RoundingMode.HALF_UP)
            assertEquals("D = $diametre", attendu, arrondi.movePointRight(2).intValueExact())
        }
        assertNull(SchaefferSeries.SLOW.volumeM3(11, 105.0))
    }

    @Test fun `un melange de deux series ne cumule pas les arrondis imprimes`() {
        // Cas illustratif. Le choix du numéro revient au professionnel sur chaque site.
        val chenes = List(10) { tige("C$it", "CH_SESSILE", 40.0) }
        val pins = List(10) { tige("P$it", "PIN_MARITIME", 30.0) }
        val feuillus = requireNotNull(SchaefferSeries.RAPID.total(8, chenes))
        val resineux = requireNotNull(SchaefferSeries.SLOW.total(10, pins))
        assertEquals(12.0, feuillus, 1e-12)
        assertEquals(7.5, resineux, 1e-12)
        assertEquals(19.5, feuillus + resineux, 1e-12)
    }

    @Test fun `chaque ancien tarif est controle mais ne debloque aucun volume de synthese`() {
        val parcelle = Parcelle("P", "F", name = "Essai", surfaceHa = 1.0, shape = null,
            slopePct = null, aspect = null, access = null, altitudeM = null, objectifType = null,
            objectifVal = null, tolerancePct = null, samplingMode = null, sampleAreaM2 = null,
            targetSpeciesCsv = null, srid = null, remarks = null)
        val placette = Placette("Z", "P", "Essai", "ENTIRE_PARCEL", null, 10_000.0, null)
        val tiges = listOf(tige("C", "CH_SESSILE", 45.0), tige("P", "PIN_MARITIME", 30.0))
        val accord = requireNotNull(SchaefferClassCubage.confirm(
            SchaefferSeries.RAPID, 9, parcelle, placette, "S", tiges,
        ))
        for (methode in TarifMethod.entries) {
            for (tige in tiges) {
                val numeros = TarifCalculator.availableTarifNumbers(methode)?.toList() ?: listOf(null)
                for (numero in numeros) {
                    // Contrôle de fonctionnement, sans figer les anciens coefficients.
                    val volume = TarifCalculator.computeVolume(
                        methode, tige.essenceCode, tige.diamCm, tige.hauteurM, numero,
                    )
                    assertTrue("$methode $numero", volume != null && volume.isFinite() && volume > 0.0)
                    if (TarifCalculator.requiresHeight(methode)) {
                        assertNull(TarifCalculator.computeVolume(
                            methode, tige.essenceCode, tige.diamCm, null, numero,
                        ))
                    }
                }
            }

            // Une sélection ancienne, même associée à une confirmation valide,
            // ne doit pas produire un volume ou un montant commercial.
            for (confirmation in listOf(null, accord)) {
                val parametres = SynthesisParameters(
                    tarifSelection = TarifSelection(methode.code, schaefferNumero = 4, ifnNumero = 4),
                    selectedPlotId = "Z", classTariff = confirmation,
                )
                val rapport = SynthesisReportCalculator.calculate(
                    parcelle, listOf(placette), tiges, emptyMap(), parametres, "S", "C", 1, 2000L,
                )
                assertNull(methode.code, rapport.volumeM3)
                assertEquals(0, rapport.volumeComputedCount)
                assertTrue(rapport.methods.isEmpty())
                assertTrue(rapport.perEssence.all { it.volumeM3 == null })
                assertNull(rapport.enteredValueEur)
                assertEquals(2, rapport.uncomputedReasons.values.sum())
            }
        }
    }

    @Test fun `FGH et coefficient de forme sont une seule identite avec facteur explicite`() {
        // Exemple de calcul, sans prescription pour une essence ou une région.
        for (methode in listOf(TarifMethod.FGH, TarifMethod.COEF_FORME)) {
            val volume = TarifCalculator.computeVolume(
                methode, "CH_SESSILE", 40.0, 20.0, coefFormOverride = 0.50,
            )
            assertEquals(0.4 * PI, requireNotNull(volume), 1e-12)
        }
    }

    @Test fun `grume temoin de la FAO avec conversion des circonferences en diametres`() {
        // Tableau 6.6, première grume. La table est reproductible avec π ≈ 22/7.
        // On ramène les volumes imprimés à π mathématique et les cm³ aux m³.
        val base = 129.0 / PI
        val milieu = 99.0 / PI
        val bout = 89.0 / PI
        val reference = mapOf(
            RoundwoodVolumeMethod.HUBER to 444386.25,
            RoundwoodVolumeMethod.SMALIAN to 556831.70,
            RoundwoodVolumeMethod.NEWTON to 481868.07,
        )
        for (methode in RoundwoodVolumeMethod.entries) {
            val grume = LogMeasurement(
                methode, 5.70, BarkConvention.OVER_BARK,
                startDiameterCm = base.takeUnless { methode == RoundwoodVolumeMethod.HUBER },
                middleDiameterCm = milieu.takeUnless { methode == RoundwoodVolumeMethod.SMALIAN },
                endDiameterCm = bout.takeUnless { methode == RoundwoodVolumeMethod.HUBER },
            )
            val resultat = HarvestedWoodCalculator.calculate(grume)
            val temoin = reference.getValue(methode) / 1_000_000 * (22.0 / 7) / PI
            // Une demi-unité du dernier chiffre imprimé vaut 5 × 10⁻⁹ m³ avant correction.
            assertEquals(methode.code, temoin, resultat.volumeM3, 5.01e-9)
            assertEquals(HarvestedWoodVolumeKind.GEOMETRIC_LOG_M3, resultat.kind)
        }
    }

    @Test fun `une enveloppe de pile reste distincte du volume de bois plein`() {
        val pile = RectangularStackMeasurement(4.0, 2.0, 1.5, "MESURE-TEST")
        val grume = LogMeasurement(
            RoundwoodVolumeMethod.HUBER, 4.0, BarkConvention.OVER_BARK, middleDiameterCm = 30.0,
        )
        val resultat = HarvestedWoodCalculator.calculate(pile)
        assertEquals(HarvestedWoodVolumeKind.STACKED_ENVELOPE_M3, resultat.kind)
        assertEquals(12.0, resultat.volumeM3, 1e-12)
        assertThrows(IllegalArgumentException::class.java) {
            HarvestedWoodCalculator.aggregate(listOf(pile, grume))
        }
    }

    private fun tige(id: String, essence: String, diametre: Double) = Tige(
        id, "P", "Z", essence, diametre, 20.0, null, null, null, 10L, null, null, null, null,
        sessionId = "S",
    )
}
