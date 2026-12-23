package com.forestry.counter.presentation.screens.forestry

import androidx.lifecycle.ViewModelStore
import com.forestry.counter.data.local.dao.ForetDao
import com.forestry.counter.data.local.dao.ParcelSyncDao
import com.forestry.counter.data.local.dao.ParcelSyncOperationDao
import com.forestry.counter.data.local.entity.BusinessReadOwner
import com.forestry.counter.data.local.entity.BusinessReadParcelParent
import com.forestry.counter.data.local.entity.ForetEntity
import com.forestry.counter.data.local.entity.ProvenanceEmbed
import com.forestry.counter.data.mapper.toEntity
import com.forestry.counter.data.repository.ForetRepositoryImpl
import com.forestry.counter.data.service.MetadataService
import com.forestry.counter.data.sync.hierarchy.BusinessReadAccess
import com.forestry.counter.domain.model.Foret
import com.forestry.counter.domain.repository.ForetRepository
import com.forestry.counter.domain.repository.ParcelleRepository
import com.forestry.counter.presentation.viewmodel.IdentityRepositoryFake
import com.forestry.counter.presentation.viewmodel.identitySessionFixture
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Le formulaire garde son autorisation et sa version d'ouverture jusqu'à la confirmation. */
@OptIn(ExperimentalCoroutinesApi::class)
class ForestDossierAccessTest {
    private val dispatcher = StandardTestDispatcher()
    private val store = ViewModelStore()
    private val original = Foret(
        foretId = "foret-A", nom = "Forêt de démonstration", proprietaireNom = "Propriétaire A",
        proprietaireEmail = "a@example.invalid", gestionnaireNom = null, typeForet = "Domaniale",
        objectifGestion = null, psgNumero = null, psgDateExpiration = null, departement = "24",
        remarques = null, createdAt = 1L, updatedAt = 2L, auteur = "A", source = "import", version = 4,
        shape = "POLYGON ((0 0,1 0,1 1,0 0))", sourceForestId = "source-A", sourceForestDataset = "jeu-A",
    )
    private val identity = IdentityRepositoryFake().apply {
        session.value = identitySessionFixture().copy(accountId = "A")
    }
    private val owners = MutableStateFlow(listOf(BusinessReadOwner("FOREST", original.foretId, "A")))
    private val parents = MutableStateFlow(emptyList<BusinessReadParcelParent>())
    private val forests = MutableStateFlow(listOf(original))
    private val dao = mockk<ParcelSyncDao>()
    private val repository = mockk<ForetRepository>(relaxUnitFun = true)
    private lateinit var model: ForestDetailViewModel

    @Before fun init() {
        Dispatchers.setMain(dispatcher)
    }

    @After fun cleanup() {
        store.clear()
        Dispatchers.resetMain()
    }

    private fun TestScope.open(): ForestDetailUiState.Success {
        every { dao.observeBusinessReadOwners() } returns owners
        every { dao.observeBusinessReadParcelParents() } returns parents
        coEvery { dao.getBusinessReadOwners() } coAnswers { owners.value }
        coEvery { dao.getBusinessReadParcelParents() } coAnswers { parents.value }
        coEvery { dao.withParcelMergeTransaction(any()) } coAnswers { firstArg<suspend () -> Unit>().invoke() }
        val access = BusinessReadAccess(identity, dao)
        access.startObserving(backgroundScope)
        every { repository.getAll() } returns forests
        coEvery { repository.getById(original.foretId) } coAnswers { forests.value.singleOrNull() }
        val parcels = mockk<ParcelleRepository>()
        every { parcels.getParcellesByForest(original.foretId) } returns flowOf(emptyList())
        model = ForestDetailViewModel(repository, parcels, original.foretId, access)
        store.put("detail", model)
        runCurrent()
        return model.uiState.value as ForestDetailUiState.Success
    }

    private fun noMutation() {
        coVerify(exactly = 0) { repository.update(any()) }
        coVerify(exactly = 0) { repository.deleteById(any()) }
    }

    @Test fun `un autre identifiant et un nom blanc ne peuvent pas etre enregistres`() = runTest(dispatcher) {
        val state = open()
        val foreign = model.saveDetails(state, original.copy(foretId = "foret-B"))
        assertEquals(ForestSaveResult.INVALID, foreign)
        assertEquals(ForestSaveResult.DENIED, model.removeDetails(state.copy(foret = original.copy(foretId = "foret-B"))))
        assertEquals(ForestSaveResult.INVALID, model.saveDetails(state, original.copy(nom = "  ")))
        noMutation()
    }

    @Test fun `une ancienne autorisation ne suit pas le changement de compte`() = runTest(dispatcher) {
        val state = open()
        identity.session.value = identitySessionFixture().copy(accountId = "B")
        // Le collecteur de la fiche n'a pas encore eu le temps de masquer son ancien état.
        assertFalse(model.isCurrentState(state))
        assertEquals(ForestSaveResult.DENIED, model.saveDetails(state, original.copy(nom = "Autre")))
        assertEquals(ForestSaveResult.DENIED, model.removeDetails(state))
        noMutation()
    }

    @Test fun `la reconnexion du meme compte ne reactive pas un ancien formulaire`() = runTest(dispatcher) {
        val state = open()
        val session = identity.session.value
        identity.logout()
        identity.session.value = session
        runCurrent()
        assertTrue(model.isCurrentState())
        assertFalse(model.isCurrentState(state))
        assertEquals(ForestSaveResult.DENIED, model.saveDetails(state, original.copy(remarques = "Ancien")))
        assertEquals(ForestSaveResult.DENIED, model.removeDetails(state))
        noMutation()
    }

    @Test fun `une reattribution du dossier invalide le formulaire avant la prochaine emission`() = runTest(dispatcher) {
        val state = open()
        owners.value = listOf(BusinessReadOwner("FOREST", original.foretId, "B"))
        assertEquals(ForestSaveResult.DENIED, model.saveDetails(state, original.copy(nom = "Ancien")))
        assertEquals(ForestSaveResult.DENIED, model.removeDetails(state))
        noMutation()
    }

    @Test fun `la perte du compte pendant la relecture interdit la mutation`() = runTest(dispatcher) {
        val state = open()
        coEvery { repository.getById(original.foretId) } coAnswers {
            identity.logout()
            original
        }
        assertEquals(ForestSaveResult.DENIED, model.saveDetails(state, original.copy(remarques = "Note")))
        noMutation()
    }

    @Test fun `un changement concurrent interdit de remplacer ou supprimer la version recente`() = runTest(dispatcher) {
        val state = open()
        forests.value = listOf(original.copy(version = 5, nom = "Nom synchronisé"))
        runCurrent()
        assertEquals(ForestSaveResult.STALE, model.saveDetails(state, original.copy(nom = "Ancien")))
        assertEquals(ForestSaveResult.STALE, model.removeDetails(state))
        noMutation()
    }

    @Test fun `seuls les champs de la fiche sont repris du brouillon`() = runTest(dispatcher) {
        val state = open()
        val allowed = original.copy(
            nom = "Nom corrigé", proprietaireNom = "Nom A", proprietaireEmail = "exemple@example.org",
            gestionnaireNom = "Gestionnaire", objectifGestion = "Production",
            psgNumero = "D-23", psgDateExpiration = 1893456000000L, remarques = "Accès au nord",
        )
        val draft = allowed.copy(
            createdAt = 99L, deletedAt = 999L, auteur = "B", source = "sync",
            shape = null, sourceForestId = "source-B", sourceForestDataset = "jeu-B",
        )
        val written = slot<Foret>()
        coEvery { repository.update(capture(written)) } returns Unit
        assertEquals(ForestSaveResult.OK, model.saveDetails(state, draft))
        assertEquals(allowed, written.captured.copy(updatedAt = allowed.updatedAt))
        coVerify(exactly = 1) { repository.update(any()) }
    }

    @Test fun `le refus transactionnel pour releve actif conserve le dossier`() = runTest(dispatcher) {
        val state = open()
        coEvery { repository.deleteById(original.foretId) } throws
            IllegalStateException("MARTELAGE_ACTIVE_FOREST_DELETE_REFUSED")
        assertEquals(ForestSaveResult.ACTIVE, model.removeDetails(state))
        assertEquals(original, (model.uiState.value as ForestDetailUiState.Success).foret)
    }

    @Test fun `une erreur de stockage ne confirme ni edition ni suppression`() = runTest(dispatcher) {
        val state = open()
        coEvery { repository.update(any()) } throws IllegalStateException("STORAGE_ERROR")
        coEvery { repository.deleteById(any()) } throws IllegalStateException("STORAGE_ERROR")
        assertEquals(ForestSaveResult.ERROR, model.saveDetails(state, original.copy(remarques = "Note")))
        assertEquals(ForestSaveResult.ERROR, model.removeDetails(state))
    }

    @Test fun `le depot conserve uuid provenance et version lors de la modification`() = runTest(dispatcher) {
        val entity = original.toEntity().copy(
            uuid = "00000000-0000-4000-8000-000000000024",
            provenance = ProvenanceEmbed("ONF", 77L, null, 2.5, "official"),
        )
        val forestDao = mockk<ForetDao>()
        val operations = mockk<ParcelSyncOperationDao>()
        val saved = slot<ForetEntity>()
        coEvery { forestDao.getById(original.foretId) } returns entity
        coEvery { forestDao.update(capture(saved)) } returns Unit
        coEvery { dao.getBusinessReadOwners() } coAnswers { owners.value }
        coEvery { operations.runJournalTransaction(any()) } coAnswers { firstArg<suspend () -> Unit>().invoke() }
        val repo = ForetRepositoryImpl(forestDao, MetadataService { "A" }, dao, operations)
        owners.value = listOf(BusinessReadOwner("FOREST", original.foretId, "B"))
        val refused = runCatching { repo.update(original) }.exceptionOrNull()
        assertEquals("FOREST_LINKED_TO_ANOTHER_ACCOUNT", refused?.message)
        owners.value = listOf(BusinessReadOwner("FOREST", original.foretId, "A"))
        repo.update(original.copy(nom = "Nouveau nom"))
        assertEquals(entity.uuid, saved.captured.uuid)
        assertEquals(entity.provenance, saved.captured.provenance)
        assertEquals(entity.version + 1, saved.captured.version)
        assertEquals("Nouveau nom", saved.captured.nom)
        val conflict = runCatching { repo.update(original.copy(version = original.version - 1)) }.exceptionOrNull()
        assertEquals("FOREST_VERSION_CONFLICT", conflict?.message)
        coVerify(exactly = 1) { forestDao.update(any()) }
    }
}
