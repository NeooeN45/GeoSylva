package com.forestry.counter.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forestry.counter.BuildConfig
import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.data.packs.HomeForestType
import com.forestry.counter.data.packs.OfflineForestryLayerStore
import com.forestry.counter.data.preferences.ThemeMode
import com.forestry.counter.domain.model.Parcelle
import com.forestry.counter.domain.repository.ForetRepository
import com.forestry.counter.domain.repository.ParcelleRepository
import com.forestry.counter.domain.usecase.pack.PackManager
import com.forestry.counter.presentation.screens.home.HomeScreen
import com.forestry.counter.presentation.screens.home.HomeViewModel
import com.forestry.counter.presentation.screens.home.homeBackground
import com.forestry.counter.presentation.theme.ForestryCounterTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assume
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Change la liste visible en mémoire. Aucun ajout, renommage ou retrait dans la base de l'appareil. */
@RunWith(AndroidJUnit4::class)
class HomeForestSelectionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun successionDesPeuplements() {
        Assume.assumeTrue(BuildConfig.DEBUG && BuildConfig.GSIE_API_BASE_URL == "http://127.0.0.1:18764/" &&
            InstrumentationRegistry.getArguments().getString("banc") == "lanmary" &&
            android.os.Build.MODEL.contains("sdk", true))
        val app = compose.activity.application as ForestryCounterApplication
        val forests = runBlocking {
            withTimeout(75_000) {
                PackManager.getInstance(app).packState.first { s -> s.activePacks.any { it.territoryId == "department:24" } }
                app.foretRepository.getAll().first { it.size == 3 }
            }
        }
        val single = forests.single { it.nom.contains("Bessède") }
        val biron = runBlocking {
            OfflineForestryLayerStore(app).searchForests("Biron").features.single { it.sourceFeatureId == "F31259G" }
        }
        val selection = MutableStateFlow(listOf(single))
        val visible = object : ForetRepository by app.foretRepository {
            override fun getAll() = selection
        }
        val noPlots = object : ParcelleRepository by app.parcelleRepository {
            override fun getAllParcelles() = flowOf(emptyList<Parcelle>())
        }
        val models = ViewModelStore()
        val model = compose.runOnIdle {
            HomeViewModel(visible, noPlots, app::homeBackground).also { models.put("accueil", it) }
        }
        try {
            compose.setContent {
                ForestryCounterTheme(themeMode = ThemeMode.LIGHT) {
                    HomeScreen(model, {}, {}, {})
                }
            }
            fun verify(type: HomeForestType?, tag: String) {
                compose.waitUntil(60_000) { model.background.value.let { it.enabled && it.uri == null && it.type == type } }
                android.os.SystemClock.sleep(900)
                captureCubage(compose, "accueil-" + tag)
                println("Accueil · sélection en mémoire · " + tag)
            }
            verify(HomeForestType.FEUILLUS, "feuillus")
            selection.value = listOf(single.copy(foretId = "essai-biron", nom = requireNotNull(biron.name),
                shape = biron.geometryGeoJson, sourceForestId = biron.sourceFeatureId))
            verify(HomeForestType.RESINEUX, "resineux")
            selection.value = forests
            verify(HomeForestType.MIXTE, "mixte")
            selection.value = listOf(single.copy(shape = null))
            verify(null, "indetermine")
        } finally {
            compose.runOnIdle { models.clear() }
        }
    }
}
