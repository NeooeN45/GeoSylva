package com.forestry.counter.ui

import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forestry.counter.BuildConfig
import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.domain.model.Foret
import com.forestry.counter.domain.model.Parcelle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Préparation facultative sur une copie jetable de l’émulateur. Ne remplace aucun dossier. */
@RunWith(AndroidJUnit4::class)
class MenuCartesDossierTest {
    @Test fun preparerLanmarySurEmulateurIsolé() {
        assumeTrue(BuildConfig.DEBUG && Build.HARDWARE.startsWith("ranchu") &&
            InstrumentationRegistry.getArguments().getString("menuCartes") == "copie-ephemere")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext.applicationContext as ForestryCounterApplication
        val geojson = instrumentation.context.assets.open("journal-lanmary-23.geojson")
            .bufferedReader().use { it.readText() }
        runBlocking {
            val droits = app.businessReadAccess.capture()
            assertNull(droits.accountId)
            val forets = app.foretRepository.getAll().first()
            val parcelles = app.parcelleRepository.getAllParcelles().first()
            check(forets.all { it.nom == "Exemple" } && parcelles.size <= 1)
            val foret = Foret("test-menu-lanmary", "Forêt de Lanmary", "Démonstration",
                null, null, null, null, null, null, "24", null)
            val parcelle = Parcelle("test-menu-23", foret.foretId, foret.foretId, "23", 16.9892159, geojson,
                null, null, null, null, null, null, null, null, null, null, 4326, null)
            check(parcelles.none { it.id == parcelle.id } && forets.none { it.foretId == foret.foretId })
            app.foretRepository.insert(foret)
            app.parcelleRepository.insertParcelle(parcelle)
            assertTrue(app.businessReadAccess.canReadParcelle(parcelle.id))
            assertEquals(parcelles.size + 1, app.parcelleRepository.getAllParcelles().first().size)
            assertEquals(forets.size + 1, app.foretRepository.getAll().first().size)
        }
    }
}
