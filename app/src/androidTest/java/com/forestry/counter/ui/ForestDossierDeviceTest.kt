package com.forestry.counter.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forestry.counter.BuildConfig
import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.data.repository.ForestAttachments
import com.forestry.counter.presentation.screens.forestry.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Réservé à la copie jetable du dossier de démonstration. Ne modifie aucune forêt. */
@RunWith(AndroidJUnit4::class)
class ForestDossierDeviceTest {
    private fun demo() : ForestryCounterApplication {
        assumeTrue(BuildConfig.DEBUG && (BuildConfig.GSIE_API_BASE_URL.isBlank() ||
            BuildConfig.GSIE_API_BASE_URL == "http://127.0.0.1:18764/") &&
            InstrumentationRegistry.getArguments().getString("banc") == "lanmary-ephemere" &&
            android.os.Build.MODEL.contains("sdk", true))
        return InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as ForestryCounterApplication
    }

    private suspend fun dossier(app: ForestryCounterApplication): ForestDetailUiState.Success = withTimeout(45000L) {
        val forest = app.foretRepository.getAll().first { it.isNotEmpty() }.single { it.nom == "Forêt domaniale de Lanmary" }
        val parcels = app.parcelleRepository.getParcellesByForest(forest.foretId).first()
        ForestDetailUiState.Success(forest, parcels, app.businessReadAccess.capture())
    }

    @Test fun lanmaryEtDocuments() {
        val app = demo()
        runBlocking {
            val item = dossier(app)
            val snapshot = withTimeout(45000L) { app.observeForestDossier(item).first() }
            val parcel = snapshot.parcels.single().parcel
            assertEquals("23", parcel.name)
            assertEquals("16,99", snapshot.area.forestArea())
            assertEquals(2, snapshot.plots)
            val survey = snapshot.openSurveys.single()
            println("Relevé de démonstration : " + survey.title + " " + survey.status + " · " + survey.stemCount)
            assertEquals("en pause", survey.status)
            val sheet = forestPdf(item.foret, snapshot, null)
            val plan = forestPdf(item.foret, snapshot, parcel)
            for ((file, bytes) in listOf("foret" to sheet, "parcelle" to plan)) {
                assertEquals("application/pdf", ForestAttachments.documentType(bytes))
                java.io.File(app.cacheDir, "preuve-$file.pdf").writeBytes(bytes)
            }
            assertEquals("795 ha", snapshot.management?.area)
        }
    }

    @Test fun rattachementEtRelectureSurCopieJetable() {
        val app = demo()
        runBlocking {
            val item = dossier(app)
            val store = ForestAttachments(app.database, app.businessReadAccess, requireNotNull(item.accessSnapshot), item.foret)
            val snapshot = withTimeout(45000L) { app.observeForestDossier(item).first() }
            val original = store.contents().first
            val blob = forestPdf(item.foret, snapshot, null) + ByteArray(150000) { 32 }
            store.attach("Fiche témoin.pdf", blob)
            val reread = ForestAttachments(app.database, app.businessReadAccess, requireNotNull(item.accessSnapshot), item.foret)
            val row = (reread.contents().first - original.toSet()).single()
            assertArrayEquals(blob, reread.read(row))
            assertTrue(runCatching { reread.attach("Doublon.pdf", blob) }.exceptionOrNull() is ForestAttachments.DuplicateDocument)
            assertTrue(runCatching { reread.read(row.copy(targetId = "autre")) }.isFailure)
            assertTrue(runCatching { reread.read(row.copy(ownerKey = "autre")) }.isFailure)
            assertTrue(runCatching { reread.read(row.copy(sha256 = "absent")) }.isFailure)
        }
    }
}
