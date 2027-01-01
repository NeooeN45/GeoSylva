package com.forestry.counter.ui

import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.R
import com.forestry.counter.data.service.MartelageGpsService
import com.forestry.counter.data.sync.hierarchy.BusinessMutationGuard
import com.forestry.counter.domain.model.*
import com.forestry.counter.presentation.screens.account.AccountScreen
import com.forestry.counter.presentation.screens.account.LoginScreen
import com.forestry.counter.presentation.screens.forestry.MartelageGpsTracking
import com.forestry.counter.presentation.theme.ForestryCounterTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Aucun changement de compte, relevé ou permission sur un appareil de terrain. */
@RunWith(AndroidJUnit4::class)
class PlayLocalUiTest {
    @get:Rule val compose = createComposeRule()
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as ForestryCounterApplication
    private fun text(id: Int) = compose.onNodeWithText(app.getString(id))

    @Test fun accueilLocalEtRetourDeLaNotice() {
        assumeTrue(!app.identityRepository.isApiConfigured && app.identityRepository.session.value == null)
        var continued = false
        compose.setContent {
            ForestryCounterTheme {
                LoginScreen(app.identityRepository, { error("Authentification inattendue") },
                    { continued = true }, { error("Récupération inattendue") }, animationsEnabled = false)
            }
        }
        text(R.string.identity_local_only).assertIsDisplayed()
        text(R.string.identity_email).assertIsDisplayed()
        text(R.string.identity_password).assertIsDisplayed()
        for (tag in listOf("local_email", "local_password")) {
            compose.onNodeWithTag(tag).assertIsDisplayed().assertIsNotEnabled()
                .performTouchInput { click() }
            compose.onAllNodes(hasSetTextAction() and isFocused()).assertCountEquals(0)
        }
        compose.onNodeWithText(app.getString(R.string.identity_sign_in), ignoreCase = true).assertDoesNotExist()
        val continuer = app.getString(R.string.identity_continue_offline).uppercase()
        compose.onNodeWithText(continuer).assertIsDisplayed().assertIsEnabled().assertHasClickAction()
        if (Build.HARDWARE in setOf("ranchu", "goldfish") &&
            InstrumentationRegistry.getArguments().getString("instance") == "avd-preparation-play") {
            compose.waitForIdle()
            val frame = compose.onRoot().captureToImage().asAndroidBitmap()
            try {
                java.io.File(app.filesDir, "test-accueil-play.png").outputStream().use {
                    check(frame.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
                }
            } finally { frame.recycle() }
        }
        text(R.string.view_privacy_policy).performClick()
        compose.onNodeWithContentDescription(app.getString(R.string.cd_back)).performClick()
        compose.onNodeWithTag("local_email").assertIsNotEnabled()
        compose.onNodeWithTag("local_password").assertIsNotEnabled()
        compose.onNodeWithText(continuer).assertIsDisplayed().assertIsEnabled().performClick()
        compose.runOnIdle { assertTrue(continued) }
    }

    @Test fun compteLocalSansBoutonDeConnexion() {
        assumeTrue(!app.identityRepository.isApiConfigured && app.identityRepository.session.value == null)
        compose.setContent {
            ForestryCounterTheme { AccountScreen(app.identityRepository, { error("Connexion inattendue") }) }
        }
        text(R.string.identity_local_only).assertIsDisplayed()
        text(R.string.account_login_action).assertDoesNotExist()
        compose.onNodeWithContentDescription(app.getString(R.string.account_management_refresh)).assertDoesNotExist()
    }

    @Test fun suiviGpsUniquementSurActionEtArretALaPause() {
        assumeTrue(Build.HARDWARE in setOf("ranchu", "goldfish") &&
            com.forestry.counter.BuildConfig.DEBUG &&
            InstrumentationRegistry.getArguments().getString("instance") == "avd-preparation-play")
        check(Settings.Global.getInt(app.contentResolver, Settings.Global.AIRPLANE_MODE_ON) == 1)
        check(!app.identityRepository.isApiConfigured && app.identityRepository.session.value == null)
        check(MartelageGpsService.hasPermission(app))
        val session = mutableStateOf(prepareSurvey())
        val enabled = mutableStateOf(false)
        val visible = mutableStateOf(true)
        val id = session.value.sessionId
        val status = MartelageGpsService.currentStatus
        compose.setContent {
            ForestryCounterTheme {
                if (visible.value) MartelageGpsTracking(session.value, enabled.value)
            }
        }
        try {
            text(R.string.survey_gps_activate).assertIsNotEnabled()
            compose.runOnIdle { enabled.value = true }
            text(R.string.survey_gps_activate).assertIsEnabled()
            compose.runOnIdle { assertFalse(status.value.recording) }
            text(R.string.survey_gps_activate).performClick()
            compose.waitUntil(20_000) { status.value.sessionId == id && status.value.recording }
            text(R.string.survey_gps_stop).performClick()
            compose.waitUntil(20_000) { !status.value.recording }
            compose.runOnIdle { visible.value = false }
            compose.waitForIdle()
            compose.runOnIdle { visible.value = true }
            text(R.string.survey_gps_activate).assertIsDisplayed()
            compose.runOnIdle { assertFalse(status.value.recording) }
            text(R.string.survey_gps_activate).performClick()
            compose.waitUntil(20_000) { status.value.sessionId == id && status.value.recording }
            val initial = session.value
            // La pause doit couper le service même sans composant visible pour demander l’arrêt.
            compose.runOnIdle { visible.value = false }
            compose.waitForIdle()
            assertTrue(status.value.recording)
            val paused = runBlocking { app.inventaireSessionRepository.pauseMartelage(id) }
            compose.waitUntil(20_000) { status.value.sessionId == id && !status.value.canStop }
            assertEquals("GPS arrêté", status.value.message)
            compose.runOnIdle {
                session.value = paused
                visible.value = true
            }
            text(R.string.survey_gps_stop).assertDoesNotExist()
            text(R.string.survey_gps_activate).assertDoesNotExist()
            val resumed = runBlocking { app.inventaireSessionRepository.resumeMartelage(id) }
            compose.runOnIdle { session.value = resumed }
            text(R.string.survey_gps_activate).assertIsEnabled()
            compose.runOnIdle { assertFalse(status.value.recording) }
            // Le retour tardif d'une ancienne autorisation ne doit pas suivre le nouveau segment.
            assertNotEquals(initial.segmentStartedElapsedMs, resumed.segmentStartedElapsedMs)
            MartelageGpsService.start(app, initial)
            compose.waitUntil(20_000) {
                status.value.sessionId == id && !status.value.canStop &&
                    status.value.message == "GPS arrêté : martelage indisponible"
            }
        } finally {
            MartelageGpsService.stop(app, id)
        }
    }

    private fun prepareSurvey(): InventaireSession = runBlocking {
        withTimeout(60_000L) {
            val forestId = "AVD-TEST-GPS"
            val p = "AVD-TEST-GPS-P"
            val w = "AVD-TEST-GPS-W"
            val date = System.currentTimeMillis()
            check(app.foretRepository.getAll().first().all { it.foretId == forestId })
            if (app.foretRepository.getById(forestId) == null) {
                app.foretRepository.insert(Foret(forestId, "Exemple", "Exemple", null, null, null, null, null, null,
                    "24", null, createdAt = date, updatedAt = date))
            }
            if (app.parcelleRepository.getParcelleById(p).first() == null) {
                app.parcelleRepository.insertParcelle(Parcelle(p, null, forestId, "23", 1.0, null,
                    null, null, null, null, null, null, null, null, null, null, 4326, null,
                    createdAt = date, updatedAt = date))
            }
            if (app.placetteRepository.getPlacetteById(w).first() == null) {
                app.placetteRepository.insertPlacette(Placette(w,p,"Toute la parcelle","ENTIRE_PARCEL",null,
                    10000.0,null,createdAt = date, updatedAt = date))
            }
            val surveys = app.inventaireSessionRepository
            val previous = surveys.getByPlacette(w).first().singleOrNull()
            when (previous?.martelageState) {
                null -> surveys.startForPlacetteWithContext(p, w, SurveyContextDraft(purpose = SurveyPurpose.MARKING),
                    BusinessMutationGuard(app.identityRepository).capture(null))
                MartelageStates.RUNNING -> requireNotNull(previous)
                else -> surveys.resumeMartelage(requireNotNull(previous).sessionId)
            }
        }
    }
}

@RunWith(AndroidJUnit4::class)
class RepeatedCubageUiTest {
    private val screen = BalanceScreenFixture()
    @get:Rule val rules = screen.rules

    @Test fun reconfirmerLeTarifSansModifierLeVolume(): Unit = with(screen) {
        open(marking = true, dark = true)
        chooseBoth()
        repeat(20) { index ->
            if (index > 0) tap("tab_RATES")
            confirm("4,650")
        }
    }
}
