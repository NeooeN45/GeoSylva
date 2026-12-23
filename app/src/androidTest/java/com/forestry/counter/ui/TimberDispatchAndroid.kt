package com.forestry.counter.ui

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import com.forestry.counter.data.local.BusinessReadIdentityFixture
import com.forestry.counter.data.local.DatabaseMigrations
import com.forestry.counter.data.local.ForestryDatabase
import com.forestry.counter.data.mapper.toParcelleEntity
import com.forestry.counter.data.preferences.ThemeMode
import com.forestry.counter.data.repository.*
import com.forestry.counter.data.sync.hierarchy.BusinessReadAccess
import com.forestry.counter.domain.field.*
import com.forestry.counter.domain.model.*
import com.forestry.counter.domain.repository.*
import com.forestry.counter.domain.usecase.export.TimberAnalysis
import com.forestry.counter.domain.wood.*
import com.forestry.counter.presentation.screens.field.*
import com.forestry.counter.presentation.screens.forestry.*
import com.forestry.counter.presentation.theme.ForestryCounterTheme
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.serialization.encodeToString
import org.junit.Assert.*

/** Base chiffrée éphémère. Le relevé de référence ne provient d'aucun chantier de production. */
internal fun verifyDispatch(compose: ComposeContentTestRule, context: Context, sale: TimberAnalysis) {
    val name = "TEST-tri-${UUID.randomUUID()}.db"
    net.sqlcipher.database.SQLiteDatabase.loadLibs(context)
    val db = Room.databaseBuilder(context, ForestryDatabase::class.java, name)
        .openHelperFactory(net.sqlcipher.database.SupportFactory("TEST-tri".toByteArray()))
        .addMigrations(*DatabaseMigrations.ALL).build()
    val identity = BusinessReadIdentityFixture()
    val repository = FieldRepositoryImpl(db, identity, BusinessReadAccess(identity, db.parcelSyncDao()))
    val theme = mutableStateOf(ThemeMode.LIGHT)
    val driver = mutableStateOf<WorksitesViewModel?>(null)
    val screen = mutableStateOf(true)
    val draft = TimberDraft().apply { products = sale.products; quotes = sale.quotes; confirmed = true }
    val bridge = DispatchBridge(repository) { true }
    var journal: FieldTarget? = null
    var reception: String? = null
    fun waitFor(tag: String) = compose.waitUntil(20_000) {
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }
    fun tap(tag: String) {
        waitFor(tag)
        val node = compose.onNodeWithTag(tag)
        if (tag != "dispatch_save" && tag != "dispatch_classified") node.performScrollTo()
        node.assertIsDisplayed().assertIsEnabled().performClick()
    }
    fun waitText(label: String) = compose.waitUntil(20_000) {
        compose.onAllNodesWithText(label, substring = true).fetchSemanticsNodes().isNotEmpty()
    }
    try {
        runBlocking { db.parcelleDao().insertParcelle(sale.source.parcel.copy(forestId = null, foretId = null).toParcelleEntity()) }
        compose.setContent {
            ForestryCounterTheme(themeMode = theme.value) {
                val vm = driver.value
                if (screen.value) Surface {
                    if (vm == null) TimberPanels(sale, draft, WoodTab.SALE, null, {}, {}, {}, {},
                        "Lanmary · Parcelle 23", bridge)
                    else WorksitesContent(vm, { journal = it }, {}, onReceipts = { reception = it },
                        onNewReceipt = { reception = it })
                }
            }
        }
        waitFor("dispatch_prepare")
        compose.onNodeWithText("1 554 €").assertExists()
        compose.onNodeWithText("1 410 €").assertExists()
        compose.onNodeWithText("1 390 €").assertExists()
        captureCubage(compose, "qualite-vente")
        compose.runOnIdle { theme.value = ThemeMode.DARK }
        captureCubage(compose, "qualite-vente-sombre")
        compose.runOnIdle { theme.value = ThemeMode.LIGHT }
        tap("dispatch_prepare")
        waitFor("dispatch_convention")
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasTestTag("dispatch_convention") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("dispatch_save").assertIsNotEnabled()
        tap("dispatch_place_ROADSIDE")
        compose.onNodeWithTag("dispatch_convention").performScrollTo().performTextReplacement("Sous écorce")
        compose.onNodeWithTag("dispatch_version").performScrollTo().performTextReplacement("1")
        captureCubage(compose, "fiche-clavier")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        compose.waitForIdle()
        tap("dispatch_ack")
        captureCubage(compose, "fiche-de-tri")
        tap("dispatch_save")
        waitText("Fiche enregistrée")
        val key = runBlocking { repository.captureAccess() }
        val site = runBlocking { repository.sites(key).single() }
        val plan = runBlocking { requireNotNull(repository.dispatch(site, key)).plan }
        val payload = FieldCodec.json.encodeToString(plan)
        listOf("1500", "1554", "546", "120", "€", "Cas fictif", "prices", "feesEur", "quotes").forEach {
            // Les empreintes SHA peuvent elles aussi contenir une suite de chiffres.
            assertFalse(payload.replace(requireNotNull(plan.origin).fingerprint, "").replace(plan.siteId, "").contains(it))
        }
        assertEquals("P", plan.parcelId)
        assertEquals(WoodDepotKind.ROADSIDE, plan.destination)
        val receipt = runBlocking { createDispatchReceipt(repository, db, identity, site, key) }
        compose.runOnIdle { driver.value = WorksitesViewModel(repository) }
        waitText(site.form.name)
        compose.onNodeWithText(site.form.name).performClick()
        waitFor("dispatch_track")
        compose.waitUntil(15_000) { driver.value?.state?.value?.busy == false }
        tap("dispatch_track")
        waitFor("dispatch_pending")
        compose.onNodeWithText("0,000 m³").assertExists()
        tap("dispatch_pending")
        for (i in 0..2) {
            compose.onNodeWithTag("dispatch_lines").performScrollToIndex(i + 1)
            tap("dispatch_line_$i")
            waitFor("dispatch_product_$i")
            compose.onNodeWithTag("dispatch_product_$i").performClick()
        }
        tap("dispatch_classified")
        waitText("18,900 m³")
        compose.onNodeWithText("−0,600 m³").assertExists()
        compose.onNodeWithText("97 %").assertExists()
        compose.onAllNodesWithText("€", substring = true).assertCountEquals(0)
        captureCubage(compose, "suivi-chantier")
        compose.runOnIdle { theme.value = ThemeMode.DARK }
        captureCubage(compose, "suivi-chantier-sombre")
        compose.runOnIdle { theme.value = ThemeMode.LIGHT }
        tap("dispatch_rules")
        waitText("Sous écorce")
        captureCubage(compose, "consignes-de-tri")
        compose.onNodeWithText("Fermer").performClick()
        tap("dispatch_journal")
        tap("dispatch_receipts")
        compose.runOnIdle {
            assertEquals(FieldTarget(FieldTargetKind.WORKSITE, site.id), journal)
            assertEquals(site.id, reception)
            screen.value = false
        }
        compose.waitForIdle()
        runBlocking {
            val current = requireNotNull(repository.dispatch(site, key))
            assertEquals(3, current.plan.assignments.size)
            assertEquals("18,900", current.balance.received.cubicNumber())
            suspend fun refused(code: FieldError, action: suspend () -> Unit) {
                try { action(); fail("Refus attendu $code") }
                catch (e: FieldException) { assertEquals(code, e.code) }
            }
            refused(FieldError.CONFLICT) { repository.prepareDispatch(site, plan, 1, key) }
            refused(FieldError.DEPENDENCIES) {
                repository.saveSite(site.id, site.form.copy(parcels = emptyList()), site.revision, false, key)
            }
            val changed = plan.copy(products = plan.products.mapIndexed { i, p -> if (i == 0) p.copy(volume = "8.0") else p })
            val revised = repository.prepareDispatch(site, changed, current.revision, key)
            assertEquals("19,100", revised.balance.planned.cubicNumber())
            assertEquals("18,900", revised.balance.received.cubicNumber())
            assertEquals(receipt, repository.receipts(site.id, key).single())
            repository.cancelReceipt(UUID.randomUUID().toString(), receipt.id, receipt.revision, "Annulation de contrôle", key)
            val cancelled = requireNotNull(repository.dispatch(site, key))
            assertEquals("0,000", cancelled.balance.received.cubicNumber())
            assertTrue(cancelled.plan.assignments.isEmpty())
            refused(FieldError.CONFLICT) {
                repository.classifyDispatch(site, cancelled.revision, current.plan.assignments, key)
            }
            val archived = repository.saveSite(site.id, site.form, site.revision, true, key)
            refused(FieldError.UNAVAILABLE) { repository.prepareDispatch(archived, plan, cancelled.revision, key) }
            identity.login("autre-compte")
            refused(FieldError.ACCESS_CHANGED) { repository.dispatch(archived, key) }
            val other = repository.captureAccess()
            assertTrue(repository.sites(other).isEmpty())
            refused(FieldError.UNAVAILABLE) { repository.dispatch(archived, other) }
        }
    } finally {
        compose.runOnIdle { screen.value = false }
        compose.waitForIdle()
        val job = driver.value?.viewModelScope?.coroutineContext?.get(Job)
        runBlocking { job?.cancelAndJoin() }
        db.close()
        context.deleteDatabase(name)
    }
}

private suspend fun createDispatchReceipt(
    repo: FieldRepository, db: ForestryDatabase, identity: BusinessReadIdentityFixture,
    site: SavedWorksite, key: FieldAccess,
): SavedReceipt {
    val depot = UUID.randomUUID()
    val depots = WoodDepotRepositoryImpl(db, identity)
    depots.createDepot(depot.toString(), WoodDepotDraft("TEST · Lanmary", WoodDepotKind.ROADSIDE), depots.captureAccess())
    val woods = WoodObjectRepositoryImpl(db, identity)
    val lines = listOf("8,100", "3,800", "7,000").mapIndexed { i, volume ->
        val objectId = UUID.randomUUID()
        val observationId = UUID.randomUUID()
        val data = RawWoodMeasurement.Log(length = RawWoodDimension("10", "m"),
            middleDiameter = RawWoodDimension(listOf("101.56", "69.56", "94.41")[i], "cm"),
            methodCode = "huber", barkConventionCode = "UNDER_BARK")
        val observation = NewWoodObservation(observationId, WoodObservationPayload(data))
        woods.execute(WoodObjectCommand.Create(WoodCommandContext(UUID.randomUUID(), depot, objectId,
            WoodOwner(WoodDepotOwnerScope.LOCAL_DEVICE), "anonymous"), WoodObjectKind.LOG,
            WoodObjectHeader("Grume ${i + 1}"), observation, true), woods.captureAccess())
        repo.link(site.id, FieldTarget(FieldTargetKind.WOOD_OBJECT, objectId.toString()), key)
        ReceiptLine(objectId = objectId.toString(), depotId = depot.toString(), observationId = observationId.toString(),
            observationRevision = 1, quantity = volume, convention = "Sous écorce", conventionVersion = "1")
    }
    val form = ReceiptForm("Réception de contrôle", "14/12/2026 10:00", lines = lines)
    val ready = repo.saveReceipt(UUID.randomUUID().toString(), site.id, form, 0, true, key)
    return repo.validateReceipt(UUID.randomUUID().toString(), ready.id, ready.revision, key)
}
