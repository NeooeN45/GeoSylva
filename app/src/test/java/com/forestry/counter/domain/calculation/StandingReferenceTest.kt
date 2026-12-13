package com.forestry.counter.domain.calculation

import java.security.MessageDigest
import kotlin.math.roundToInt
import org.junit.Assert.*
import org.junit.Test

class StandingReferenceTest {
    @Test fun `Schaeffer en circonférence retrouve 1040 cases imprimées sans arrondir en classe de diamètre`() {
        // Massenet, tableaux 4 et 6. C croissant, numéros 1 à 20, volumes en dixièmes séparés par des virgules.
        val hashes = mapOf(
            SchaefferSeries.RAPID to "50d738e867ed5b9075dc2cb1fbc8763a3700694ca50931f225f5af145e75f7ab",
            SchaefferSeries.SLOW to "c4b97e0816ddfb9ecc993e7ff5db591c14d5adf33f33f3990c96e5925c38f5ae",
        )
        for ((series, hash) in hashes) {
            val table = (50..300 step 10).flatMap { c ->
                (1..20).map { n ->
                    (10 * requireNotNull(series.volumeFromClassCircumferenceM3(n, c.toDouble()))).roundToInt()
                }
            }
            val digest = MessageDigest.getInstance("SHA-256").digest(table.joinToString(",").toByteArray())
            assertEquals(520, table.size)
            assertEquals(hash, digest.joinToString("") { "%02x".format(it) })
            for (c in listOf(40.0, 51.0, 120.0001, 310.0, Double.NaN, Double.POSITIVE_INFINITY)) {
                assertNull(series.volumeFromClassCircumferenceM3(9, c))
            }
            assertNull(series.volumeFromClassCircumferenceM3(0, 100.0))
            assertNull(series.volumeFromClassCircumferenceM3(21, 100.0))
        }
    }

    @Test fun `Algan comparé aux 17 lignes de Cuzieu et à la table Lobsann`() {
        val algan9 = listOf(2, 4, 6, 9, 13, 17, 22, 28, 34, 41, 48, 56, 64, 72, 81, 91, 102)
        algan9.forEachIndexed { index, expected ->
            val d = 20.0 + index * 5
            assertEquals(expected / 10.0, requireNotNull(AlganTable.COMMON.volumeM3(9, d)), 0.0)
        }
        assertEquals(2.2, requireNotNull(AlganTable.COMMON.volumeM3(9, 50.0)), 0.0)
        assertEquals(0.125, requireNotNull(AlganTable.LOBSANN.volumeM3(12, 15.0)), 0.0)
        assertEquals(0.25, requireNotNull(AlganTable.LOBSANN.volumeM3(12, 20.0)), 0.0)
        assertEquals(21.4, requireNotNull(AlganTable.LOBSANN.volumeM3(12, 130.0)), 0.0)
        assertNull(AlganTable.LOBSANN.volumeM3(12, 135.0))
        assertNull(AlganTable.LOBSANN.volumeM3(11, 40.0))
        assertNull(AlganTable.COMMON.volumeM3(12, 20.0))
        assertNull(AlganTable.COMMON.volumeM3(8, 85.0))
        assertEquals(11.0, requireNotNull(AlganTable.REICHSHOFFEN.volumeM3(11, 100.0)), 0.0)
        assertEquals(11.4, requireNotNull(AlganTable.COMMON.volumeM3(11, 100.0)), 0.0)
        assertEquals(0.13, requireNotNull(AlganTable.REICHSHOFFEN.volumeM3(13, 15.0)), 0.0)
        assertNull(AlganTable.REICHSHOFFEN.volumeM3(12, 40.0))
        // 68 volumes des deux annexes d'aménagement, en litres.
        fun litres(table: AlganTable, number: Int, maximumCm: Int) = (15..maximumCm step 5).map { d ->
            (1000 * requireNotNull(table.volumeM3(number, d.toDouble()))).roundToInt()
        }
        val local = litres(AlganTable.LOBSANN, 12, 130) +
            litres(AlganTable.REICHSHOFFEN, 11, 120) + litres(AlganTable.REICHSHOFFEN, 13, 120)
        val digest = MessageDigest.getInstance("SHA-256").digest(local.joinToString(",").toByteArray())
        assertEquals("ab81b58e36fee4b12041a4d9f038aa42ec9e478e45f7b4aeaea06e6ced1350d2",
            digest.joinToString("") { "%02x".format(it) })
    }

    @Test fun `Algan contrôle de la grille entière et des refus`() {
        val concordant = (20..100 step 5).flatMap { d ->
            (1..20).map { n -> AlganTable.COMMON.volumeM3(n, d.toDouble()) }
        }
        assertEquals(330, concordant.count { it != null })
        // Extraction indépendante du tableau 2 avec les dix divergences marquées par un tiret.
        val grid = concordant.joinToString(",") { value -> value?.let { (it * 10).roundToInt().toString() } ?: "-" }
        val digest = MessageDigest.getInstance("SHA-256").digest(grid.toByteArray())
        assertEquals("6d4f1acfed98cc041419a4c5d200553f46d0916c6ddf19eaad6d1d48f6652730",
            digest.joinToString("") { "%02x".format(it) })
        for (n in 1..20) {
            assertEquals((8 + n) / 10.0, requireNotNull(AlganTable.COMMON.volumeM3(n, 45.0)), 0.0)
            val column = (20..100 step 5).mapNotNull { AlganTable.COMMON.volumeM3(n, it.toDouble()) }
            assertTrue(column.zipWithNext().all { (a, b) -> a < b })
        }
        for (table in AlganTable.entries) {
            for (n in listOf(0, 21, Int.MIN_VALUE, Int.MAX_VALUE)) assertNull(table.volumeM3(n, 45.0))
            for (d in listOf(-1.0, 0.0, 14.0, 19.99, 40.01, 42.5, 135.0, Double.NaN, Double.POSITIVE_INFINITY)) {
                assertNull(table.volumeM3(12, d))
            }
        }
    }

    @Test fun `fiche 26 CNPF étalonnage individuel puis transfert à une bille comparable`() {
        val dmm = requireNotNull(CircumferenceTaper.calibrateCmPerM(170.0, 125.0, 20.0))
        assertEquals(5.0, dmm, 0.0)
        val example = requireNotNull(CircumferenceTaper.estimate(170.0, 10.0, dmm))
        assertEquals(150.0, example.midpointCm, 0.0)
        assertEquals(1.7904931097838226, example.volumeM3, 1e-12)
        // Chaudé, exemple publié avec C130 = 180 cm et longueur de 8 m, fiche 26 p. 4.
        for ((rate, expected) in listOf(7.0 to 1.609, 6.0 to 1.671, 5.0 to 1.733)) {
            val result = requireNotNull(CircumferenceTaper.estimate(180.0, 8.0, rate))
            assertEquals(expected, result.volumeM3, 0.0005)
        }
        assertNull(CircumferenceTaper.calibrateCmPerM(170.0, 125.0, 2.0))
        assertNull(CircumferenceTaper.calibrateCmPerM(125.0, 170.0, 10.0))
        assertNull(CircumferenceTaper.estimate(10.0, 8.0, 6.0))
        assertNull(CircumferenceTaper.estimate(170.0, 1.99, 6.0))
        for (bad in listOf(-1.0, Double.NaN, Double.POSITIVE_INFINITY, Double.MAX_VALUE)) {
            assertNull(CircumferenceTaper.estimate(170.0, 8.0, bad))
            assertNull(CircumferenceTaper.estimate(bad, 8.0, 6.0))
        }
    }

    @Test fun `les 185 Douglas de Bourgogne Franche Comté reproduisent le total Chaudé imprimé`() {
        val heights = listOf(13, 18, 20, 22, 24, 24, 26, 26, 28, 28, 30, 32)
        val counts = listOf(0, 0, 6, 12, 30, 47, 39, 26, 20, 4, 1, 0)
        val volumes = heights.mapIndexed { i, h ->
            requireNotNull(Chaude16Example.douglas18M3(25.0 + 5 * i, h.toDouble()))
        }
        assertEquals(1.418, volumes[3], 0.0)
        assertEquals(5.353, volumes[9], 0.0)
        val total = volumes.indices.sumOf { volumes[it] * counts[it] }
        assertEquals(508.288, total, 1e-10)
        assertEquals(508, total.roundToInt())
        assertNull(Chaude16Example.douglas18M3(70.0, 40.0))
        assertNull(Chaude16Example.douglas18M3(67.5, 28.0))
        assertNull(Chaude16Example.douglas18M3(85.0, 32.0))
    }

    @Test fun `collines alsaciennes la hauteur moyenne distingue les deux chênes et rejette les extrapolations`() {
        val sessile = AlsaceStand.Species.CHENE_SESSILE
        assertEquals(227.0, requireNotNull(sessile.volumePerHa(20.0, 25.0)), 1e-10)
        assertEquals(207.2, requireNotNull(AlsaceStand.Species.CHENE_PEDONCULE.volumePerHa(20.0, 25.0)), 1e-10)
        assertNull(sessile.volumePerHa(20.0, 26.0))
        assertNull(sessile.volumePerHa(20.0, 40.0))
        assertNull(AlsaceStand.Species.DOUGLAS.volumePerHa(20.0, 35.0))
        assertNull(AlsaceStand.Species.AULNE.volumePerHa(20.0, 10.0))
        assertNull(sessile.volumePerHa(Double.NaN, 25.0))
        assertNull(sessile.volumePerHa(-0.2, 25.0))
        assertEquals(90, AlsaceStand.Species.entries.sumOf { species ->
            (10..40 step 5).count { species.volumePerHa(1.0, it.toDouble()) != null }
        })
    }

    @Test fun `quatre catégories de bois du CNPF sans chevauchement ni confusion avec un dénombrement`() {
        val g = AlsaceStand.BasalAreas(5.0, 9.0, 8.0, 4.0)
        val algan = requireNotNull(g.volumePerHa(AlsaceStand.Series.ALGAN, 10))
        assertEquals(284.31, algan, 1e-10)
        assertEquals(284, algan.roundToInt())
        assertEquals(284.24, requireNotNull(g.volumePerHa(AlsaceStand.Series.SLOW, 10)), 1e-10)
        assertEquals(284.31, requireNotNull(g.volumePerHa(AlsaceStand.Series.RAPID, 10)), 1e-10)
        for (s in AlsaceStand.Series.entries) {
            assertNull(g.volumePerHa(s, 0))
            assertNull(g.volumePerHa(s, 21))
            assertNull(g.copy(medium = -1.0).volumePerHa(s, 10))
            assertNull(g.copy(small = Double.NaN).volumePerHa(s, 10))
            assertNull(g.copy(large = Double.MAX_VALUE).volumePerHa(s, 10))
        }
    }

    @Test fun `les 240 coefficients et 133 cases par hauteur concordent avec la relecture du guide`() {
        fun digest(values: List<Int>): String = MessageDigest.getInstance("SHA-256")
            .digest(values.joinToString(",").toByteArray()).joinToString("") { "%02x".format(it) }
        val vectors = listOf(
            AlsaceStand.BasalAreas(1.0, 0.0, 0.0, 0.0),
            AlsaceStand.BasalAreas(0.0, 1.0, 0.0, 0.0),
            AlsaceStand.BasalAreas(0.0, 0.0, 1.0, 0.0),
            AlsaceStand.BasalAreas(0.0, 0.0, 0.0, 1.0),
        )
        val byTariff = (1..20).flatMap { n -> AlsaceStand.Series.entries.flatMap { series ->
            vectors.map { g -> (100 * requireNotNull(g.volumePerHa(series, n))).roundToInt() }
        } }
        val byHeight = AlsaceStand.Species.entries.flatMap { species ->
            (10..40 step 5).map { h -> (100 * (species.volumePerHa(1.0, h.toDouble()) ?: 0.0)).roundToInt() }
        }
        assertEquals("09ea9d87b04990cf7acd3858b6d362f726132bf89c96835534b5af32717038bc", digest(byTariff))
        assertEquals("9727e457186b9de962fcc40ac3cbc8df7a0cbb06a0760e6dda716752f9199a5b", digest(byHeight))
    }

    @Test fun `cinq mensurations de la campagne IGN 2025 en mètres alimentent le modèle aérien`() {
        // V IGN est un bois fort tige avec réfaction. Seuls les résultats de l'équation 30 sont testés ici.
        fun checkTree(row: HeightVolumeEvidence.EmergeRow, c13m: Double, h: Double, expected: Double) {
            val actual = HeightVolumeEvidence.emergeTotalM3(c13m * 100.0, h, row)
            assertEquals(expected, requireNotNull(actual), 0.0000005)
        }
        checkTree(HeightVolumeEvidence.EmergeRow.QUERCUS_ROBUR_PETRAEA, 1.787, 26.6, 4.217617)
        checkTree(HeightVolumeEvidence.EmergeRow.QUERCUS_ROBUR_PETRAEA, 1.573, 27.2, 3.289487)
        checkTree(HeightVolumeEvidence.EmergeRow.FAGUS_SYLVATICA, 1.019, 17.9, 0.935826)
        checkTree(HeightVolumeEvidence.EmergeRow.PINUS_PINASTER, 1.679, 24.7, 2.831894)
        checkTree(HeightVolumeEvidence.EmergeRow.PSEUDOTSUGA_MENZIESII, 1.782, 36.5, 3.780052)
    }
}
