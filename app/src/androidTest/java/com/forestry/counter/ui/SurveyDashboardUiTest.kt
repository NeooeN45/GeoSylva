package com.forestry.counter.ui

import android.content.res.Configuration
import android.os.SystemClock
import android.view.ContextThemeWrapper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forestry.counter.data.local.BusinessReadIdentityFixture
import com.forestry.counter.data.local.ForestryDatabase
import com.forestry.counter.data.local.entity.HierarchySyncAssociationEntity
import com.forestry.counter.data.mapper.*
import com.forestry.counter.data.preferences.ThemeMode
import com.forestry.counter.data.preferences.UserPreferencesManager
import com.forestry.counter.data.repository.*
import com.forestry.counter.data.service.MetadataService
import com.forestry.counter.data.sync.ParcelMutationJournal
import com.forestry.counter.data.sync.hierarchy.BusinessMutationGuard
import com.forestry.counter.data.sync.hierarchy.BusinessReadAccess
import com.forestry.counter.domain.calculation.*
import com.forestry.counter.domain.model.*
import com.forestry.counter.presentation.screens.forestry.MartelageScreen
import com.forestry.counter.presentation.theme.ForestryCounterTheme
import java.time.Instant
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** Exerce le véritable écran du technicien avec des observations de test en mémoire. */
internal class BalanceScreenFixture {
    val compose = createComposeRule()
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val date = Instant.parse("2026-12-13T09:30:00Z").toEpochMilli()
    private val common = SurveyContextDraft(populationReference = "Démonstration 23",
        protocolReference = "Pied à pied", protocolVersion = "1", inventoriedHorizontalAreaM2 = 10_000.0,
        areaSourceReference = "Plan 23")

    private val visible = mutableStateOf(true)
    private val user = BusinessReadIdentityFixture()
    private var memory: ForestryDatabase? = null
    private var unchanged: suspend () -> Boolean = { true }

    val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun after() { memory?.close() }
    }).around(compose)

    private class FieldClock : MartelageClock {
        var time = 0L
        override fun read() = MartelageClockReading(time, time - Instant.parse("2026-12-01T00:00:00Z").toEpochMilli(), 7)
    }

    /** Prépare la référence en empruntant la transaction de clôture réellement utilisée sur le terrain. */
    private suspend fun closeInventory(
        db: ForestryDatabase, sessions: InventaireSessionRepositoryImpl, session: InventaireSession,
        catalog: EssenceRepositoryImpl, expectedVolume: Double = 19.5, expectedCount: Int = 20,
    ) {
        val dao = db.inventaireSessionDao()
        val p = checkNotNull(dao.getLiveParent(session.parcelleId)).toParcelle()
        val plot = checkNotNull(dao.getLivePlot(p.id, checkNotNull(session.placetteId))).toPlacette()
        val trees = dao.getLiveTrees(session.sessionId).map { it.toTige() }
        val species = catalog.getAllEssences().first()
        val origin = FamilyCubageSource(p, plot, session, trees, species)
        val volume = requireNotNull(FamilyCubage.confirm(origin, FamilyCubage.open(origin), mapOf(
            CubageFamily.FEUILLUS to FamilySelection(FamilyTariff(SchaefferSeries.RAPID, 8), true),
            CubageFamily.RESINEUX to FamilySelection(FamilyTariff(SchaefferSeries.SLOW, 10), true),
        )))
        val plan = FamilyTariffPlan(volume.confirmations, volume.families, volume.sourceFingerprint)
        val params = SynthesisParameters(selectedPlotId = plot.id, familyPlan = plan, sourcePolicy = FamilyTariffPlan.POLICY)
        val report = SynthesisReportCalculator.calculate(p, listOf(plot), trees, species.associate { it.code to it.name },
            params, session.sessionId, session.campaignId, session.revisionNumber, session.dateDebut + 90_000L)
        check(report.volumeM3 == expectedVolume && report.observationCount == expectedCount)
        val calculation = MartelageCalculationSnapshotV1(report.generatedAt, report.engineVersion,
            Json.encodeToJsonElement(params).jsonObject, Json.encodeToJsonElement(report).jsonObject, volume.sourceFingerprint)
        val closed = sessions.closeMartelage(session.sessionId, calculation)
        val context = checkNotNull(sessions.getContext(session.sessionId))
        val snapshot = checkNotNull(sessions.getClosedSnapshot(session.sessionId))
        check(context.isSealed && closed.closedSnapshotJson != null)
        val previous = unchanged
        unchanged = {
            previous() && sessions.getById(session.sessionId)?.closedSnapshotJson == closed.closedSnapshotJson &&
                sessions.getClosedSnapshot(session.sessionId) == snapshot &&
                sessions.getContext(session.sessionId) == context
        }
    }

    fun verifyArchive() { runBlocking { check(unchanged()) { "L’inventaire clôturé a changé" } } }
    fun switchAccount() { user.login("HORS-DOSSIER-" + SystemClock.elapsedRealtime()) }

    fun open(
        marking: Boolean, dark: Boolean, reference: Boolean = false, twoFamilies: Boolean = true,
        earlierInventory: Boolean = false,
    ) {
        val db = Room.inMemoryDatabaseBuilder(context, ForestryDatabase::class.java).build()
        memory = db
        val owner = "ESSAI-BILAN-" + SystemClock.elapsedRealtime()
        user.login(owner)
        val access = BusinessReadAccess(user, db.parcelSyncDao())
        val metadata = MetadataService { user.session.value?.accountId }
        val guard = BusinessMutationGuard(user)::capture
        val clock = FieldClock()
        val sessions = InventaireSessionRepositoryImpl(db.inventaireSessionDao(), metadata, clock, guard,
            access, db.surveyContextDao(), db.observationQualificationDao())
        val plots = PlacetteRepositoryImpl(db.placetteDao(), metadata, guard, access)
        val journal = ParcelMutationJournal(db.parcelleDao(), db.parcelSyncDao(), db.parcelSyncOperationDao(), null,
            { metadata.currentAccountId() }, mutationGuardFactory = guard)
        val parcels = ParcelleRepositoryImpl(db.parcelleDao(), metadata, journal, db.tigeDao(), db.placetteDao(), access)
        val stems = TigeRepositoryImpl(db.tigeDao(), metadata, clock, guard, access)
        val species = EssenceRepositoryImpl(db.essenceDao(), metadata)
        val forests = ForetRepositoryImpl(db.foretDao(), metadata, db.parcelSyncDao(), db.parcelSyncOperationDao(),
            guard, readAccess = access)
        val calculator = ForestryCalculator(ParameterRepositoryImpl(db.parameterDao()))
        val prefs = UserPreferencesManager(context)
        val parcelle = Parcelle("P", null, "F", "23", 1.0, null, null, null, null, null,
            null, null, null, null, null, null, 4326, null, createdAt = date, updatedAt = date)
        val plot = Placette("W", parcelle.id, "Toute la parcelle", "ENTIRE_PARCEL", null, 10_000.0, null,
            createdAt = date, updatedAt = date)
        suspend fun record(cut: Boolean, whenTaken: Long, oak: Int, pine: Int): InventaireSession {
            clock.time = whenTaken
            val form = common.copy(
                purpose = if (cut) SurveyPurpose.MARKING else SurveyPurpose.INVENTORY,
                populationScope = if (cut) SurveyPopulationScope.MARKED_STEMS else SurveyPopulationScope.ALL_STEMS,
                inventoryComplete = if (cut) null else true,
            )
            val survey = sessions.startForPlacetteWithContext(parcelle.id, plot.id, form, guard(owner))
            stems.insertTiges(List(oak + pine) { index ->
                Tige("${survey.sessionId}-$index", parcelle.id, plot.id,
                    if (index < oak) "CH_SESSILE" else "PIN_MARITIME", if (index < oak) 40.0 else 30.0,
                    null, null, null, null, whenTaken + index, null, null, null, null, sessionId = survey.sessionId)
            })
            clock.time += 100_000L
            return sessions.pauseMartelage(survey.sessionId)
        }
        val session = runBlocking {
            db.foretDao().insert(Foret("F", "Forêt de démonstration", "Exemple", null, null, null,
                null, null, null, null, null, createdAt = date, updatedAt = date).toEntity())
            db.parcelleDao().insertParcelle(parcelle.toParcelleEntity())
            db.placetteDao().insertNewPlacettes(listOf(plot.toPlacetteEntity()))
            db.hierarchySyncDao().insertAssociation(HierarchySyncAssociationEntity(
                forestId = "F", accountId = owner, apiOrigin = "https://test.invalid",
                activatedAt = date, lastCapturedHash = null, serverVersion = null, lastSuccessAt = null, lastErrorCode = null,
            ))
            species.insertEssence(Essence("CH_SESSILE", "Chêne sessile", "Feuillu", null))
            species.insertEssence(Essence("PIN_MARITIME", "Pin maritime", "Résineux", null))
            if (earlierInventory) closeInventory(db, sessions, record(false, date - 172_800_000L, 20, 20), species, 39.0, 40)
            if (reference) closeInventory(db, sessions, record(false, date - 86_400_000L, 10, 10), species)
            record(marking, date, if (marking) 2 else 10, if (!twoFamilies) 0 else if (marking) 3 else 10)
        }
        compose.setContent {
            if (!visible.value) return@setContent
            val activite = LocalContext.current
            val french = remember(activite) {
                ContextThemeWrapper(activite, 0).apply {
                    applyOverrideConfiguration(Configuration(activite.resources.configuration).apply { setLocale(Locale.FRANCE) })
                }
            }
            CompositionLocalProvider(LocalContext provides french, LocalConfiguration provides french.resources.configuration) {
                ForestryCounterTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                    MartelageScreen("PLACETTE", "F", parcelle.id, plot.id, species, stems, parcels, calculator, prefs,
                        forestRepository = forests,
                        onNavigateToMap = {}, placetteRepository = plots, sessionRepository = sessions,
                        initialSessionId = session.sessionId, businessReadAccess = access, onNavigateBack = { visible.value = false })
                }
            }
        }
        waitFor("tab_RATES")
        waitFor("family_edit_FEUILLUS")
    }

    fun waitFor(tag: String) {
        compose.waitUntil(65_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    }

    fun tap(tag: String) {
        compose.waitUntil(60_000) {
            compose.onAllNodes(hasTestTag(tag) and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        val control = compose.onNodeWithTag(tag)
        if (!control.isDisplayed()) control.performScrollTo()
        control.assertIsEnabled().performClick()
        compose.waitForIdle()
    }

    fun pick(family: String, series: String, number: Int, default: Boolean = false) {
        tap("family_edit_$family")
        tap("family_series")
        tap("family_series_$series")
        tap("family_number")
        tap("family_number_$number")
        if (default) tap("family_default")
        tap("family_save")
    }

    fun leaveAndReturn() {
        tap("balance_back")
        compose.onNodeWithTag("balance_volume").assertDoesNotExist()
        compose.runOnIdle { visible.value = true }
        waitFor("family_edit_FEUILLUS")
    }

    fun chooseBoth() {
        pick("FEUILLUS", "RAPID", 8)
        pick("RESINEUX", "SLOW", 10)
    }

    fun confirm(expected: String) {
        compose.onNodeWithTag("family_confirm").assertIsNotEnabled()
        tap("family_d130")
        tap("family_confirm")
        volume(expected)
    }

    fun volume(expected: String) {
        waitFor("balance_volume")
        compose.onNodeWithTag("balance_volume").assertTextContains("$expected m³")
    }

    /** Cinq tiges marquées. Les prix fictifs sont saisis depuis les champs du technicien. */
    fun sales(dark: Boolean, capture: (String) -> Unit = {}) {
        fun input(tag: String, raw: String) {
            waitFor(tag)
            val field = compose.onNodeWithTag(tag)
            if (!field.isDisplayed()) field.performScrollTo()
            field.performTextReplacement(raw)
            // L’ouverture du clavier Android déplace le bas du panneau après la saisie.
            // Attendre la fin de cette transition avant le prochain appui réel.
            InstrumentationRegistry.getInstrumentation().uiAutomation.waitForIdle(300L, 10_000L)
            compose.waitForIdle()
        }
        fun validateGrade() {
            tap("save_grade")
            // Le tableau existe aussi derrière la fenêtre. Attendre sa fermeture explicite.
            compose.waitUntil(10_000L) { compose.onAllNodesWithTag("save_grade").fetchSemanticsNodes().isEmpty() }
        }
        fun checkValue(tag: String, expected: String) {
            waitFor(tag)
            compose.onNodeWithTag(tag).assertTextContains(expected, substring = true)
        }
        fun page(id: String) {
            compose.onNodeWithTag("balance_scroll").performScrollToIndex(0)
            compose.waitForIdle()
            capture(id)
        }
        fun pricing(key: String, expected: String, vararg prices: String) {
            checkValue("sale_$key", "À saisir")
            tap("sale_$key")
            compose.onNodeWithTag("save_grade").assertDoesNotExist()
            waitFor("quote_fees")
            compose.onNodeWithTag("save_offer").assertIsNotEnabled()
            if (key.endsWith("UNIT")) prices.forEachIndexed { index, price -> input("quote_price_$index", price) }
            else input("quote_lot", prices.single())
            if (key.startsWith("ROADSIDE")) input("quote_logging", "112")
            input("quote_fees", "18")
            compose.onNodeWithTag("save_offer").assertIsNotEnabled()
            input("quote_other", "2")
            checkValue("sale_total", expected)
            tap("save_offer")
            checkValue("sale_$key", expected)
        }
        open(marking = true, dark = dark, reference = true)
        chooseBoth()
        confirm("4,650")
        tap("balance_intent")
        tap("intent_CUT")
        tap("tab_SALE")
        waitFor("sale_STANDING_BLOCK")
        page("depart")
        tap("sale_species_CH_SESSILE")
        tap("grade_Sciage_B")
        input("grade_value_0", "1,600")
        tap("grade_Sciage_C")
        input("grade_value_1", "0,801")
        compose.onNodeWithTag("save_grade").assertIsNotEnabled()
        tap("fill_1")
        checkValue("grade_remaining", "0,000")
        tap("grade_help")
        waitFor("grade_return")
        capture("criteres")
        tap("grade_return")
        checkValue("grade_value_1", "0,800")
        capture("qualites")
        validateGrade()
        tap("wood_quality")
        tap("grade_Sciage_B")
        tap("fill_0")
        checkValue("grade_value_0", "2,250")
        capture("pin")
        validateGrade()
        checkValue("sale_STANDING_UNIT", "À saisir")
        checkValue("sale_ROADSIDE_UNIT", "À saisir")
        pricing("STANDING_BLOCK", "330 €", "350")
        pricing("ROADSIDE_BLOCK", "343 €", "475")
        pricing("STANDING_UNIT", "361 €", "145", "85", "36")
        pricing("ROADSIDE_UNIT", "383 €", "180", "115", "60")
        checkValue("sale_difference", "+22 €")
        tap("sale_species_CH_SESSILE")
        input("grade_value_0", "1.6")
        validateGrade()
        checkValue("sale_STANDING_UNIT", "361 €")
        page("vente")
        tap("sale_compare")
        checkValue("sale_threshold", "134 €")
        capture("comparaison")
        tap("sale_reference")
        waitFor("reference_0")
        capture("reference")
        tap("reference_0")
        checkValue("compare_mode_3", "+53 €")
        tap("compare_mode_1")
        checkValue("compare_mode_3", "+22 €")
        tap("sale_detail")
        tap("detail_0")
        checkValue("sale_total", "330 €")
        tap("sale_detail")
        tap("detail_3")
        tap("sale_edit")
        checkValue("quote_logging", "112")
        capture("frais")
        input("quote_logging", "134")
        checkValue("sale_total", "361 €")
        tap("balance_dismiss")
        checkValue("sale_total", "383 €")
        tap("balance_dismiss")
        tap("sale_basis_1")
        checkValue("sale_difference", "+134 €")
        page("brut")
        tap("sale_difference")
        checkValue("compare_mode_3", "+134 €")
        capture("comparaison-brut")
        tap("balance_dismiss")
        tap("sale_basis_0")
        tap("wood_pdf")
        waitFor("wood_print_sale")
        capture("documents")
        tap("balance_dismiss")
        tap("sale_species_CH_SESSILE")
        input("grade_value_0", "1,500")
        tap("fill_1")
        validateGrade()
        checkValue("sale_STANDING_BLOCK", "330 €")
        checkValue("sale_ROADSIDE_BLOCK", "343 €")
        checkValue("sale_STANDING_UNIT", "À revoir")
        checkValue("sale_ROADSIDE_UNIT", "À revoir")
        page("revision")
        tap("sale_STANDING_UNIT")
        checkValue("quote_price_0", "145")
        checkValue("sale_total", "355 €")
        tap("save_offer")
        checkValue("sale_ROADSIDE_UNIT", "À revoir")
        tap("sale_ROADSIDE_UNIT")
        tap("save_offer")
        checkValue("sale_difference", "+21,50 €")
        tap("tab_SUMMARY")
        volume("4,650")
        tap("balance_intent")
        tap("intent_KEEP")
        tap("tab_SALE")
        waitFor("sale_blocked")
        compose.onNodeWithTag("sale_compare").assertDoesNotExist()
        tap("sale_intent")
        tap("intent_CUT")
        checkValue("sale_STANDING_BLOCK", "À saisir")
        verifyArchive()
    }
}

@RunWith(AndroidJUnit4::class)
class SurveyDashboardUiTest {
    private val screen = BalanceScreenFixture()
    @get:Rule val rules = screen.rules
    private val compose = screen.compose

    @Test fun triEtQuatreOffresAvecRevalidation() = screen.sales(false)

    @Test fun essaiDeuxFamillesPuisConfirmationSansRemplacerLeBilan(): Unit = with(screen) {
        open(marking = false, dark = false)
        chooseBoth()
        confirm("19,500")
        tap("balance_stems")
        volume("19,500")
        tap("balance_bar")
        waitFor("shares_table")
        compose.onNodeWithText("61,5 %", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("38,5 %", useUnmergedTree = true).assertExists()
        tap("balance_dismiss")
        tap("balance_diameters")
        waitFor("diameter_table")
        tap("balance_dismiss")
        tap("tab_RATES")
        tap("family_compare")
        compose.onNodeWithText("20,667", useUnmergedTree = true).assertExists()
        tap("family_apply")
        compose.onNodeWithTag("family_confirm").assertIsNotEnabled()
        tap("tab_SUMMARY")
        volume("19,500")
        tap("tab_RATES")
        confirm("20,667")
        tap("wood_pdf")
        waitFor("wood_print_volumes")
        compose.onNodeWithTag("wood_print_sale").assertDoesNotExist()
    }

    @Test fun martelageEnReserveEtSansInventaire(): Unit = with(screen) {
        open(marking = true, dark = true)
        chooseBoth()
        confirm("4,650")
        tap("tab_SALE")
        waitFor("sale_blocked")
        tap("sale_intent")
        tap("intent_KEEP")
        waitFor("sale_blocked")
        compose.onNodeWithTag("sale_STANDING_BLOCK").assertDoesNotExist()
        tap("sale_intent")
        tap("intent_CUT")
        waitFor("sale_STANDING_BLOCK")
        compose.onNodeWithTag("sale_basis_0").assertIsSelected()
        tap("sale_basis_1")
        compose.onNodeWithTag("sale_basis_1").assertIsSelected()
        compose.onNodeWithTag("sale_basis_0").assertIsNotSelected()
        WoodSaleMode.modes.forEach { compose.onNodeWithTag("sale_${it.delivery}_${it.settlement}").assertExists() }
        tap("sale_ROADSIDE_UNIT")
        waitFor("grade_Sciage_B")
        tap("grade_Sciage_B")
        tap("fill_0")
        tap("grade_Sciage_C")
        compose.onNodeWithTag("fill_1").assertIsNotEnabled()
        compose.onNodeWithTag("save_grade").assertIsNotEnabled()
        tap("balance_dismiss")
        tap("sale_compare")
        compose.onNodeWithTag("compare_mode_3").assertExists()
        tap("balance_dismiss")
        tap("tab_SUMMARY")
        tap("balance_link")
        waitFor("harvest_empty")
        compose.onNodeWithTag("harvest_confirm").assertDoesNotExist()
    }

    @Test fun inventaireVerifieInclusPuisDetache(): Unit = with(screen) {
        open(marking = true, dark = false, reference = true)
        chooseBoth()
        confirm("4,650")
        tap("balance_intent")
        tap("intent_CUT")
        tap("balance_link")
        waitFor("harvest_accept")
        compose.onNodeWithTag("harvest_confirm").assertIsNotEnabled()
        tap("harvest_accept")
        tap("harvest_confirm")
        waitForHarvest("14,850", "19,500", "23,8")
        tap("balance_stems")
        compose.onNodeWithTag("balance_link").assertTextContains("Prélèvement · tiges")
            .assertTextContains("Restant estimé · 15 tiges sur 20 tiges").assertTextContains("25,0 %")
        tap("balance_basal")
        compose.onNodeWithTag("balance_link").assertTextContains("Prélèvement · m²")
            .assertTextContains("Restant estimé · 1,500 m² sur 1,963 m²").assertTextContains("23,6 %")
        tap("balance_species_CH_SESSILE")
        waitFor("species_remaining")
        assertSheetValue("Feuillus · 2 tiges")
        assertSheetValue("8 tiges · 9,600 m³")
        tap("balance_dismiss")
        tap("balance_link")
        waitFor("harvest_table")
        assertSheetValue("14,850")
        tap("harvest_detach")
        verifyArchive()
        compose.onNodeWithText("Aucun inventaire lié", useUnmergedTree = true).assertExists()
    }

    // Le titre du panneau peut être composé avant ses lignes de données.
    private fun assertSheetValue(text: String) {
        compose.waitUntil(20_000L) {
            compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        val value = compose.onNodeWithText(text, useUnmergedTree = true)
        if (!value.isDisplayed()) value.performScrollTo()
        value.assertIsDisplayed()
    }

    private fun waitForHarvest(volume: String, before: String, percentage: String) {
        screen.tap("balance_volume")
        val text = "Restant estimé · $volume m³ sur $before m³"
        compose.waitUntil(45_000) {
            compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("balance_link").assertHasClickAction().assertTextContains("Prélèvement · m³")
            .assertTextContains(text).assertTextContains("$percentage %")
    }

    @Test fun deuxInventairesExigentUnChoixEtUneAttestationPropreAuDossier(): Unit = with(screen) {
        open(marking = true, dark = true, reference = true, earlierInventory = true)
        chooseBoth()
        confirm("4,650")
        tap("balance_intent")
        tap("intent_CUT")
        tap("balance_link")
        waitFor("inventory_1")
        compose.onNodeWithTag("inventory_0").assertIsNotSelected().assertTextContains("19,500 m³", substring = true)
        compose.onNodeWithTag("inventory_1").assertIsNotSelected().assertTextContains("39,000 m³", substring = true)
        compose.onNodeWithTag("harvest_accept").assertDoesNotExist()
        compose.onNodeWithTag("harvest_confirm").assertDoesNotExist()
        tap("inventory_0")
        tap("harvest_accept")
        compose.onNodeWithTag("harvest_confirm").assertIsEnabled()
        tap("inventory_1")
        compose.onNodeWithTag("inventory_1").assertIsSelected()
        compose.onNodeWithTag("inventory_0").assertIsNotSelected()
        compose.onNodeWithTag("harvest_confirm").assertIsNotEnabled()
        tap("harvest_accept")
        tap("harvest_confirm")
        waitForHarvest("34,350", "39,000", "11,9")
        tap("balance_intent")
        tap("intent_KEEP")
        compose.onNodeWithText("Restant estimé · 34,350 m³ sur 39,000 m³", useUnmergedTree = true).assertDoesNotExist()
        tap("tab_SALE")
        waitFor("sale_blocked")
        verifyArchive()
    }

    @Test fun uneSeuleFamilleEtDefautDistinctDuDernierChoix(): Unit = with(screen) {
        open(marking = false, dark = true, twoFamilies = false)
        compose.onNodeWithTag("family_edit_RESINEUX").assertDoesNotExist()
        pick("FEUILLUS", "RAPID", 8, default = true)
        confirm("12,000")
        tap("tab_RATES")
        tap("family_compare")
        waitFor("trial_FEUILLUS_series")
        compose.onNodeWithTag("freeze_FEUILLUS").assertDoesNotExist()
        compose.onNodeWithTag("freeze_RESINEUX").assertDoesNotExist()
        tap("balance_dismiss")
        pick("FEUILLUS", "RAPID", 9)
        confirm("12,750")
        tap("tab_RATES")
        tap("family_edit_FEUILLUS")
        waitFor("family_restore")
        compose.onNodeWithTag("family_last").assertTextContains("Schaeffer rapide n° 9")
        compose.onNodeWithTag("family_restore").assertTextContains("Schaeffer rapide n° 8")
        tap("family_restore")
        tap("family_save")
        confirm("12,000")
    }

    @Test fun retourSurLeReleveAvecDefautEtDernierChoixDistincts(): Unit = with(screen) {
        open(marking = false, dark = true)
        pick("FEUILLUS", "RAPID", 8, default = true)
        pick("RESINEUX", "SLOW", 10)
        confirm("19,500")
        tap("tab_RATES")
        pick("FEUILLUS", "RAPID", 9)
        confirm("20,250")
        leaveAndReturn()
        compose.onNodeWithTag("family_total").assertTextEquals("19,500 m³")
        compose.onNodeWithTag("family_confirm").assertIsNotEnabled()
        compose.onNodeWithTag("tab_SUMMARY").assertIsNotEnabled()
        compose.onNodeWithTag("wood_pdf").assertDoesNotExist()
        tap("family_edit_FEUILLUS")
        waitFor("family_last")
        compose.onNodeWithTag("family_last").assertTextContains("Schaeffer rapide n° 9")
        tap("balance_dismiss")
        confirm("19,500")
    }

    @Test fun lesIndicateursPilotentLesPartsEtRestentSelectionnesAuRetourDuCubage(): Unit = with(screen) {
        open(marking = false, dark = false)
        chooseBoth()
        confirm("19,500")
        compose.onNodeWithTag("balance_basal").assertIsSelected()
        compose.onNodeWithTag("balance_species_CH_SESSILE").assertTextContains("1,257 m²")
        tap("balance_volume")
        compose.onNodeWithTag("balance_volume").assertIsSelected()
        compose.onNodeWithTag("balance_species_CH_SESSILE").assertTextContains("12,000 m³")
        tap("balance_stems")
        compose.onNodeWithTag("balance_stems").assertIsSelected()
        compose.onNodeWithTag("balance_species_CH_SESSILE").assertTextContains("10 tiges")
        tap("balance_metric")
        waitFor("shares_table")
        assertSheetValue("64,0 %")
        tap("balance_dismiss")
        tap("tab_RATES")
        tap("tab_SUMMARY")
        volume("19,500")
        compose.onNodeWithTag("balance_stems").assertIsSelected()
        compose.onNodeWithTag("balance_basal").assertIsNotSelected()
    }

    @Test fun unTarifFigeConserveSonNumeroEtNeChangeLeBilanQuApresConfirmation(): Unit = with(screen) {
        open(marking = false, dark = true)
        chooseBoth()
        confirm("19,500")
        tap("tab_RATES")
        tap("family_compare")
        tap("freeze_RESINEUX")
        compose.onNodeWithTag("freeze_RESINEUX").assertIsOn()
        compose.onNodeWithTag("trial_RESINEUX_number").assertDoesNotExist()
        compose.onNodeWithTag("trial_RESINEUX_initial").assertTextContains("Schaeffer lent n° 10 · tarif de départ")
        assertSheetValue("20,250")
        tap("freeze_FEUILLUS")
        compose.onNodeWithTag("family_apply").assertIsNotEnabled()
        tap("freeze_RESINEUX")
        compose.onNodeWithTag("trial_RESINEUX_number").assertTextContains("n° 11")
        assertSheetValue("19,917")
        tap("freeze_FEUILLUS")
        tap("freeze_RESINEUX")
        tap("family_apply")
        compose.onNodeWithTag("family_total").assertTextEquals("20,250 m³")
        compose.onNodeWithTag("family_confirm").assertIsNotEnabled()
        tap("tab_SUMMARY")
        volume("19,500")
        tap("tab_RATES")
        confirm("20,250")
        compose.onNodeWithTag("balance_basal").assertTextContains("1,963 m²")
        compose.onNodeWithTag("balance_stems").assertTextContains("20")
    }

    @Test fun essaiInteractifSansEcraserLeChoixNiLaConfirmation(): Unit = with(screen) {
        open(marking = false, dark = true)
        chooseBoth()
        confirm("19,500")
        tap("tab_RATES")
        tap("family_compare")
        tap("trial_RESINEUX_number")
        compose.onNodeWithTag("trial_RESINEUX_number_11").assertIsDisplayed()
        tap("trial_RESINEUX_number_20")
        tap("trial_RESINEUX_number")
        compose.onNodeWithTag("trial_RESINEUX_number_20").assertIsDisplayed()
        tap("trial_RESINEUX_number_1")
        tap("trial_RESINEUX_number")
        compose.onNodeWithTag("trial_RESINEUX_number_1").assertIsDisplayed()
        tap("trial_RESINEUX_number_10")
        compose.onNodeWithText("20,250", useUnmergedTree = true).assertExists()
        tap("trial_FEUILLUS_number")
        tap("trial_FEUILLUS_number_8")
        compose.onNodeWithTag("family_apply").assertIsNotEnabled()
        tap("trial_FEUILLUS_series")
        tap("trial_FEUILLUS_series_SLOW")
        compose.onNodeWithTag("family_apply").assertIsEnabled()
        tap("balance_dismiss")
        compose.onNodeWithTag("family_total").assertTextEquals("19,500 m³")
        tap("tab_SUMMARY")
        volume("19,500")
    }

    @Test fun changementDeCompteMasqueLesChiffresEtLaComparaison(): Unit = with(screen) {
        open(marking = false, dark = false)
        chooseBoth()
        confirm("19,500")
        tap("tab_RATES")
        tap("family_compare")
        waitFor("tariff_comparison")
        switchAccount()
        compose.waitUntil(45_000) {
            compose.onAllNodesWithTag("tariff_comparison").fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithTag("family_total").assertDoesNotExist()
        compose.onNodeWithTag("balance_volume").assertDoesNotExist()
        compose.onNodeWithTag("wood_pdf").assertDoesNotExist()
        compose.onNodeWithText("Chêne sessile", useUnmergedTree = true).assertDoesNotExist()
    }
}
