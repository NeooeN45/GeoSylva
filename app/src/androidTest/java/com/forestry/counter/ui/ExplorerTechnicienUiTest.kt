package com.forestry.counter.ui

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.R
import com.forestry.counter.data.preferences.ThemeMode
import com.forestry.counter.presentation.navigation.JourneyNavigation
import com.forestry.counter.presentation.navigation.Screen
import com.forestry.counter.presentation.screens.calculator.CalculatorScreen
import com.forestry.counter.presentation.screens.explorer.ExplorerCategory
import com.forestry.counter.presentation.screens.explorer.ExplorerContent
import com.forestry.counter.presentation.screens.explorer.ExplorerChoice
import com.forestry.counter.presentation.screens.explorer.ExplorerChoiceSheet
import com.forestry.counter.presentation.theme.ForestryCounterTheme
import java.util.Locale
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExplorerTechnicienUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val profil = mutableStateOf("technicien_prive")
    private val theme = mutableStateOf(ThemeMode.LIGHT)
    private val ouvertures = mutableListOf<String>()
    private val cartes = listOf("FORETS", "PARCELLES", "PLACETTES", "DIAGNOSTICS")
    private val outils = listOf("ARBRES", "SYNTHESE", "CALCULS")

    private fun ouvrir(largeur: Int = 400, taille: Float = 1f) {
        compose.setContent {
            val config = Configuration(LocalConfiguration.current).apply { setLocale(Locale.FRANCE) }
            CompositionLocalProvider(
                LocalContext provides LocalContext.current.createConfigurationContext(config),
                LocalConfiguration provides config,
                LocalDensity provides Density(LocalDensity.current.density, taille),
            ) {
                ForestryCounterTheme(themeMode = theme.value) {
                    Box(Modifier.size(largeur.dp, 680.dp)) {
                        ExplorerContent(JourneyNavigation.access(profil.value),
                            { ouvertures += "FORETS" }, { ouvertures += "PROJECTS" },
                            { ouvertures += it.name }, { ouvertures += "DEPOTS" }, { ouvertures += "METIER" })
                    }
                }
            }
        }
    }

    private fun cible(code: String) = compose.onNodeWithTag("explorer_$code")

    @Test fun les_sept_actions_et_le_changement_de_metier_sont_accessibles() {
        ouvrir()
        for (code in cartes + outils + "METIER") {
            cible(code).performScrollTo().assertIsDisplayed().assertHasClickAction().performClick()
            compose.runOnIdle { assertEquals(code, ouvertures.last()) }
        }
        compose.runOnIdle { assertEquals(cartes + outils + "METIER", ouvertures) }
    }

    @Test fun les_cartes_sont_alignees_et_les_raccourcis_restent_en_sombre() {
        ouvrir()
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            compose.runOnIdle { theme.value = mode }
            val rectangles = cartes.map { cible(it).assertIsDisplayed().fetchSemanticsNode().boundsInRoot }
            assertEquals(rectangles[0].top, rectangles[1].top)
            assertEquals(rectangles[0].bottom, rectangles[1].bottom)
            assertEquals(rectangles[2].top, rectangles[3].top)
            assertEquals(rectangles[2].bottom, rectangles[3].bottom)
            assertEquals(rectangles[0].left, rectangles[2].left)
            assertTrue(rectangles[0].right < rectangles[1].left)
            outils.forEach { cible(it).assertHasClickAction() }
            compose.onNodeWithText("Outils forestiers").assertIsDisplayed()
        }
    }

    @Test fun le_texte_agrandi_passe_sur_une_colonne_et_ne_tronque_pas_les_libelles() {
        ouvrir(340, 1.6f)
        val mesures = compose.activity.cacheDir.resolve("explorer-texte-160.txt")
        mesures.writeText("Libellé, ligne, largeur du cadre, largeur du paragraphe, début, fin, hauteur du cadre, bas\n")
        assertTrue(cible("FORETS").fetchSemanticsNode().boundsInRoot.bottom <
            cible("PARCELLES").fetchSemanticsNode().boundsInRoot.top)
        listOf("Placettes", "Diagnostics", "Relevés d’arbres", "Synthèse de martelage",
            "Volumes et surface terrière", "Calculatrice", "Changer de métier").forEach { label ->
            val resultats = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(label, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(resultats) }
            val resultat = resultats.single()
            val dernier = resultat.lineCount - 1
            assertEquals(label, label.length, resultat.getLineEnd(dernier, visibleEnd = true))
            // Un paragraphe peut être plus large que son contenu. Vérifier les lignes rendues
            // et la présence du dernier caractère, y compris lors d'un retour à la ligne.
            for (ligne in 0..dernier) {
                val debut = resultat.getLineLeft(ligne)
                val fin = resultat.getLineRight(ligne)
                val bas = resultat.getLineBottom(ligne)
                val releve = "$label, $ligne, ${resultat.size.width}, ${resultat.multiParagraph.width}, " +
                    "$debut, $fin, ${resultat.size.height}, $bas"
                mesures.appendText(releve + "\n")
                assertFalse(releve, resultat.isLineEllipsized(ligne))
                assertTrue(releve, debut >= 0f && fin <= resultat.size.width)
                assertTrue(releve, bas <= resultat.size.height)
            }
            assertFalse(label, resultat.didOverflowHeight)
        }
        cible("METIER").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("METIER"), ouvertures) }
    }

    @Test fun le_conducteur_ne_recupere_aucun_raccourci_technicien() {
        ouvrir()
        cible("CALCULS").assertExists()
        compose.runOnIdle { profil.value = "conducteur_travaux_forestiers" }
        (cartes + outils).forEach { cible(it).assertDoesNotExist() }
        compose.onNodeWithTag("journey_depots").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf("DEPOTS"), ouvertures) }
    }

    @Test fun seule_la_session_choisie_est_transmise_a_la_synthese() {
        val gestion = JourneyNavigation.access("technicien_public")
        val route = JourneyNavigation.explorerRoute(gestion, ExplorerCategory.SYNTHESE, "p23", sessionId = "s-deux")
        assertEquals(Screen.Martelage.forParcelle("p23", "s-deux"), route)
        assertNotEquals(Screen.Martelage.forParcelle("p23", "s-un"), route)
        assertNull(JourneyNavigation.explorerRoute(gestion, ExplorerCategory.SYNTHESE, "p23", sessionId = "s?2"))
    }

    @Test fun calcul_libre_sans_compteur_et_sans_enregistrement_dans_un_groupe() {
        val app = compose.activity.application as ForestryCounterApplication
        compose.setContent {
            ForestryCounterTheme(themeMode = ThemeMode.LIGHT) {
                CalculatorScreen(groupId = null, validateGroup = { error("Aucun groupe à consulter") },
                    counterRepository = app.counterRepository, formulaRepository = app.formulaRepository,
                    formulaParser = app.formulaParser, preferencesManager = app.userPreferences,
                    onNavigateBack = {})
            }
        }
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.insert_counter)).assertDoesNotExist()
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("12*3")
        val attendu = String.format(Locale.getDefault(), "%.4f", 36.0)
        compose.onNodeWithText(attendu).assertExists()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.cd_upload)).performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.save_as_formula)).assertDoesNotExist()
        compose.onNodeWithText(compose.activity.getString(R.string.export_result)).assertIsDisplayed()
    }

    @Test fun deux_parcelles_homonymes_restent_distinctes_et_le_filtre_porte_sur_la_foret() {
        compose.setContent {
            ForestryCounterTheme(themeMode = ThemeMode.LIGHT) {
                ExplorerChoiceSheet(
                    title = "Choisir une parcelle",
                    choices = listOf(ExplorerChoice("b", "Parcelle 23", "Bessède"),
                        ExplorerChoice("l", "Parcelle 23", "Lanmary")) +
                        (1..10).map { ExplorerChoice("p$it", "Parcelle $it") },
                    onChoose = { ouvertures += it.id }, onDismiss = {},
                )
            }
        }
        compose.onNodeWithTag("explorer_search").performTextInput("lanm")
        compose.onNodeWithText("Bessède").assertDoesNotExist()
        compose.onNodeWithText("Lanmary").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf("l"), ouvertures) }
    }
}
