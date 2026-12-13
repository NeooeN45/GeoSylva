package com.forestry.counter.data.local

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forestry.counter.data.local.entity.EssenceEntity
import com.forestry.counter.data.mapper.toParcelleEntity
import com.forestry.counter.data.mapper.toPlacetteEntity
import com.forestry.counter.data.repository.DeperisRepository
import com.forestry.counter.data.sync.hierarchy.BusinessReadAccess
import com.forestry.counter.domain.diagnostic.Deperis
import com.forestry.counter.domain.diagnostic.CrownPosition
import com.forestry.counter.domain.diagnostic.DeperisSeal
import com.forestry.counter.domain.diagnostic.deperisDigest
import com.forestry.counter.domain.usecase.export.DeperisPdf
import com.forestry.counter.domain.diagnostic.DeperisCriterion
import com.forestry.counter.domain.diagnostic.DeperisGrade
import com.forestry.counter.domain.model.Parcelle
import com.forestry.counter.domain.model.Placette
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Base de test éphémère, sans relevé de martelage ni connexion à un serveur. */
@RunWith(AndroidJUnit4::class)
class DeperisRoomTest {
    private val identity = BusinessReadIdentityFixture()
    private lateinit var db: ForestryDatabase
    private lateinit var policy: BusinessReadAccess
    private val visit = UUID.randomUUID().toString()
    private val repository get() = DeperisRepository(db, policy, "P", "W")

    @Before fun init() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext, ForestryDatabase::class.java,
        ).build()
        policy = BusinessReadAccess(identity, db.parcelSyncDao())
        val parcel = Parcelle("P", null, name = "Test", surfaceHa = 1.0, shape = null, slopePct = null,
            aspect = null, access = null, altitudeM = null, objectifType = null, objectifVal = null,
            tolerancePct = null, samplingMode = null, sampleAreaM2 = null, targetSpeciesCsv = null,
            srid = null, remarks = null)
        db.parcelleDao().insertParcelle(parcel.toParcelleEntity())
        db.placetteDao().insertNewPlacettes(listOf("W", "Z").map {
            Placette(it, "P", "Test", "CIRC", 10.0, 314.159, null).toPlacetteEntity()
        })
        db.essenceDao().insertEssence(EssenceEntity("CH", "Chêne", "Feuillu", null, null))
        db.essenceDao().insertEssence(EssenceEntity("PIN", "Pin", "Résineux", null, null))
        Unit
    }

    @After fun close() = db.close()

    @Test fun clotureIsoleePositionIndividuelleEtPdfPagine() = runBlocking {
        withTimeout(40_000L) {
            val state = repository.survey.first()
            val access = requireNotNull(state.access)
            val oak = state.species.single { it.code == "CH" }
            val fix = CrownPosition(0.82, 45.24, 4.0, System.currentTimeMillis())
            repository.record(access, visit, "A01", oak, 1, 0, position = fix)
            val old = repository.survey.first().records
            repository.record(access, visit, "A02", oak, 3, 3)
            val stale = DeperisSeal(visit, state.scope, System.currentTimeMillis(), deperisDigest(state.scope, old))
            assertTrue(runCatching { repository.verifiedVisit(access, stale, true) }.isFailure)
            val rows = repository.survey.first().records
            assertEquals(fix, rows.single { it.tree.tag == "A01" }.position)
            assertNull(rows.single { it.tree.tag == "A02" }.position)
            val seal = stale.copy(hash = deperisDigest(state.scope, rows))
            repository.verifiedVisit(access, seal, true)
            assertEquals(seal, repository.survey.first().closed[visit])
            assertTrue(runCatching { repository.record(access, visit, "A03", oak, 4, 4) }.isFailure)
            assertTrue(runCatching { repository.verifiedVisit(access, seal, true) }.isFailure)
            repository.verifiedVisit(access, seal, false)
            assertTrue(runCatching { DeperisPdf.render(seal, old) }.isFailure)
            val many = (1..31).map { n ->
                val row = rows[n % 2]
                row.copy(observationId = "id$n", tree = row.tree.copy(tag = "A$n"))
            }
            val report = DeperisPdf.render(seal.copy(hash = deperisDigest(state.scope, many)), many)
            val file = java.io.File.createTempFile("deperis-", ".pdf", InstrumentationRegistry.getInstrumentation().targetContext.cacheDir)
            try {
                file.writeBytes(report)
                val renderer = android.graphics.pdf.PdfRenderer(android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY))
                try { assertEquals(4, renderer.pageCount) } finally { renderer.close() }
            } finally { file.delete() }
            assertTrue(db.tigeDao().getTigesByParcelleNow("P").isEmpty())
        }
    }

    @Test fun deuxVisitesSansMartelageEtSansEcrasement() = runBlocking {
        withTimeout(20_000L) {
            val state = repository.survey.first()
            val access = requireNotNull(state.access)
            val oak = state.species.single { it.code == "CH" }
            val pine = state.species.single { it.code == "PIN" }
            repository.record(access, visit, " A01 ", oak, 2, 2)
            assertTrue(runCatching { repository.record(access, visit, "a01", oak, 4, 5) }.isFailure)
            assertTrue(runCatching { repository.record(access, visit, "A02", oak, 6, 0) }.isFailure)
            repository.record(access, visit, "B01", pine, 1, 0)
            val prior = repository.survey.first().records.single { it.tree.tag == "A01" }
            val next = UUID.randomUUID().toString()
            assertTrue(runCatching { repository.record(access, next, "A01", pine, 1, 0, prior) }.isFailure)
            assertTrue(runCatching { repository.record(access, next, "A01", oak, 3, 3, prior, byteArrayOf(1)) }.isFailure)
            repository.record(access, next, "A01", oak, 3, 3, prior)
            val survey = repository.survey.first()
            val linked = survey.records.single { it.tree.visitId == next }
            assertEquals(prior.observationId, linked.tree.previousId)
            assertEquals(prior.tree.trackId, linked.tree.trackId)
            assertEquals(0, survey.unreadable)
            assertEquals(3, survey.records.size)
            val first = survey.records.filter { it.tree.visitId == visit }
            assertEquals(2, first.size)
            assertEquals(DeperisGrade.D, first.single { it.criterion == DeperisCriterion.MR }.tree.grade)
            assertEquals(DeperisGrade.B, first.single { it.criterion == DeperisCriterion.MA }.tree.grade)
            assertTrue(DeperisRepository(db, policy, "P", "Z").survey.first().records.isEmpty())
            assertTrue(db.tigeDao().getTigesByParcelleNow("P").isEmpty())
        }
    }

    @Test fun observationsIsoleesParCompteEtControlesSurLesDeuxMesures() = runBlocking {
        withTimeout(20_000L) {
            identity.login("alice")
            val state = repository.survey.first()
            val access = requireNotNull(state.access)
            val oak = state.species.single { it.code == "CH" }
            val output = java.io.ByteArrayOutputStream()
            val testImage = android.graphics.Bitmap.createBitmap(32, 32, android.graphics.Bitmap.Config.ARGB_8888)
            assertTrue(testImage.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, output))
            testImage.recycle()
            val bytes = output.toByteArray()
            repository.record(access, visit, "A01", oak, 0, 0, photo = bytes)
            val row = repository.survey.first().records.single()
            assertArrayEquals(bytes, repository.photo(access, row))
            identity.login("bob")
            assertTrue(repository.survey.first().records.isEmpty())
            assertTrue(runCatching { repository.photo(policy.capture(), row) }.isFailure)
            identity.login("alice")
            assertTrue(runCatching { repository.photo(access, row) }.isFailure)
            assertTrue(runCatching { repository.record(access, visit, "A02", oak, 1, 1) }.isFailure)
            assertEquals(1, repository.survey.first().records.size)
            val saved = db.treeObservationDao().observeProtocol("P", "W", Deperis.PROTOCOL).first().single()
            assertEquals(setOf("MB", "MR"), saved.measurements.map { it.type }.toSet())
            db.openHelper.writableDatabase.execSQL("UPDATE measurements SET value = 5 WHERE type = 'MR'")
            val after = repository.survey.first()
            assertEquals(1, after.unreadable)
            assertTrue(after.records.isEmpty())
            assertTrue(runCatching { repository.photo(policy.capture(), row) }.isFailure)
        }
    }
}
