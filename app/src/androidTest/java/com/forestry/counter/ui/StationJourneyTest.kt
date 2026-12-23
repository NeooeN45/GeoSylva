package com.forestry.counter.ui

import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forestry.counter.BuildConfig
import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.R
import com.forestry.counter.data.preferences.ThemeMode
import com.forestry.counter.domain.model.station.*
import com.forestry.counter.domain.usecase.export.StationPdfExporter
import com.forestry.counter.presentation.screens.forestry.StationDiagnosticScreen
import com.forestry.counter.presentation.screens.forestry.StationDiagnosticViewModel
import com.forestry.counter.presentation.theme.ForestryCounterTheme
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Banc local volontaire. Le contour, la grille et les dépôts sont réels.
 * Les observations simulées et les images témoins n'existent que sur la copie jetable.
 */
@RunWith(AndroidJUnit4::class)
class StationJourneyTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val app get() = ins.targetContext.applicationContext as ForestryCounterApplication
    private val mode = mutableStateOf(ThemeMode.LIGHT)
    private lateinit var vm: StationDiagnosticViewModel

    private fun capture(name: String) {
        compose.waitForIdle()
        Thread.sleep(390)
        val frame = requireNotNull(ins.uiAutomation.takeScreenshot())
        try {
            File(app.cacheDir,"station-$name.png").outputStream().use { assertTrue(frame.compress(Bitmap.CompressFormat.PNG,100,it)) }
        } finally { frame.recycle() }
    }

    private fun shot(name: String) {
        for ((theme,suffix) in listOf(ThemeMode.LIGHT to "clair",ThemeMode.DARK to "sombre")) {
            compose.runOnIdle { mode.value = theme }
            capture("$name-$suffix")
        }
        compose.runOnIdle { mode.value = ThemeMode.LIGHT }
    }

    private fun photo(id: Int,name: String): DiagnosticPhoto {
        val dir = File(requireNotNull(app.getExternalFilesDir(null)),"photos/station").apply { mkdirs() }
        val file = File(dir,"test-$name.png")
        app.resources.openRawResource(id).use { input -> file.outputStream().use { input.copyTo(it) } }
        return DiagnosticPhoto(FileProvider.getUriForFile(app,"${app.packageName}.fileprovider",file).toString(),"Illustration de test · $name")
    }

    private fun click(title: String) { compose.onNodeWithText(title).performClick() }
    private fun setup() {
        assumeTrue(BuildConfig.DEBUG && Build.MODEL.contains("sdk",true) &&
            InstrumentationRegistry.getArguments().getString("banc") == "station-lanmary")
        val id = runBlocking {
            withTimeout(20000) { app.parcelleRepository.getAllParcelles().first { rows -> rows.any { it.name == "23" } } }
                .single { it.name == "23" }.id
        }
        compose.runOnUiThread {
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(compose.activity.window,false)
            val provider = ViewModelProvider(compose.activity,viewModelFactory { initializer { StationDiagnosticViewModel(id,app) } })
            vm = provider.get("station:$id:${app.identityRepository.sessionGeneration.value}",StationDiagnosticViewModel::class.java)
        }
        compose.setContent {
            ForestryCounterTheme(themeMode = mode.value) { StationDiagnosticScreen(id,app) {} }
        }
        compose.waitUntil(90000) { vm.accessible && !vm.loading }
        assertEquals(255,vm.grid?.points?.size)
        assertEquals("A",vm.survey.point?.name)
    }

    @Test fun menusEtControles() {
        setup()
        shot("Releve")
        compose.onNodeWithContentDescription("Actions du relevé").performClick()
        shot("Menu")
        click("Fermer")
        click("Pack 24")
        click("B · 154 m")
        shot("Carte")
        click("Choisir ce point")
        click("Zone de relevé")
        compose.onNodeWithTag("station_surface").performTextReplacement("400")
        compose.runOnIdle { vm.change("date","2026-06-18") }
        compose.runOnIdle { compose.activity.currentFocus?.clearFocus() }
        shot("Zone")
        compose.onNodeWithContentDescription("Fermer le volet").performClick()
        compose.onNodeWithText("Abandonner ces modifications ?").assertExists()
        click("Revenir à la saisie")
        assertEquals("400",vm.edit.fields["surface"])
        click("Valider la saisie")
        assertEquals("400",vm.survey.fields["surface"])
        click("Pack 24")
        click("A · 129 m")
        click("Choisir ce point")
        assertTrue(vm.survey.fields.isEmpty())
        click("Relief et exposition")
        compose.runOnIdle {
            vm.change("pente","8"); vm.change("az","328"); vm.change("unite","°"); vm.change("topo","Mi-versant")
        }
        shot("Relief")
        click("Valider la saisie")
        click("Profil de sol")
        click("Décrire un second horizon")
        compose.runOnIdle {
            val values = mapOf("fin" to "18","eg" to "10","tex" to "Limoneuse","fin2" to "45","eg2" to "30",
                "tex2" to "Argilo-limoneuse","arret" to "Pierres","outil" to "Tarière","ph" to "5,5",
                "zph" to "12","protocole" to "pH eau","hcl" to "Non réalisé")
            values.forEach { (k,v) -> vm.change(k,v) }
        }
        compose.onNodeWithText("≈ 21,0 %").assertExists()
        shot("Profil")
        click("Texture")
        compose.runOnIdle {
            vm.change("tex",""); vm.change("grains","Non"); vm.change("doux","Oui"); vm.change("colle","Non")
        }
        shot("Texture")
        click("Retenir cette piste")
        assertEquals("Limoneuse",vm.edit.fields["tex"])
        click("Humus")
        compose.runOnIdle {
            mapOf("aere" to "Oui","ol" to "Oui","of" to "Continu","oh" to "Présent","structure" to "Non grumeleux",
                "transition" to "Graduelle","epoh" to "10").forEach { (k,v) -> vm.change(k,v) }
        }
        compose.onNodeWithText("Reconnaître les horizons").performScrollTo()
        compose.onNodeWithText("Interprétation à vérifier").assertExists()
        shot("Humus10")
        compose.runOnIdle { vm.change("epoh","14") }
        compose.onNodeWithText("Reconnaître les horizons").performScrollTo()
        compose.onNodeWithText("Piste · Dysmoder").assertExists()
        shot("Humus14")
        click("Retenir cette piste")
        compose.runOnIdle { vm.soilTab = 3 }
        shot("Analyses")
        click("Valider la saisie")
        assertEquals("Dysmoder",vm.survey.fields["forme"])
        click("Eau et drainage")
        compose.runOnIdle {
            vm.change("rouille","Observé"); vm.change("pox","60"); vm.change("gley","Non vu"); vm.change("drainage","Bon")
        }
        shot("Eau")
        click("Valider la saisie")
        assertEquals("eau",vm.panel)
        compose.waitForIdle()
        Thread.sleep(5200)
        assertNull(vm.survey.fields["pox"])
        compose.runOnIdle { vm.change("pox","32") }
        click("Valider la saisie")
        click("Flore indicatrice")
        compose.runOnIdle {
            vm.edit = vm.edit.copy(plants = listOf(StationPlant("fougere","Fougère aigle","Pteridium aquilinum","Herbacée","Confirmée","20")))
        }
        shot("Flore")
        compose.runOnIdle {
            vm.edit = vm.edit.copy(plants = vm.edit.plants + StationPlant("houx","Houx commun","Ilex aquifolium","Arbustive"))
        }
        click("Valider la saisie")
        click("Photos et notes")
        shot("Photos")
        val image1 = photo(R.drawable.station_v2_sous_bois,"sous-bois")
        compose.runOnIdle {
            vm.edit = vm.edit.copy(photos = listOf(image1),notes = "Observations simulées pour le contrôle Android.")
        }
        click("Valider la saisie")
        compose.runOnIdle {
            vm.open("site")
            mapOf("date" to "2026-06-18","surface" to "400","homogene" to "Oui","perturbe" to "Non",
                "chemin" to "68","lisiere" to "44").forEach { (k,v) -> vm.change(k,v) }
            vm.applyEdit()
        }
        click("Bilan")
        assertEquals(2,vm.survey.alerts.size)
        shot("Bilan")
        click("Type non déterminé")
        shot("Lecture")
        click("Fermer")
        click("Enregistrer le brouillon")
        compose.waitUntil(20000) { !vm.busy && !vm.hasChanges }
        val first = vm.current
        assertNotNull(first.auteur)
        val saved = runBlocking { app.stationRepository.getByParcelle(first.parcelleId).first() }
        assertTrue(saved.any { it.survey?.point?.name == "B" && it.survey?.fields?.get("surface") == "400" && it.survey?.depth == null })
        assertEquals(first.survey,saved.single { it.id == first.id }.survey)
        File(app.cacheDir,"station-test-id").writeText(first.id)
    }

    @Test fun apresRedemarrage() {
        setup()
        val id = File(app.cacheDir,"station-test-id").readText()
        compose.waitUntil(15000) { vm.history.value.any { it.id == id } }
        val row = vm.history.value.single { it.id == id }
        assertEquals("Dysmoder",row.survey?.fields?.get("forme"))
        assertEquals("32",row.survey?.fields?.get("pox"))
        assertFalse(requireNotNull(row.survey).ready)
        compose.runOnIdle { vm.resume(row); vm.open("photos") }
        val image2 = photo(R.drawable.station_v2_vignettes,"illustrations")
        compose.runOnIdle {
            vm.edit = vm.edit.copy(photos = vm.edit.photos + image2)
            vm.applyEdit()
            vm.summary = true
            vm.open("final")
        }
        shot("Finaliser")
        click("Finaliser la fiche")
        compose.waitUntil(20000) { !vm.busy }
        val stored = runBlocking { app.stationRepository.getById(id).first() }
        assertFalse(requireNotNull(stored).isDraft)
        assertEquals(row.version+1,stored.version)
        assertEquals(2,stored.survey?.photoCount)
        assertTrue(runBlocking { runCatching { app.stationRepository.save(row) }.isFailure })
        assertTrue(runBlocking { runCatching { app.stationRepository.save(stored.copy(isDraft = true)) }.isFailure })
        val file = File(app.cacheDir,"station-test.pdf")
        StationPdfExporter.export(app,Uri.fromFile(file),stored,vm.contextTitle)
        assertTrue(file.length() > 2000)
        compose.waitForIdle()
        Thread.sleep(5200)
        shot("Fiche")
        compose.runOnIdle { vm.open("history") }
        shot("Historique")
    }
}
