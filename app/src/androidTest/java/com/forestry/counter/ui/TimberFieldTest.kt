package com.forestry.counter.ui

import android.graphics.Bitmap
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import com.forestry.counter.data.local.BusinessReadIdentityFixture
import com.forestry.counter.data.local.ForestryDatabase
import com.forestry.counter.data.preferences.FamilyCubageStore
import com.forestry.counter.data.sync.hierarchy.BusinessReadAccess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import org.junit.rules.TemporaryFolder
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forestry.counter.data.local.CanonicalEssences
import com.forestry.counter.data.packs.DepartmentTimberPack
import com.forestry.counter.data.preferences.ThemeMode
import com.forestry.counter.domain.calculation.*
import com.forestry.counter.domain.model.*
import com.forestry.counter.domain.usecase.export.*
import com.forestry.counter.presentation.screens.forestry.*
import com.forestry.counter.presentation.theme.ForestryCounterTheme
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TimberFieldTest {
    @get:Rule val compose = createComposeRule()
    private val device = InstrumentationRegistry.getInstrumentation()
    private val context = device.targetContext
    private val start = 1797152880000L
    private val src = FamilyCubageSource(
        Parcelle("P", "F", name = "23", surfaceHa = 1.0, shape = null, slopePct = null, aspect = null,
            access = null, altitudeM = null, objectifType = null, objectifVal = null, tolerancePct = null,
            samplingMode = null, sampleAreaM2 = null, targetSpeciesCsv = null, srid = null, remarks = null,
            codeInseeCommune = "24001", createdAt = start, updatedAt = start),
        Placette("W", "P", "2", "ENTIRE_PARCEL", null, 10_000.0, null, createdAt = start, updatedAt = start),
        InventaireSession("S", "P", MartelageStates.TYPE, start, null, null, null, null, null, null,
            martelageState = MartelageStates.RUNNING, campaignId = "C", placetteId = "W"),
        List(20) { i -> Tige("t$i", "P", "W", if (i < 10) "CH_SESSILE" else "PIN_MARITIME",
            if (i < 10) 40.0 else 30.0, null, null, null, null, start + i, null, null, null, null, sessionId = "S") },
        CanonicalEssences.ALL,
    )
    private val choices = mapOf(CubageFamily.FEUILLUS to FamilySelection(FamilyTariff(SchaefferSeries.RAPID, 8), true),
        CubageFamily.RESINEUX to FamilySelection(FamilyTariff(SchaefferSeries.SLOW, 10), true))
    private val result = checkNotNull(FamilyCubage.confirm(src, FamilyCubage.open(src), choices))
    private val day = LocalDate.of(2026, 12, 13)
    private val volumes = result.byEssence
    private val products = listOf(ProductAllocation("CH_SESSILE", "Sciage", "B", "8,400"),
        ProductAllocation("CH_SESSILE", "Sciage", "C", "3,600"), ProductAllocation("PIN_MARITIME", "Sciage", "B", "7.5"))
    private val standing = SaleQuote(WoodSaleMode(WoodDelivery.STANDING, WoodSettlement.UNIT),
        WoodPriceSource.SIMULATION, day, "Cas fictif", prices = products.map { it.key }.zip(listOf("120","70","32")).toMap(),
        feesEur = "90", otherCostsEur = "0")
    private val roadside = standing.copy(mode = WoodSaleMode(WoodDelivery.ROADSIDE, WoodSettlement.UNIT),
        prices = products.map { it.key }.zip(listOf("160","110","60")).toMap(), operationEur = "546")
    private val block = standing.copy(mode = WoodSaleMode(WoodDelivery.STANDING, WoodSettlement.BLOCK),
        prices = emptyMap(), totalEur = "1480")
    private val plan = FamilyTariffPlan(result.confirmations, result.families, result.sourceFingerprint)
    private val params = SynthesisParameters(selectedPlotId = src.plot.id, familyPlan = plan, sourcePolicy = FamilyTariffPlan.POLICY)

    private val sale = TimberAnalysis("Lanmary · Parcelle 23 · Placette 2 · Démonstration", "Martelage", src, result,
        products, listOf(block, standing, roadside).associateBy { it.mode }, true, day)

    @get:Rule val temporary = TemporaryFolder(context.cacheDir)

    @Test fun persistanceReelleDesTarifsParFamilleEtParCompte() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, ForestryDatabase::class.java).build()
        val user = BusinessReadIdentityFixture().apply { login("A") }
        val access = BusinessReadAccess(user, db.parcelSyncDao())
        val broad = CubageFamily.FEUILLUS
        val conifer = CubageFamily.RESINEUX
        val rapid = choices.getValue(broad).tariff
        val slow = choices.getValue(conifer).tariff
        suspend fun ouvrirDisque(block: suspend FamilyCubageStore.() -> Unit) {
            val job = Job()
            val prefs = PreferenceDataStoreFactory.create(scope = CoroutineScope(job + Dispatchers.IO)) {
                File(temporary.root, "familles.preferences_pb")
            }
            try { FamilyCubageStore(prefs, access).block() } finally { job.cancelAndJoin() }
        }
        try {
            ouvrirDisque {
                val request = requireNotNull(open(access.capture(), src))
                val first = choices + (broad to FamilySelection(rapid, true, DefaultAction.SET))
                assertNotNull(confirm(request, src, first))
                val second = requireNotNull(open(access.capture(), src))
                assertNotNull(confirm(second, src, choices + (broad to FamilySelection(slow, true))))
                user.login("B")
                val other = requireNotNull(open(access.capture(), src))
                assertTrue(other.opening.groups.values.all { it.memory.suggested == null })
                assertNotNull(confirm(other, src, choices))
            }
            ouvrirDisque {
                user.login(null)
                assertTrue(requireNotNull(open(access.capture(), src)).opening.groups.values.all { it.memory.suggested == null })
                user.login("A")
                val next = requireNotNull(open(access.capture(), src))
                assertEquals(rapid, next.opening.groups.getValue(broad).memory.suggested)
                assertEquals(slow, next.opening.groups.getValue(broad).memory.last)
                assertEquals(slow, next.opening.groups.getValue(conifer).memory.last)
                assertNotNull(confirm(next, src, choices + (broad to FamilySelection(slow, true, DefaultAction.CLEAR))))
            }
            ouvrirDisque {
                val next = requireNotNull(open(access.capture(), src))
                assertNull(next.opening.groups.getValue(broad).memory.default)
                assertEquals(slow, next.opening.groups.getValue(broad).memory.suggested)
                assertNull(confirm(next, src, emptyMap()))
            }
        } finally { db.close() }
    }

    @Test fun verificationDesDocumentsSurAndroid() {
        val report = SynthesisReportCalculator.calculate(src.parcel, listOf(src.plot), src.trees,
            src.species.associate { it.code to it.name }, params, "S", "C", 1, start + 31)
        val json = Json { encodeDefaults = true; prettyPrint = true }
        val document = SynthesisDocument(report, true, start + 34, result.sourceFingerprint,
            json.encodeToJsonElement(params).jsonObject, src.trees)
        File(context.cacheDir, "test-mixte.json").writeText(json.encodeToString(document))
        val volumesPdf = TimberReportPdf.render(sale, false)
        val salePdf = TimberReportPdf.render(sale, true)
        assertTrue(volumesPdf.size > 1000 && salePdf.size > 1000)
        File(context.cacheDir, "test-cubage.pdf").writeBytes(volumesPdf)
        File(context.cacheDir, "test-vente.pdf").writeBytes(salePdf)
        assertEquals(19.5, requireNotNull(report.volumeM3), 0.000001)
        assertEquals("1554.00", sale.amounts.getValue(roadside.mode).net.toPlainString())
    }

    @Test fun lesPetitesOffresTiennentSurUnePageEtLesGrandsLotsRestentPaginables() {
        fun pages(file: File): Int {
            val fd = android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
            return android.graphics.pdf.PdfRenderer(fd).use { it.pageCount }
        }
        val simple = File(temporary.root, "court.pdf")
        simple.writeBytes(TimberReportPdf.render(sale, true))
        assertEquals(1, pages(simple))
        val many = List(60) { index ->
            ProductAllocation(if (index < 36) "CH_SESSILE" else "PIN_MARITIME",
                "Produit " + (index + 1).toString().padStart(2, '0'), "B", "0,300")
        }
        val offer = roadside.copy(prices = many.associate { it.key to "100" })
        val analysis = sale.copy(products = many, quotes = mapOf(offer.mode to offer))
        assertEquals("1164.00", analysis.amounts.getValue(offer.mode).net.toPlainString())
        val large = File(context.cacheDir, "test-vente-longue.pdf")
        large.writeBytes(TimberReportPdf.render(analysis, true))
        assertTrue(pages(large) >= 4)
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        // Laisser le rendu du canevas et le retour tactile atteindre le compositeur Android.
        device.waitForIdleSync()
        compose.mainClock.advanceTimeBy(600)
        android.os.SystemClock.sleep(300)
        compose.waitForIdle()
        // À la fermeture du dialogue, Compose peut être prêt une image avant la surface Android.
        // Écarter une trame uniforme sans tenir compte des barres système ni du thème.
        repeat(8) { attempt ->
            if (attempt > 0) android.os.SystemClock.sleep(200)
            device.waitForIdleSync()
            val bitmap = device.uiAutomation.takeScreenshot() ?: return@repeat
            try {
                if (!visibleContent(bitmap)) return@repeat
                File(context.cacheDir, "test-$name.png").outputStream().use {
                    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
                return
            } finally { bitmap.recycle() }
        }
        error("Capture Android vide après plusieurs essais pour $name")
    }

    private fun visibleContent(bitmap: Bitmap): Boolean {
        val image = if (bitmap.config == Bitmap.Config.HARDWARE) {
            requireNotNull(bitmap.copy(Bitmap.Config.ARGB_8888, false))
        } else bitmap
        try {
            var low = 255
            var high = 0
            for (row in 6..25) for (col in 2..29) {
                val pixel = image.getPixel(image.width * col / 32, image.height * row / 32)
                val brightness = (android.graphics.Color.red(pixel) + 2 * android.graphics.Color.green(pixel) +
                    android.graphics.Color.blue(pixel)) / 4
                low = minOf(low, brightness)
                high = maxOf(high, brightness)
                if (high - low > 45) return true
            }
            return false
        } finally { if (image !== bitmap) image.recycle() }
    }

    @Test fun accesAuxTroisOrientationsEtAuComparatif() {
        val pack = runBlocking { DepartmentTimberPack.load(context.assets, "24001", "24") }
        val route = mutableStateOf<WoodTab?>(null)
        val theme = mutableStateOf(ThemeMode.LIGHT)
        val draft = TimberDraft().apply { products = sale.products; quotes = sale.quotes; confirmed = true }
        val opening = FamilyCubage.open(src, choices.mapValues { (family, selection) ->
            FamilyTariffMemory(selection.tariff, selection.tariff.takeIf { family == CubageFamily.FEUILLUS })
        })
        var printed: Boolean? = null
        compose.setContent {
            ForestryCounterTheme(themeMode = theme.value) {
                val scroll = rememberScrollState()
                val tab = route.value
                LaunchedEffect(tab) { scroll.scrollTo(0) }
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(scroll).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        if (tab == null) FamilyCubagePanel(opening, {
                            assertEquals(19.5, requireNotNull(FamilyCubage.confirm(src, opening, it)).totalM3, 0.000001)
                            route.value = WoodTab.VOLUME
                        }, sector = "Lanmary · Parcelle 23", subtitle = "Martelage · 20 tiges") else {
                            Text("Synthèse", style = MaterialTheme.typography.titleLarge)
                            WoodBanner("Lanmary · Parcelle 23", "Martelage · 20 tiges")
                            WoodTabs(tab) { route.value = it }
                            TimberPanels(sale, draft, tab, pack, { route.value = null }, { route.value = it },
                                { printed = it }, {})
                        }
                    }
                }
            }
        }
        fun tap(tag: String) = compose.onNodeWithTag(tag).performScrollTo().performClick()
        compose.waitUntil(15000) { compose.onAllNodesWithContentDescription(context.getString(
            com.forestry.counter.R.string.wood_illustration)).fetchSemanticsNodes().size >= 2 }
        capture("tarifs")
        tap("family_edit_RESINEUX")
        tap("family_number_11")
        tap("family_default_RESINEUX")
        capture("menu")
        compose.onNodeWithTag("family_cancel").performClick()
        tap("family_compare")
        tap("family_rate_SLOW_8")
        compose.onNodeWithTag("family_simulated").assertTextContains("19,944 m³")
        capture("comparaison")
        tap("family_tab_RESINEUX")
        tap("family_rate_RAPID_10")
        capture("comparaison-pins")
        tap("family_tab_FEUILLUS")
        compose.runOnIdle { theme.value = ThemeMode.DARK }
        capture("comparaison-sombre")
        tap("family_return")
        capture("tarifs-sombre")
        tap("family_edit_FEUILLUS")
        capture("menu-sombre")
        compose.onNodeWithTag("family_cancel").performClick()
        compose.runOnIdle { theme.value = ThemeMode.LIGHT }
        tap("family_review")
        compose.onNodeWithTag("family_confirm").assertIsNotEnabled()
        compose.onNodeWithTag("family_d130").performClick()
        capture("confirmation")
        compose.onNodeWithTag("family_confirm").performClick()
        compose.onNodeWithText("19,500 m³").assertExists()
        compose.waitUntil(15000) { compose.onAllNodesWithContentDescription(context.getString(
            com.forestry.counter.R.string.wood_illustration)).fetchSemanticsNodes().size >= 2 }
        capture("volumes")
        tap("wood_quality")
        compose.onNodeWithTag("quantity_0").performScrollTo().performTextReplacement("9,500")
        compose.onNodeWithTag("wood_apply").assertIsNotEnabled()
        device.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        compose.waitForIdle()
        if (compose.onAllNodesWithTag("wood_apply").fetchSemanticsNodes().isNotEmpty())
            compose.onNodeWithText(context.getString(com.forestry.counter.R.string.cancel)).performClick()
        tap("wood_compare")
        tap("wood_mode_ROADSIDE_UNIT")
        compose.onAllNodesWithText("1 554 €").assertCountEquals(2)
        capture("vente")
        compose.runOnIdle { theme.value = ThemeMode.DARK }
        capture("vente-sombre")
        tap("wood_market")
        compose.onNodeWithText("Fibois Nouvelle-Aquitaine", substring = true).performScrollTo().assertIsDisplayed()
        tap("wood_pdf")
        compose.onNodeWithTag("wood_print_sale").performClick()
        compose.runOnIdle { assertEquals(true, printed) }
    }

    @Test fun saisieDesProduitsEtDevisDepuisUneSimulationVide() {
        val draft = TimberDraft()
        val tab = mutableStateOf(WoodTab.VOLUME)
        compose.setContent {
            ForestryCounterTheme(themeMode = ThemeMode.LIGHT) {
                val scroll = rememberScrollState()
                LaunchedEffect(tab.value) { scroll.scrollTo(0) }
                Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(10.dp)) {
                    TimberPanels(sale.copy(products = draft.products, quotes = draft.quotes,
                        confirmed = draft.confirmed), draft, tab.value, null, {}, { tab.value = it }, {}, {})
                }
            }
        }
        fun tap(tag: String) = compose.onNodeWithTag(tag).performScrollTo().performClick()
        fun input(tag: String, text: String) {
            compose.onNodeWithTag(tag).performScrollTo().performTextReplacement(text)
        }
        tap("wood_quality")
        tap("add_grade_CH_SESSILE")
        listOf(products[0], products[2], products[1]).forEachIndexed { index, p ->
            input("product_$index", p.product)
            input("grade_$index", p.grade)
            input("quantity_$index", p.cubicMetres)
        }
        tap("wood_accept")
        compose.onNodeWithTag("wood_apply").assertIsEnabled().performClick()
        tap("wood_compare")
        tap("wood_mode_ROADSIDE_UNIT")
        tap("wood_cost")
        listOf("160", "60", "110").forEachIndexed { i, amount -> input("quote_price_$i", amount) }
        input("quote_logging", "546")
        input("quote_fees", "90")
        compose.onNodeWithTag("wood_apply").assertIsNotEnabled()
        input("quote_other", "0")
        compose.onNodeWithTag("wood_apply").assertIsEnabled().performClick()
        compose.onAllNodesWithText("1 554 €").assertCountEquals(2)
        compose.runOnIdle {
            assertEquals(roadside.prices, draft.quotes.getValue(roadside.mode).prices)
        }
    }

    @Test fun chaqueEssencePossedeUneIllustration() = runBlocking {
        val codes = CanonicalEssences.ALL.map { it.code }
        assertEquals(106, codes.size)
        val slots = codes.map { requireNotNull(ForestIllustrations.cell(it)) }
        assertEquals(104, slots.distinct().size)
        for (id in slots.map { it.first }.distinct()) {
            val img = requireNotNull(ForestIllustrations.load(context.assets, id))
            assertTrue(img.width > 1000 && img.height > 950)
        }
    }
}
