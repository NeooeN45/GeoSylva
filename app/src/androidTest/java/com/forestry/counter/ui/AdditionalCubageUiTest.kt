package com.forestry.counter.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.core.app.ActivityOptionsCompat
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.forestry.counter.data.local.CanonicalEssences
import com.forestry.counter.data.preferences.ThemeMode
import com.forestry.counter.domain.calculation.*
import com.forestry.counter.domain.model.*
import androidx.compose.runtime.*
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.forestry.counter.data.local.BusinessReadIdentityFixture
import com.forestry.counter.data.local.ForestryDatabase
import com.forestry.counter.data.preferences.SurveyTariffStore
import com.forestry.counter.data.sync.hierarchy.BusinessReadAccess
import com.forestry.counter.presentation.screens.forestry.*
import java.io.File
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import com.forestry.counter.presentation.theme.ForestryCounterTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AdditionalCubageUiTest {
    @get:Rule val compose = createComposeRule()
    private val start = 1700000000000L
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

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    @get:Rule val temporary = TemporaryFolder(context.cacheDir)

    // Seule la destination est simulée. La production, les gardes et l'écriture restent celles de GeoSylva.
    private class Destination : ActivityResultRegistry(), ActivityResultRegistryOwner {
        override val activityResultRegistry: ActivityResultRegistry get() = this
        @Volatile var launch: Int? = null
        override fun <I, O> onLaunch(
            requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?,
        ) {
            check(input is String && input.endsWith(".pdf"))
            launch = requestCode
        }
        fun complete(file: File?) {
            val request = requireNotNull(launch)
            launch = null
            val data = file?.let { Intent().setData(Uri.fromFile(it)) }
            check(dispatchResult(request, if (file == null) Activity.RESULT_CANCELED else Activity.RESULT_OK, data))
        }
    }

    private fun awaitTag(tag: String) {
        compose.waitUntil(20000) { compose.onAllNodesWithTag("extra_$tag").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun confirmerComparerRelireSansReprendreLesAttestations() {
        val db = Room.inMemoryDatabaseBuilder(context, ForestryDatabase::class.java).build()
        val user = BusinessReadIdentityFixture().apply { login("technicien") }
        val access = BusinessReadAccess(user, db.parcelSyncDao())
        val job = Job()
        val data = PreferenceDataStoreFactory.create(scope = CoroutineScope(job + Dispatchers.IO)) {
            File(temporary.root, "synthese.preferences_pb")
        }
        try {
            val destination = Destination()
            val store = SurveyTariffStore(data, access)
            var snapshot by mutableStateOf(runBlocking { access.capture() })
            var current by mutableStateOf(src)
            val opening = FamilyCubage.open(src)
            var screen by mutableIntStateOf(0)
            var mode by mutableStateOf(ThemeMode.LIGHT)
            compose.setContent {
                ForestryCounterTheme(themeMode = mode) {
                    CompositionLocalProvider(LocalActivityResultRegistryOwner provides destination) {
                        key(screen) {
                            SurveyWorkspace(current, snapshot, access) {
                                val actions = rememberSurveyActions(store, snapshot, current, "Inventaire", false) {
                                    access.isCurrent(snapshot)
                                }
                                CompositionLocalProvider(LocalSurveyActions provides actions) {
                                    FamilyCubagePanel(opening, { error("Schaeffer doit rester inchangé") },
                                        sector = "Parcelle 23 · Placette 2", subtitle = "Inventaire · 20 tiges")
                                }
                            }
                        }
                    }
                }
            }
            click("open")
            click("method_ALGAN")
            select("N_BROAD", "9")
            select("N_CONIFER", "10")
            click("confirmed")
            read("20,000 m³")
            awaitTag("save")
            click("trial_N_BROAD")
            captureCubage(compose, "synthese-numeros")
            click("option_10")
            awaitTag("adopt")
            node("trial_total").assertTextContains("21,000", substring = true)
            node("trial_CH_SESSILE").assertTextContains("14,000", substring = true)
            node("trial_PIN_MARITIME").assertTextContains("7,000", substring = true)
            val refreshed = runBlocking { access.capture() }
            compose.runOnIdle {
                current = src.copy(session = src.session.copy(traceJson = "position", version = 2))
                snapshot = refreshed
            }
            node("trial_total").assertTextContains("21,000", substring = true)
            node("value").performScrollTo()
            node("top_pdf").assertIsNotEnabled()
            captureCubage(compose, "synthese-comparaison")
            compose.runOnIdle { mode = ThemeMode.DARK }
            node("trial_total").assertTextContains("21,000", substring = true)
            captureCubage(compose, "synthese-sombre")
            compose.runOnIdle { mode = ThemeMode.LIGHT }
            click("adopt")
            compose.waitUntil(10000) {
                compose.onAllNodes(hasTestTag("extra_value") and hasText("21,000 m³")).fetchSemanticsNodes().isNotEmpty()
            }
            click("edit")
            node("field_N_BROAD").assertTextContains("N° 10")
            node("confirmed").assertIsOff()
            click("confirmed")
            read("21,000 m³")
            click("trial_N_BROAD")
            click("option_9")
            awaitTag("adopt")
            click("retained_N_CONIFER")
            click("option_12")
            compose.waitUntil(10000) {
                compose.onAllNodes(hasTestTag("extra_value") and hasText("22,000 m³")).fetchSemanticsNodes().isNotEmpty()
            }
            click("retained_N_CONIFER")
            click("option_10")
            compose.waitUntil(10000) {
                compose.onAllNodes(hasTestTag("extra_value") and hasText("21,000 m³")).fetchSemanticsNodes().isNotEmpty()
            }
            click("remember")
            click("save")
            awaitTag("pdf")
            node("value").assertTextEquals("21,000 m³")
            node("top_pdf").assertIsEnabled()
            captureCubage(compose, "synthese-confirmee")
            node("top_pdf").performClick()
            compose.waitUntil(20000) { destination.launch != null }
            compose.runOnIdle { destination.complete(null) }
            node("pdf").assertIsEnabled()
            click("pdf")
            compose.waitUntil(20000) { destination.launch != null }
            val file = File(context.cacheDir, "test-synthese-retenue.pdf")
            compose.runOnIdle { destination.complete(file) }
            awaitTag("notice")
            node("notice").assertTextEquals("PDF enregistré.")
            assertEquals("%PDF", file.inputStream().use { it.readBytes().take(4).toByteArray().decodeToString() })
            val saved = runBlocking { requireNotNull(store.open(snapshot, src)) }
            assertEquals(21.0, requireNotNull(saved.saved).retained.volume, 0.0)
            assertEquals(20.0, requireNotNull(saved.saved?.trial).volume, 0.0)
            assertEquals(10, saved.defaults[CubageFamily.FEUILLUS])
            compose.runOnIdle { screen++ }
            click("open")
            awaitTag("saved")
            click("saved")
            node("pdf").assertExists()
            node("value").assertTextEquals("21,000 m³")
            click("catalog")
            click("method_ALGAN")
            node("field_N_BROAD").assertTextContains("N° 10")
            node("confirmed").assertIsOff()
            node("compute").assertIsNotEnabled()
            node("back").performClick()
            click("saved")
            click("pdf")
            compose.waitUntil(20000) { destination.launch != null }
            val blocked = File(temporary.root, "refuse.pdf")
            compose.runOnIdle {
                user.login("autre")
                destination.complete(blocked)
            }
            awaitTag("notice")
            node("notice").assertTextContains("Export interrompu", substring = true)
            assertFalse(blocked.exists())
            node("pdf").assertExists()
            node("value").assertExists()
            compose.runOnIdle { current = current.copy(trees = current.trees.drop(1)) }
            node("pdf").assertDoesNotExist()
            node("value").assertDoesNotExist()
        } finally {
            runBlocking { job.cancelAndJoin() }
            db.close()
        }
    }

    private fun open(theme: ThemeMode = ThemeMode.LIGHT, source: FamilyCubageSource = src) {
        val opening = FamilyCubage.open(source)
        compose.setContent {
            ForestryCounterTheme(themeMode = theme) {
                FamilyCubagePanel(opening, { error("Un calcul complémentaire ne doit rien appliquer.") },
                    sector = "Parcelle 23 · Placette 2", subtitle = "Martelage · ${source.trees.size} tiges")
            }
        }
        click("open")
    }

    private fun node(tag: String) = compose.onNodeWithTag("extra_$tag")
    private fun click(tag: String) {
        if (tag.startsWith("method_") && compose.onAllNodesWithTag("extra_$tag").fetchSemanticsNodes().isEmpty()) {
            val section = ExtraMethod.valueOf(tag.removePrefix("method_")).section
            node("group_${section.name}").performScrollTo().performClick()
        }
        node(tag).performScrollTo().performClick()
    }
    private fun select(field: String, option: String) {
        click("field_$field")
        click("option_$option")
    }
    private fun input(field: String, value: String) {
        node("field_$field").performScrollTo().performTextReplacement(value)
    }

    private fun read(expected: String, marker: String = "value", capture: String? = null) {
        click("compute")
        compose.waitUntil(15000) {
            compose.onAllNodesWithTag("extra_$marker").fetchSemanticsNodes().isNotEmpty()
        }
        node(marker).assertTextContains(expected, substring = marker == "refusal")
        if (capture != null) captureCubage(compose, "fiche-$capture")
    }

    @Test fun uneClasseContesteeBloqueLaConfirmationDansLesDeuxColonnes() {
        val lot = src.copy(trees = listOf(src.trees.first().copy(diamCm = 20.0)))
        val opening = FamilyCubage.open(lot)
        val actions = SurveyActions(null, false, "Parcelle 23 · Placette 2", emptyMap(), false, null,
            { _, _, _ -> error("Décision invalide") }, { _, _ -> error("Export non confirmé") })
        compose.setContent {
            ForestryCounterTheme(themeMode = ThemeMode.LIGHT) {
                CompositionLocalProvider(LocalSurveyActions provides actions) {
                    FamilyCubagePanel(opening, { error("Schaeffer doit rester inchangé") })
                }
            }
        }
        click("open")
        click("suggest_ALGAN")
        select("N", "9")
        click("confirmed")
        read("0,200 m³")
        fun discordance() {
            compose.waitUntil(15000) {
                compose.onAllNodesWithText("contradictoire", substring = true).fetchSemanticsNodes().isNotEmpty()
            }
            node("save").assertIsNotEnabled()
        }
        click("trial_N")
        click("option_12")
        discordance()
        node("value").assertTextEquals("0,200 m³")
        click("cancel_trial")
        node("save").assertIsEnabled()
        click("retained_N")
        click("option_12")
        discordance()
        node("value").assertDoesNotExist()
    }

    @Test fun filtrerLeCatalogueParReleveEtParNomSansAccent() {
        open(ThemeMode.DARK)
        captureCubage(compose, "catalogue-sombre")
        click("mine")
        node("suggest_ALGAN").assertIsDisplayed()
        node("group_HARVEST").assertDoesNotExist()
        node("method_HUBER").assertDoesNotExist()
        node("search").performTextReplacement("douglas")
        node("empty").assertExists()
        click("all")
        node("method_DOUGLAS_HT").assertExists()
        node("search").performTextReplacement("decroissance")
        node("method_TAPER").assertExists()
        node("method_CALIBRATION").assertExists()
        node("method_DOUGLAS_HT").assertDoesNotExist()
        captureCubage(compose, "catalogue-recherche")
        click("clear")
        click("group_STANDING")
        node("method_ALGAN").assertExists()
        click("group_STANDING")
        node("method_ALGAN").assertDoesNotExist()
        click("suggest_ALGAN")
        node("field_N_BROAD").assertExists()
    }

    @Test fun deuxGroupesSansAltererLesChoixEtControleDuDomaine() {
        open()
        captureCubage(compose, "extra-catalogue")
        click("method_ALGAN")
        select("N_BROAD", "9")
        select("N_CONIFER", "10")
        node("compute").assertIsNotEnabled()
        click("confirmed")
        captureCubage(compose, "extra-parametres")
        read("20,000 m³")
        compose.onNodeWithText("13,000 m³").assertExists()
        compose.onNodeWithText("7,000 m³").assertExists()
        captureCubage(compose, "extra-algan")
        click("catalog")
        click("method_DOUGLAS_HO")
        node("limit").assertTextContains("uniquement de Douglas", substring = true)
        node("compute").assertDoesNotExist()
        click("manual")
        node("field_D").assertExists()
        node("back").performClick()
        node("back").performClick()
        compose.onNodeWithTag("family_compare").assertIsNotEnabled()
    }

    @Test fun unArbreUneHauteurConfirmationIndividuelle() {
        open(source = src.copy(trees = listOf(src.trees.first().copy(essenceCode = "DOUGLAS_VERT", hauteurM = 20.0))))
        click("method_DOUGLAS_HT")
        click("field_ZONE")
        click("confirmed")
        node("compute").assertIsNotEnabled()
        click("height_0")
        read("1,025 m³", capture = "DOUGLAS_HT")
        node("back").performClick()
        node("field_ZONE").assertIsOff()
        node("confirmed").assertIsOff()
        node("height_0").assertIsOff()
        node("compute").assertIsNotEnabled()
    }

    @Test fun editionEtClasseExplicitesPourLesTablesSurPied() {
        open()
        click("method_ALGAN")
        click("manual")
        select("N", "12")
        input("D", "20")
        read("contradictoire", "refusal")
        captureCubage(compose, "extra-refus")
        input("D", "40")
        node("refusal").assertDoesNotExist()
        select("N", "9")
        read("1,300 m³", capture = "ALGAN")
        click("catalog")
        click("method_LOBSANN")
        click("manual")
        click("field_ZONE")
        input("D", "20")
        read("0,250 m³", capture = "LOBSANN")
        click("catalog")
        click("method_REICHSHOFFEN")
        click("manual")
        click("field_ZONE")
        select("FAMILY", "RESINEUX")
        input("D", "100")
        read("11,000 m³", capture = "REICHSHOFFEN")
        for ((key, expected) in listOf("C_RAPID" to "1,386 m³", "C_SLOW" to "1,422 m³")) {
            click("catalog")
            click("method_$key")
            select("N", "9")
            input("C", "130")
            read(expected, capture = key)
        }
    }

    @Test fun hauteursDecoupeEtDecroissance() {
        open()
        click("method_DOUGLAS_HO")
        click("manual")
        click("field_ZONE")
        input("D", "40")
        input("HO", "2800")
        read("en mètres", "refusal")
        input("HO", "28")
        read("1,404 m³", capture = "DOUGLAS_HO")
        click("catalog")
        click("method_FORM")
        select("BARK", "OVER_BARK")
        input("D", "70")
        input("CUT", "28")
        input("F", "0,5")
        read("5,388 m³", capture = "FORM")
        click("edit")
        input("CUT", "26")
        read("Coefficient de forme", "refusal")
        input("F", "0,45")
        select("BARK", "UNDER_BARK")
        input("D", "70")
        read("Coefficient de forme", "refusal")
        node("back").performClick()
        click("method_CALIBRATION")
        input("C", "170")
        input("C_MID", "125")
        input("LENGTH", "20")
        read("5,000 cm/m", capture = "CALIBRATION")
        click("catalog")
        click("method_TAPER")
        input("C", "170")
        input("LENGTH", "10")
        input("LOSS", "5")
        read("1,790 m³", capture = "TAPER")
        click("catalog")
        click("method_CHAUDE_16")
        input("D", "70")
        input("CUT", "28")
        read("5,353 m³", capture = "CHAUDE_16")
    }

    @Test fun volumesAeriensEtAjustementLocal() {
        open()
        for ((key, expected) in listOf("EMERGE" to "0,951 m³", "EMERGE_ONF" to "0,918 m³", "EMERGE_31" to "0,799 m³")) {
            click("method_$key")
            if (key != "EMERGE_31") select("ROW", "QUERCUS_ROBUR_PETRAEA")
            input("C", "90")
            input("H", "25")
            read(expected, capture = key)
            click("catalog")
        }
        click("method_SCHUMACHER")
        val params = mapOf("TREE_SPECIES" to "Pinus ayacahuite", "AREA" to "MX-PUE",
            "D" to "30", "H" to "25", "REF" to "Monárrez-González 2024", "SPECIES" to "Pinus ayacahuite",
            "REGION" to "MX-PUE", "D_MIN" to "8.3", "D_MAX" to "97,4", "H_MIN" to "8,58", "H_MAX" to "49,3",
            "A" to "0,00011", "B" to "1.81574", "E" to "0.84786")
        params.forEach { (field, value) -> input(field, value) }
        read("0,810 m³", capture = "SCHUMACHER")
    }

    @Test fun peuplementEtSurfacesTerrieres() {
        open()
        click("method_ALSACE_HEIGHT")
        click("field_ZONE")
        select("ROW", "CHENE_SESSILE")
        input("G", "20")
        input("HM", "25")
        read("227,000 m³/ha", capture = "ALSACE_HEIGHT")
        click("catalog")
        click("method_ALSACE_GROUP")
        click("field_ZONE")
        select("SERIES", "SLOW")
        select("N", "10")
        input("PB", "5")
        input("BM", "9")
        input("GB", "8")
        input("TGB", "4")
        read("284,240 m³/ha", capture = "ALSACE_GROUP")
    }

    @Test fun changementDeConventionExigeUneNouvelleMesure() {
        open(ThemeMode.DARK)
        click("method_HUBER")
        select("BARK", "OVER_BARK")
        select("SECTION", "DIAM")
        input("LENGTH", "4")
        input("MID", "30")
        read("0,283 m³")
        click("edit")
        select("SECTION", "TOUR")
        read("Mi-longueur", "refusal")
        input("MID", "99")
        select("BARK", "UNDER_BARK")
        read("Mi-longueur", "refusal")
        captureCubage(compose, "extra-sections")
    }

    @Test fun grumesFaoEtPileApparenteEnSombre() {
        open(ThemeMode.DARK)
        for ((key, expected) in listOf("HUBER" to "0,445 m³", "SMALIAN" to "0,557 m³", "NEWTON" to "0,482 m³")) {
            click("method_$key")
            select("BARK", "OVER_BARK")
            select("SECTION", "TOUR")
            input("LENGTH", "5,70")
            if (key != "HUBER") input("START", "129")
            if (key != "SMALIAN") input("MID", "99")
            if (key != "HUBER") input("END", "89")
            read(expected, capture = key)
            click("catalog")
        }
        click("method_STACK")
        input("LENGTH", "4")
        input("WIDTH", "2,6")
        input("MEAN", "2,5")
        input("PROTOCOL", "Manitoba 2025")
        read("26,000 m³ apparents", capture = "STACK")
    }
}
