package com.forestry.counter.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Cas de référence calculés indépendamment du moteur de GeoSylva.
 *
 * CNPF, IBP FR v3.2 du 02/02/2026, fiche de définition, p. 3 et 4.
 * https://www.cnpf.fr/sites/socle/files/2026-04/IBP_FR_v3_2_260202.pdf
 *
 * CNPF, Méthodes de relevé du 09/09/2025, p. 9, tableaux 4 et 5.
 * https://www.cnpf.fr/sites/socle/files/2026-04/IBP_met_fr_250909.pdf
 * Le tableau 4 illustre les conversions de surface. Les seuils de la
 * fiche v3.2 priment sur les exemples des versions antérieures.
 */
class IbpCnpfReferenceTest {

    @Test
    fun `A les cas 1 2 et 4 utilisent les mêmes seuils usuels`() {
        for (cas in listOf(1, 2, 4)) {
            val scores = (0..6).map { n -> IbpCnpf.a(n, if (n == 0) 0.0 else 50.0, cas) }
            assertEquals("Cas $cas", listOf(0, 0, 1, 2, 2, 5, 5), scores)
        }
    }

    @Test
    fun `A le cas 3 et les exceptions du cas 2 atteignent le maximum à trois genres`() {
        val attendus = listOf(0, 1, 2, 5, 5)
        val couverts = listOf(0.0, 25.0, 50.0, 75.0, 100.0)
        assertEquals(attendus, couverts.mapIndexed { n, pct -> IbpCnpf.a(n, pct, 3) })
        assertEquals(attendus, couverts.mapIndexed { n, pct -> IbpCnpf.a(n, pct, 2, true) })
    }

    @Test
    fun `A le couvert inférieur à cinquante pour cent plafonne sans relever les petites notes`() {
        for (cas in 1..4) {
            assertEquals(2, IbpCnpf.a(5, 49.999, cas))
            assertEquals(5, IbpCnpf.a(5, 50.0, cas))
        }
        assertEquals(1, IbpCnpf.a(2, 25.0, 1))
        assertEquals(2, IbpCnpf.a(3, 25.0, 2, true))
        assertEquals(2, IbpCnpf.a(3, 25.0, 3))
    }

    @Test
    fun `B de une à cinq strates retenues après application du seuil de couvert`() {
        assertEquals(listOf(0, 1, 2, 2, 5), (1..5).map { IbpCnpf.b(it) })
    }

    @Test
    fun `B la grille commence à une strate et ne donne pas de score pour zéro strate`() {
        assertEquals(-1, IbpCnpf.b(0))
        assertEquals(-1, IbpCnpf.b(-1))
        assertEquals(-1, IbpCnpf.b(6))
    }

    @Test
    fun `C sur pied la somme des deux catégories atteint une unité par hectare`() {
        // Deux hectares, un gros et un moyen donnent ensemble exactement 1 bois par hectare.
        assertEquals(0, IbpCnpf.bois(1, 0, 20_000.0))
        assertEquals(1, IbpCnpf.bois(1, 1, 20_000.0))
        assertEquals(2, IbpCnpf.bois(2, 0, 20_000.0))
        assertEquals(2, IbpCnpf.bois(5, 20, 20_000.0))
        assertEquals(5, IbpCnpf.bois(6, 0, 20_000.0))
    }

    @Test
    fun `D au sol le seuil de trois gros par hectare est franchi au huitième sur deux hectares et demi`() {
        assertEquals(0, IbpCnpf.bois(0, 2, 25_000.0))
        assertEquals(1, IbpCnpf.bois(0, 3, 25_000.0))
        assertEquals(2, IbpCnpf.bois(3, 0, 25_000.0))
        assertEquals(2, IbpCnpf.bois(7, 0, 25_000.0))
        assertEquals(5, IbpCnpf.bois(8, 0, 25_000.0))
    }

    @Test
    fun `E seuil de cinq très gros bois vivants par hectare et distinction des gros bois`() {
        assertEquals(0, IbpCnpf.bois(1, 0, 20_000.0, true))
        assertEquals(1, IbpCnpf.bois(1, 1, 20_000.0, true))
        assertEquals(1, IbpCnpf.bois(0, 20, 20_000.0, true))
        assertEquals(2, IbpCnpf.bois(2, 0, 20_000.0, true))
        assertEquals(2, IbpCnpf.bois(9, 0, 20_000.0, true))
        assertEquals(5, IbpCnpf.bois(10, 0, 20_000.0, true))
        assertEquals(2, IbpCnpf.bois(12, 0, 25_000.0, true))
        assertEquals(5, IbpCnpf.bois(13, 0, 25_000.0, true))
    }

    @Test
    fun `C D E effets de seuil pour les surfaces inférieures à un hectare`() {
        assertEquals(2, IbpCnpf.bois(1, 0, 5_000.0))
        assertEquals(5, IbpCnpf.bois(2, 0, 5_000.0))
        assertEquals(2, IbpCnpf.bois(2, 0, 5_000.0, true))
        assertEquals(5, IbpCnpf.bois(3, 0, 5_000.0, true))
        assertEquals(5, IbpCnpf.bois(1, 0, 3_300.0))
        assertEquals(2, IbpCnpf.bois(1, 0, 3_300.0, true))
        assertEquals(5, IbpCnpf.bois(1, 0, 2_000.0, true))
    }

    @Test
    fun `F seuils de deux trois et huit arbres porteurs par hectare`() {
        assertEquals(0, IbpCnpf.f(groupes(1), 10_000.0))
        assertEquals(1, IbpCnpf.f(groupes(2), 10_000.0))
        assertEquals(2, IbpCnpf.f(groupes(2, 1), 10_000.0))
        assertEquals(2, IbpCnpf.f(groupes(2, 2, 2, 1), 10_000.0))
        assertEquals(5, IbpCnpf.f(groupes(2, 2, 2, 2), 10_000.0))
    }

    @Test
    fun `F le plafonnement est distinct pour chacun des quinze groupes`() {
        repeat(15) { indice ->
            val effectifs = List(15) { if (it == indice) 100 else 0 }
            assertEquals("Groupe ${indice + 1}", 1, IbpCnpf.f(effectifs, 10_000.0))
        }
        // Sur 0,5 ha, un seul arbre est retenu par groupe.
        assertEquals(1, IbpCnpf.f(groupes(4), 5_000.0))
        assertEquals(2, IbpCnpf.f(groupes(4, 1), 5_000.0))
        assertEquals(5, IbpCnpf.f(groupes(1, 1, 1, 1), 5_000.0))
        // Sur 2,5 ha, cinq arbres sont retenus par groupe. La densité ne doit pas être arrondie.
        assertEquals(0, IbpCnpf.f(groupes(4), 25_000.0))
        assertEquals(1, IbpCnpf.f(groupes(8, 2), 25_000.0))
        assertEquals(2, IbpCnpf.f(groupes(8, 3), 25_000.0))
        assertEquals(2, IbpCnpf.f(groupes(5, 5, 5, 4), 25_000.0))
        assertEquals(5, IbpCnpf.f(groupes(5, 5, 5, 5), 25_000.0))
    }

    @Test
    fun `F plafond arrondi à un arbre par groupe pour une petite placette isolée`() {
        // Tableau 4 de la méthode. La note 1 est impossible sur ces deux surfaces.
        assertEquals(0, IbpCnpf.f(groupes(), 3_300.0))
        assertEquals(2, IbpCnpf.f(groupes(1), 3_300.0))
        assertEquals(2, IbpCnpf.f(groupes(4, 1), 3_300.0))
        assertEquals(5, IbpCnpf.f(groupes(1, 1, 1), 3_300.0))
        assertEquals(0, IbpCnpf.f(groupes(), 2_000.0))
        assertEquals(2, IbpCnpf.f(groupes(2), 2_000.0))
        assertEquals(5, IbpCnpf.f(groupes(1, 1), 2_000.0))
    }

    @Test
    fun `F le regroupement plafonne les densités par groupe sans arrondir les effectifs`() {
        // Tableau 5. À surface totale identique, la règle de la placette isolée ne s’applique pas.
        assertEquals(1, IbpCnpf.f(groupes(1), 3_300.0, true))
        assertEquals(2, IbpCnpf.f(groupes(1, 1, 1), 3_300.0, true))
        assertEquals(1, IbpCnpf.f(groupes(2), 2_000.0, true))
        assertEquals(2, IbpCnpf.f(groupes(1, 1), 2_000.0, true))
        assertEquals(5, IbpCnpf.f(groupes(1, 1, 1, 1), 2_000.0, true))
    }

    @Test
    fun `G les bornes un et cinq pour cent sont incluses dans les cas usuels`() {
        val surfaces = listOf(0.0, 0.01, 0.999, 1.0, 5.0, 5.001, 100.0)
        for (cas in listOf(1, 2, 4)) {
            assertEquals("Cas $cas", listOf(0, 2, 2, 5, 5, 2, 2), surfaces.map { IbpCnpf.g(it, cas) })
        }
    }

    @Test
    fun `G cas 3 et cas 2 dérogatoire une petite ouverture positive ne vaut que deux points`() {
        val surfaces = listOf(0.0, 0.5, 0.999, 1.0, 5.0, 5.001, 100.0)
        val attendus = listOf(0, 2, 2, 5, 5, 5, 5)
        assertEquals(attendus, surfaces.map { IbpCnpf.g(it, 3) })
        assertEquals(attendus, surfaces.map { IbpCnpf.g(it, 2, true) })
    }

    @Test
    fun `H continuité de la forêt et travail du sol en plein`() {
        assertEquals(0, IbpCnpf.h("RECENTE"))
        assertEquals(2, IbpCnpf.h("PARTIELLE"))
        assertEquals(2, IbpCnpf.h("SOL_TRAVAILLE"))
        assertEquals(5, IbpCnpf.h("ANCIENNE"))
        assertEquals(-1, IbpCnpf.h(""))
        assertEquals(-1, IbpCnpf.h("INCONNUE"))
    }

    @Test
    fun `I nombre de types aquatiques distincts`() {
        assertEquals(0, IbpCnpf.ij(0))
        assertEquals(2, IbpCnpf.ij(1))
        assertEquals(5, IbpCnpf.ij(2))
        assertEquals(5, IbpCnpf.ij(11))
        assertEquals(-1, IbpCnpf.ij(-1))
    }

    @Test
    fun `J chaque type rocheux doit dépasser strictement vingt mètres carrés cumulés`() {
        assertEquals(0, IbpCnpf.j(roches(19.99, 20.0)))
        assertEquals(2, IbpCnpf.j(roches(20.001, 20.0)))
        assertEquals(2, IbpCnpf.j(roches(250.0)))
        assertEquals(5, IbpCnpf.j(roches(20.001, 20.001)))
        assertEquals(5, IbpCnpf.j(List(12) { 21.0 }))
    }

    @Test
    fun `Une surface absente ou invalide ne produit pas de densité`() {
        for (m2 in listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertEquals(-1, IbpCnpf.bois(1, 2, m2))
            assertEquals(-1, IbpCnpf.bois(1, 2, m2, true))
            assertEquals(-1, IbpCnpf.f(groupes(2, 2), m2))
        }
        assertEquals(-1, IbpCnpf.bois(-1, 3, 10_000.0))
        assertEquals(-1, IbpCnpf.bois(0, -1, 10_000.0, true))
        assertEquals(-1, IbpCnpf.f(groupes(2, -1), 10_000.0))
        assertEquals(-1, IbpCnpf.f(List(14) { 0 }, 10_000.0))
        assertEquals(-1, IbpCnpf.f(List(16) { 0 }, 10_000.0))
    }

    @Test
    fun `Les données manquantes ou aberrantes sont refusées sans les ramener à zéro`() {
        assertEquals(-1, IbpCnpf.a(5, null, 1))
        assertEquals(-1, IbpCnpf.a(-1, 50.0, 1))
        for (cas in listOf(0, 5)) {
            assertEquals(-1, IbpCnpf.a(5, 70.0, cas))
            assertEquals(-1, IbpCnpf.g(3.0, cas))
        }
        for (pct in listOf(-0.1, 100.01, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertEquals(-1, IbpCnpf.a(4, pct, 1))
            assertEquals(-1, IbpCnpf.g(pct, 1))
        }
        for (m2 in listOf(-1.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertEquals(-1, IbpCnpf.j(roches(30.0, m2)))
        }
    }

    @Test
    fun `Dossier témoin sur deux hectares avec scores distincts et total sur cinquante`() {
        val dossier = IbpAnswers.new()
            .set(IbpCriterionId.E1, IbpCnpf.a(5, 75.0, 1))
            .set(IbpCriterionId.E2, IbpCnpf.b(4))
            .set(IbpCriterionId.BMS, IbpCnpf.bois(1, 1, 20_000.0))
            .set(IbpCriterionId.BMC, IbpCnpf.bois(6, 0, 20_000.0))
            .set(IbpCriterionId.GB, IbpCnpf.bois(5, 1, 20_000.0, true))
            .set(IbpCriterionId.DMH, IbpCnpf.f(groupes(6, 2, 2), 20_000.0))
            .set(IbpCriterionId.VS, IbpCnpf.g(5.1, 1))
            .set(IbpCriterionId.CF, IbpCnpf.h("ANCIENNE"))
            .set(IbpCriterionId.CO, IbpCnpf.ij(1))
            .set(IbpCriterionId.HC, IbpCnpf.j(roches(22.0, 25.0)))
        assertEquals(listOf(5, 2, 1, 5, 2, 2, 2, 5, 2, 5), IbpCriterionId.ALL.map(dossier::get))
        assertEquals(19, dossier.scoreA)
        assertEquals(12, dossier.scoreB)
        assertEquals(31, dossier.scoreTotal)
        assertTrue(dossier.isComplete)
        for (facteur in IbpCriterionId.ALL) {
            val incomplet = dossier.set(facteur, -1)
            assertFalse(incomplet.isComplete)
            assertEquals(9, incomplet.answeredCount)
            assertEquals(-1, incomplet.scoreTotal)
        }
    }

    @Test
    fun `Le total nul exige dix observations et le maximum vaut cinquante`() {
        val vide = IbpAnswers.new()
        assertEquals(0, vide.answeredCount)
        assertEquals(-1, vide.scoreTotal)
        val nul = IbpCriterionId.ALL.fold(vide) { a, id -> a.set(id, 0) }
        val maximal = IbpCriterionId.ALL.fold(vide) { a, id -> a.set(id, 5) }
        assertEquals(10, nul.answeredCount)
        assertEquals(0, nul.scoreTotal)
        assertEquals(35, maximal.scoreA)
        assertEquals(15, maximal.scoreB)
        assertEquals(50, maximal.scoreTotal)
    }

    private fun groupes(vararg effectifs: Int): List<Int> = List(15) { effectifs.getOrNull(it) ?: 0 }

    private fun roches(vararg surfaces: Double): List<Double> = List(12) { surfaces.getOrNull(it) ?: 0.0 }
}
