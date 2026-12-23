package com.forestry.counter.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.forestry.counter.R
import com.forestry.counter.data.preferences.ThemeMode
import com.forestry.counter.domain.model.Parcelle
import com.forestry.counter.presentation.screens.forestry.*
import com.forestry.counter.presentation.theme.ForestryCounterTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ParcelInfoUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val source = Parcelle(
        id = "23", forestId = "foret", name = "23", surfaceHa = 16.989215942382813,
        shape = "libellé", geometrieIgnWkt = "POLYGON ((0.82 45.24,0.83 45.24,0.83 45.25,0.82 45.25,0.82 45.24))",
        srid = 4326, slopePct = 9.2, altitudeM = 156.0, aspect = "Est", access = null, samplingMode = null,
        tolerancePct = null, remarks = null, objectifType = null, objectifVal = null, sampleAreaM2 = null,
        targetSpeciesCsv = null, nomCommune = "Antonne-et-Trigonant", sectionCadastrale = "0E",
        numeroCadastral = "0273", source = "Référence de test",
    )
    private var saved: Parcelle? = null
    private var dismissed = false
    private fun open(parcel: Parcelle = source, scale: Float = 1f, dark: Boolean = false) {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                ForestryCounterTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                    ParcelInfoDialog(parcel, null, "Forêt de test", PlotSummary(2, 1), false, false,
                        null, { dismissed = true }, save = { saved = it })
                }
            }
        }
        compose.waitUntil(20_000) {
            compose.onAllNodesWithTag("infos_fiche").fetchSemanticsNodes().isNotEmpty() &&
                compose.onAllNodesWithTag("infos_chargement").fetchSemanticsNodes().isEmpty()
        }
    }

    private fun node(tag: String) = compose.onNodeWithTag("infos_" + tag)
    private fun go(tag: String) = node(tag).performScrollTo().performClick()
    private fun save() = compose.onNodeWithText(compose.activity.getString(R.string.save))

    @Test fun surface_manquante_pre_remplie_et_retour_au_contour_sans_ecraser_le_dossier() {
        val parcel = source.copy(surfaceHa = null)
        open(parcel)
        go("FIELD")
        val surface = node("surface").performScrollTo()
        val text = surface.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text
        assertTrue((parcelDecimal(text) ?: 0.0) > 0.0)
        surface.performTextReplacement("99")
        compose.onNodeWithText(compose.activity.getString(R.string.parcel_info_restore, text))
            .performScrollTo().performClick()
        surface.assertTextContains(text)
        save().performClick()
        compose.runOnIdle { assertEquals(parcel, saved) }
    }

    @Test fun onglets_et_correction_conservent_surface_et_geometrie() {
        open()
        go("DATA")
        go("CADASTRE")
        compose.onNodeWithText("0E · 0273").assertIsDisplayed()
        node("retour").performClick()
        node("FIELD").performClick()
        node("pente").performTextReplacement("-8")
        save().assertIsNotEnabled()
        node("pente").performTextReplacement("8,6")
        node("remarques").performScrollTo().performTextReplacement("Terrain")
        node("OVERVIEW").performClick()
        go("DATA")
        node("FIELD").performClick()
        node("pente").assertTextContains("8,6")
        save().assertIsEnabled().performClick()
        compose.runOnIdle {
            assertEquals(source.copy(slopePct = 8.6, remarks = "Terrain"), saved)
            assertFalse(dismissed)
        }
    }

    @Test fun sans_contour_en_sombre_saisie_agrandie_et_annulation() {
        open(source.copy(geometrieIgnWkt = null, altitudeM = null, aspect = null, slopePct = null), 1.35f, true)
        go("RELIEF")
        compose.onNodeWithText(compose.activity.getString(R.string.parcel_info_terrain_absent)).assertExists()
        node("FIELD").performClick()
        node("altitude").performScrollTo().performTextReplacement("-2,5")
        save().assertIsEnabled()
        node("tolerance").performScrollTo().performTextReplacement("125")
        save().assertIsNotEnabled()
        compose.onNodeWithText(compose.activity.getString(R.string.cancel)).assertIsDisplayed().performClick()
        compose.runOnIdle { assertNull(saved); assertTrue(dismissed) }
    }

    @Test fun chemins_des_rubriques_sans_pack_cadastral() {
        open()
        for (page in listOf("VEGETATION", "ACCESS", "NATURE", "SOURCES")) {
            go(page)
            node("retour").assertHasClickAction().performClick()
        }
        node("OVERVIEW").performClick()
        go("vignette")
        compose.onNodeWithTag("parcelles_donnees_contour").performScrollTo().performClick()
        node("contour").performScrollTo().assertTextContains(requireNotNull(source.geometrieIgnWkt))
        node("fermer").performClick()
        compose.runOnIdle { assertTrue(dismissed); assertNull(saved) }
    }
}
