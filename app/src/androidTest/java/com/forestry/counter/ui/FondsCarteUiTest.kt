package com.forestry.counter.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.forestry.counter.data.packs.*
import com.forestry.counter.data.preferences.ThemeMode
import com.forestry.counter.domain.model.pack.*
import com.forestry.counter.presentation.screens.forestry.*
import com.forestry.counter.presentation.theme.ForestryCounterTheme
import com.mapbox.geojson.Point
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Cas reproductibles du composant. Le rendu des tuiles est vérifié séparément sur la carte réelle. */
@RunWith(AndroidJUnit4::class)
class FondsCarteUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val session = SessionFonds(libre = false)
    private val exemple = GeoPackDescriptor("fr-department-24",PackLevel.DEPARTEMENTAL,"Dordogne","24",
        version = "24.1",buildDate = "2026-12",sizeKb = 1,status = PackStatus.INSTALLED,
        features = PackFeatures(),forestryLayerCounts = atlasKeys.associateWith { 1 })
    private val cache = CacheFonds().apply {
        tropLoin = false
        couverture = CouvertureDuPack.COMPLETE
        couches = atlasKeys.associateWith {
            if (it == "eau") AtlasLayer()
            else AtlasLayer(listOf(AtlasItem(Point.fromLngLat(.8,45.2))),credit = "Essai · 2026-09-01 · Exemple")
        }
    }

    private fun ouvrir(sansPack: Boolean = false, nuit: Boolean = false, agrandi: Boolean = false) {
        session.afficher(PanneauFonds.FONDS)
        val carte = DonneesFonds(session,exemple.takeUnless { sansPack },false,!sansPack,cache)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, if (agrandi) 1.35f else 1f)) {
                ForestryCounterTheme(themeMode = if (nuit) ThemeMode.DARK else ThemeMode.LIGHT) {
                    Box(Modifier.width(320.dp).height(480.dp)) {
                        PanneauDeCarte(carte,null,Modifier.fillMaxWidth().heightIn(max = 470.dp),null,{},null)
                    }
                }
            }
        }
    }

    @Test fun saisieContinueEtEffacementDuChampDesLieux() {
        ouvrir()
        compose.runOnIdle { session.afficher(PanneauFonds.LIEUX) }
        val champ = compose.onNodeWithContentDescription("Rechercher un lieu-dit")
        champ.performScrollTo().performClick()
        for (lettre in "Lanmary") champ.performTextInput(lettre.toString())
        compose.runOnIdle { assertEquals("Lanmary",session.lieuRecherche) }
        champ.performTextReplacement("Forêt domaniale de Lanmary")
        compose.runOnIdle { assertEquals("Forêt domaniale de Lanmary",session.lieuRecherche) }
        compose.onNodeWithContentDescription("Effacer la recherche").performClick()
        compose.runOnIdle { assertEquals("",session.lieuRecherche) }
    }

    @Test fun coucheChoisieMaisIndisponibleResteCocheeTantQueLeTechnicienNeLaRetirePas() {
        cache.tropLoin = true
        ouvrir()
        val routes = compose.onNodeWithContentDescription("Routes et chemins")
        routes.performScrollTo().assertIsOn().assertIsEnabled()
        compose.runOnIdle { cache.tropLoin = false }
        routes.assertIsOn()
        compose.runOnIdle { cache.tropLoin = true }
        routes.assertIsOn().performClick()
        routes.assertIsOff().assertIsNotEnabled()
        compose.runOnIdle { cache.tropLoin = false }
        routes.assertIsOff().assertIsEnabled()
    }

    @Test fun leChargementDesTroisCouchesNeDeplacePasLesFondsSousLeDoigt() {
        val lues = cache.couches
        cache.couches = emptyMap()
        session.choix = session.choix.basculer("relief",atlasKeys)
        session.afficher(PanneauFonds.FONDS)
        val carte = DonneesFonds(session,exemple,false,true,cache)
        compose.setContent {
            ForestryCounterTheme(themeMode = ThemeMode.LIGHT) {
                Box(Modifier.fillMaxSize(),contentAlignment = androidx.compose.ui.Alignment.BottomCenter) {
                    PanneauDeCarte(carte,null,Modifier.fillMaxWidth().heightIn(max = 540.dp),null,{},null)
                }
            }
        }
        val contours = compose.onNodeWithText("Contours")
        val avant = contours.getUnclippedBoundsInRoot().top.value
        compose.runOnIdle { cache.couches = lues }
        val apres = contours.getUnclippedBoundsInRoot().top.value
        assertEquals("Le bouton Contours ne doit pas se déplacer pendant la lecture du pack",avant,apres,1f)
        // Le même troisième choix reste accessible au filtre pendant le rechargement.
        compose.runOnIdle { cache.couches = emptyMap() }
        compose.onNodeWithText("Voir les 3 couches choisies").performScrollTo().performClick()
        compose.onNodeWithText("3 couches").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Routes et chemins").performScrollTo().assertIsOn().performClick()
        compose.onNodeWithText("2 couches").performScrollTo().assertIsDisplayed()
        compose.runOnIdle {
            cache.couches = lues
            assertEquals(setOf("cadastre","relief"),carte.visibles)
        }
    }

    @Test fun lesTroisAccesAuxCartesRestentLisiblesAvecPeuDeHauteur() {
        var mode: CarteMode? = null
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density,1.35f)) {
                ForestryCounterTheme(themeMode = ThemeMode.LIGHT) {
                    MenuCartes(
                        onSelectMode = { mode = it }, onPacks = {}, onLocate = {}, onResume = {},
                        modifier = Modifier.width(360.dp).height(280.dp),
                    )
                }
            }
        }
        for ((titre,choix) in listOf("Parcelles et couches" to CarteMode.MAPS,
            "Recherche sur carte" to CarteMode.RECHERCHE, "Carte libre" to CarteMode.LIBRE)) {
            compose.onNodeWithTag("menu_cartes_${choix.name}").assertTextContains(titre)
                .performScrollTo().assertIsDisplayed().performClick()
            compose.runOnIdle { assertEquals(choix,mode) }
        }
    }

    @Test fun sansPackNiReseauConserveUniquementLeContour() {
        ouvrir(sansPack = true, nuit = true, agrandi = true)
        compose.onNodeWithTag("fond_NEUTRE").assertIsSelected()
        compose.onNodeWithTag("fond_TERRAIN").assertIsNotEnabled()
        compose.onNodeWithTag("fond_SATELLITE").assertIsNotEnabled()
        compose.onNodeWithTag("fond_ORTHO").assertIsNotEnabled()
        compose.onNodeWithText("Voir la carte").assertIsDisplayed().performClick()
        compose.runOnIdle { assertNull(session.panneau) }
    }

    @Test fun passerParLeCatalogueEtModifierLopaciteAvecUneGrandePolice() {
        ouvrir(nuit = true,agrandi = true)
        compose.onNodeWithText("Tout voir").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Rechercher une couche").performTextReplacement("pentes")
        compose.onNodeWithText("Pentes").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Pentes").performScrollTo().performClick()
        compose.onNodeWithTag("opacite_relief").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(.62f) }
        compose.runOnIdle {
            assertEquals(.62f,session.choix.couches.alpha("relief"),.0001f)
            assertTrue("relief" in session.choix.couches.active)
        }
        compose.onNodeWithContentDescription("Rétablir l’opacité").performClick()
        compose.runOnIdle { assertEquals(.46f,session.choix.couches.alpha("relief"),.0001f) }
    }

    @Test fun pasDeParcellaireRestreintEtAucuneDonneeHydrographiqueDansLaZone() {
        ouvrir()
        compose.onNodeWithText("Tout voir").performScrollTo().performClick()
        val champ = compose.onNodeWithContentDescription("Rechercher une couche")
        champ.performTextReplacement("ONF")
        compose.onNodeWithText("Aucune couche trouvée.").performScrollTo().assertIsDisplayed()
        champ.performScrollTo().performTextReplacement("cours")
        compose.onNodeWithText("Aucune donnée ici").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Cours d’eau").assertIsNotEnabled()
    }

    @Test fun lesChoixRestentActifsApresUnAllerRetourDansLaLegende() {
        ouvrir()
        compose.onNodeWithTag("fond_TERRAIN").performClick()
        compose.onNodeWithText("Légende").performClick()
        compose.onNodeWithText("Légende et sources").assertIsDisplayed()
        compose.onNodeWithContentDescription("Retour").performClick()
        compose.onNodeWithTag("fond_TERRAIN").assertIsSelected()
        compose.runOnIdle { assertEquals(setOf("cadastre","routes"),session.choix.couches.visible) }
    }
}
