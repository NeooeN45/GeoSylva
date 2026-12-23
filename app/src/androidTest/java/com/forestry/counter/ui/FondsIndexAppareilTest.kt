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
/** Sur le pack complet du banc uniquement. Le dernier bloc est au-delà de l'ancienne limite. */
class FondsIndexAppareilTest {
    @Test fun tousLesLieuxDitsSontLusPuisLanmaryEstLocalise() = runBlocking {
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
        val index = requireNotNull(store.listerLieux(pack))
        assertFalse(index.partiel)
        assertEquals(48_106, index.noms.size)
        assertEquals("LES CLAUDS",index.noms.last().nom)
        assertEquals(502436L,index.noms.last().bloc)
        val resultats = requireNotNull(store.chercherLieux(pack,index,"lanmary"))
        assertEquals(5,resultats.size)
        assertTrue(resultats.all { it.point.longitude() in 0.78..0.86 && it.point.latitude() in 45.22..45.27 })
        val chateau = requireNotNull(store.chercherLieux(pack,index,"Lanmary château"))
        assertEquals("CHATEAU DE LANMARY",chateau.single().nom)
        assertNull(store.chercherLieux(pack.copy(version = "autre"),index,"Lanmary"))
        println("Lieux-dits · " + index.noms.size + " entrées · Lanmary · " + resultats.size + " lieux")
    }
}
