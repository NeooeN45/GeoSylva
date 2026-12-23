package com.forestry.counter.ui

import android.os.Build
import android.provider.Settings
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forestry.counter.BuildConfig
import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.data.packs.OfflineForestryLayerStore
import com.forestry.counter.data.packs.ParcelInfoSource
import com.forestry.counter.domain.location.ParcelBounds
import com.forestry.counter.domain.location.ParcelCoordinate
import com.forestry.counter.domain.location.ParcelGeometry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume
import org.junit.Test
import org.junit.runner.RunWith

/** Lecture seule sur le banc équipé de l’édition signée 24.1. */
@RunWith(AndroidJUnit4::class)
class DordogneCoverageTest {
    @Test fun communesHorsLigne() {
        Assume.assumeTrue(BuildConfig.DEBUG && BuildConfig.GSIE_API_BASE_URL == "http://127.0.0.1:18764/" &&
            Build.MODEL.contains("sdk", true) && InstrumentationRegistry.getArguments().getString("banc") == "lanmary")
        val run = InstrumentationRegistry.getInstrumentation()
        val app = run.targetContext.applicationContext as ForestryCounterApplication
        assertEquals(1, Settings.Global.getInt(app.contentResolver, Settings.Global.AIRPLANE_MODE_ON))
        val points = run.context.assets.open("dordogne-24.1.csv").bufferedReader().use { it.readLines().drop(1) }
        assertEquals(503, points.size)
        val store = OfflineForestryLayerStore(app)
        val codes = mutableSetOf<String>()
        val conflits = mutableSetOf<String>()
        runBlocking {
            val temoin = app.parcelleRepository.getAllParcelles().first().first { it.name == "23" }
            for (line in points) {
                val (idu, lon, lat, refs) = line.split(';')
                val code = idu.take(5)
                assertTrue(code, codes.add(code))
                val x = lon.toDouble()
                val y = lat.toDouble()
                val result = store.loadParcels(ParcelBounds(x, y, x, y), "cadastre")
                assertTrue(idu, result.layerAvailable && !result.truncated)
                val matches = result.features.filter {
                    ParcelGeometry.fromGeoJson(it.geometryGeoJson).contains(ParcelCoordinate(x, y))
                }
                assertEquals(idu, refs.split(',').sorted(), matches.map { it.sourceFeatureId }.sorted())
                val target = matches.single { it.sourceFeatureId == idu }
                assertEquals(idu, "24.1", target.packVersion)
                if (matches.size > 1) {
                    conflits += code
                    // Réutiliser uniquement la structure du dossier. Aucune écriture.
                    val exemple = temoin.copy(shape = target.geometryGeoJson, srid = 4326, geometrieIgnWkt = null)
                    val info = ParcelInfoSource(app).load(exemple, false)
                    assertFalse(idu, info.failed)
                    assertTrue(idu, info.cadastre.items.mapNotNull { it.insee }.distinct().size > 1)
                    assertNull(idu, info.locality)
                }
                if (codes.size % 50 == 0) println("Dordogne · témoins contrôlés = " + codes.size)
            }
        }
        assertEquals(setOf("24060", "24326"), conflits)
        println("Dordogne · communes=" + codes.size + " · conflits confirmés sans attribution=" + conflits.size)
    }
}
