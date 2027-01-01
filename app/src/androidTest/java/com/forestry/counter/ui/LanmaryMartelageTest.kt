package com.forestry.counter.ui

import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forestry.counter.R
import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.data.preferences.ThemeMode
import com.forestry.counter.data.sync.hierarchy.BusinessMutationGuard
import com.forestry.counter.domain.model.*
import com.forestry.counter.presentation.MainActivity
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Recette locale uniquement. L’activité, la navigation, le catalogue botanique et la base sont ceux de l’APK.
 * Le pilote déclare le métier et prépare un martelage fictif sur un contour public par les dépôts applicatifs sur un AVD sans compte.
 */
@RunWith(AndroidJUnit4::class)
class LanmaryMartelageTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext as ForestryCounterApplication
    private val device = createAndroidComposeRule<MainActivity>()
    private val events = JSONArray()
    private val db get() = app.database
    private val forestId = "TEMOIN-LANMARY-AVD"
    private val folders = listOf("23")
    private val trace = JSONObject().put("parcours", events)
    private var scenario = "initialisation"

    private fun assertIsolated() {
        check(InstrumentationRegistry.getArguments().getString("instance") == "integration-5594")
        check(Build.HARDWARE in setOf("ranchu", "goldfish") && Build.VERSION.SDK_INT == 36)
        check(Settings.Global.getInt(app.contentResolver, Settings.Global.AIRPLANE_MODE_ON) == 1)
        check(app.getSystemService(ConnectivityManager::class.java).activeNetwork == null)
        check(app.identityRepository.session.value == null)
    }

    private val setup = object : ExternalResource() {
        override fun before() {
            org.junit.Assume.assumeTrue(com.forestry.counter.BuildConfig.DEBUG &&
                com.forestry.counter.BuildConfig.GSIE_API_BASE_URL == "http://127.0.0.1:18764/" &&
                InstrumentationRegistry.getArguments().getString("instance") == "integration-5594")
            assertIsolated()
            val languages = app.getSystemService(android.app.LocaleManager::class.java)
            val requested = android.os.LocaleList.forLanguageTags("fr")
            if (languages.applicationLocales != requested) languages.applicationLocales = requested
            trace.put("activite", MainActivity::class.java.name)
            runBlocking {
                withTimeout(60_000L) {
                    check(app.foretRepository.getAll().first().all { it.foretId == forestId })
                    check(app.parcelleRepository.getAllParcelles().first().all { it.id in folders.map { n -> "$forestId-p$n" } })
                    with(app.userPreferences) {
                        setAppLanguage("fr")
                        setLanguageSuggestionAnswered(true)
                        setUserProfession("technicien_prive")
                        setOnboardingCompleted(true)
                        setCoachMarkTourPending(false)
                        setCoachMarkTourCompleted(true)
                        setAnimationsEnabled(false)
                    }
                    app.essenceRepository.getAllEssences().first { table ->
                        val codes = table.map { it.code }
                        "CH_SESSILE" in codes && "PIN_MARITIME" in codes
                    }
                    val date = System.currentTimeMillis()
                    if (app.foretRepository.getById(forestId) == null) {
                        app.foretRepository.insert(Foret(forestId, "Forêt domaniale de Lanmary", "Exemple", null, null, null,
                            null, null, null, "24", null, createdAt = date, updatedAt = date))
                    }
                    for (n in folders) seed(n, date)
                }
            }
        }
    }
    @get:Rule val rules: RuleChain = RuleChain.outerRule(setup).around(device)

    private suspend fun seed(n: String, date: Long) {
        val p = "$forestId-p$n"
        val w = "$forestId-w$n"
        check(n == "23")
        val oak = 2
        val pine = 3
        val form = SurveyContextDraft(purpose = SurveyPurpose.MARKING)
        val contour = instrumentation.context.assets.open("lanmary-23.wkt").bufferedReader().use { it.readText().trim() }
        val existing = app.parcelleRepository.getParcelleById(p).first()
        check(existing == null || existing.shape == contour)
        if (existing == null) {
            app.parcelleRepository.insertParcelle(Parcelle(p, null, forestId, n, 16.989215942382813, contour, null, null, null, null,
                null, null, null, null, null, null, 4326, null, createdAt = date, updatedAt = date))
        }
        if (app.placetteRepository.getPlacetteById(w).first() == null) {
            app.placetteRepository.insertPlacette(Placette(w,p,"Toute la parcelle","ENTIRE_PARCEL",null,169892.15942382813,null,
                createdAt = date, updatedAt = date))
        }
        val surveys = app.inventaireSessionRepository
        if (surveys.getByPlacette(w).first().isEmpty()) {
            val guard = BusinessMutationGuard(app.identityRepository).capture(null)
            val session = surveys.startForPlacetteWithContext(p,w,form,guard)
            val taken = System.currentTimeMillis()
            app.tigeRepository.insertTiges(List(oak + pine) { index ->
                Tige("${session.sessionId}-$index",p,w,if (index<oak) "CH_SESSILE" else "PIN_MARITIME",
                    if (index<oak) 40.0 else 30.0, null,null,null,null,taken,null,null,null,null,sessionId = session.sessionId)
            })
            surveys.pauseMartelage(session.sessionId)
        }
        val checked = surveys.getByPlacette(w).first().single()
        check(app.surveyContextRepository.getContext(checked.sessionId)?.draft?.purpose == form.purpose)
        check(db.inventaireSessionDao().getLiveTrees(checked.sessionId).size==oak+pine)
    }

    private fun await(q: SemanticsMatcher): SemanticsNodeInteraction {
        device.waitUntil(55_000L) { device.onAllNodes(q).fetchSemanticsNodes().isNotEmpty() }
        return device.onAllNodes(q).onFirst()
    }

    private fun click(q: SemanticsMatcher, label: String, physical: Boolean = false) {
        events.put("Viser $label")
        val item = await(q and isEnabled())
        if (!item.isDisplayed()) item.performScrollTo()
        item.assertIsDisplayed().assertHasClickAction()
        if (physical) item.performTouchInput { click() } else item.performClick()
        device.waitForIdle()
        events.put("Action $label")
    }

    private fun tap(id: String, physical: Boolean = false) = click(hasTestTag(id), id, physical)

    private fun shot(name: String) {
        device.waitForIdle()
        SystemClock.sleep(900)
        val frame = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            val dest = File(app.cacheDir,"lanmary-$scenario-$name.png")
            dest.outputStream().use { check(frame.compress(Bitmap.CompressFormat.PNG,100,it)) }
            events.put("Image $name")
        } finally { frame.recycle() }
    }

    private fun strings(id: Int) = device.activity.getString(id)

    private fun throughSurvey(n: String) {
        check(n == "23")
        val title = "martelage"
        val target = "4,650"
        val parcelLabel = device.activity.getString(R.string.diag_scope_parcel_number, n)
        val label = strings(R.string.survey_preparation_marking)
        await(hasTestTag("explorer_SYNTHESE")).performScrollTo().assertIsDisplayed()
        shot("explorer")
        tap("explorer_SYNTHESE",true)
        val parcel = hasText(parcelLabel) and hasClickAction()
        await(parcel).assertExists()
        shot("parcelles")
        click(parcel,"parcelle $n",true)
        val survey = hasText("$label · ",substring=true) and hasClickAction()
        await(survey).assertExists()
        shot("$title-releves")
        click(survey,title,true)
        await(hasTestTag("family_edit_FEUILLUS")).assertExists()
        device.onAllNodesWithContentDescription(strings(R.string.journey_nav_open)).assertCountEquals(0)
        device.onNodeWithTag("family_confirm").assertIsNotEnabled()
        for ((key,serie,num) in listOf(Triple("FEUILLUS","RAPID",8), Triple("RESINEUX","SLOW",10))) {
            tap("family_edit_$key")
            tap("family_series")
            tap("family_series_$serie")
            tap("family_number")
            tap("family_number_$num")
            tap("family_save")
        }
        tap("family_d130")
        shot("$title-cubage")
        tap("family_confirm",true)
        await(hasTestTag("balance_volume")).assertTextContains("$target m³")
        device.onNodeWithTag("balance_banner").assertTextContains(parcelLabel)
        tap("balance_intent")
        tap("intent_CUT")
        await(hasTestTag("balance_basal")).assertIsSelected()
        shot("$title-bilan")
        tap("tab_SALE",true)
        await(hasTestTag("sale_STANDING_UNIT")).assertExists()
        shot("avant-saisie")
        tap("sale_field")
        await(hasTestTag("sale_field_area")).performScrollTo().assertTextContains("0,274 m³/ha", substring = true)
        await(hasTestTag("sale_field_lidar")).assertTextContains("20,4 m", substring = true)
        await(hasTestTag("sale_field_water")).assertTextContains("2,85 km", substring = true)
        await(hasTestTag("sale_field_weather")).performScrollTo().assertTextContains("108,2 mm", substring = true)
        shot("contexte")
        tap("sale_field")
        // Les archives territoriales ne doivent jamais remplir une offre du technicien.
        tap("wood_market")
        await(hasTestTag("market_edition")).assertTextContains("Automne 2024", substring = true)
        tap("market_CH_SESSILE")
        await(hasTestTag("market_range_oak_frame")).assertTextContains("70–100 €/m³", substring = true)
        shot("marche-chene")
        tap("market_PIN_MARITIME")
        await(hasTestTag("market_range_pine_box")).assertTextContains("22–28 €/m³", substring = true)
        device.onAllNodesWithTag("market_range_oak_frame").assertCountEquals(0)
        shot("marche-pin")
        tap("market_delivery_1")
        await(hasTestTag("market_missing")).assertIsDisplayed()
        shot("marche-absent")
        tap("market_CH_SESSILE")
        await(hasTestTag("market_range_oak_fuel")).assertTextContains("30–37 €/stère", substring = true)
        shot("marche-route")
        tap("market_delivery_2")
        await(hasTestTag("market_sale_2025-03-04")).assertTextContains("1 388 €", substring = true)
        await(hasTestTag("market_sale_2014-06-10")).assertTextContains("1 648 €", substring = true)
        shot("marche-ventes")
        tap("balance_dismiss")
        for (mode in listOf("STANDING", "ROADSIDE")) {
            await(hasTestTag("sale_${mode}_BLOCK")).assertTextContains("À saisir", substring = true)
                .assert(hasContentDescription("Sans offre", substring = true))
            await(hasTestTag("sale_${mode}_UNIT")).assertTextContains("À répartir", substring = true)
                .assert(hasContentDescription("Sans offre", substring = true))
        }
        events.put("Archives consultées, quatre offres vierges avant saisie")
        fun enter(tag: String, text: String) {
            val node = await(hasTestTag(tag))
            if (!node.isDisplayed()) node.performScrollTo()
            node.performTextReplacement(text)
            device.waitForIdle()
        }
        tap("sale_species_CH_SESSILE",true)
        tap("grade_Sciage_B",true)
        enter("grade_value_0","1,600")
        tap("grade_Sciage_C",true)
        tap("fill_1")
        shot("chene")
        tap("save_grade",true)
        tap("sale_species_PIN_MARITIME")
        tap("grade_Sciage_B",true)
        tap("fill_0")
        tap("save_grade",true)
        tap("wood_market")
        tap("market_CH_SESSILE")
        await(hasTestTag("market_grades")).assertTextContains("Sciage B", substring = true)
            .assertTextContains("Sciage C", substring = true)
        shot("marche-tri")
        tap("balance_dismiss")
        for (mode in listOf("STANDING_BLOCK", "STANDING_UNIT", "ROADSIDE_BLOCK", "ROADSIDE_UNIT")) {
            await(hasTestTag("sale_$mode")).assertTextContains("À saisir", substring = true)
                .assert(hasContentDescription("Sans offre", substring = true))
        }
        fun enterOffer(key:String, vararg prices:String) {
            tap("sale_$key")
            if (prices.size == 1) enter("quote_lot",prices.first())
            else prices.forEachIndexed { index, p -> enter("quote_price_$index",p) }
            if (key.startsWith("ROADSIDE")) enter("quote_logging","112")
            enter("quote_fees","18")
            enter("quote_other","2")
            tap("save_offer",true)
        }
        enterOffer("STANDING_BLOCK","350")
        enterOffer("STANDING_UNIT","145","85","36")
        enterOffer("ROADSIDE_BLOCK","475")
        enterOffer("ROADSIDE_UNIT","180","115","60")
        await(hasTestTag("sale_difference")).assertTextContains("+22 €",substring=true)
        fun amounts(expected: List<Int>) {
            listOf("STANDING_BLOCK", "STANDING_UNIT", "ROADSIDE_BLOCK", "ROADSIDE_UNIT").zip(expected).forEach { (key, euros) ->
                await(hasTestTag("sale_$key")).assertTextContains("$euros €", substring = true)
                events.put("$key · $euros €")
            }
        }
        amounts(listOf(330, 361, 343, 383))
        tap("wood_market")
        tap("market_PIN_MARITIME")
        await(hasTestTag("market_grades")).assertTextContains("Sciage B", substring = true)
        tap("balance_dismiss")
        amounts(listOf(330, 361, 343, 383))
        events.put("Prix et frais inchangés après nouvelle consultation")
        tap("sale_basis_1")
        amounts(listOf(350, 381, 475, 515))
        shot("brut")
        tap("sale_basis_0")
        device.onNodeWithTag("balance_scroll").performScrollToIndex(0)
        shot("vente")
        tap("sale_compare",true)
        await(hasTestTag("sale_threshold")).assertTextContains("134 €",substring=true)
        shot("comparaison")
        tap("balance_dismiss")
        tap("tab_SUMMARY",true)
        await(hasTestTag("balance_volume")).assertTextContains("$target m³")
        tap("balance_back",true)
        await(hasTestTag("journey_explorer")).assertExists()
        events.put("Retour Explorer depuis $title")
    }

    private fun runThrough(theme: ThemeMode) {
        scenario = if (theme == ThemeMode.DARK) "sombre" else "clair"
        try {
            runBlocking { app.userPreferences.setThemeMode(theme) }
            val titre = strings(R.string.journey_nav_explorer)
            check(titre == "Explorer") { "La langue de l’activité doit être le français." }
            // La barre Material fusionne la légende avec l’onglet et retire la description redondante.
            val explorer = hasText(titre) and isSelectable() and hasClickAction()
            await(explorer).assertIsDisplayed()
            // L’onglet existe pendant le chargement. Attendre la première donnée du dossier hors ligne.
            await(hasText("Forêt domaniale", substring = true)).assertIsDisplayed()
            events.put("Accueil prêt")
            shot("depart")
            click(explorer,"onglet Explorer",true)

            throughSurvey("23")
            assertIsolated()
            trace.put("statut","ok")
        } catch (e: Throwable) {
            trace.put("statut","interrompu")
            runCatching { shot("diagnostic") }
            runCatching {
                val tree = device.onAllNodes(isRoot()).printToString(45)
                File(app.cacheDir,"lanmary-$scenario-arbre.txt").writeText(tree.take(48000))
            }
            throw e
        } finally {
            File(app.cacheDir,"lanmary-$scenario.json").writeText(trace.toString(2))
        }
    }

    @Test fun preparerLanmary() {
        check(runBlocking { app.parcelleRepository.getAllParcelles().first().single().name } == "23")
        assertIsolated()
    }

    @Test fun depuisAccueilClair() = runThrough(ThemeMode.LIGHT)
    @Test fun depuisAccueilSombre() = runThrough(ThemeMode.DARK)
}
