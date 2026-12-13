package com.forestry.counter.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forestry.counter.R
import com.forestry.counter.data.local.CanonicalEssences
import com.forestry.counter.data.preferences.ThemeMode
import com.forestry.counter.domain.model.Essence
import com.forestry.counter.presentation.screens.forestry.EssenceSelectionSheet
import com.forestry.counter.presentation.screens.forestry.chargerPhotosEssences
import com.forestry.counter.presentation.screens.forestry.rechercherEssences
import com.forestry.counter.presentation.theme.ForestryCounterTheme
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Aucun accès au réseau ni aux relevés du technicien. */
@RunWith(AndroidJUnit4::class)
class EssenceSelectionFieldTest {
    @get:Rule val compose = createComposeRule()
    private val appareil = InstrumentationRegistry.getInstrumentation()
    private val contexte get() = appareil.targetContext
    private val catalogue = CanonicalEssences.ALL.sortedBy { it.name }

    @Test fun lesPhotosDuCatalogueSeDecodentEtLesTaxonsSontRetrouves() {
        val photos = runBlocking { chargerPhotosEssences(contexte.assets) }
        val codes = catalogue.map { it.code }.toSet()
        assertTrue(photos.keys.containsAll(listOf(
            "CH_SESSILE", "PIN_MARITIME", "HETRE_COMMUN", "DOUGLAS_VERT", "CHATAIGNIER", "EPICEA_COMMUN",
        )))
        for ((code, photo) in photos) {
            assertTrue(code, code in codes)
            val image = contexte.assets.open("photos-essences/${photo.fichier}").use {
                BitmapFactory.decodeStream(it)
            }
            try {
                assertTrue(code, image != null && image.width > 0 && image.height > 0)
            } finally { image?.recycle() }
            assertTrue(code, photo.auteur.isNotBlank() && photo.licence.isNotBlank())
            assertTrue(code, rechercherEssences(catalogue, photo.nomLatin, photos).any { it.code == code })
        }
        assertEquals("Quercus petraea", photos.getValue("CH_SESSILE").nomLatin)
        assertEquals("Populus × canadensis", photos.getValue("PEUPLIER_HYBR").nomLatin)
        assertEquals(
            setOf("PIN_NOIR_AUTR", "PIN_LARICIO", "PIN_SALZMANN"),
            rechercherEssences(catalogue, "Pinus nigra", photos).map { it.code }.toSet(),
        )
        assertEquals("PIN_LARICIO", rechercherEssences(catalogue, "corsicana", photos).single().code)
        assertEquals("PIN_SALZMANN", rechercherEssences(catalogue, "salzmannii", photos).single().code)
    }

    @Test fun choixDirectZoomCreditsEtFiltresEnClairEtSombre() {
        val theme = mutableStateOf(ThemeMode.LIGHT)
        val choix = mutableListOf<String>()
        compose.setContent {
            ForestryCounterTheme(themeMode = theme.value) {
                EssenceSelectionSheet(
                    title = stringResource(R.string.add_essence_title),
                    candidates = catalogue,
                    onDismiss = { error("Fermeture du sélecteur inattendue") },
                    onSelect = { choix.add(it) },
                )
            }
        }
        val loupe = contexte.getString(R.string.essence_field_zoom, "Chêne sessile")
        compose.waitUntil(15_000) {
            compose.onAllNodesWithContentDescription(loupe).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Quercus petraea").assertIsDisplayed()
        compose.onNodeWithText("Pinus pinaster").assertIsDisplayed()
        capture("clair")
        compose.onNodeWithContentDescription(loupe).performClick()
        compose.onNodeWithText(contexte.getString(R.string.essence_photo_source)).assertExists()
        capture("detail")
        compose.onNodeWithContentDescription(contexte.getString(R.string.close)).performClick()
        compose.runOnIdle {
            assertTrue(choix.isEmpty())
            theme.value = ThemeMode.DARK
        }
        capture("sombre")
        compose.onNodeWithContentDescription(contexte.getString(R.string.essence_photo_credits)).performClick()
        compose.onNodeWithText(contexte.getString(R.string.close)).performClick()
        compose.onNodeWithText(contexte.getString(R.string.essence_selection_conifers)).performClick()
        compose.onNodeWithTag("essence-carte-CH_SESSILE").assertDoesNotExist()
        compose.onNodeWithTag("essence-recherche").performTextInput("pinus pinaster")
        compose.onNodeWithTag("essence-carte-PIN_MARITIME").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf("PIN_MARITIME"), choix) }
    }

    @Test fun grandePoliceEtEssenceLocaleSansCliche() {
        val local = Essence("TEST_LOCAL", "Essence locale", "Feuillu", null)
        val choix = mutableListOf<String>()
        compose.setContent {
            val densite = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(densite.density, fontScale = 1.65f)) {
                ForestryCounterTheme {
                    EssenceSelectionSheet(
                        stringResource(R.string.deperis_species), candidates = listOf(local),
                        onDismiss = {}, onSelect = { choix.add(it) },
                    )
                }
            }
        }
        compose.onNodeWithTag("essence-grille").performScrollToKey(local.code)
        compose.onNodeWithTag("essence-carte-TEST_LOCAL").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf("TEST_LOCAL"), choix) }
    }

    private fun capture(nom: String) {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(600)
        appareil.waitForIdleSync()
        android.os.SystemClock.sleep(300)
        compose.waitForIdle()
        val image = checkNotNull(appareil.uiAutomation.takeScreenshot())
        try {
            File(contexte.cacheDir, "test-essences-$nom.png").outputStream().use {
                check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally { image.recycle() }
    }
}
