package com.forestry.counter.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forestry.counter.BuildConfig
import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.data.packs.*
import com.forestry.counter.data.preferences.ThemeMode
import com.forestry.counter.data.remote.identity.*
import com.forestry.counter.domain.model.Parcelle
import com.forestry.counter.domain.usecase.pack.*
import com.forestry.counter.presentation.screens.forestry.*
import com.forestry.counter.presentation.screens.packs.DepartmentPacksScreen
import com.forestry.counter.presentation.theme.ForestryCounterTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

/** Seulement sur le double éphémère de l'AVD de qualification, avec le catalogue local signé. */
@RunWith(AndroidJUnit4::class)
class DepartmentPackJourneyTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val app get() = compose.activity.application as ForestryCounterApplication
    private val manager get() = PackManager.getInstance(app)
    private var dark by mutableStateOf(false)
    private var parcel by mutableStateOf<Parcelle?>(null)
    private val installed get() = manager.packState.value.activePacks.singleOrNull { it.id == "fr-department-24" }

    @Before fun prepare() {
        Assume.assumeTrue(BuildConfig.DEBUG && BuildConfig.GSIE_API_BASE_URL == "http://127.0.0.1:18764/" &&
            InstrumentationRegistry.getArguments().getString("banc") == "lanmary" &&
            android.os.Build.MODEL.contains("sdk", true))
        val sessions = EncryptedIdentitySessionStore(app)
        val local = StoredIdentityTokens("dordogne-essai-local", "local-refresh")
        check(sessions.read().let { it == null || it == local }) { "Session préexistante à préserver" }
        check(sessions.saveIfCurrent(requireNotNull(sessions.reserveAuthentication()), local) is IdentitySessionWrite.Saved)
        println("Réseau Wi-Fi de l’émulateur = " + DepartmentPackOptions(app).wifiConnected())
    }

    private fun open(version: String, firstLaunch: Boolean = false) {
        compose.setContent {
            ForestryCounterTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                val p = parcel
                if (p == null) DepartmentPacksScreen(firstLaunch, onBack = {}, onMaps = {})
                else ParcelInfoDialog(p, null, "Forêt domaniale de Lanmary", PlotSummary(2, 0), false,
                    false, null, {}, save = { error("Le contrôle ne doit pas écrire dans le dossier") })
            }
        }
        compose.waitUntil(35_000) {
            val state = manager.packState.value
            !state.catalogRefreshing && (state.catalogIssue != null || state.offers().any {
                it.codeINSEE == "24" && it.version == version
            })
        }
        val state = manager.packState.value
        assertNull("Catalogue " + state.catalogError, state.catalogIssue)
        assertFalse(state.catalogFromCache)
        assertTrue(state.offers().any { it.codeINSEE == "24" && it.version == version })
    }

    private fun node(tag: String) = compose.onNodeWithTag("dept_" + tag)
    private fun has(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    private fun awaitTag(tag: String) = compose.waitUntil(20_000) { has("dept_" + tag) }
    private fun both(name: String) {
        for (night in listOf(false, true)) {
            compose.runOnIdle { dark = night }
            captureCubage(compose, name + if (night) "-sombre" else "-clair")
        }
        compose.runOnIdle { dark = false }
    }
    private fun prepareAndConfirm(tag: String, name: String) {
        node(tag).performClick()
        awaitTag("confirm")
        if (name.isNotEmpty()) both(name)
        val options = DepartmentPackOptions(app)
        if (options.wifi && !options.wifiConnected()) {
            node("wifi").performScrollTo().performClick()
            compose.waitUntil(5_000) { !options.wifi }
        }
        node("confirm").performScrollTo().assertIsEnabled().performClick()
    }

    @Test fun installation() {
        open("1", true)
        assertNull(installed)
        node("list").performClick()
        for (code in listOf("24", "33")) {
            node("search").performTextReplacement(if (code == "24") "dordogne" else code)
            awaitTag("pick_" + code)
            val pick = node("pick_" + code)
            if (compose.onAllNodes(hasTestTag("dept_pick_" + code) and isNotSelected()).fetchSemanticsNodes().isNotEmpty())
                pick.performClick()
            pick.assertIsSelected()
        }
        node("apply").performClick()
        awaitTag("prepare")
        node("prepare").assertIsEnabled()
        both("choix")
        prepareAndConfirm("prepare", "telechargement")
        compose.waitUntil(50_000) { has("dept_error") || (installed?.version == "1" &&
            manager.packState.value.activePacks.any { it.codeINSEE == "33" }) }
        assertEquals("1", installed?.version)
        assertTrue(manager.packState.value.activePacks.any { it.codeINSEE == "33" })
        verifyParcel(1)
    }

    @Test fun coupure() {
        open("2")
        val initial = requireNotNull(installed)
        assertEquals("1", initial.version)
        prepareAndConfirm("update_24", "")
        awaitTag("error")
        assertEquals(initial, installed)
        val partial = java.io.File(app.filesDir, "packs").walkTopDown().filter { it.name.endsWith(".part") }.toList()
        assertEquals(86_016L, partial.single().length())
        captureCubage(compose, "interruption")
        node("error_close").performClick()
        verifyParcel(1, false)
    }

    @Test fun actualisation() {
        open("2")
        assertEquals("1", installed?.version)
        awaitTag("update_24")
        both("gestion")
        prepareAndConfirm("update_24", "confirmation")
        compose.waitUntil(45_000) { installed?.version == "2" || has("dept_error") }
        assertEquals("2", installed?.version)
        assertTrue(manager.packState.value.retainedPacks.any { it.codeINSEE == "24" && it.version == "1" })
        assertTrue(runCatching { runBlocking { manager.uninstallPack("fr-department-24", "1") } }.isFailure)
        assertEquals("2", installed?.version)
        both("apres")
        verifyParcel(2)
    }

    /** L’extrait initial est remplacé par le véritable paquet départemental du banc local. */
    @Test fun departementComplet() {
        open("24.1")
        val previous = requireNotNull(installed)
        assertEquals("1", previous.version)
        awaitTag("update_24")
        both("mise-a-jour")
        prepareAndConfirm("update_24", "verification")
        compose.waitUntil(420_000) { installed?.version == "24.1" || has("dept_error") }
        val state = manager.packState.value
        assertEquals(state.lastError, "24.1", installed?.version)
        val pack = requireNotNull(installed)
        assertTrue(state.retainedPacks.any { it.checksum == previous.checksum })
        assertEquals(1_862_484, pack.forestryLayerCounts["cadastre"])
        assertEquals(14, pack.forestryLayerCounts.size)
        assertEquals(24, pack.forestryQuarantinedCounts.values.sum())
        both("installe")
        verifyDepartment(true)
    }

    @Test fun controleSansReseau() {
        assertTrue(android.provider.Settings.Global.getInt(app.contentResolver,
            android.provider.Settings.Global.AIRPLANE_MODE_ON, 0) == 1)
        assertFalse(DepartmentPackOptions(app).wifiConnected())
        compose.waitUntil(75_000) { installed?.version == "24.1" || manager.packState.value.lastError != null }
        assertEquals(manager.packState.value.lastError, "24.1", installed?.version)
        verifyDepartment(false)
    }

    @Test fun repriseDepartement() {
        open("24.1")
        assertEquals("1", installed?.version)
        prepareAndConfirm("update_24", "")
        compose.waitUntil(240_000) { has("dept_error") || installed?.version == "24.1" }
        assertEquals("1", installed?.version)
        val partial = java.io.File(app.filesDir, "packs").walkTopDown().single { it.name.endsWith(".part") }
        val expected = manager.packState.value.offers().single { it.codeINSEE == "24" }
        assertEquals(requireNotNull(expected.archiveBytes) / 2, partial.length())
        println("Coupure contrôlée après " + partial.length() + " octets")
        node("error_close").performClick()
        verifyParcel(1, false)
    }

    private fun verifyDepartment(render: Boolean) {
        val p = runBlocking { app.parcelleRepository.getAllParcelles().first().single {
            it.name == "23" && it.surfaceHa?.let { ha -> ha in 16.98..17.0 } == true
        } }
        val start = android.os.SystemClock.elapsedRealtime()
        val info = runBlocking { ParcelInfoSource(app).load(p, false) }
        val duration = android.os.SystemClock.elapsedRealtime() - start
        val cad = info.cadastre
        println("Dordogne · délai=" + duration + " ms · échec=" + info.failed +
            " · commune=" + info.locality?.municipality + " · intersections=" + cad.items.size +
            " · limite=" + cad.limited + " · couverture=" + cad.coverage + " · relief=" + info.relief)
        println("Contexte local = " + info.context)
        assertFalse(info.failed)
        assertFalse(cad.limited)
        assertEquals(25, cad.items.size)
        assertEquals(98.100254, requireNotNull(cad.coverage), .002)
        assertEquals("Antonne-et-Trigonant", info.locality?.municipality)
        assertEquals("24011", info.locality?.insee)
        assertEquals("240110000E0273", cad.items.first().id)
        assertEquals(67214.847, cad.items.first().area, .5)
        assertEquals(5, cad.items.count { it.area < 100.0 })
        assertTrue(cad.sources.all { it.contains("24.1") && it.contains("2026-09-01") })
        assertNull(info.layers[ParcelLayer.ONF])
        val ctx = requireNotNull(info.context)
        assertTrue(ctx.incomplete.toString(), ctx.incomplete.isEmpty())
        assertEquals("24.1", ctx.version)
        val relief = requireNotNull(info.relief)
        assertEquals(255, relief.samples)
        assertEquals(135.4549, relief.mean, .001)
        assertEquals(9.1033, relief.slope, .001)
        assertEquals(1, relief.dominant)
        val veg = ctx.layers.getValue("vegetation")
        assertEquals(57.4758, veg.values.first(), .02)
        assertEquals(98.48004, veg.values.sum(), .05)
        assertTrue(ctx.layers.getValue("ser").keys.single().contains("F15"))
        assertTrue(ctx.layers.getValue("zonages").keys.any { it.contains("720000932") })
        assertEquals(0.0, ctx.nearest.getValue("routes").metres, .01)
        assertEquals(207.87, ctx.nearest.getValue("plans_eau").metres, .2)
        assertNull(ctx.nearest["eau"])
        assertTrue(ctx.machines.getValue("porteur").values.sum() in 98.0..100.001)
        assertTrue(ctx.machines.getValue("skidder").values.sum() in 98.0..100.001)
        val public = runBlocking { ParcelInfoSource(app).load(p, true) }
        assertTrue(public.layers.getValue(ParcelLayer.ONF).items.any { it.id == "F17273I:23" })
        assertTrue(public.layers.getValue(ParcelLayer.FORESTS).items.any { it.id == "F17273I" })
        assertTrue(runBlocking { OfflineForestryLayerStore(app).searchForests("Lanmary") }
            .features.any { it.sourceFeatureId == "F17273I" })
        if (render) {
            compose.runOnIdle { parcel = p }
            compose.waitUntil(75_000) { has("infos_fiche") && !has("infos_chargement") }
            compose.onNodeWithText("Antonne-et-Trigonant", substring = true).assertExists()
            both("fiche")
            compose.onNodeWithTag("infos_DATA").performScrollTo().performClick()
            both("donnees")
            for (page in listOf("CADASTRE", "VEGETATION", "ACCESS", "NATURE", "RELIEF", "IDENTITY", "SOURCES")) {
                compose.onNodeWithTag("infos_" + page).performScrollTo().performClick()
                both("detail-" + page)
                compose.onNodeWithTag("infos_retour").performClick()
            }
        }
        assertEquals(p, runBlocking { app.parcelleRepository.getAllParcelles().first().single { it.id == p.id } })
    }

    @Test fun restauration() {
        open("2")
        val v2 = requireNotNull(installed)
        node("details_24").performScrollTo().performClick()
        awaitTag("previous_24")
        node("previous_24").performScrollTo().performClick()
        node("action").performScrollTo().performClick()
        compose.waitUntil(30_000) { installed?.version == "1" }
        node("details_24").performScrollTo().performClick()
        awaitTag("previous_24")
        node("previous_24").performScrollTo().performClick()
        node("action").performScrollTo().performClick()
        compose.waitUntil(30_000) { installed?.version == "2" }
        assertEquals(v2.checksum, installed?.checksum)
        verifyParcel(2, false)
    }

    @Test fun corruption() {
        open("3")
        val previous = requireNotNull(installed)
        assertEquals("2", previous.version)
        prepareAndConfirm("update_24", "")
        awaitTag("error")
        val cause = manager.packState.value.lastError.orEmpty()
        assertTrue("Cause du rejet = " + cause, cause.contains("Checksum SHA-256 invalide"))
        captureCubage(compose, "rejet")
        assertEquals(previous, installed)
        assertFalse(manager.packState.value.retainedPacks.any { it.codeINSEE == "24" && it.version == "3" })
        node("error_close").performClick()
        verifyParcel(2, false)
    }

    private fun verifyParcel(version: Int, capture: Boolean = true) {
        val p = runBlocking { app.parcelleRepository.getAllParcelles().first().single {
            it.name == "23" && it.surfaceHa?.let { ha -> ha in 16.98..17.0 } == true
        } }
        val info = runBlocking { ParcelInfoSource(app).load(p, false) }
        val cad = info.cadastre
        val second = version == 2
        println("Édition $version, intersections=" + cad.items.size + ", couverture=" + cad.coverage +
            ", commune=" + info.locality?.municipality + ", lecture limitée=" + cad.limited)
        assertFalse(info.failed)
        // La V1 ne couvre que l'ouest de l'emprise. La V2 englobe la parcelle entière.
        assertEquals(!second, cad.limited)
        assertEquals(if (second) 25 else 11, cad.items.size)
        assertEquals(if (second) 98.10 else 46.09, requireNotNull(cad.coverage), .05)
        if (second) {
            assertEquals("Antonne-et-Trigonant", info.locality?.municipality)
            assertEquals("24011", info.locality?.insee)
            assertEquals(5, cad.items.count { it.area < 100.0 })
            assertTrue(cad.items.any { it.label == "0E · 0273" })
        } else assertNull(info.locality)
        compose.runOnIdle { parcel = p }
        compose.waitUntil(30_000) { has("infos_fiche") && !has("infos_chargement") }
        if (second) compose.onNodeWithText("Antonne-et-Trigonant", substring = true).assertExists()
        if (capture) both("fiche-v$version")
        compose.onNodeWithTag("infos_DATA").performScrollTo().performClick()
        compose.onNodeWithTag("infos_CADASTRE").performScrollTo().performClick()
        if (capture) both("cadastre-v$version")
        assertEquals(p, runBlocking { app.parcelleRepository.getAllParcelles().first().single { it.id == p.id } })
    }
}
