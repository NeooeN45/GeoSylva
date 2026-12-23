package com.forestry.counter.ui

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.forestry.counter.R
import com.forestry.counter.data.preferences.FontSize
import com.forestry.counter.data.preferences.ThemeMode
import com.forestry.counter.presentation.screens.forestry.ForestDepartment
import com.forestry.counter.presentation.screens.forestry.ForestListContent
import com.forestry.counter.presentation.screens.forestry.ForestListEntry
import com.forestry.counter.presentation.theme.ForestryCounterTheme
import java.util.Locale
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ForestListUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val a = ForestListEntry("a", "Bois des Brumes", null, "manual", ForestDepartment("24", "Dordogne"))
    private val b = ForestListEntry("b", "Bois des Sources", null, "manual", ForestDepartment("88", "Vosges"))
    private val c = ForestListEntry("c", "Bois du Ruisseau", null, "manual", ForestDepartment("35", "Ille-et-Vilaine"))
    private val dossiers = mutableStateOf<List<ForestListEntry>?>(listOf(a, b, c))
    private val photos = mutableStateOf(true)
    private val echec = mutableStateOf(false)
    private val attente = mutableStateOf(false)
    private val theme = mutableStateOf(ThemeMode.LIGHT)
    private val police = mutableStateOf(FontSize.MEDIUM)
    private val actions = mutableListOf<String>()

    private fun ouvrir(largeur: Int = 420, hauteur: Int = 950, taille: Float = 1f) {
        compose.setContent {
            val config = Configuration(LocalConfiguration.current).apply { setLocale(Locale.FRANCE) }
            CompositionLocalProvider(
                LocalContext provides LocalContext.current.createConfigurationContext(config),
                LocalConfiguration provides config,
                LocalDensity provides Density(LocalDensity.current.density, taille),
            ) {
                ForestryCounterTheme(themeMode = theme.value, fontSize = police.value) {
                    Box(Modifier.size(largeur.dp, hauteur.dp)) {
                        ForestListContent(
                            entries = dossiers.value, backgroundEnabled = photos.value,
                            loadFailed = echec.value && dossiers.value == null,
                            actionFailed = echec.value && dossiers.value != null, pending = attente.value,
                            onRetry = { actions += "réessai" }, onBack = { actions += "retour" },
                            onAdd = { actions += "ajout" }, onLegacy = { actions += "archives" },
                            onSelect = { actions += it },
                        )
                    }
                }
            }
        }
    }

    private fun bouton(id: String) = compose.onNodeWithTag("forets_$id")
    private fun fond(id: Int) {
        compose.waitUntil(12_000) {
            compose.onAllNodesWithTag("forets_fond_$id").fetchSemanticsNodes().isNotEmpty()
        }
        bouton("fond_$id").assertIsDisplayed()
    }

    @Test fun les_cartes_et_les_actions_sont_alignees_et_accessibles() {
        ouvrir()
        compose.onNodeWithText("3 dossiers").assertIsDisplayed()
        for (nom in listOf("Dordogne · 24", "Vosges · 88", "Ille-et-Vilaine · 35")) {
            compose.onNodeWithText(nom).assertIsDisplayed()
        }
        val cartes = listOf("a", "b", "c").map {
            bouton("dossier_$it").assertIsDisplayed().performClick().fetchSemanticsNode().boundsInRoot
        }
        assertTrue(cartes.all { it.left == cartes.first().left && it.right == cartes.first().right })
        assertTrue(cartes.zipWithNext().all { (x, y) -> x.bottom < y.top })
        val ajout = bouton("ajout").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals(cartes.first().left, ajout.left)
        assertEquals(cartes.first().right, ajout.right)
        assertTrue(bouton("archives").performClick().fetchSemanticsNode().boundsInRoot.bottom < ajout.top)
        bouton("ajout").performClick()
        bouton("retour").performClick()
        compose.runOnIdle { assertEquals(listOf("a", "b", "c", "archives", "ajout", "retour"), actions) }
    }

    @Test fun le_reglage_de_police_interne_est_respecte_et_le_menu_a_sa_place() {
        police.value = FontSize.SMALL
        ouvrir()
        val nom = compose.onNodeWithText(a.name, useUnmergedTree = true)
        val hauteur = nom.fetchSemanticsNode().boundsInRoot.height
        compose.runOnIdle { police.value = FontSize.LARGE }
        assertTrue(nom.fetchSemanticsNode().boundsInRoot.height > hauteur)
        val reserve = compose.onRoot().fetchSemanticsNode().boundsInRoot.bottom -
            bouton("ajout").fetchSemanticsNode().boundsInRoot.bottom
        assertTrue(reserve >= 103 * compose.activity.resources.displayMetrics.density)
    }

    @Test fun le_fond_suit_les_changements_de_majorite_et_le_reglage_sans_photo() {
        dossiers.value = listOf(a)
        ouvrir()
        fond(R.drawable.diagnostics_foret_perigord)
        compose.onNodeWithText("1 dossier").assertIsDisplayed()
        compose.runOnIdle { dossiers.value = listOf(a, b, c) }
        fond(R.drawable.diagnostics_foret_perigord)
        captureCubage(compose, "forets-egalite")
        compose.runOnIdle { dossiers.value = listOf(a, b, b.copy(id = "d", name = "Sapinière du Haut Bois")) }
        fond(R.drawable.forets_vosges)
        captureCubage(compose, "forets-vosges")
        compose.runOnIdle { dossiers.value = listOf(a, c.copy(id = "e", name = "Bois du Chêne"), c) }
        fond(R.drawable.forets_ille_et_vilaine)
        captureCubage(compose, "forets-ille-et-vilaine")
        compose.runOnIdle { dossiers.value = listOf(a, b) }
        fond(R.drawable.forest_background)
        compose.runOnIdle { photos.value = false }
        bouton("fond_" + R.drawable.forest_background).assertDoesNotExist()
        bouton("ajout").assertIsDisplayed()
    }

    @Test fun au_retour_une_egalite_conserve_le_fond_de_la_seule_session_courante() {
        val restoration = StateRestorationTester(compose)
        // Comme au retour de la création, le nouveau dossier n’apparaît qu’à la restauration.
        var records = listOf(b)
        var generation = 1L
        restoration.setContent {
            ForestryCounterTheme(themeMode = ThemeMode.DARK, accentColor = Color.White, cardAccentColor = Color.White) {
                key("technicien", generation) {
                    ForestListContent(records, true, false, false, false, {}, {}, {}, {}, {})
                }
            }
        }
        fond(R.drawable.forets_vosges)
        records = listOf(a, b)
        restoration.emulateSavedInstanceStateRestore()
        fond(R.drawable.forets_vosges)
        generation++
        restoration.emulateSavedInstanceStateRestore()
        fond(R.drawable.forest_background)
    }

    @Test fun chargement_erreur_reessai_vide_et_action_en_cours() {
        dossiers.value = null
        ouvrir()
        compose.onNodeWithText("Chargement des forêts…").assertIsDisplayed()
        bouton("ajout").assertDoesNotExist()
        compose.runOnIdle { echec.value = true }
        bouton("reessai").assertIsDisplayed().performClick()
        compose.runOnIdle { dossiers.value = emptyList(); echec.value = false }
        compose.onNodeWithText("Aucune forêt enregistrée").assertIsDisplayed()
        bouton("ajout").assertIsEnabled()
        bouton("archives").assertIsEnabled()
        compose.runOnIdle { dossiers.value = listOf(a); attente.value = true }
        bouton("ajout").assertIsNotEnabled()
        bouton("archives").assertIsNotEnabled()
        bouton("dossier_a").assertIsNotEnabled()
        compose.runOnIdle { attente.value = false; echec.value = true }
        compose.onNodeWithText("Ce dossier ne peut pas", substring = true).assertIsDisplayed()
        bouton("dossier_a").assertIsEnabled()
        compose.runOnIdle { assertEquals(listOf("réessai"), actions) }
    }

    @Test fun liste_longue_en_sombre_et_texte_agrandi_gardent_les_actions_accessibles() {
        theme.value = ThemeMode.DARK
        dossiers.value = List(48) { c.copy(id = it.toString(), name = "Forêt communale de Saint-Aubin-du-Cormier $it") }
        ouvrir(330, 565, 1.6f)
        bouton("liste").performScrollToNode(hasTestTag("forets_dossier_47"))
        bouton("dossier_47").assertIsDisplayed().performClick()
        bouton("liste").performScrollToNode(hasTestTag("forets_archives"))
        bouton("archives").performScrollTo().assertIsDisplayed().performClick()
        bouton("ajout").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf("47", "archives", "ajout"), actions) }
    }
}
