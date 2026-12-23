package com.forestry.counter.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forestry.counter.data.preferences.ThemeMode
import com.forestry.counter.domain.model.Parcelle
import com.forestry.counter.domain.model.Placette
import com.forestry.counter.domain.usecase.maps.ForestScopeChoice
import com.forestry.counter.domain.usecase.maps.ForestScopeKind
import com.forestry.counter.domain.usecase.maps.MapDataScope
import com.forestry.counter.presentation.screens.forestry.*
import com.forestry.counter.presentation.screens.forestry.cartes.AtlasCatalog
import com.forestry.counter.presentation.screens.forestry.cartes.AtlasPalette
import com.forestry.counter.presentation.screens.forestry.cartes.AtlasState
import com.forestry.counter.presentation.screens.forestry.cartes.Palette
import com.forestry.counter.presentation.theme.ForestryCounterTheme
import com.quintessences.geosylva.cartography.mapbox.MapFailureReason
import com.quintessences.geosylva.cartography.mapbox.MapRenderStatus
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Panneaux Compose isolés. Le parcours du satellite dans l'application est vérifié séparément. */
@RunWith(AndroidJUnit4::class)
class RechercheCarteUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var session: SearchSession
    private var chosen: MapDataScope? = null
    private var returned = false

    private fun open(dark: Boolean = false, large: Boolean = false) {
        val shape = InstrumentationRegistry.getInstrumentation().context.assets.open("journal-lanmary-23.geojson")
            .bufferedReader().use { it.readText() }
        val forest = ForestScopeChoice("f", "Forêt domaniale de Lanmary", ForestScopeKind.CANONICAL)
        val parcel = Parcelle("p","f","f","23",16.99,shape,null,null,null,null,null,null,null,null,null,null,4326,null)
        val plots = listOf(2,1).map { Placette("id$it","p","Placette $it","CIRCLE",null,500.0,null) }
        val data = searchForests(listOf(forest), listOf(parcel), plots, mapOf("f" to "Dordogne (24)"))
        session = SearchSession(data, AtlasState(AtlasCatalog(),null,false,dark))
        session.choose = { chosen = it }
        compose.setContent {
            CompositionLocalProvider(Palette provides AtlasPalette(dark),
                LocalDensity provides Density(LocalDensity.current.density, if (large) 1.35f else 1f)) {
                ForestryCounterTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                    Column(Modifier.width(320.dp).fillMaxHeight()) {
                        RechercheBar(session) { returned = true }
                        SearchSheet(session, null, Modifier.weight(1f), false)
                    }
                }
            }
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun entreeConserveLaRechercheAuLieuDeRevenirEnArriere() {
        open()
        val field = compose.onNodeWithTag("recherche_zone")
        field.performClick()
        field.performTextInput("Lanmary")
        field.performKeyInput { pressKey(Key.Enter) }
        compose.runOnIdle {
            assertFalse(returned)
            assertEquals("Lanmary",session.query)
        }
        compose.onNodeWithText("Ouvrir la parcelle 23").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(MapDataScope.Parcel("p"),chosen) }
    }

    @Test fun rechercheContinueEtSelectionDepuisUneForet() {
        open()
        val field = compose.onNodeWithTag("recherche_zone")
        field.performClick()
        for (lettre in "Lanmary") field.performTextInput(lettre.toString())
        compose.runOnIdle { assertEquals("Lanmary",session.query) }
        compose.onNodeWithContentDescription("Effacer la recherche").performClick()
        compose.runOnIdle { assertEquals("",session.query) }
        compose.runOnIdle {
            session.chosenForest = "f"
            session.query = "Forêt domaniale de Lanmary"
        }
        compose.runOnIdle { assertEquals("f",session.chosenForest) }
        field.performTextReplacement("23")
        compose.runOnIdle {
            assertEquals("23",session.query)
            assertNull(session.chosenForest)
        }
    }

    @Test fun rechercheAuClavierEtChoixDePlacetteEnTexteAgrandi() {
        open(dark=true,large=true)
        val field = compose.onNodeWithTag("recherche_zone")
        field.performClick()
        field.performTextInput("placette 2")
        field.performImeAction()
        compose.onNodeWithText("Placette 1").assertDoesNotExist()
        compose.onNodeWithText("Placette 2").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(MapDataScope.Plot("id2"),chosen) }
    }

    @Test fun erreurDeTuileConserveLaZoneEtPermetUneNouvelleTentative() {
        open()
        compose.runOnIdle {
            session.edit("23")
            session.onMapStatus(MapRenderStatus.Failed(MapFailureReason.TILE))
        }
        compose.onNodeWithText("Contour conservé").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(SearchBase.CONTOUR,session.base)
            assertNotNull(session.bounds)
        }
        compose.onNodeWithText("Réessayer").performClick()
        compose.runOnIdle {
            assertFalse(session.unavailable)
            assertEquals(SearchBase.SATELLITE,session.base)
            assertEquals("23",session.query)
        }
    }

    @Test fun rechercheVideNeProposeAucuneAutrePlacette() {
        open(dark=true)
        compose.runOnIdle { session.edit("placette 24") }
        compose.onNodeWithText("Placette 2").assertDoesNotExist()
        compose.onNodeWithText("Voir tous les dossiers").performClick()
        compose.onNodeWithText("Mes forêts").assertIsDisplayed()
        compose.runOnIdle { assertNull(chosen) }
    }
}
