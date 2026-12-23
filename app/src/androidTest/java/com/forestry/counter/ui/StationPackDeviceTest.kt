package com.forestry.counter.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forestry.counter.BuildConfig
import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.data.packs.*
import com.forestry.counter.domain.usecase.pack.PackInstallationStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Le fichier du banc est une archive signée réelle, fournie uniquement sur l'émulateur jetable. */
@RunWith(AndroidJUnit4::class)
class StationPackDeviceTest {
    @Test fun lectureDeLaGrille() = runBlocking {
        assumeTrue(BuildConfig.DEBUG && android.os.Build.MODEL.contains("sdk",true) &&
            InstrumentationRegistry.getArguments().getString("banc") == "station-lanmary")
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as ForestryCounterApplication
        val contract = AdministrativePackContract(BuildConfig.GSIE_PACK_PUBLIC_KEY_DER_BASE64)
        val store = PackInstallationStore(File(app.filesDir,"packs"))
        val signed = Json.decodeFromString(SignedManifestDto.serializer(),File(app.cacheDir,"station-signe.json").readText())
        val desc = contract.descriptor(signed.metadata(),null)
        assertEquals("department:24",desc.territoryId)
        assertEquals("24.1",desc.version)
        if (store.activePacks().none { it.id == desc.id && it.version == desc.version && it.checksum == desc.checksum }) {
            check(store.activePacks().none { it.id == desc.id })
            val source = File(app.cacheDir,"station-temoin.pack")
            contract.validateArtifact(source,desc)
            store.activate(desc,source)
        }
        val candidates = kotlinx.coroutines.withTimeout(15000) {
            app.parcelleRepository.getAllParcelles().first { rows -> rows.any { it.name == "23" } }
        }.filter { it.name == "23" }
        val grid = candidates.mapNotNull { StationGridSource(app).load(it) }.single { it.points.size == 255 }
        val points = grid.points
        assertEquals(listOf(129,154,138),points.take(3).map { it.altitude })
        assertEquals(6.107559,requireNotNull(points.first().slope),0.00001)
        assertEquals(337.91,requireNotNull(points.first().direction),0.01)
        assertEquals(7.6,requireNotNull(points[1].road),.06)
        assertNull(points[2].direction)
        assertEquals(249,points.count { it.insee == "24011" })
        assertEquals(255,points.count { it.ser?.startsWith("F15") == true })
        assertEquals(252,points.count { it.cover != null })
        assertEquals(37,points.count { (it.road ?: 100.0) < 20.0 })
        assertEquals(167,points.count { it.road != null })
        assertEquals(135.45,points.map { requireNotNull(it.altitude) }.average(),.005)
        assertTrue(points.all { it.guideReview })
        val codec = kotlinx.serialization.builtins.ListSerializer(com.forestry.counter.domain.model.station.StationPoint.serializer())
        File(app.cacheDir,"station-grille.json").writeText(Json.encodeToString(codec,points))
    }
}
