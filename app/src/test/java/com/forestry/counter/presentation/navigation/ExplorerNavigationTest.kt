package com.forestry.counter.presentation.navigation

import com.forestry.counter.domain.journey.JourneyFeature
import com.forestry.counter.presentation.screens.explorer.ExplorerCategory
import com.forestry.counter.presentation.screens.explorer.ExplorerCategory.*
import org.junit.Assert.*
import org.junit.Test

class ExplorerNavigationTest {
    private val gestion = JourneyNavigation.access("technicien_prive")

    @Test fun les_deux_techniciens_et_les_anciens_profils_retrouvent_les_memes_outils() {
        listOf("technicien_public", "technicien_prive", "forestier_onf", "forestier_cnpf", "forestier_ddt").forEach {
            val access = JourneyNavigation.access(it)
            assertEquals(listOf(FORETS, PARCELLES, PLACETTES, DIAGNOSTICS), JourneyNavigation.categories(access))
            assertEquals(listOf(ARBRES, SYNTHESE, CALCULS), JourneyNavigation.tools(access))
        }
    }

    @Test fun aucune_carte_ne_redirige_vers_le_diagnostic_par_defaut() {
        assertEquals(Screen.Forets.route, JourneyNavigation.explorerRoute(gestion, FORETS))
        assertNull(JourneyNavigation.explorerRoute(gestion, PARCELLES))
        assertEquals(Screen.ForestManagement.createRoute("f-1"),
            JourneyNavigation.explorerRoute(gestion, PARCELLES, forestId = "f-1"))
        assertNull(JourneyNavigation.explorerRoute(gestion, PARCELLES, forestId = "none"))
        assertEquals(Screen.DiagnosticScopes.route, JourneyNavigation.explorerRoute(gestion, DIAGNOSTICS))
        assertNull(JourneyNavigation.explorerRoute(gestion, PLACETTES))
        assertEquals(Screen.Placettes.createRoute("p23"), JourneyNavigation.explorerRoute(gestion, PLACETTES, "p23"))
        assertNull(JourneyNavigation.explorerRoute(gestion, PREUVES))
    }

    @Test fun un_releve_ne_s_ouvre_qu_avec_ses_deux_identifiants() {
        assertNull(JourneyNavigation.explorerRoute(gestion, ARBRES))
        assertNull(JourneyNavigation.explorerRoute(gestion, ARBRES, "p23"))
        assertNull(JourneyNavigation.explorerRoute(gestion, ARBRES, "", "a"))
        assertNull(JourneyNavigation.explorerRoute(gestion, ARBRES, "p23", "a/b"))
        assertEquals(Screen.PlacetteDetail.createRoute("p23", "a"),
            JourneyNavigation.explorerRoute(gestion, ARBRES, "p23", "a"))
    }

    @Test fun synthese_et_calcul_libre_ne_fabriquent_pas_de_groupe_ni_de_session() {
        assertNull(JourneyNavigation.explorerRoute(gestion, SYNTHESE))
        assertEquals(Screen.Martelage.forParcelle("p23"), JourneyNavigation.explorerRoute(gestion, SYNTHESE, parcelId = "p23"))
        assertEquals(Screen.QuickCalculator.route, JourneyNavigation.explorerRoute(gestion, CALCULS))
        assertEquals(Screen.Calculator.createRoute("g-1"), JourneyNavigation.explorerRoute(gestion, CALCULS, groupId = "g-1"))
        assertNull(JourneyNavigation.explorerRoute(gestion, CALCULS, groupId = "g?1"))
    }

    @Test fun les_outils_sont_controles_aussi_a_l_ouverture() {
        listOf(null, "autre", "commerce_bois", "conducteur_travaux_forestiers", "admin").forEach { code ->
            val access = JourneyNavigation.access(code)
            assertTrue(JourneyNavigation.tools(access).isEmpty())
            ExplorerCategory.entries.forEach { category ->
                assertNull(JourneyNavigation.explorerRoute(access, category, "p", "a", "g", "f"))
            }
        }
        val limite = gestion.copy(allowedFeatures = setOf(JourneyFeature.FOREST_SUMMARIES))
        assertEquals(listOf(SYNTHESE), JourneyNavigation.tools(limite))
        assertNull(JourneyNavigation.explorerRoute(limite, CALCULS))
        assertNull(JourneyNavigation.explorerRoute(limite, ARBRES, "p23", "a"))
    }
}
