package com.forestry.counter.domain.usecase.ripisylve

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Grille indicative V1 du 20 décembre 2026, exemple fictif de la maquette. */
class RipisylveSurveyEngineTest {
    private val exemple = RipisylveSurvey(
        lieu = "Tronçon A", rive = "gauche", longueur = "50",
        couvert = "37,5", largeur = "large", herbe = "42", arbuste = "25", arbre = "65",
        ess = "5", tp = "1", p = "5", m = "8", g = "6", micro = "2",
        san = "4", inv = "0", inad = "0", stab = "10",
    )

    private fun evaluer(fiche: RipisylveSurvey) = RipisylveSurveyEngine.evaluate(fiche)

    private fun verifierPoints(
        indice: Int,
        vararg cas: Pair<String, Int?>,
        saisie: (String) -> RipisylveSurvey,
    ) {
        for ((valeur, attendu) in cas) {
            val resultat = evaluer(saisie(valeur))
            val contexte = "Critère ${indice + 1}, saisie « $valeur »"
            assertEquals(contexte, attendu, resultat.points[indice])
            if (attendu == null) assertNull(contexte, resultat.total)
        }
    }

    @Test fun une_fiche_vierge_ne_produit_aucune_mesure_ni_note() {
        val resultat = evaluer(RipisylveSurvey())
        assertEquals(List(10) { null }, resultat.points)
        assertEquals(0, resultat.completed)
        assertNull(resultat.total)
        assertNull(resultat.coverage)
        assertNull(resultat.classes)
        assertNull(resultat.layers)
    }

    @Test fun le_troncon_fictif_donne_75_points_sans_exiger_de_note_libre() {
        val resultat = evaluer(exemple)
        assertEquals(listOf(20, 20, 20, 5, 5, 10, 0, 0, 0, -5), resultat.points)
        assertEquals(10, resultat.completed)
        assertTrue(resultat.issues.isEmpty())
        assertEquals(75, resultat.total)
        assertEquals(75.0, requireNotNull(resultat.coverage), 1e-9)
        assertEquals(3, resultat.layers)
        assertEquals(3, resultat.classes)
        assertEquals(75, evaluer(exemple.copy(rive = "droite", note = "Repère aval")).total)
    }

    @Test fun effacer_une_mesure_retire_uniquement_son_critere_et_le_total() {
        val complet = evaluer(exemple).points
        val omissions = listOf(
            0 to exemple.copy(couvert = ""), 1 to exemple.copy(largeur = ""),
            2 to exemple.copy(herbe = ""), 2 to exemple.copy(arbuste = ""), 2 to exemple.copy(arbre = ""),
            3 to exemple.copy(ess = ""),
            4 to exemple.copy(tp = ""), 4 to exemple.copy(p = ""), 4 to exemple.copy(m = ""), 4 to exemple.copy(g = ""),
            5 to exemple.copy(micro = ""), 6 to exemple.copy(san = ""), 7 to exemple.copy(inv = ""),
            8 to exemple.copy(inad = ""), 9 to exemple.copy(stab = ""),
        )
        for ((indice, fiche) in omissions) {
            val resultat = evaluer(fiche)
            assertEquals(fiche.toString(), complet.toMutableList().apply { this[indice] = null }, resultat.points)
            assertEquals(9, resultat.completed)
            assertNull(resultat.total)
            when (indice) {
                0 -> assertNull(resultat.coverage)
                2 -> assertNull(resultat.layers)
                4 -> assertNull(resultat.classes)
            }
        }
        assertEquals(75, evaluer(exemple.copy(inv = "0")).total)
    }

    @Test fun une_seule_rive_un_repere_et_exactement_50_metres_conditionnent_le_total() {
        for (fiche in listOf(
            exemple.copy(lieu = ""), exemple.copy(lieu = "   "), exemple.copy(rive = ""),
            exemple.copy(rive = "les deux"), exemple.copy(longueur = "49,999"), exemple.copy(longueur = "50.001"),
        )) {
            val resultat = evaluer(fiche)
            assertEquals(10, resultat.completed)
            assertTrue(fiche.toString(), resultat.issues.isNotEmpty())
            assertNull(resultat.total)
        }
        val court = evaluer(exemple.copy(longueur = "40", couvert = "30"))
        assertEquals(75.0, requireNotNull(court.coverage), 1e-9)
        assertEquals(20, court.points[0])
        assertNull(court.total)
        for (longueur in listOf("", "0", "-1", "50 m", "50,0001", "100000")) {
            val resultat = evaluer(exemple.copy(longueur = longueur))
            assertNull(longueur, resultat.coverage)
            assertNull(resultat.points[0])
            assertNull(resultat.total)
        }
    }

    @Test fun la_continuite_suit_les_bornes_du_tableau_sans_arrondir_le_pourcentage() {
        verifierPoints(
            0, "0" to 0, "5" to 0, "5,001" to 5, "12,5" to 5, "12.501" to 10,
            "25" to 10, "25,001" to 20, "37,5" to 20, "37,501" to 30, "50" to 30,
            "50,001" to null, "-1" to null, "xxx" to null,
        ) { exemple.copy(couvert = it) }
        val depassement = evaluer(exemple.copy(couvert = "51"))
        assertNull(depassement.coverage)
        assertTrue(depassement.issues.isNotEmpty())
        assertNull(depassement.total)
    }

    @Test fun la_largeur_exige_une_modalite_connue() {
        verifierPoints(1, "rang" to 0, "moy" to 10, "large" to 20, "autre" to null) {
            exemple.copy(largeur = it)
        }
    }

    @Test fun chaque_strate_est_retenue_des_25_pour_cent_meme_en_cas_de_superposition() {
        verifierPoints(2, "24,999" to 10, "25" to 20, "100" to 20, "100,001" to null) {
            exemple.copy(arbuste = it)
        }
        val unique = evaluer(exemple.copy(herbe = "0", arbre = "24,99"))
        assertEquals(1, unique.layers)
        assertEquals(0, unique.points[2])
        val aucune = evaluer(exemple.copy(herbe = "0", arbuste = "24,99", arbre = "0"))
        assertEquals(0, aucune.layers)
        assertNull(aucune.points[2])
        assertTrue(aucune.issues.isNotEmpty())
        assertNull(aucune.total)
    }

    @Test fun les_essences_et_microhabitats_sont_deux_comptages_distincts() {
        verifierPoints(3, "0" to 0, "4" to 0, "5" to 5, "7" to 5, "8" to 10, "9" to 10, "4,3" to null) {
            exemple.copy(ess = it)
        }
        verifierPoints(5, "0" to 0, "1" to 5, "2" to 10, "3" to 10, "99999" to 10) {
            exemple.copy(micro = it)
        }
    }

    @Test fun une_classe_doit_representer_au_moins_un_dixieme_des_tiges_du_troncon() {
        fun verifier(tp: String, p: String, m: String, g: String, classes: Int, points: Int) {
            val fiche = exemple.copy(ess = "1", tp = tp, p = p, m = m, g = g)
            val resultat = evaluer(fiche)
            assertEquals(fiche.toString(), classes, resultat.classes)
            assertEquals(fiche.toString(), points, resultat.points[4])
        }
        verifier("1", "0", "0", "0", 1, 0)
        verifier("9", "0", "0", "1", 2, 5)
        verifier("0", "9", "10", "1", 2, 5)
        verifier("1", "5", "8", "6", 3, 5)
        verifier("1", "1", "1", "7", 4, 10)
        verifier("1", "1", "1", "8", 1, 0)
        verifier("2", "2", "2", "14", 4, 10)
        val aucune = evaluer(exemple.copy(tp = "0", p = "0", m = "0", g = "0"))
        assertNull(aucune.classes)
        assertNull(aucune.points[4])
        assertTrue(aucune.issues.isNotEmpty())
        assertNull(aucune.total)
    }

    @Test fun les_quatre_decotes_respectent_leurs_seuils_propres() {
        verifierPoints(
            6, "0" to 0, "5" to 0, "5,001" to -10, "25" to -10, "25,001" to -15,
            "49,999" to -15, "50" to -20, "100" to -20,
        ) { exemple.copy(san = it) }
        verifierPoints(
            7, "0" to 0, "0,001" to -5, "5" to -5, "5.001" to -10, "25" to -10,
            "25.001" to -15, "49.999" to -15, "50" to -20, "100" to -20, "101" to null,
        ) { exemple.copy(inv = it) }
        verifierPoints(8, "0" to 0, "1" to -5, "3" to -5, "4" to -10, "3.5" to null) {
            exemple.copy(inad = it)
        }
        verifierPoints(9, "0" to 0, "9,999" to 0, "10" to -5, "30" to -5, "30,001" to -10, "100" to -10) {
            exemple.copy(stab = it)
        }
    }

    @Test fun les_decimales_sont_reservees_aux_mesures_et_limitees_a_trois_chiffres() {
        val fiche = exemple.copy(longueur = " 50,000 ", couvert = " 37.500 ", inv = "0,000")
        assertEquals(75, evaluer(fiche).total)
        for (valeur in listOf(" ", "-1", "+1", "1e1", "NaN", "1 0", "1.", ",5", "1,2.3", "1.0001", "000001")) {
            verifierPoints(6, valeur to null) { exemple.copy(san = it) }
        }
        for (valeur in listOf("1,0", "1.0", "100000", "-1", "1e1")) {
            verifierPoints(4, valeur to null) { exemple.copy(tp = it) }
            verifierPoints(5, valeur to null) { exemple.copy(micro = it) }
        }
    }

    @Test fun les_incoherences_suspendent_le_total_meme_avec_dix_criteres_renseignes() {
        for (fiche in listOf(exemple.copy(ess = "0"), exemple.copy(ess = "21"), exemple.copy(couvert = "0"))) {
            val resultat = evaluer(fiche)
            assertEquals(10, resultat.completed)
            assertTrue(fiche.toString(), resultat.issues.isNotEmpty())
            assertNull(resultat.total)
        }
    }

    @Test fun les_bornes_du_total_sont_incluses_sans_ecretage() {
        val minimum = exemple.copy(
            couvert = "4", largeur = "rang", arbuste = "0", arbre = "0",
            ess = "1", tp = "10", p = "0", m = "0", g = "0", micro = "0", san = "50", stab = "0",
        )
        assertEquals(0, evaluer(minimum.copy(san = "0")).total)
        assertEquals(-20, evaluer(minimum).total)
        val horsPlage = evaluer(minimum.copy(inv = "1"))
        assertEquals(listOf(0, 0, 0, 0, 0, 0, -20, -5, 0, 0), horsPlage.points)
        assertTrue(horsPlage.issues.isNotEmpty())
        assertNull(horsPlage.total)
        val maximum = exemple.copy(couvert = "50", ess = "8", tp = "2", g = "5", stab = "0")
        assertEquals(100, evaluer(maximum).total)
    }
}
