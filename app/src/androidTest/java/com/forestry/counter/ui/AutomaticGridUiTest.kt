package com.forestry.counter.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forestry.counter.data.preferences.PlotMarkerColor
import com.forestry.counter.data.preferences.ThemeMode
import com.forestry.counter.domain.location.ParcelGeometry
import com.forestry.counter.domain.location.PlotOutsidePreview
import com.forestry.counter.presentation.components.PlotMarkerEditor
import com.forestry.counter.presentation.screens.forestry.*
import com.forestry.counter.presentation.theme.ForestryCounterTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Les panneaux restent utilisables sans charger de fond de carte ni ouvrir de dossier réel. */
@RunWith(AndroidJUnit4::class)
class AutomaticGridUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val source by lazy {
        val raw = InstrumentationRegistry.getInstrumentation().context.assets.open("journal-lanmary-23.geojson")
            .bufferedReader().use { it.readText() }
        CreatePlacetteFormState(scope = PlotScope.AUTOMATIC_GRID, firstNumber = 3L,
            geometry = ParcelGeometry.fromGeoJson(raw), isLoading = false,
            sizeMeasure = FootprintSizeMeasure.AREA).previewGrid()
    }
    private val choice = mutableStateOf<Boolean?>(null)
    private var selected: String? = null
    private var confirmed: Boolean? = null
    private var next: GridPage? = null

    private fun open(page: GridPage, mode: ThemeMode, scale: Float) {
        val plan = source
        val markers = PlotMarkerEditor(PlotMarkerColor.SAGE, null, false, false, {}, {})
        val action = GridActions(open = { next = it }, back = {}, detail = { selected = it }, toggle = {},
            edit = {}, mesh = {}, decision = { choice.value = it }, restore = {}, apply = {},
            review = { confirmed = choice.value }, save = { fail("Aucune création dans cet écran") }, retry = {})
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                ForestryCounterTheme(themeMode = mode) {
                    Box(Modifier.size(320.dp, 420.dp)) {
                        GridSheet(page, GridPage.PLAN, plan, null, PlotOutsidePreview.NotRequested,
                            PlotParameterDraft.from(plan), plan.cellAreaInput, choice.value, "", {},
                            true, {}, markers, gridTheme(), action, false)
                    }
                }
            }
        }
    }

    @Test fun les_bordures_exigent_un_choix_explicite_et_reversible() {
        open(GridPage.BOUNDARY, ThemeMode.LIGHT, 1f)
        compose.onNodeWithText("Valider le choix").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Examiner la placette 5").performClick()
        compose.runOnIdle { assertEquals(source.pointIds[2], selected) }
        compose.onNodeWithText("Les exclure").performScrollTo().performClick()
        compose.onNodeWithText("Valider · 12 placettes").assertIsEnabled()
        compose.onNodeWithText("Les conserver").performScrollTo().performClick()
        compose.onNodeWithText("Valider · 16 placettes").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(false, confirmed) }
    }

    @Test fun en_gros_caracteres_les_reglages_defilent_et_la_confirmation_reste_visible() {
        open(GridPage.PLAN, ThemeMode.DARK, 1.35f)
        compose.onNodeWithText("Maille").performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(GridPage.MESH, next) }
        compose.onNodeWithText("Placette").performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(GridPage.SHAPE, next) }
        compose.onNodeWithText("Vérifier les 4 bordures").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(GridPage.BOUNDARY, next) }
    }
}
