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
import com.forestry.counter.presentation.screens.forestry.ParcelListContent
import com.forestry.counter.presentation.screens.forestry.PlotSummary
import com.forestry.counter.presentation.theme.ForestryCounterTheme
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ParcelListUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private fun parcel(name: String, surface: Double?, shape: String?) = Parcelle(
        id = name, forestId = "foret", foretId = "foret", name = name, surfaceHa = surface, shape = shape,
        slopePct = null, aspect = null, access = null, altitudeM = null, objectifType = null,
        objectifVal = null, tolerancePct = null, samplingMode = null, sampleAreaM2 = null,
        targetSpeciesCsv = null, srid = 4326, remarks = null,
    )

    private val premier = parcel("23", 16.99,
        "MULTIPOLYGON (((0 0,4 0,4 4,0 4,0 0),(1 1,1 2,2 2,2 1,1 1)),((6 0,8 0,8 2,6 2,6 0)))").copy(updatedAt = 1)
    private val second = parcel("11", 5.2, null).copy(updatedAt = 2)
    private val lignes = mutableStateOf(listOf(premier))
    private val mode = mutableStateOf(ThemeMode.LIGHT)
    private val nombre = MutableStateFlow(PlotSummary(2))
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
                        ParcelListContent(
                            title = "Forêt domaniale de Lanmary", parcels = lignes.value,
                            background = R.drawable.diagnostics_foret_perigord,
                            plotCounts = { if (it == premier.id) nombre else flowOf(PlotSummary(0)) },
                            onBack = { appels += "retour" }, onAdd = { appels += "ajout" },
                            onMap = { appels += "carte" }, onJournal = { appels += "journal" },
                            onSynthesis = { appels += "synthese" }, onDetails = { appels += "details" },
                            onOpen = { appels += "ouvrir-" + it.id }, onEdit = { appels += "modifier-" + it.id },
                            onDelete = { appels += "demande-" + it.id },
                        )
                    }
                }
            }
        }
    }

    private fun cible(tag: String) = compose.onNodeWithTag("parcelles_$tag")
    private fun attendre(tag: String) = compose.waitUntil(12_000) {
        compose.onAllNodesWithTag("parcelles_$tag", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    }

    @Test fun contour_et_comptage_vivant_sans_tri_ni_conseil_sur_une_parcelle() {
        ouvrir()
        attendre("contour_23")
        compose.onNodeWithText("Forêt domaniale de Lanmary").assertIsDisplayed()
        compose.onNodeWithText("Parcelle 23").assertIsDisplayed()
        compose.onNodeWithText("16,99 ha").assertIsDisplayed()
        compose.onNodeWithText("Voir les 2 placettes").assertIsDisplayed()
        cible("tri").assertDoesNotExist()
        cible("vide").assertDoesNotExist()
        compose.runOnIdle { nombre.value = PlotSummary(1) }
        compose.onNodeWithText("Voir la placette").assertIsDisplayed()
        compose.runOnIdle { nombre.value = PlotSummary(0) }
        compose.onNodeWithText("Voir les placettes").assertIsDisplayed()
        compose.runOnIdle { nombre.value = PlotSummary(0, 1) }
        compose.onNodeWithText("Voir le relevé").assertIsDisplayed()
        compose.runOnIdle { nombre.value = PlotSummary(2, 1) }
        compose.onNodeWithText("Voir les relevés et placettes").assertIsDisplayed()
        cible("ouvrir_23").performClick()
        compose.runOnIdle { assertEquals(listOf("ouvrir-23"), appels) }
    }

    @Test fun les_quatre_outils_le_retour_et_ajouter_sont_distincts() {
        ouvrir()
        val actions = listOf("carte", "journal", "synthese", "details", "ajout", "retour")
        actions.forEach { cible(it).assertIsDisplayed().assertHasClickAction().performClick() }
        compose.runOnIdle { assertEquals(actions, appels) }
    }

    @Test fun les_actions_du_menu_restent_liees_au_bon_dossier() {
        lignes.value = listOf(premier, second)
        ouvrir()
        cible("menu_11").performClick()
        cible("modifier").assertIsDisplayed().performClick()
        cible("menu_23").performClick()
        cible("supprimer").assertIsDisplayed().performClick()
        cible("menu_23").performClick()
        cible("fermer").performClick()
        compose.runOnIdle { assertEquals(listOf("modifier-11", "demande-23"), appels) }
        cible("menu_11").performClick()
        compose.runOnIdle { lignes.value = listOf(premier) }
        cible("supprimer").assertDoesNotExist()
    }

    @Test fun trois_tris_et_miniature_de_secours_en_clair_et_sombre() {
        lignes.value = listOf(premier, second)
        ouvrir()
        attendre("sans_contour_11")
        attendre("contour_23")
        fun avant(a: String, b: String) = assertTrue(cible("menu_$a").fetchSemanticsNode().boundsInRoot.top <
            cible("menu_$b").fetchSemanticsNode().boundsInRoot.top)
        avant("11", "23")
        cible("tri").performClick()
        cible("ordre_SURFACE").assertIsDisplayed()
        captureCubage(compose, "parcelles-tri-clair")
        cible("ordre_SURFACE").performClick()
        avant("23", "11")
        compose.runOnIdle { mode.value = ThemeMode.DARK }
        cible("tri").performClick()
        cible("ordre_UPDATED_AT").assertIsDisplayed()
        captureCubage(compose, "parcelles-tri-sombre")
        cible("ordre_UPDATED_AT").performClick()
        avant("11", "23")
        cible("tri").performClick()
        cible("ordre_NAME").performClick()
        avant("11", "23")
    }

    @Test fun liste_vide_puis_arrivee_des_dossiers() {
        lignes.value = listOf(premier.copy(deletedAt = 1L))
        ouvrir()
        cible("vide").assertIsDisplayed()
        cible("tri").assertDoesNotExist()
        cible("ajout").assertIsDisplayed().performClick()
        compose.runOnIdle { lignes.value = listOf(second) }
        cible("vide").assertDoesNotExist()
        cible("menu_11").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf("ajout"), appels) }
    }

    @Test fun petit_ecran_texte_agrandi_et_liste_longue() {
        mode.value = ThemeMode.DARK
        lignes.value = List(40) { second.copy(id = "p$it", name = "Peuplement de la combe du Grand Chêne $it") }
        ouvrir(330, 580, 1.6f)
        for (outil in listOf("carte", "journal", "synthese", "details")) {
            cible(outil).performScrollTo().assertIsDisplayed().performClick()
        }
        cible("liste").performScrollToNode(hasTestTag("parcelles_menu_p39"))
        cible("menu_p39").performScrollTo().assertIsDisplayed().performClick()
        cible("modifier").performClick()
        cible("ajout").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf("carte", "journal", "synthese", "details", "modifier-p39", "ajout"), appels) }
    }
}
