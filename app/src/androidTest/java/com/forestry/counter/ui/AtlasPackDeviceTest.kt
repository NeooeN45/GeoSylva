package com.forestry.counter.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forestry.counter.BuildConfig
import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.data.packs.*
import com.forestry.counter.domain.location.ParcelBounds
import com.forestry.counter.domain.usecase.pack.PackManager
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AtlasPackDeviceTest {
    @Test fun lanmary() = runBlocking {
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
        val window = ParcelBounds(.814, 45.235, .831, 45.249)
        val keys = pack.forestryLayerCounts.keys
        assertEquals(14, keys.size)
        val start = android.os.SystemClock.elapsedRealtime()
        val snapshot = store.readAtlas(pack, window, keys, true)
        println("Lanmary · " + snapshot.mapValues { it.value.items.size } + " · " +
            (android.os.SystemClock.elapsedRealtime() - start) + " ms")
        assertEquals(keys, snapshot.keys)
        snapshot.forEach { (key, layer) ->
            assertFalse(key, layer.limited)
            assertFalse(key, layer.failed)
            assertEquals(key, key == "eau", layer.items.isEmpty())
        }
        assertEquals(16.99, requireNotNull(snapshot.getValue("onf_parcels").items.single { it.name == "23" }.hectares), .02)
        assertTrue(snapshot.getValue("cadastre").items.any { it.name == "240110000E0273" })
        assertTrue(snapshot.getValue("relief").items.map { it.band }.distinct().size > 1)
        assertTrue(store.readAtlas(pack, window, setOf("onf_parcels"), false).isEmpty())
        assertTrue(store.readAtlas(pack.copy(version = "autre"), window, keys, true).isEmpty())
    }
}
