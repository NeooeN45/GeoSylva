package com.forestry.counter.domain.calculation

import com.forestry.counter.domain.calculation.reception.BarkConvention
import com.forestry.counter.domain.calculation.reception.HarvestedWoodCalculator
import com.forestry.counter.domain.calculation.reception.HarvestedWoodVolumeKind
import com.forestry.counter.domain.calculation.reception.LogMeasurement
import com.forestry.counter.domain.calculation.reception.RectangularStackMeasurement
import com.forestry.counter.domain.calculation.reception.RoundwoodVolumeMethod
import com.forestry.counter.domain.wood.RawWoodDimension
import com.forestry.counter.domain.wood.RawWoodMeasurement
import com.forestry.counter.domain.wood.RawWoodObservation
import com.forestry.counter.domain.wood.WoodDiagnostic
import com.forestry.counter.domain.wood.WoodDiagnosticCode
import com.forestry.counter.domain.wood.WoodField
import com.forestry.counter.domain.wood.WoodObservationCalculation
import com.forestry.counter.domain.wood.WoodObservationCalculator
import java.time.Instant
import java.util.UUID
import kotlin.math.PI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Chaque série garde ses unités et ses arrondis de publication, sans arrondir les mesures. */
class HarvestReferenceSeriesTest {
    private data class Volumes(val huber: Double, val smalian: Double, val newton: Double) {
        operator fun get(methode: RoundwoodVolumeMethod) = when (methode) {
            RoundwoodVolumeMethod.HUBER -> huber
            RoundwoodVolumeMethod.SMALIAN -> smalian
            RoundwoodVolumeMethod.NEWTON -> newton
        }
    }

    private data class Billon(
        val longueur: Double,
        val base: Double,
        val milieu: Double,
        val bout: Double,
        val volumes: Volumes,
    ) {
        fun mesure(methode: RoundwoodVolumeMethod, longueurEnM: Double, diametreEnCm: Double) =
            LogMeasurement(
                methode, longueur * longueurEnM, BarkConvention.OVER_BARK,
                startDiameterCm = (base * diametreEnCm).takeUnless { methode == RoundwoodVolumeMethod.HUBER },
                middleDiameterCm = (milieu * diametreEnCm).takeUnless { methode == RoundwoodVolumeMethod.SMALIAN },
                endDiameterCm = (bout * diametreEnCm).takeUnless { methode == RoundwoodVolumeMethod.HUBER },
            )
    }

    @Test fun `les cinq grumes du teck FAO et leurs totaux reproduisent le tableau 6_6`() {
        // https://www.fao.org/4/x6831f/X6831f16.htm — tableau 6.6.
        // Longueur et circonférences en cm. Les deux premières colonnes de volumes
        // sont inversées ici pour garder le même ordre de méthodes dans les deux séries.
        val teck = listOf(
            Billon(570.0, 129.0, 99.0, 89.0, Volumes(444386.25, 556831.70, 481868.07)),
            Billon(630.0, 89.0, 90.1, 91.0, Volumes(406823.00, 405970.57, 406538.86)),
            Billon(68.0, 64.0, 60.0, 54.9, Volumes(19472.73, 19229.35, 19391.60)),
            Billon(102.0, 76.0, 85.0, 84.6, Volumes(58621.02, 52467.48, 56569.84)),
            Billon(111.0, 84.9, 80.1, 76.2, Volumes(56650.45, 57455.84, 56918.91)),
        )
        val totaux = Volumes(985953.45, 1091954.94, 1021287.28)
        // Les 18 valeurs imprimées en cm³ sont compatibles avec π ≈ 22/7.
        // Avec des circonférences le volume varie comme 1/π. La correction
        // s'applique aux seuls témoins et à leur demi-unité du dernier chiffre.
        val facteur = (22.0 / 7.0) / PI / 1_000_000.0
        for (methode in RoundwoodVolumeMethod.entries) {
            val mesures = teck.map { it.mesure(methode, longueurEnM = 0.01, diametreEnCm = 1.0 / PI) }
            val lot = HarvestedWoodCalculator.aggregate(mesures)
            assertEquals(teck.size, lot.results.size)
            teck.forEachIndexed { index, grume ->
                val resultat = lot.results[index]
                assertEquals(methode.code, resultat.methodCode)
                assertEquals(HarvestedWoodVolumeKind.GEOMETRIC_LOG_M3, resultat.kind)
                assertEquals(
                    "FAO $methode grume ${index + 1}",
                    grume.volumes[methode] * facteur, resultat.volumeM3, 0.005 * facteur,
                )
            }
            assertEquals("FAO total $methode", totaux[methode] * facteur, lot.volumeM3, 0.005 * facteur)
        }
    }

    @Test fun `les quatre grumes de Beers reproduisent les pieds cubes publies`() {
        // T. W. Beers (1987), « Log data and volumes », page PDF 24.
        // https://literature.hpcalc.org/community/substantial-programs-hp-11c-15c.pdf#page=24
        // Longueurs en pieds et diamètres en pouces. Ne prendre ni le petit
        // diamètre tronqué destiné au sciage, ni les volumes en pieds-planche.
        val grumes = listOf(
            Billon(16.0, 16.6, 15.4, 14.5, Volumes(20.7, 21.20, 20.863)),
            Billon(14.0, 12.4, 10.0, 9.1, Volumes(7.6, 9.03, 8.101)),
            Billon(4.0, 24.5, 24.0, 23.8, Volumes(12.6, 12.73, 12.620)),
            Billon(8.2, 18.0, 17.5, 17.0, Volumes(13.7, 13.71, 13.700)),
        )
        val demiUnite = Volumes(0.05, 0.005, 0.0005)
        val piedCubeEnM3 = 0.028316846592
        grumes.forEachIndexed { index, grume ->
            for (methode in RoundwoodVolumeMethod.entries) {
                val mesure = grume.mesure(methode, longueurEnM = 0.3048, diametreEnCm = 2.54)
                val volume = HarvestedWoodCalculator.calculate(mesure).volumeM3
                assertEquals(
                    "Beers $methode grume ${index + 1}",
                    grume.volumes[methode], volume / piedCubeEnM3, demiUnite[methode],
                )
            }
        }
    }

    @Test fun `le formulaire convertit les mesures de Beers sans inventer le milieu`() {
        // Deuxième grume de Beers. Son milieu de 10 pouces diffère de la moyenne des bouts.
        val grume = RawWoodMeasurement.Log(
            length = RawWoodDimension("4,2672", "m"),
            startDiameter = RawWoodDimension("314,96", "mm"),
            middleDiameter = RawWoodDimension("25,4", "cm"),
            endDiameter = RawWoodDimension("231,14", "mm"),
            methodCode = "newton", barkConventionCode = "UNDER_BARK",
        )
        val calcul = (calculer(grume) as WoodObservationCalculation.Calculated).result
        assertEquals(8.101, calcul.volumeM3 / 0.028316846592, 0.0005)
        assertEquals(BarkConvention.UNDER_BARK, calcul.barkConvention)
        val incomplet = calculer(grume.copy(middleDiameter = null)) as WoodObservationCalculation.Uncalculable
        assertTrue(WoodDiagnostic(WoodField.MIDDLE_DIAMETER, WoodDiagnosticCode.MISSING_VALUE) in incomplet.diagnostics)
    }

    @Test fun `les piles publiees restent des volumes apparents avec leur propre protocole`() {
        // Manitoba, Manual of Scaling Instructions (janvier 2025), fig. 15, p. 20.
        // https://manitoba.ca/nrnd/forest/pubs/forest_lands/scaling-manual.pdf
        val manitoba = RectangularStackMeasurement(4.0, 2.60, 2.50, "MB-2025-fig15")
        // Nouvelle-Écosse, Buying Firewood, p. 2, exemple « Stacked Cubic Metres ».
        // https://novascotia.ca/natr/publications/energy/buyfirewood.pdf#page=2
        val nouvelleEcosse = RectangularStackMeasurement(5.0, 2.40, 2.0, "NS-p2")
        for ((pile, attendu) in listOf(manitoba to 26.0, nouvelleEcosse to 24.0)) {
            val resultat = HarvestedWoodCalculator.calculate(pile)
            assertEquals(attendu, resultat.volumeM3, 1e-12)
            assertEquals(HarvestedWoodVolumeKind.STACKED_ENVELOPE_M3, resultat.kind)
            assertEquals(pile.protocolReference, resultat.protocolReference)
            assertNull(resultat.barkConvention)
        }
        assertThrows(IllegalArgumentException::class.java) {
            HarvestedWoodCalculator.aggregate(listOf(manitoba, nouvelleEcosse))
        }
        val sansLargeur = RawWoodMeasurement.Pile(
            length = RawWoodDimension("5", "m"), meanHeight = RawWoodDimension("2", "m"),
            pieceLength = RawWoodDimension("2,4", "m"),
            protocolReference = nouvelleEcosse.protocolReference,
            shapeCode = RawWoodMeasurement.Pile.RECTANGULAR_ENVELOPE,
        )
        val incomplet = calculer(sansLargeur) as WoodObservationCalculation.Uncalculable
        assertTrue(WoodDiagnostic(WoodField.WIDTH, WoodDiagnosticCode.MISSING_VALUE) in incomplet.diagnostics)
        val pile = sansLargeur.copy(width = RawWoodDimension("240", "cm"))
        assertEquals(24.0, (calculer(pile) as WoodObservationCalculation.Calculated).result.volumeM3, 1e-12)
    }

    private fun calculer(mesure: RawWoodMeasurement) = WoodObservationCalculator.calculate(
        RawWoodObservation(UUID(0L, 1L), UUID(0L, 2L), Instant.EPOCH, mesure),
    )
}
