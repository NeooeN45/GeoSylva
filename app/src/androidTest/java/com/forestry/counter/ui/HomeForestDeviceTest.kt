package com.forestry.counter.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forestry.counter.BuildConfig
import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.data.packs.*
import com.forestry.counter.domain.usecase.pack.PackManager
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeForestDeviceTest {
    @Test fun fondSelonLesDossiers() = runBlocking {
        Assume.assumeTrue(BuildConfig.DEBUG && BuildConfig.GSIE_API_BASE_URL == "http://127.0.0.1:18764/" &&
            InstrumentationRegistry.getArguments().getString("banc") == "lanmary" &&
            android.os.Build.MODEL.contains("sdk", true))
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as ForestryCounterApplication
        val state = withTimeout(75_000) {
            PackManager.getInstance(app).packState.first { packs -> packs.activePacks.any { it.territoryId == "department:24" } }
        }
        val pack = state.activePacks.single {
            it.territoryId == "department:24" && it.version == "24.1"
        }
        val store = OfflineForestryLayerStore(app)
        val forests = withTimeout(20_000) { app.foretRepository.getAll().first { it.size == 3 } }
        val parcels = withTimeout(20_000) { app.parcelleRepository.getAllParcelles().first { it.isNotEmpty() } }
        val actual = homeForestDossiers(forests, parcels)
        val start = android.os.SystemClock.elapsedRealtime()
        val coverage = store.homeForestCoverage(actual, listOf(pack))
        println("Accueil · surfaces des dossiers en hectares " +
            coverage.squareMetres.mapValues { it.value / 10000.0 } + " · " +
            (android.os.SystemClock.elapsedRealtime() - start) + " ms")
        assertEquals(HomeForestType.MIXTE, coverage.dominant)
        // Les contours sauvegardés peuvent être issus d’une autre édition. Reproduire aussi
        // le calcul indépendant PROJ + GEOS sur les géométries exactes de l’édition de référence.
        val reference = listOf("Lanmary" to "F17273I", "Bessède" to "F17305O").map { (name, id) ->
            val feature = store.searchForests(name).features.single { it.sourceFeatureId == id }
            HomeForestDossier(id, feature.geometryGeoJson, emptyMap())
        }
        val published = store.homeForestCoverage(reference, listOf(pack))
        println("Accueil · contours publics de référence en hectares " +
            published.squareMetres.mapValues { it.value / 10000.0 })
        assertEquals(coverage.dominant, published.dominant)
        fun checkArea(type: HomeForestType, hectares: Double) =
            assertEquals(hectares, published.squareMetres.getValue(type) / 10000.0, .05)
        checkArea(HomeForestType.MIXTE, 293.4634)
        checkArea(HomeForestType.RESINEUX, 278.2987)
        checkArea(HomeForestType.FEUILLUS, 231.8831)
        val bessede = forests.filter { it.nom.contains("Bessède") }
        val one = store.homeForestCoverage(homeForestDossiers(bessede, parcels), listOf(pack))
        println("Accueil · Bessède seule " + one.dominant)
        assertEquals(HomeForestType.FEUILLUS, one.dominant)
        assertNull(store.homeForestCoverage(actual, emptyList()).dominant)
        assertNull(store.homeForestCoverage(emptyList(), listOf(pack)).dominant)
        assertNull(store.homeForestCoverage(actual, listOf(pack.copy(version = "0"))).dominant)
    }
}
