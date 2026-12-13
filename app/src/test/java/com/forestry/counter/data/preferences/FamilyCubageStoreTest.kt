package com.forestry.counter.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.forestry.counter.data.local.dao.ParcelSyncDao
import com.forestry.counter.data.local.entity.BusinessReadOwner
import com.forestry.counter.data.sync.hierarchy.BusinessReadAccess
import com.forestry.counter.domain.calculation.CubageFamily
import com.forestry.counter.domain.calculation.DefaultAction
import com.forestry.counter.domain.calculation.FamilySelection
import com.forestry.counter.domain.calculation.FamilyTariff
import com.forestry.counter.domain.calculation.SchaefferSeries
import com.forestry.counter.domain.calculation.mixedCubageFixture
import com.forestry.counter.presentation.viewmodel.IdentityRepositoryFake
import com.forestry.counter.presentation.viewmodel.identitySessionFixture
import io.mockk.coEvery
import io.mockk.mockk
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FamilyCubageStoreTest {
    @get:Rule val folder = TemporaryFolder()
    private val source = mixedCubageFixture()
    private val broad = CubageFamily.FEUILLUS
    private val conifer = CubageFamily.RESINEUX
    private val rapid = FamilyTariff(SchaefferSeries.RAPID, 8)
    private val slow = FamilyTariff(SchaefferSeries.SLOW, 10)
    private val choices = mapOf(broad to FamilySelection(rapid, true, DefaultAction.SET),
        conifer to FamilySelection(slow, true))
    private val identity = IdentityRepositoryFake().apply {
        session.value = identitySessionFixture().copy(accountId = "compte-forestier-A")
    }
    private var owners = emptyList<BusinessReadOwner>()
    private val dao = mockk<ParcelSyncDao>().also { dao ->
        coEvery { dao.getBusinessReadOwners() } coAnswers { owners }
        coEvery { dao.getBusinessReadParcelParents() } returns emptyList()
        coEvery { dao.withParcelMergeTransaction(any()) } coAnswers { firstArg<suspend () -> Unit>().invoke() }
    }
    private val access = BusinessReadAccess(identity, dao)

    // Sous Windows, File.renameTo de DataStore 1.0 ne remplace pas un fichier existant.
    // On garde le test disque de réouverture et on vérifie les remplacements sur Android.
    private class PreferencesEnMemoire : DataStore<Preferences> {
        private val lock = Mutex()
        override val data = MutableStateFlow(emptyPreferences())
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            lock.withLock { transform(data.value).toPreferences().also { data.value = it } }
    }

    private inner class Fixture(disk: Boolean) {
        val job = Job()
        val preferences: DataStore<Preferences> = if (disk) {
            PreferenceDataStoreFactory.create(scope = CoroutineScope(job + Dispatchers.IO)) {
                File(folder.root, "cubage.preferences_pb")
            }
        } else PreferencesEnMemoire()
        val store = FamilyCubageStore(preferences, access)
        suspend fun open() = requireNotNull(store.open(access.capture(), source))
    }

    private suspend fun withStore(disk: Boolean = File.separatorChar != '\\', block: suspend Fixture.() -> Unit) {
        val fixture = Fixture(disk)
        try {
            fixture.block()
        } finally {
            fixture.job.cancelAndJoin()
        }
    }

    @Test fun `fermeture puis relecture conserve les choix sans produire de calcul automatique`() = runBlocking {
        withStore(disk = true) {
            val request = open()
            assertTrue(request.opening.groups.values.all { it.memory.suggested == null })
            assertNotNull(store.confirm(request, source, choices))
            assertNull(store.confirm(request, source, choices))
            assertFalse(preferences.data.first().toString().contains("compte-forestier-A"))
        }
        withStore(disk = true) {
            val request = open()
            assertEquals(rapid, request.opening.groups.getValue(broad).memory.default)
            assertEquals(slow, request.opening.groups.getValue(conifer).memory.last)
            assertNull(request.opening.groups.getValue(conifer).memory.default)
            assertNull(store.confirm(request, source, emptyMap()))
        }
    }

    @Test fun `modifier le dernier choix et retirer le défaut laisse intacte la seconde famille`() = runBlocking {
        withStore {
            assertNotNull(store.confirm(open(), source, choices))
            val single = source.copy(trees = source.trees.take(1))
            val one = requireNotNull(store.open(access.capture(), single))
            assertNotNull(store.confirm(one, single, mapOf(broad to FamilySelection(slow, true))))
            val next = open()
            assertEquals(rapid, next.opening.groups.getValue(broad).memory.suggested)
            assertEquals(slow, next.opening.groups.getValue(broad).memory.last)
            assertEquals(slow, next.opening.groups.getValue(conifer).memory.last)
            assertNotNull(store.confirm(next, source, choices + (broad to FamilySelection(slow, true, DefaultAction.CLEAR))))
            val cleared = open().opening.groups.getValue(broad).memory
            assertNull(cleared.default)
            assertEquals(slow, cleared.suggested)
        }
    }

    @Test fun `aucun transfert entre comptes ou vers la visite locale et accès révoqué à la déconnexion`() = runBlocking {
        withStore {
            assertNotNull(store.confirm(open(), source, choices))
            val old = open()
            val accountA = identity.session.value
            identity.logout()
            assertTrue(open().opening.groups.values.all { it.memory.suggested == null })
            identity.session.value = identitySessionFixture().copy(accountId = "compte-forestier-B")
            assertTrue(open().opening.groups.values.all { it.memory.suggested == null })
            assertNotNull(store.confirm(open(), source, choices + (broad to FamilySelection(slow, true))))
            identity.session.value = accountA
            assertNull(store.confirm(old, source, choices))
            assertEquals(rapid, open().opening.groups.getValue(broad).memory.last)
            val stale = open()
            owners = listOf(BusinessReadOwner("PARCEL", "P", "compte-forestier-B"))
            assertNull(store.confirm(stale, source, choices))
            assertNull(store.open(access.capture(), source))
        }
    }

    @Test fun `une entrée invalide ou une fenêtre périmée ne remplace jamais le dernier choix valide`() = runBlocking {
        withStore {
            val first = open()
            val other = open()
            assertNull(store.confirm(first, source.copy(trees = source.trees.drop(1)), choices))
            assertTrue(preferences.data.first().asMap().isEmpty())
            assertNotNull(store.confirm(open(), source, choices))
            assertNull(store.confirm(other, source, choices + (broad to FamilySelection(slow, true))))
            assertEquals(rapid, open().opening.groups.getValue(broad).memory.last)
            preferences.edit { prefs ->
                prefs.asMap().keys.toList().forEach { prefs[stringPreferencesKey(it.name)] = "donnée incomplète" }
            }
            assertTrue(open().opening.groups.values.all { it.memory.suggested == null })
        }
    }
}
