package com.forestry.counter.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forestry.counter.data.packs.atlasParcel
import com.forestry.counter.data.preferences.ThemeMode
import com.forestry.counter.domain.location.ParcelGeometry
import com.forestry.counter.presentation.screens.forestry.*
import com.forestry.counter.presentation.screens.forestry.cartes.AtlasTarget
import com.forestry.counter.presentation.theme.ForestryCounterTheme
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MenuCartesUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var restaurer: () -> Unit
    private var action: String? = null

    @Before fun francais() { restaurer = useFrenchMapTestWindow(compose.activity) }
    @After fun retablir() { if (::restaurer.isInitialized) restaurer() }

    private fun ouvrir(theme: ThemeMode, cible: ApercuMenu? = null, packs: List<String> = emptyList(),
        chargement: Boolean = false) {
        compose.setContent {
            ForestryCounterTheme(themeMode = theme) {
                MenuCartes(onSelectMode = { action = it.name }, onPacks = { action = "packs" },
                    onLocate = { action = "zones" }, onResume = { action = "reprise" },
                    apercu = cible, departements = packs, chargement = chargement)
            }
        }
    }

    private fun verifier(theme: ThemeMode) {
        val geojson = InstrumentationRegistry.getInstrumentation().context.assets.open("journal-lanmary-23.geojson")
            .bufferedReader().use { it.readText() }
        val zone = atlasParcel(ParcelGeometry.fromGeoJson(geojson), "23", "zone", 16.9892159)
        ouvrir(theme, ApercuMenu(AtlasTarget("onf_parcels", zone, "Forêt de Lanmary"), true), listOf("Dordogne"))
        compose.onNodeWithText("Reprendre").assertIsDisplayed()
        compose.onNodeWithText("Parcelle 23 · 16,99 ha").assertIsDisplayed()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("© IGN · 2024").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("menu_cartes_reprise").performClick()
        compose.runOnIdle { assertEquals("reprise", action) }
        compose.onNodeWithTag("menu_cartes_packs").performClick()
        compose.runOnIdle { assertEquals("packs", action) }
        compose.onNodeWithTag("menu_cartes_zone").performScrollTo().performClick()
        compose.runOnIdle { assertEquals("zones", action) }
        compose.onNodeWithTag("menu_cartes_disponibilite")
            .assertTextContains("Dordogne · Pack disponible hors ligne").performScrollTo().performClick()
        compose.runOnIdle { assertEquals("packs", action) }
    }

    @Test fun accesClairs() = verifier(ThemeMode.LIGHT)
    @Test fun accesSombres() = verifier(ThemeMode.DARK)

    @Test fun sansDossierNiPackLeRaccourciExploreSansInventerDeParcelle() {
        ouvrir(ThemeMode.LIGHT)
        compose.onNodeWithText("Reprendre").assertDoesNotExist()
        compose.onNodeWithText("© IGN · 2024").assertDoesNotExist()
        compose.onNodeWithTag("menu_cartes_explorer").performClick()
        compose.runOnIdle { assertEquals("LIBRE", action) }
        compose.onNodeWithText("Choisir mes départements hors ligne").performScrollTo().performClick()
        compose.runOnIdle { assertEquals("packs", action) }
    }

    @Test fun pasDeMauvaisDossierPendantLaLecture() {
        ouvrir(ThemeMode.DARK, chargement = true)
        compose.onNodeWithTag("menu_cartes_explorer").assertIsNotEnabled()
        compose.onNodeWithTag("menu_cartes_reprise").assertDoesNotExist()
        compose.onNodeWithTag("menu_cartes_packs").assertIsEnabled()
    }
}
