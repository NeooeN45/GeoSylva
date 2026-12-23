package com.forestry.counter.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forestry.counter.data.local.BusinessReadIdentityFixture
import com.forestry.counter.data.local.ForestryDatabase
import com.forestry.counter.data.preferences.ThemeMode
import com.forestry.counter.data.repository.FieldRepositoryImpl
import com.forestry.counter.data.sync.hierarchy.BusinessReadAccess
import com.forestry.counter.domain.field.*
import com.forestry.counter.presentation.screens.field.*
import com.forestry.counter.presentation.theme.ForestryCounterTheme
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.*
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

/** Base Room isolée et données d'exercice. Captures réservées à l'exécution de démonstration. */
@RunWith(AndroidJUnit4::class)
class ForestJournalUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context by lazy { ApplicationProvider.getApplicationContext<Context>().let {
        it.createConfigurationContext(Configuration(it.resources.configuration).apply { setLocale(Locale.FRANCE) })
    } }
    private lateinit var db: ForestryDatabase
    private lateinit var repo: FieldRepositoryImpl
    private val identity = BusinessReadIdentityFixture()
    private val forest = FieldTarget(FieldTargetKind.FOREST, "foret-test")
    private val folder by lazy { File(context.getExternalFilesDir(null), "carnet-39-v2") }
    private val capture = InstrumentationRegistry.getArguments().getString("captures_carnet") == "oui"
    private val chablis = UUID(0, 7).toString()
    private val semis = UUID(0, 8).toString()
    private val sol = UUID(0, 9).toString()
    private val day = LocalDate.now(ZoneOffset.UTC)
    private val morning = day.atTime(12, 27).toInstant(ZoneOffset.UTC).toEpochMilli()
    private var clock = morning
    private var dark = false

    @Before fun init() {
        db = Room.inMemoryDatabaseBuilder(context, ForestryDatabase::class.java).build()
        val sql = db.openHelper.writableDatabase
        sql.execSQL("INSERT INTO forets(foretId,nom,proprietaireNom,createdAt,updatedAt) VALUES('foret-test','Forêt domaniale de Lanmary','Essai',10,20)")
        sql.execSQL("INSERT INTO forets(foretId,nom,proprietaireNom,createdAt,updatedAt) VALUES('autre','Hors dossier','Essai',10,20)")
        sql.execSQL("INSERT INTO parcelles(parcelleId,foretId,name,surfaceHa,createdAt,updatedAt) VALUES('parcelle-test','foret-test','23',16.99,10,20)")
        sql.execSQL("INSERT INTO parcelles(parcelleId,foretId,name,surfaceHa,createdAt,updatedAt) VALUES('autre-test','autre','Parcelle hors dossier',1,10,20)")
        for (i in listOf(2, 1, 10)) sql.execSQL("INSERT INTO placettes(placetteId,parcelleOwnerId,name,createdAt,updatedAt,deletedAt) VALUES('p$i','parcelle-test','Placette $i',10,20," + (if (i == 10) "30" else "NULL") + ")")
        repo = FieldRepositoryImpl(db, identity, BusinessReadAccess(identity, db.parcelSyncDao())) { clock }
    }

    @After fun close() { compose.waitForIdle(); db.close() }

    private fun image(): ByteArray {
        if (capture) return File(folder, "chablis.png").readBytes()
        return ByteArrayOutputStream().use { out ->
            Bitmap.createBitmap(140, 140, Bitmap.Config.ARGB_8888).apply { eraseColor(0xff17472e.toInt()) }
                .compress(Bitmap.CompressFormat.PNG, 100, out)
            out.toByteArray()
        }
    }

    private fun seed() = runBlocking {
        val token = repo.captureAccess()
        val pic = repo.addPhoto(forest, image(), "image/png", "", token)
        fun date(d: LocalDate, hour: Int, minute: Int) = d.atTime(hour,minute).format(FieldEntryForm.dateFormat)
        val f = FieldEntryForm(kind = FieldEntryKind.BEFORE, title = "Sol humide au carrefour",
            notes = "Traces de roues sur le chemin sud.", observed = date(day.minusDays(1),16,40), zone = "GMT")
        repo.append(sol, forest, f, token)
        repo.append(semis, forest, f.copy(kind=FieldEntryKind.NOTE, title="Semis sous couvert",
            notes="Jeunes plants au bord du sentier.", observed=date(day,9,20)),token)
        clock = morning + 240000
        repo.append(chablis, forest, f.copy(kind=FieldEntryKind.INCIDENT, title="Chablis sur la piste nord",
            observed=date(day,10,15), notes="Un tronc bloque le passage.", photoIds=listOf(pic.id),
            latitude="45.242387",longitude="0.821620"),token)
        val places = repo.journalPlaces(forest, token)
        assertEquals(listOf("foret-test","parcelle-test","p1","p2"), places.map { it.target.id })
        assertEquals(listOf(3,0,0,0),places.map { it.count })
        clock = morning + 540000
    }

    private fun render(night: Boolean, service: TeamJournalWorkspace? = null, resumeDraft: Boolean = false) {
        dark = night
        var here by mutableStateOf(forest)
        compose.runOnUiThread {
            compose.activity.enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
                navigationBarStyle = if (night) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0))
        }
        compose.setContent {
            CompositionLocalProvider(androidx.activity.compose.LocalActivityResultRegistryOwner provides compose.activity,
                LocalTeamJournal provides service, LocalContext provides context, LocalConfiguration provides context.resources.configuration) {
                ForestryCounterTheme(themeMode = if (night) ThemeMode.DARK else ThemeMode.LIGHT) {
                    key(here) { FieldJournalScreen(repo, here, onPlace = { here = it }, onBack = {}) }
                }
            }
        }
        waitFor(if (resumeDraft) "field_save" else "field_add")
    }

    private fun waitFor(tag: String) {
        compose.waitUntil(25000) { compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
    }
    private fun tap(tag: String) {
        waitFor(tag)
        compose.onNodeWithTag(tag, useUnmergedTree = true).performClick()
        compose.waitForIdle()
    }
    private fun field(tag: String): SemanticsNodeInteraction {
        compose.onNodeWithTag("field_content").performScrollToNode(hasTestTag(tag))
        return compose.onNodeWithTag(tag).performScrollTo()
    }
    // Les feuilles Compose occupent leur propre fenêtre. Cibler le clavier sans dépendre
    // de la fenêtre qu'Espresso estime active, ni envoyer Retour à une feuille déjà fermée.
    private fun hideInput() {
        compose.waitForIdle()
        compose.runOnUiThread {
            val windows = if (android.os.Build.VERSION.SDK_INT >= 29) android.view.inspector.WindowInspector.getGlobalWindowViews()
                else listOf(compose.activity.window.decorView)
            for (root in windows) {
                val imm = root.context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                if (root.isAttachedToWindow) imm?.hideSoftInputFromWindow(root.windowToken, 0)
            }
        }
        compose.waitForIdle()
    }

    private fun shot(name: String) {
        if (!capture) return
        hideInput()
        compose.waitForIdle()
        Thread.sleep(470)
        val image = checkNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        val file = File(folder, name + (if (dark) "-sombre.png" else "-clair.png"))
        file.outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        image.recycle()
    }
    private fun parcours(night: Boolean) {
        seed()
        render(night)
        waitFor("journal_bitmap")
        compose.onNodeWithText("Sol humide au carrefour").assertIsDisplayed()
        shot("Liste")
        tap("journal_filters")
        tap("kind_INCIDENT")
        shot("Filtres")
        tap("journal_apply")
        compose.onNodeWithText("Semis sous couvert").assertDoesNotExist()
        shot("Filtre-actif")
        compose.onNodeWithText("Effacer").performClick()
        tap("quick_PHOTO")
        compose.onNodeWithText("Sol humide au carrefour").assertDoesNotExist()
        tap("quick_LOCATION")
        compose.onNodeWithText("Chablis sur la piste nord").assertIsDisplayed()
        tap("quick_ALL")
        tap("journal_thumb")
        compose.onNodeWithText("Photo du constat").assertIsDisplayed()
        shot("Photo")
        compose.onNode(hasContentDescription("Retour") and hasAnyAncestor(isDialog())).performClick()
        tap("journal_note_" + chablis)
        waitFor("journal_history")
        shot("Detail")
        compose.onNodeWithText("Dates").performClick()
        compose.onNodeWithText("Les deux dates").assertIsDisplayed()
        shot("Dates")
        tap("journal_close")
        tap("journal_place")
        waitFor("place_PARCEL_parcelle-test")
        shot("Secteur")
        tap("place_PARCEL_parcelle-test")
        compose.waitUntil(20000) { compose.onAllNodesWithText("Carnet prêt pour le terrain").fetchSemanticsNodes().isNotEmpty() }
        shot("Parcelle")
        tap("journal_place")
        tap("place_FOREST_foret-test")
        waitFor("journal_search")
        compose.onNodeWithTag("journal_search").performTextInput("sentier")
        compose.onNodeWithText("Chablis sur la piste nord").assertDoesNotExist()
        shot("Recherche")
        tap("journal_note_" + semis)
        tap("journal_correct")
        waitFor("field_notes")
        field("field_notes").performTextReplacement("Jeunes plants au bord du sentier. Hauteur 20 cm.")
        hideInput()
        field("journal_reason").performTextInput("Ajout de la hauteur.")
        hideInput()
        tap("field_save")
        waitFor("field_add")
        val version = runBlocking {
            val token = repo.captureAccess()
            val entries = repo.entries(forest, token)
            assertEquals(4, entries.size)
            assertEquals(3, repo.journalPlaces(forest,token).first().count)
            entries.single { it.form.correctionOf == semis }
        }
        waitFor("journal_bitmap")
        shot("Correction")
        tap("journal_note_" + version.id)
        tap("journal_history")
        waitFor("journal_versions")
        compose.onNodeWithText("Version 2").assertIsDisplayed()
        compose.onNodeWithText("Version 1").assertIsDisplayed()
        compose.onNodeWithText("Motif · Ajout de la hauteur.").assertIsDisplayed()
        shot("Historique")
        tap("journal_close")
        tap("field_add")
        tap("journal_presets")
        waitFor("preset_WINDFALL")
        shot("Modeles")
        tap("preset_WINDFALL")
        field("field_name").assertTextContains("Chablis · Forêt domaniale de Lanmary")
        shot("Prefill")
        field("field_notes").performTextInput("Piste à contrôler")
        hideInput()
        tap("field_save")
        waitFor("field_add")
        runBlocking {
            val entry = repo.entries(forest,repo.captureAccess()).single { it.form.title.startsWith("Chablis ·") }
            assertEquals(FieldEntryKind.INCIDENT,entry.form.kind)
            assertEquals(FieldJournalTemplate.WINDFALL, entry.form.journalTemplate)
            assertEquals("Piste à contrôler",entry.form.notes)
            assertTrue(entry.form.observed.isNotBlank())
            assertTrue(entry.form.latitude.isBlank() && entry.form.photoIds.isEmpty())
        }
    }


    /** Le canal d'essai écrit uniquement dans le répertoire de l'émulateur réservé aux captures. */
    @Test fun echange_de_la_seule_version_choisie() = runBlocking {
        val author = UUID(0, 1).toString()
        identity.login(author)
        val token = repo.captureAccess()
        val media = repo.addPhoto(forest, image(), "image/png", "Légende personnelle", token)
        val privateEntry = repo.append(sol, forest, FieldEntryForm(title = "Brouillon privé"), token)
        val value = FieldEntryForm(zone = "Europe/Paris").choosePreset(
            JournalPreset.WINDFALL, "Lanmary", Instant.parse("2026-12-21T09:15:00Z"),
        ).copy(title = "Piste nord", notes = "Un tronc bloque le passage.", photoIds = listOf(media.id),
            latitude = "45,242387", longitude = "0,821620")
        val item = repo.append(chablis, forest, value, token)
        val allowed = TeamJournalScope(author, identity.sessionGeneration.value, UUID(0, 3), UUID(0, 4),
            UUID(0, 5), UUID(0, 6), forest, "Travaux")
        val channel = object : TeamJournalChannel {
            var sent = 0
            override suspend fun authorized(target: FieldTarget) = listOf(allowed)
            override suspend fun send(scope: TeamJournalScope, note: TeamJournalNote, photos: Map<String, ByteArray>): UUID {
                assertEquals(allowed, scope)
                assertEquals(item.id, note.entryId)
                assertEquals("WINDFALL", note.template)
                assertEquals(1, photos.size)
                val bytes = photos.getValue(media.id)
                val payload = FieldCodec.json.encodeToString(TeamJournalNote.serializer(), note)
                assertFalse(payload.contains(privateEntry.id))
                assertFalse(payload.contains("privé"))
                assertFalse(payload.contains("Légende personnelle"))
                if (capture) {
                    File(folder, "partage-test.json").writeText(payload)
                    File(folder, "partage-test.png").writeBytes(bytes)
                }
                sent++
                return UUID(0, 20)
            }
        }
        val client = TeamJournalClient(repo,channel)
        val preview = client.preview(token, allowed, item.id)
        assertTrue(preview.hasPrecisePoint)
        assertEquals(0, channel.sent)
        client.confirm(preview)
        assertEquals(1, channel.sent)
        val pending = client.preview(token, allowed, item.id)
        identity.login(UUID(0, 2).toString())
        assertTrue(runCatching { client.confirm(pending) }.isFailure)
        assertEquals(1, channel.sent)
    }

    private fun teamMap(night: Boolean) {
        val author = UUID(0, 1).toString()
        identity.login(author)
        val geojson = InstrumentationRegistry.getInstrumentation().context.assets.open("journal-lanmary-23.geojson")
            .bufferedReader().use { it.readText() }
        val picture = image()
        val service = TeamJournalFixture(forest, author, identity.sessionGeneration.value, picture, geojson)
        runBlocking {
            val current = repo.captureAccess()
            val photo = repo.addPhoto(forest, picture, "image/png", "", current)
            repo.append(chablis, forest, FieldEntryForm(kind = FieldEntryKind.NOTE, title = "Repérage de lisière",
                notes = "Point personnel à compléter.", observed = "21/12/2026 10:15", zone = "Europe/Paris",
                latitude = "45.2374022", longitude = "0.820051", photoIds = listOf(photo.id)), current)
        }
        render(night, service)
        tap("journal_team_map")
        waitFor("team_list")
        waitFor("journal_bitmap")
        if (capture) {
            // Le rendu Mapbox est observé sans sollicitation répétée du service.
            val markers = SemanticsMatcher("repère") {
                it.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.TestTag) { "" }.startsWith("marker_")
            }
            var since = 0L
            val rendered = runCatching { compose.waitUntil(45000) {
                val complete = compose.onAllNodes(markers, useUnmergedTree = true).fetchSemanticsNodes().size == 6 &&
                    compose.onAllNodesWithText("Chargement de la carte", substring = true).fetchSemanticsNodes().isEmpty()
                val now = android.os.SystemClock.elapsedRealtime()
                if (!complete) since = 0L else if (since == 0L) since = now
                complete && now - since > 2200
            } }.isSuccess
            val count = compose.onAllNodes(markers, useUnmergedTree = true).fetchSemanticsNodes().size
            File(folder, if (night) "projection-sombre.txt" else "projection-clair.txt")
                .writeText("Carte stabilisée = " + rendered + "\nRepères = " + count)
            shot("Carte")
            assertTrue("Rendu complet des six repères requis", rendered)
            tap("marker_" + UUID(0, 31))
            compose.onNodeWithText("Semis sous couvert").assertIsDisplayed()
            tap("marker_" + UUID(0, 23))
            compose.onNodeWithText("Chablis sur la piste nord").assertIsDisplayed()
        }
        tap("team_filter")
        shot("Equipes")
        tap("team_scope_" + service.survey.team)
        tap("team_apply")
        tap("team_list")
        compose.onNodeWithText("Chablis sur la piste nord").assertDoesNotExist()
        tap("team_item_" + UUID(0,31))
        compose.onNodeWithText("Semis sous couvert").assertIsDisplayed()
        tap("team_filter")
        tap("team_all")
        tap("team_apply")
        tap("team_list")
        tap("team_item_" + UUID(0,23))
        tap("team_follow")
        waitFor("team_assign")
        shot("Suivi")
        tap("team_assign")
        shot("Attribution")
        tap("team_person_" + service.hugo.id)
        waitFor("team_status_DOING")
        tap("team_status_DOING")
        tap("team_comment")
        waitFor("team_message")
        compose.onNodeWithTag("team_message").performTextInput("Passage dégagé.")
        hideInput()
        shot("Commentaire")
        tap("team_submit")
        waitFor("team_status_DONE")
        tap("team_status_DONE")
        val revised = service.data.value!!.records.single { it.id == UUID(0, 23) }
        assertEquals(service.hugo.id, revised.assigned)
        assertEquals(Treatment.DONE, revised.status)
        assertEquals("Passage dégagé.", revised.comments.last().text)
        assertEquals("Un tronc bloque le passage.", revised.note.text)
        shot("Traite")
        tap("journal_close")
        tap("team_filter")
        tap("team_private")
        tap("team_apply")
        tap("team_share")
        tap("team_dest_" + service.works.team)
        assertEquals(5,service.data.value!!.records.size)
        shot("Partage")
        tap("team_send")
        compose.waitUntil(25000) { service.data.value!!.records.size == 6 }
        waitFor("team_assign")
        val selected = service.data.value!!.records.last()
        assertEquals(service.works, selected.scope)
        assertEquals("Repérage de lisière", selected.note.title)
        assertEquals(1, selected.note.photos.size)
        assertEquals(45.2374022, selected.note.position!!.latitude, 0.0000001)
        compose.runOnIdle { service.data.value = null }
        waitFor("field_add")
        compose.onNodeWithTag("journal_team_map").assertDoesNotExist()
        compose.onNodeWithText("Repérage de lisière").assertIsDisplayed()
    }

    /** Le polygone local provient du jeu d'essai cartographique, jamais d'un centre codé dans l'écran. */
    private fun observationArea() {
        val raw = InstrumentationRegistry.getInstrumentation().context.assets.open("journal-lanmary-23.geojson")
            .bufferedReader().use { it.readText() }
        val sql = db.openHelper.writableDatabase
        sql.execSQL("UPDATE parcelles SET shape=?,srid=4326 WHERE parcelleId='parcelle-test'", arrayOf(raw))
        sql.execSQL("UPDATE parcelles SET shape='POLYGON ((1 1,2 1,2 2,1 2,1 1))',srid=4326 WHERE parcelleId='autre-test'")
        runBlocking {
            val token = repo.captureAccess()
            for (target in listOf(forest, FieldTarget(FieldTargetKind.PARCEL, "parcelle-test"), FieldTarget(FieldTargetKind.PLOT, "p1"))) {
                val area = repo.observationArea(target, token)
                assertEquals(1, area.parcels.size)
                assertEquals(raw, area.parcels.single().single())
                val scene = area.scene()
                assertEquals(1, scene.outline.features.size)
                assertTrue(scene.corners.all { it.latitude in 45.22..45.26 && it.longitude in .79..0.85 })
            }
        }
    }

    private fun visible(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun waitMap() {
        compose.waitUntil(65000) { visible("observation_ready") }
        Thread.sleep(1900)
    }
    private fun settleDraft() {
        compose.waitUntil(12000) { compose.onAllNodesWithText("Brouillon sauvegardé").fetchSemanticsNodes().isNotEmpty() }
    }
    private fun draftForm(): FieldEntryForm = runBlocking {
        val draft = checkNotNull(repo.loadDraft(forest, "journal-v1", repo.captureAccess()))
        FieldCodec.json.decodeFromString(JournalDraft.serializer(), draft.content).form
    }

    private fun mapTap(x: Float, y: Float) {
        compose.onNodeWithTag("observation_satellite", useUnmergedTree = true).performTouchInput {
            click(androidx.compose.ui.geometry.Offset(width * x, height * y))
        }
        waitFor("obs_placed")
        waitFor("observation_marker")
    }

    private fun guided(night: Boolean) {
        observationArea()
        render(night)
        tap("field_add")
        settleDraft()
        shot("Nouvelle")
        tap("journal_presets")
        waitFor("preset_WINDFALL")
        shot("Categories")
        for (model in JournalPreset.entries) compose.onNodeWithTag("preset_" + model.name).assertExists()
        tap("preset_WINDFALL")
        field("field_name").assertTextContains("Chablis · Forêt domaniale de Lanmary")
        settleDraft()
        shot("Chablis")
        tap("field_date")
        waitFor("date_now")
        shot("Datation")
        tap("date_empty")
        tap("date_apply")
        settleDraft()
        assertTrue(draftForm().observed.isBlank())
        tap("field_date")
        tap("date_now")
        tap("date_apply")
        field("field_name").performTextReplacement("Chablis sur la piste nord")
        hideInput()
        field("field_notes").performTextReplacement("Chemin nord.")
        hideInput()
        tap("observation_guide")
        compose.onNodeWithTag("observation_append").assertIsNotEnabled()
        tap("guide_plus")
        compose.onNodeWithTag("guide_value").performTextInput("chêne pédonculé")
        hideInput()
        tap("guide_option_2")
        compose.onNodeWithTag("guide_detail").performScrollTo().performTextInput("Dégager la piste nord.")
        hideInput()
        val suggestion = "1 tige au sol (chêne pédonculé). Passage bloqué. Dégager la piste nord."
        compose.onNodeWithTag("guide_preview").assertTextContains(suggestion)
        compose.onNodeWithTag("guide_count").performScrollTo()
        shot("Guide")
        tap("observation_append")
        val expected = "Chemin nord.\n$suggestion"
        field("field_notes").assertTextContains(expected)
        settleDraft()
        assertEquals(expected, draftForm().notes)
        assertFalse(draftForm().hasPoint())
        field("observation_map").performClick()
        waitMap()
        compose.onNodeWithTag("obs_confirm").assertIsNotEnabled()
        shot("Sans-point")
        mapTap(.39f, .52f)
        shot("Placement")
        assertFalse(draftForm().hasPoint())
        tap("obs_map_menu")
        shot("Options")
        tap("obs_manual")
        compose.onNodeWithTag("obs_lat").performTextReplacement("92")
        compose.onNodeWithTag("obs_preview_point").assertIsNotEnabled()
        hideInput()
        tap("journal_close")
        tap("obs_confirm")
        settleDraft()
        val before = draftForm()
        assertEquals("MANUAL", before.locationSource)
        assertTrue(before.accuracyM.isEmpty())
        val point = checkNotNull(observationPoint(before.latitude, before.longitude))
        assertTrue(point.lon in .79..0.85 && point.lat in 45.22..45.26)
        waitFor("observation_marker")
        Thread.sleep(1200)
        shot("Localisee")
        compose.onNodeWithTag("obs_thumbnail", useUnmergedTree = true).performTouchInput { click(center) }
        waitMap()
        mapTap(.57f, .53f)
        tap("obs_map_back")
        settleDraft()
        assertEquals(before, draftForm())
        tap("field_save")
        waitFor("field_add")
        val entry = runBlocking { repo.entries(forest, repo.captureAccess()).single() }
        assertEquals(before, entry.form)
        assertEquals(FieldJournalTemplate.WINDFALL, entry.form.journalTemplate)
        tap("journal_note_" + entry.id)
        waitFor("journal_correct")
        shot("Enregistree")
    }

    @Test fun v2_guide_clair() = guided(false)
    @Test fun v2_guide_sombre() = guided(true)

    @Test fun v2_champs_et_restauration() {
        val restore = androidx.compose.ui.test.junit4.StateRestorationTester(compose)
        restore.setContent {
            CompositionLocalProvider(androidx.activity.compose.LocalActivityResultRegistryOwner provides compose.activity,
                LocalContext provides context, LocalConfiguration provides context.resources.configuration) {
                ForestryCounterTheme(themeMode = ThemeMode.LIGHT) { FieldJournalScreen(repo, forest, onBack = {}) }
            }
        }
        tap("field_add")
        tap("quick_WINDFALL")
        tap("observation_guide")
        tap("guide_plus")
        tap("guide_option_2")
        restore.emulateSavedInstanceStateRestore()
        waitFor("guide_preview")
        compose.onNodeWithTag("guide_preview").assertTextContains("1 tige au sol. Passage bloqué.")
        tap("journal_close")
        tap("journal_presets")
        tap("preset_SURVEY")
        field("observation_duration").performTextReplacement("45")
        hideInput()
        field("observation_equipment").performTextReplacement("Compas et télémètre")
        hideInput()
        settleDraft()
        assertTrue(draftForm().notes.isBlank())
        shot("Visite")
        tap("journal_presets")
        compose.onNodeWithTag("preset_WINDFALL").assertDoesNotExist()
        tap("journal_close")
        tap("field_save")
        waitFor("field_add")
        val entry = runBlocking { repo.entries(forest, repo.captureAccess()).single() }
        assertEquals("45", entry.form.durationMinutes)
        assertEquals("Compas et télémètre", entry.form.equipment)
        tap("field_add")
        tap("quick_ACCESS")
        field("observation_vehicle").performTextReplacement("Grumier")
        hideInput()
        field("observation_restriction").performTextReplacement("Barrière à refermer")
        hideInput()
        settleDraft()
        shot("Acces")
        tap("field_save")
        waitFor("field_add")
        runBlocking { assertEquals("Grumier", repo.entries(forest, repo.captureAccess()).single { it.form.kind == FieldEntryKind.ACCESS }.form.vehicle) }
    }

    /** Le banc ADB pilote le fournisseur matériel de l'émulateur. Aucune injection dans le modèle de vue. */
    private fun live(night: Boolean) {
        Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("gps_avd") == "oui")
        observationArea()
        // Reprise d’un brouillon photographié. Seule la localisation est encore à définir.
        val expected = runBlocking {
            val token = repo.captureAccess()
            val photo = repo.addPhoto(forest, image(), "image/png", "", token)
            val note = FieldEntryForm(zone = "GMT").choosePreset(JournalPreset.WINDFALL,
                "Forêt domaniale de Lanmary", day.atTime(10, 15).toInstant(ZoneOffset.UTC)).copy(
                title = "Chablis sur la piste nord", photoIds = listOf(photo.id),
                notes = "1 tige au sol (chêne pédonculé). Passage bloqué. Dégager la piste nord.")
            val initial = JournalDraft(UUID.randomUUID().toString(), note)
            repo.saveDraft(forest, "journal-v1", null, FieldCodec.json.encodeToString(JournalDraft.serializer(), initial), token)
            note
        }
        render(night, resumeDraft = true)
        waitFor("journal_bitmap")
        assertEquals(expected, draftForm())
        settleDraft()
        field("observation_map").performClick()
        waitMap()
        val signal = File(folder, "signal.txt")
        signal.writeText("attente")
        tap("obs_gps")
        waitFor("obs_searching")
        shot("Recherche-gps")
        assertFalse(draftForm().hasPoint())
        signal.writeText("premier")
        waitFor("obs_fix")
        waitFor("observation_live_dot")
        Thread.sleep(1300)
        shot("Gps-premier")
        signal.writeText("second")
        Thread.sleep(4000)
        waitFor("observation_live_dot")
        shot("Gps")
        assertFalse(draftForm().hasPoint())
        tap("obs_confirm")
        settleDraft()
        signal.writeText("arrete")
        val form = draftForm()
        assertEquals(expected, form.withObservationPoint(null))
        assertEquals("GPS", form.locationSource)
        assertEquals(45.24235, form.latitude.toDouble(), .000005)
        assertEquals(.82094, form.longitude.toDouble(), .000005)
        assertTrue(form.accuracyM.toDouble() > 0.0)
        waitFor("observation_marker")
        Thread.sleep(1200)
        shot("Fiche-gps")
        tap("field_save")
        waitFor("field_add")
        val entry = runBlocking { repo.entries(forest, repo.captureAccess()).single() }
        assertEquals(form, entry.form)
        waitFor("journal_bitmap")
        tap("journal_note_" + entry.id)
        tap("journal_correct")
        field("observation_map").performClick()
        waitMap()
        tap("obs_gps")
        signal.writeText("premier")
        waitFor("obs_fix")
        mapTap(.48f, .49f)
        signal.writeText("arrete")
        tap("obs_confirm")
        settleDraft()
        val moved = draftForm()
        assertEquals("MANUAL", moved.locationSource)
        assertTrue(moved.accuracyM.isBlank())
        assertNotEquals(form.latitude, moved.latitude)
        assertEquals(form.notes, moved.notes)
        field("observation_map").performClick()
        waitMap()
        tap("obs_map_menu")
        tap("obs_remove")
        tap("obs_confirm_remove")
        settleDraft()
        assertFalse(draftForm().hasPoint())
        assertEquals(entry.id, draftForm().correctionOf)
    }

    @Test fun v2_gps_clair() = live(false)
    @Test fun v2_gps_sombre() = live(true)

    @Test fun v2_gps_interrompu() {
        Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("gps_avd") == "oui")
        observationArea()
        render(false)
        tap("field_add")
        tap("quick_WINDFALL")
        settleDraft()
        field("observation_map").performClick()
        waitMap()
        val signal = File(folder, "signal.txt")
        signal.writeText("pause")
        tap("obs_gps")
        waitFor("obs_searching")
        Thread.sleep(1800)
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        signal.writeText("fond")
        Thread.sleep(3000)
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        waitFor("obs_gps_error")
        assertFalse(draftForm().hasPoint())
        shot("Interruption")
        tap("obs_map")
        mapTap(.4f, .5f)
        tap("obs_confirm")
        settleDraft()
        assertEquals("MANUAL", draftForm().locationSource)
        signal.writeText("arrete")
    }

    /** Les deux profils nécessitent un émulateur isolé dont le banc règle uniquement les autorisations de l'APK de test. */
    @Test fun v2_gps_indisponible() {
        val mode = InstrumentationRegistry.getArguments().getString("erreur_position")
        Assume.assumeTrue(mode in listOf("refus", "signal"))
        observationArea()
        render(false)
        tap("field_add")
        tap("quick_WINDFALL")
        settleDraft()
        field("observation_map").performClick()
        waitMap()
        tap("obs_gps")
        if (mode == "signal") waitFor("obs_searching")
        compose.waitUntil(42000) { visible("obs_gps_error") }
        compose.onNodeWithText(if (mode == "refus") "Localisation précise requise" else "Aucun signal GPS", substring = true).assertExists()
        compose.onNodeWithTag("obs_confirm").assertIsNotEnabled()
        assertFalse(draftForm().hasPoint())
        shot(if (mode == "refus") "Refus" else "Sans-signal")
        mapTap(.39f, .52f)
        tap("obs_confirm")
        settleDraft()
        val point = draftForm()
        assertTrue(point.hasPoint())
        assertEquals("MANUAL", point.locationSource)
        assertTrue(point.accuracyM.isEmpty())
    }

    @Test fun equipe_clair() = teamMap(false)
    @Test fun equipe_sombre() = teamMap(true)

    @Test fun parcours_clair() = parcours(false)
    @Test fun parcours_sombre() = parcours(true)
}
