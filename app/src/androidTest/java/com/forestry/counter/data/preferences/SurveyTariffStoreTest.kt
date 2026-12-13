package com.forestry.counter.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forestry.counter.data.local.BusinessReadIdentityFixture
import com.forestry.counter.data.local.CanonicalEssences
import com.forestry.counter.data.local.ForestryDatabase
import com.forestry.counter.data.local.entity.ParcelSyncEntity
import com.forestry.counter.data.sync.hierarchy.BusinessReadAccess
import com.forestry.counter.domain.calculation.CubageFamily.FEUILLUS
import com.forestry.counter.domain.calculation.CubageFamily.RESINEUX
import com.forestry.counter.domain.calculation.CubageMeasure.*
import com.forestry.counter.domain.calculation.ExtraMethod.*
import com.forestry.counter.domain.calculation.FamilyCubageSource
import com.forestry.counter.domain.calculation.SurveyChoice
import com.forestry.counter.domain.calculation.SurveyCubage
import com.forestry.counter.domain.model.InventaireSession
import com.forestry.counter.domain.model.MartelageStates
import com.forestry.counter.domain.model.Parcelle
import com.forestry.counter.domain.model.Placette
import com.forestry.counter.domain.model.Tige
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SurveyTariffStoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    @get:Rule val folder = TemporaryFolder(context.cacheDir)
    private val identity = BusinessReadIdentityFixture()
    private lateinit var db: ForestryDatabase
    private lateinit var access: BusinessReadAccess
    private lateinit var job: Job
    private lateinit var data: DataStore<Preferences>
    private lateinit var store: SurveyTariffStore
    private val start = 1_700_000_000_000L
    private val account = "compte-essai-A"
    private val parcel = "parcelle-essai"
    private val plot = "placette-essai"

    private fun lot(id: String) = FamilyCubageSource(
        Parcelle(parcel, "foret-essai", name = "Dossier confidentiel", surfaceHa = 1.0, shape = null,
            slopePct = null, aspect = null, access = null, altitudeM = null, objectifType = null,
            objectifVal = null, tolerancePct = null, samplingMode = null, sampleAreaM2 = null,
            targetSpeciesCsv = null, srid = null, remarks = null, createdAt = start, updatedAt = start),
        Placette(plot, parcel, "2", "ENTIRE_PARCEL", null, 10_000.0, null, start, start),
        InventaireSession(id, parcel, MartelageStates.TYPE, start, null, null, null, null, null, null,
            martelageState = MartelageStates.RUNNING, campaignId = "campagne-essai", placetteId = plot),
        listOf("CH_SESSILE", "PIN_MARITIME").mapIndexed { i, code ->
            Tige("tige-essai-$i", parcel, plot, code, if (i == 0) 40.0 else 30.0,
                null, null, null, null, start + i, null, null, null, null, sessionId = id)
        },
        CanonicalEssences.ALL,
    )

    private val source = lot("session-essai-1")
    private val other = lot("session-essai-2")
    private val algan = SurveyChoice(ALGAN, mapOf(N_BROAD to "9", N_CONIFER to "10"), true)
    private val alternate = SurveyChoice(ALGAN, mapOf(N_BROAD to "11", N_CONIFER to "12"), true)

    @Before fun preparer() {
        db = Room.inMemoryDatabaseBuilder(context, ForestryDatabase::class.java).build()
        identity.login(account)
        access = BusinessReadAccess(identity, db.parcelSyncDao())
        ouvrirDisque()
    }

    private fun ouvrirDisque() {
        job = Job()
        data = PreferenceDataStoreFactory.create(scope = CoroutineScope(job + Dispatchers.IO)) {
            File(folder.root, "synthese.preferences_pb")
        }
        store = SurveyTariffStore(data, access)
    }

    @After fun fermer() = runBlocking {
        job.cancelAndJoin()
        db.close()
    }

    private suspend fun ouvrir(lot: FamilyCubageSource = source) =
        requireNotNull(store.open(access.capture(), lot))

    @Test fun effacementDeTousLesProfilsEtInvalidationDesDemandesEnCours() = runBlocking {
        val old = ouvrir(other)
        val report = requireNotNull(store.confirm(ouvrir(), source, algan, false))
        identity.login("second")
        assertNotNull(store.confirm(ouvrir(), source, algan, true))
        identity.login(account)
        val inFlight = ouvrir(other)
        clearSurveyTariffs(data)
        assertFalse(store.verify(access.capture(), source, report))
        assertNull(ouvrir().saved)
        assertNull(store.confirm(old, other, algan, true))
        assertNull(store.confirm(inFlight, other, algan, true))
        identity.login("second")
        assertNull(ouvrir().saved)
        assertTrue(ouvrir().defaults.isEmpty())
        assertNotNull(store.confirm(ouvrir(), source, algan, false))
    }

    @Test fun relectureSurDisqueEtRetraitDuDefautPourLaSeuleFamillePresente() = runBlocking {
        val first = ouvrir()
        assertNull(first.saved)
        assertTrue(first.defaults.isEmpty())
        val comparison = algan.copy(trial = alternate.values)
        val result = requireNotNull(store.confirm(first, source, comparison, true))
        assertNull(store.confirm(first, source, alternate, true))
        val raw = data.data.first().asMap().toString()
        for (privateValue in listOf(account, parcel, plot, source.session.sessionId, source.parcel.name,
            "campagne-essai", "tige-essai")) assertFalse(raw.contains(privateValue))

        job.cancelAndJoin()
        ouvrirDisque()
        val restored = ouvrir()
        assertEquals(result.decision, restored.saved?.decision)
        assertNotNull(restored.saved?.trial)
        assertEquals(result.trial, restored.saved?.trial)
        assertTrue(store.verify(access.capture(), source, result))
        assertEquals(mapOf(FEUILLUS to 9, RESINEUX to 10), restored.defaults)
        val single = other.copy(trees = other.trees.take(1))
        val next = ouvrir(single)
        assertNull(next.saved)
        assertEquals(mapOf(FEUILLUS to 9), next.defaults)
        assertNotNull(store.confirm(next, single, SurveyChoice(ALGAN, mapOf(N to "8"), true), false))
        assertEquals(mapOf(RESINEUX to 10), ouvrir().defaults)
        assertTrue(store.verify(access.capture(), source, result))
        assertNotNull(ouvrir(single).saved)
    }

    @Test fun changementDeProfilReconnexionEtRevocationDeParcelle() = runBlocking {
        val snapshot = access.capture()
        val result = requireNotNull(store.confirm(ouvrir(), source, algan, true))
        val old = ouvrir()
        for (actor in listOf(null, "compte-essai-B")) {
            identity.login(actor)
            assertNull(ouvrir().saved)
            assertTrue(ouvrir().defaults.isEmpty())
            assertFalse(store.verify(access.capture(), source, result))
            assertNull(store.open(snapshot, source))
            assertNotNull(store.confirm(ouvrir(), source, alternate, true))
        }
        identity.login(account)
        assertNull(store.confirm(old, source, alternate, true))
        assertFalse(store.verify(snapshot, source, result))
        assertTrue(store.verify(access.capture(), source, result))
        assertEquals(mapOf(FEUILLUS to 9, RESINEUX to 10), ouvrir().defaults)
        val pending = ouvrir()
        db.parcelSyncDao().upsert(ParcelSyncEntity("compte-essai-B", parcel, "UPSERT", "operation-essai",
            "SYNCED", 1, 0, start, null, start, start, null))
        assertNull(store.confirm(pending, source, alternate, true))
        assertNull(store.open(access.capture(), source))
        assertFalse(store.verify(access.capture(), source, result))
    }

    @Test fun lotModifieArchiveEtNouveauCalculSansAttestation() = runBlocking {
        val first = requireNotNull(store.confirm(ouvrir(), source, algan, true))
        val edited = source.copy(trees = source.trees.map { it.copy(diamCm = 45.0) })
        for (different in listOf(edited, other)) {
            assertNull(ouvrir(different).saved)
            assertFalse(store.verify(access.capture(), different, first))
            assertNull(store.confirm(ouvrir(), different, alternate, false))
        }
        val archive = source.copy(session = source.session.copy(martelageState = MartelageStates.CLOSED,
            dateFin = start + 3000L))
        assertNull(store.open(access.capture(), archive))
        assertFalse(store.verify(access.capture(), archive, first))
        assertNull(store.confirm(ouvrir(), archive, algan, true))
        val pending = ouvrir()
        assertNull(store.confirm(pending, source, SurveyChoice(ALGAN, algan.values, false), false))
        assertNull(store.confirm(pending, source, alternate, false))
        assertTrue(store.verify(access.capture(), source, first))
        val updated = requireNotNull(store.confirm(ouvrir(edited), edited, alternate, false))
        assertTrue(store.verify(access.capture(), edited, updated))
        assertFalse(store.verify(access.capture(), source, first))
        assertNull(ouvrir().saved)
    }

    @Test fun deuxConfirmationsConcurrentesEtConflitSurLesDefautsEntreLots() = runBlocking {
        val otherPending = ouvrir(other)
        val tickets = listOf(ouvrir() to algan, ouvrir() to alternate)
        val results = tickets.map { (ticket, choice) ->
            async(Dispatchers.Default) { store.confirm(ticket, source, choice, true) }
        }.awaitAll()
        val winner = results.filterNotNull().single()
        assertEquals(winner.decision, ouvrir().saved?.decision)
        assertNull(store.confirm(otherPending, other, algan, false))
        assertNull(ouvrir(other).saved)
        assertEquals(SurveyCubage.defaults(winner), ouvrir(other).defaults)
        val nextChoice = if (results.first() == null) algan else alternate
        val next = requireNotNull(store.confirm(ouvrir(), source, nextChoice, false))
        assertTrue(ouvrir().defaults.isEmpty())
        assertFalse(store.verify(access.capture(), source, winner))
        assertTrue(store.verify(access.capture(), source, next))
    }

    @Test fun aucuneHauteurZoneOuAttestationProposeeSurUnAutreReleve() = runBlocking {
        val stem = source.trees.first().copy(essenceCode = "DOUGLAS_VERT", hauteurM = 20.0)
        val douglas = source.copy(trees = listOf(stem))
        val values = mapOf(ZONE to DOUGLAS_HT.name)
        val choice = SurveyChoice(DOUGLAS_HT, values, true, setOf(stem.id))
        val saved = requireNotNull(store.confirm(ouvrir(douglas), douglas, choice, false))
        assertFalse(data.data.first().asMap().toString().contains(stem.id))
        assertEquals(saved.decision, ouvrir(douglas).saved?.decision)
        assertTrue(ouvrir(other).defaults.isEmpty())
        assertNull(ouvrir(other).saved)
        assertNull(store.confirm(ouvrir(douglas), douglas, SurveyChoice(DOUGLAS_HT, values, true), false))
        assertTrue(store.verify(access.capture(), douglas, saved))
    }

    @Test fun changementDeProprietairePendantLaMiseEnFileDeLEcriture() = runBlocking {
        val disk = data
        val delayed = SurveyTariffStore(object : DataStore<Preferences> by disk {
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
                db.parcelSyncDao().upsert(ParcelSyncEntity("compte-essai-B", parcel, "UPSERT", "operation-essai",
                    "SYNCED", 1, 0, start, null, start, start, null))
                return disk.updateData(transform)
            }
        }, access)
        val pending = requireNotNull(delayed.open(access.capture(), source))
        assertNull(delayed.confirm(pending, source, algan, true))
        assertTrue(data.data.first().asMap().isEmpty())
    }

    @Test fun versionInconnueDonneesIllisiblesEtEchecDisque() = runBlocking {
        val result = requireNotNull(store.confirm(ouvrir(), source, algan, true))
        data.edit { prefs ->
            for ((key, value) in prefs.asMap().toMap()) {
                if (value is Int) prefs[intPreferencesKey(key.name)] = 21
                if (value is String) {
                    assertTrue(value.contains(SurveyCubage.VERSION))
                    prefs[stringPreferencesKey(key.name)] = value.replace(SurveyCubage.VERSION, "version-inconnue")
                }
            }
        }
        assertNull(ouvrir().saved)
        assertFalse(store.verify(access.capture(), source, result))
        assertTrue(ouvrir().defaults.isEmpty())
        data.edit { prefs ->
            for (key in prefs.asMap().keys.toList()) prefs[stringPreferencesKey(key.name)] = "{"
        }
        assertNull(ouvrir().saved)
        assertTrue(ouvrir().defaults.isEmpty())
        val failed = SurveyTariffStore(object : DataStore<Preferences> by data {
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
                throw IOException("Échec simulé de l’écriture")
        }, access)
        assertNull(failed.confirm(ouvrir(), source, algan, true))
        assertNull(ouvrir().saved)
        val recovered = requireNotNull(store.confirm(ouvrir(), source, algan, true))
        val unreadable = SurveyTariffStore(object : DataStore<Preferences> by data {
            override val data: Flow<Preferences> = flow { throw IOException("Échec simulé de la lecture") }
        }, access)
        assertNull(unreadable.open(access.capture(), source))
        assertFalse(unreadable.verify(access.capture(), source, recovered))
        assertTrue(store.verify(access.capture(), source, recovered))
    }
}
