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
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.forestry.counter.R
import com.forestry.counter.data.preferences.ThemeMode
import com.forestry.counter.domain.model.Parcelle
import com.forestry.counter.presentation.screens.forestry.PlacetteListContent
import com.forestry.counter.domain.model.Placette
import com.forestry.counter.presentation.theme.ForestryCounterTheme
import java.util.Locale
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlotListUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private fun parcel(name: String, surface: Double?, shape: String?) = Parcelle(
        id = name, forestId = "foret", foretId = "foret", name = name, surfaceHa = surface, shape = shape,
        slopePct = null, aspect = null, access = null, altitudeM = null, objectifType = null,
        objectifVal = null, tolerancePct = null, samplingMode = null, sampleAreaM2 = null,
        targetSpeciesCsv = null, srid = 4326, remarks = null,
    )

    private val parent = parcel("23", 16.9892,
        "MULTIPOLYGON (((0 1,3 2,3 0,1 0,0 1)),((4 2,6 3,7 1,4 0,4 2)))")
    private fun plot(n: Int) = Placette("id$n", parent.id, "Placette $n",
        "CIRC", null, 500.0, null, createdAt = 1L, updatedAt = n.toLong())
    private val whole = plot(50).copy(id = "total", name = "Toute la parcelle",
        type = "ENTIRE_PARCEL", surfaceM2 = 169892.0)
    private val lignes = mutableStateOf(listOf(plot(10), plot(2), plot(1)))
    private val mode = mutableStateOf(ThemeMode.LIGHT)
    private val appels = mutableListOf<String>()
    private fun ouvrir(largeur: Int = 420, hauteur: Int = 940, taille: Float = 1f) {
        compose.setContent {
            val config = Configuration(LocalConfiguration.current).apply { setLocale(Locale.FRANCE) }
            CompositionLocalProvider(
                LocalContext provides LocalContext.current.createConfigurationContext(config),
                LocalConfiguration provides config,
                LocalDensity provides Density(LocalDensity.current.density, taille),
            ) {
                ForestryCounterTheme(themeMode = mode.value) {
                    Box(Modifier.size(largeur.dp, hauteur.dp)) {
                        PlacetteListContent(parent, "Lanmary", lignes.value, R.drawable.diagnostics_foret_perigord,
                            onBack = { appels += "retour" }, onAdd = { appels += "ajout" },
                            onMap = { appels += "carte" }, onJournal = { appels += "journal" },
                            onSynthesis = { appels += "synthese" },
                            onOpen = { appels += "ouvrir-" + it.id }, onEdit = { appels += "modifier-" + it.id },
                            onDelete = { appels += "demande-" + it.id })
                    }
                }
            }
        }
    }

    private fun cible(tag: String) = compose.onNodeWithTag("placettes_$tag")
    private fun avant(a: String, b: String) = assertTrue(cible("menu_$a").fetchSemanticsNode().boundsInRoot.top <
        cible("menu_$b").fetchSemanticsNode().boundsInRoot.top)

    @Test fun compteur_et_confirmation_de_creation_respectent_le_singulier_et_le_pluriel() {
        for (locale in listOf(Locale.FRANCE, Locale.ENGLISH)) {
            val context = compose.activity
            val config = Configuration(context.resources.configuration).apply { setLocale(locale) }
            val strings = context.createConfigurationContext(config).resources
            val singular = if (locale == Locale.FRANCE) "1 placette" else "1 plot"
            val plural = if (locale == Locale.FRANCE) "2 placettes" else "2 plots"
            val verb = if (locale == Locale.FRANCE) "Créer" else "Create"
            assertEquals(singular, strings.getQuantityString(R.plurals.plot_count, 1, 1))
            assertEquals(plural, strings.getQuantityString(R.plurals.plot_count, 2, 2))
            assertEquals("$verb $singular", strings.getQuantityString(R.plurals.plots_create, 1, 1))
            assertEquals("$verb $plural", strings.getQuantityString(R.plurals.plots_create, 2, 2))
        }
    }

    @Test fun le_tri_est_numerique_et_la_date_ne_change_pas_les_reperes() {
        ouvrir()
        avant("id1", "id2")
        avant("id2", "id10")
        compose.onNodeWithText("3 placettes").assertIsDisplayed()
        cible("tri").performClick()
        cible("ordre_date").assertIsDisplayed()
        captureCubage(compose, "placettes-tri-clair")
        cible("ordre_date").performClick()
        avant("id10", "id2")
        cible("ouvrir_id10").assert(hasText("10")).performClick()
        compose.runOnIdle { mode.value = ThemeMode.DARK }
        cible("tri").performClick()
        cible("ordre_nom").assertIsDisplayed()
        captureCubage(compose, "placettes-tri-sombre")
        cible("ordre_nom").performClick()
        avant("id2", "id10")
        compose.runOnIdle { assertEquals(listOf("ouvrir-id10"), appels) }
    }

    @Test fun le_releve_entier_est_une_fiche_avec_surface_et_contour_sans_numero() {
        lignes.value = listOf(whole)
        ouvrir()
        compose.waitUntil(12_000) {
            compose.onAllNodesWithTag("parcelles_contour_23", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("16,99 ha").assertIsDisplayed()
        compose.onNodeWithText("Toute la parcelle").assertIsDisplayed()
        compose.onNodeWithText("Nouveau relevé").assertIsDisplayed()
        compose.onNodeWithText("50").assertDoesNotExist()
        cible("tri").assertDoesNotExist()
        captureCubage(compose, "entier-clair")
        compose.runOnIdle { mode.value = ThemeMode.DARK }
        compose.onNodeWithText("Ouvrir le relevé").assertIsDisplayed()
        captureCubage(compose, "entier-sombre")
        cible("ouvrir_total").performClick()
        cible("menu_total").performClick()
        cible("modifier").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf("ouvrir-total","modifier-total"), appels) }
    }

    @Test fun les_releves_entiers_homonymes_restent_distincts_jusque_dans_le_menu() {
        lignes.value = listOf(whole.copy(createdAt = 1704106800000L),
            whole.copy(id = "autre", createdAt = 1704106800500L))
        ouvrir()
        compose.onNodeWithText("Réf. tota", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Réf. autr", substring = true).assertIsDisplayed()
        cible("menu_total").assertIsDisplayed().performClick()
        compose.onNodeWithText("Toute la parcelle · ", substring = true).assert(hasText("Réf. tota", substring = true))
        cible("modifier").performClick()
        compose.runOnIdle { assertEquals(listOf("modifier-total"), appels) }
    }

    @Test fun un_ancien_doublon_de_placette_est_identifiable_sans_renumerotation() {
        lignes.value = listOf(plot(2).copy(createdAt = 0), plot(2).copy(id = "bis2", name = "Plot 2", createdAt = 0))
        ouvrir()
        cible("ouvrir_id2").assert(hasText("2")).assert(hasText("Réf. id2", substring = true))
        cible("ouvrir_bis2").assert(hasText("2")).assert(hasText("Réf. bis2", substring = true))
        cible("menu_bis2").performClick()
        compose.onNodeWithText("Placette 2 · Réf. bis2").assertIsDisplayed()
        cible("modifier").performClick()
        compose.runOnIdle { assertEquals(listOf("modifier-bis2"), appels) }
    }

    @Test fun les_releves_entiers_ne_sont_pas_comptes_comme_placettes() {
        lignes.value = listOf(plot(2), whole, plot(9).copy(deletedAt = 9L), plot(1))
        ouvrir()
        compose.onNodeWithText("2 placettes").assertExists()
        avant("total","id1")
        cible("menu_id9").assertDoesNotExist()
        cible("menu_id1").performClick()
        cible("supprimer").performClick()
        cible("menu_id2").performClick()
        compose.runOnIdle {
            assertEquals(listOf("demande-id1"), appels)
            lignes.value = listOf(whole, plot(1))
        }
        cible("supprimer").assertDoesNotExist()
        cible("tri").assertDoesNotExist()
    }

    @Test fun vide_puis_utilisation_du_nom_personnalise_sans_chiffre_invente() {
        lignes.value = emptyList()
        ouvrir()
        cible("vide").assertIsDisplayed()
        cible("ajout").performClick()
        compose.runOnIdle { lignes.value = listOf(plot(5).copy(name = "Bois des pins", type = "HEX")) }
        compose.onNodeWithText("Bois des pins").assertIsDisplayed()
        compose.onNodeWithText("1").assertDoesNotExist()
        cible("ouvrir_id5").performClick()
        compose.runOnIdle { assertEquals(listOf("ajout","ouvrir-id5"), appels) }
    }

    @Test fun sur_petit_ecran_un_lot_reste_accessible_avec_du_texte_agrandi() {
        lignes.value = (1..45).map { plot(it) }
        ouvrir(330, 580, 1.6f)
        cible("liste").performScrollToNode(hasTestTag("placettes_menu_id45"))
        cible("menu_id45").performScrollTo().assertIsDisplayed().performClick()
        cible("modifier").performClick()
        cible("ajout").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf("modifier-id45","ajout"), appels) }
    }
}
