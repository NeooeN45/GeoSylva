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
import com.forestry.counter.domain.usecase.ripisylve.*
import com.forestry.counter.data.repository.*
import com.forestry.counter.presentation.screens.forestry.*
import com.forestry.counter.presentation.theme.ForestryCounterTheme
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Cas fictif réservé à l’émulateur de revue de Lanmary. */
@RunWith(AndroidJUnit4::class)
class RipisylveJourneyTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val app get() = ins.targetContext.applicationContext as ForestryCounterApplication
    private val mode = mutableStateOf(ThemeMode.LIGHT)
    private lateinit var vm: RipisylveViewModel

    private fun capture(name: String) {
        compose.waitForIdle()
        Thread.sleep(390)
        val frame = requireNotNull(ins.uiAutomation.takeScreenshot())
        try {
            File(app.cacheDir,"rive-$name.png").outputStream().use { assertTrue(frame.compress(Bitmap.CompressFormat.PNG,100,it)) }
        } finally { frame.recycle() }
    }

    private fun fermerClavier() {
        val window = compose.activity.window
        compose.runOnIdle {
            androidx.core.view.WindowCompat.getInsetsController(window,window.decorView)
                .hide(androidx.core.view.WindowInsetsCompat.Type.ime())
        }
        compose.waitUntil(5000) {
            androidx.core.view.ViewCompat.getRootWindowInsets(window.decorView)
                ?.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()) != true
        }
        compose.waitForIdle()
    }

    private fun shot(name: String) {
        if (name in setOf("Raccourcis","Termine")) Thread.sleep(2700)
        if (name in setOf("Strates","Berges","Continuite","Diametres","Habitats","Notes","Rive")) fermerClavier()
        if (name == "Continuite") compose.onNodeWithText("Mesurer le long de la rive").performScrollTo()
        if (name == "Diametres") compose.onNodeWithTag("rive_ess").performScrollTo()
        for ((theme,suffix) in listOf(ThemeMode.LIGHT to "clair",ThemeMode.DARK to "sombre")) {
            compose.runOnIdle { mode.value = theme }
            capture("$name-$suffix")
        }
        compose.runOnIdle { mode.value = ThemeMode.LIGHT }
    }

    private fun click(title: String) { compose.onNodeWithText(title).performClick() }
    private fun setup() {
        assumeTrue(BuildConfig.DEBUG && Build.MODEL.contains("sdk",true) &&
            InstrumentationRegistry.getArguments().getString("banc") == "rive-lanmary")
        val id = runBlocking {
            withTimeout(20000) { app.parcelleRepository.getAllParcelles().first { rows -> rows.any { it.name == "23" } } }
                .single { it.name == "23" }.id
        }
        compose.runOnUiThread {
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(compose.activity.window,false)
            val provider = ViewModelProvider(compose.activity,viewModelFactory { initializer { RipisylveViewModel(id,app) } })
            vm = provider.get("rive:$id",RipisylveViewModel::class.java)
        }
        compose.setContent {
            ForestryCounterTheme(themeMode = mode.value) { RipisylveDiagnosticScreen(id,app) {} }
        }
        compose.waitUntil(90000) { vm.accessible }
    }

    private fun set(key: String, value: String) {
        compose.onNodeWithTag("rive_$key").performScrollTo().performTextReplacement(value)
    }

    private fun go(title: String) {
        compose.onNodeWithText(title).performScrollTo().performClick()
    }
    private fun accept() {
        fermerClavier()
        // Attendre que le bouton ait rejoint sa position finale après le repli du clavier système.
        val bouton = compose.onNodeWithText("Valider la saisie").assertIsEnabled()
        var y = bouton.fetchSemanticsNode().boundsInWindow.top
        var stable = 0
        compose.waitUntil(5000) {
            val position = bouton.fetchSemanticsNode().boundsInWindow.top
            stable = if (position == y) stable + 1 else 0
            y = position
            stable >= 4
        }
        bouton.performClick()
        compose.waitUntil(5000) { vm.panel == -1 }
    }

    @Test fun parcoursTerrain() {
        setup()
        shot("Releve")
        compose.onNodeWithText("Très mauvaise").assertDoesNotExist()
        click("Bilan")
        shot("Vide")
        click("Saisie")
        click("Choisir")
        click("Rive gauche")
        set("lieu", "Tronçon A")
        set("longueur", "40")
        accept()
        go("Continuité et largeur")
        set("couvert", "30")
        compose.onNodeWithText("75 %").assertExists()
        compose.onNodeWithText("Observation libre").assertExists()
        compose.onNodeWithText("+20 pts", substring = true).assertDoesNotExist()
        accept()
        click("Modifier")
        click("Confirmer 50 m")
        shot("Rive")
        accept()
        go("Continuité et largeur")
        set("couvert", "51")
        compose.onNodeWithText("Valider la saisie").assertIsNotEnabled()
        shot("Controles")
        set("couvert", "37,5")
        go("5 m et plus")
        compose.onNodeWithTag("rive_couvert").performScrollTo()
        shot("Continuite")
        accept()
        go("Strates de végétation")
        set("herbe", "42")
        set("arbuste", "25")
        set("arbre", "65")
        shot("Strates")
        accept()
        go("Essences et diamètres")
        set("ess", "5")
        set("tp","1")
        set("p","5")
        set("m","8")
        set("g","6")
        shot("Diametres")
        accept()
        go("Microhabitats")
        set("micro","2")
        shot("Habitats")
        accept()
        go("État des berges")
        set("san","4")
        set("inv","0")
        set("inad","0")
        set("stab","10")
        shot("Berges")
        accept()
        go("Photos et notes")
        set("note","Repère aval au niveau du gros aulne. Exemple fictif.")
        shot("Notes")
        accept()
        click("Bilan")
        compose.onNodeWithText("75 points").assertExists()
        shot("Bilan")
        compose.onNodeWithText("Référence et limites").performScrollTo()
        shot("Details")
        go("Stabilité")
        set("inv","")
        accept()
        compose.onNodeWithText("75 points").assertDoesNotExist()
        go("Espèces envahissantes")
        set("inv","0")
        accept()
        assertEquals(75, vm.result.total)
        click("Enregistrer le brouillon")
        compose.waitUntil(15000) { !vm.busy && !vm.dirty && vm.history.value.any { it.id == vm.current.id } }
        val original = vm.current
        val visitId = original.id
        File(app.cacheDir,"rive-test-reprise.id").writeText(original.id)
        compose.onNodeWithContentDescription("Accès rapide").performClick()
        shot("Raccourcis")
        go("Photos et notes")
        compose.onNodeWithText("Observations de terrain").assertExists()
        compose.onNodeWithContentDescription("Fermer le volet").performClick()
        compose.onNodeWithContentDescription("Menu du diagnostic").performScrollTo().performClick()
        shot("Menu")
        go("Nouveau tronçon")
        assertEquals(0, vm.result.completed)
        compose.onNodeWithContentDescription("Menu du diagnostic").performClick()
        go("Mes relevés")
        shot("Historique")
        compose.onNode(hasText("Tronçon A") and hasAnyAncestor(hasTestTag("visite_$visitId"))).performScrollTo().performClick()
        assertEquals(original.survey,vm.current.survey)
        go("Modifier")
        go("Rive droite")
        compose.onNodeWithText("Valider la saisie").assertIsNotEnabled()
        go("Rive gauche")
        accept()
        compose.onNodeWithContentDescription("Guide de terrain").performClick()
        shot("Guide")
        click("Fermer")
        click("Bilan")
        go("Stabilité")
        set("stab","9")
        accept()
        assertEquals(80,vm.result.total)
        click("Enregistrer le brouillon")
        compose.waitUntil(15000) { !vm.busy && vm.current.version > original.version }
        val store = RipisylveVisitStore(app.database.ripisylveDao(),app.database.placetteDao(),app.businessReadAccess)
        runBlocking {
            assertTrue(runCatching { store.save(original,false) { true } }.isFailure)
            assertTrue(runCatching { store.save(vm.current.copy(parcel="absente"),false) { true } }.isFailure)
            assertTrue(runCatching { store.save(vm.current,false) { false } }.isFailure)
            assertTrue(runCatching { store.save(vm.current.copy(survey=vm.current.survey.copy(rive="droite")),false) { true } }.isFailure)
            val another = store.save(RipisylveVisit(original.parcel,survey=RipisylveSurvey(lieu="Tronçon B", rive="droite")),false) { true }
            val rows = withTimeout(12000) { store.history(original.parcel).first { list -> list.any { it.id==another.id } } }
            assertEquals("9",rows.single { it.id==original.id }.survey.stab)
            assertEquals("",rows.single { it.id==another.id }.survey.stab)
            store.remove(another) { true }
            assertTrue(runCatching { store.save(another,false) { true } }.isFailure)
        }
    }

    @Test fun archivesEtPhotos() {
        setup()
        val key = java.util.UUID.randomUUID().toString()
        val parcel = vm.current.parcel
        val dao = app.database.ripisylveDao()
        val folder = File(app.cacheDir,"field_capture").apply { mkdirs() }
        val tmp = File(folder, "$key.png")
        runBlocking {
            val store = RipisylveVisitStore(dao, app.database.placetteDao(),app.businessReadAccess)
            dao.insertVisit(com.forestry.counter.data.local.entity.RipisylveVisitEntity(
                key,parcel,System.currentTimeMillis(),true,1,"""{"schema":1,"lieu":"Archive incomplète"}"""))
            try {
                val row = withTimeout(12000) {
                    store.history(parcel).first { list -> list.any { it.id == key } }.single { it.id == key }
                }
                assertFalse(row.readable)
                assertTrue(runCatching { store.save(row.copy(closed = false),false) { true } }.isFailure)
            } finally { dao.archiveVisit(key,System.currentTimeMillis()) }
            try {
                tmp.writeText("Contenu invalide")
                val uri = FileProvider.getUriForFile(app,"${app.packageName}.fileprovider",tmp)
                assertTrue(runCatching { copyRiverPhoto(app,uri) }.isFailure)
                app.resources.openRawResource(R.drawable.ripisylve_riviere).use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output) }
                }
                val copy = copyRiverPhoto(app,uri)
                try {
                    assertTrue(tmp.readBytes().contentEquals(copy.readBytes()))
                    val local = FileProvider.getUriForFile(app,"${app.packageName}.fileprovider",copy)
                    assertNotEquals(uri,local)
                    assertTrue(tmp.delete())
                    assertTrue(app.contentResolver.openInputStream(local)?.use { it.read() >= 0 } == true)
                } finally { copy.delete() }
            } finally { tmp.delete() }
        }
    }

    @Test fun repriseApresRedemarrage() {
        setup()
        val visitId = File(app.cacheDir,"rive-test-reprise.id").readText()
        compose.waitUntil(15000) { vm.history.value.any { it.id == visitId && it.survey.lieu=="Tronçon A" && it.survey.note.contains("Exemple fictif") } }
        compose.onNodeWithContentDescription("Menu du diagnostic").performClick()
        go("Mes relevés")
        compose.onNode(hasText("Tronçon A") and hasAnyAncestor(hasTestTag("visite_$visitId"))).performScrollTo().performClick()
        assertEquals(80,vm.result.total)
        assertEquals("37,5",vm.current.survey.couvert)
        assertEquals("0",vm.current.survey.inv)
        click("Bilan")
        shot("Reprise")
        go("Stabilité")
        set("stab","10")
        accept()
        compose.onNodeWithContentDescription("Accès rapide").performClick()
        go("Actions du relevé")
        go("Terminer le relevé")
        shot("Cloture")
        click("Confirmer")
        compose.waitUntil(15000) { !vm.busy && vm.current.closed }
        assertEquals(75,vm.result.total)
        shot("Termine")
        go("Stabilité")
        compose.onNodeWithText("Valider la saisie").assertDoesNotExist()
        compose.onNodeWithText("10 %").assertExists()
        shot("Lecture")
        click("Fermer")
        val store = RipisylveVisitStore(app.database.ripisylveDao(),app.database.placetteDao(),app.businessReadAccess)
        runBlocking { assertTrue(runCatching { store.save(vm.current.copy(closed=false),false) { true } }.isFailure) }
    }
}
