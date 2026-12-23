package com.forestry.counter.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.Room
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.forestry.counter.data.local.BusinessReadIdentityFixture
import com.forestry.counter.data.local.ForestryDatabase
import com.forestry.counter.data.preferences.ThemeMode
import com.forestry.counter.data.repository.FieldRepositoryImpl
import com.forestry.counter.data.sync.hierarchy.BusinessReadAccess
import com.forestry.counter.domain.field.*
import com.forestry.counter.presentation.screens.field.*
import com.forestry.counter.presentation.theme.ForestryCounterTheme
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

/** Aller-retour de qualification. Seul l'adaptateur d'essai lit le dossier réservé aux données fictives. */
@RunWith(AndroidJUnit4::class)
class TeamJournalExchangeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context by lazy { ApplicationProvider.getApplicationContext<android.content.Context>() }
    private val folder by lazy {
        val batch = checkNotNull(InstrumentationRegistry.getArguments().getString("lot_gsie"))
        require(batch.matches(Regex("[a-f0-9]{32}")))
        File(context.getExternalFilesDir(null), "carnet-39-v2/lot-" + batch)
    }
    private val target = FieldTarget(FieldTargetKind.FOREST, "foret-test")
    private val member = UUID(0, 2)
    private val scope = TeamJournalScope(member.toString(), 2, UUID(0, 3), UUID(0, 4), UUID(0, 5), UUID(0, 6), target, "Équipe Travaux")
    private val grant = JournalGrant(scope, false, true, true, listOf(TeamMember(member,"Hugo Vidal")))

    private inner class Relay : TeamJournalWorkspace {
        val state = MutableStateFlow<JournalBoard?>(null)
        val media = File(folder, "reception.png").readBytes()
        override fun board(target: FieldTarget) = state.also { check(target == scope.target) }
        override suspend fun authorized(target: FieldTarget) = emptyList<TeamJournalScope>()
        override suspend fun send(scope: TeamJournalScope, note: TeamJournalNote, photos: Map<String,ByteArray>): UUID =
            error("Publication interdite à ce membre")
        override suspend fun attachment(scope: TeamJournalScope, id: UUID, photoId: String): ByteArray {
            val item = checkNotNull(state.value).records.single()
            check(scope == item.scope && item.id == id && item.note.photos.single().id == photoId)
            return media
        }

        suspend fun refresh(step: Int) = withContext(Dispatchers.IO) {
            val file = File(folder, "reponse-" + step + ".json")
            withTimeout(35000) { while (!file.exists()) delay(120) }
            val result = JSONObject(file.readText())
            if (result.optBoolean("revoked")) {
                state.value = null
            } else {
                check(result.getString("member") == member.toString())
                val row = result.getJSONObject("record")
                val binding = row.getJSONObject("scope")
                check(binding.getString("folder") == scope.folder.toString() && binding.getString("team") == scope.team.toString())
                check(binding.getString("organisation") == scope.organisation.toString() && binding.getString("workspace") == scope.workspace.toString())
                val note = FieldCodec.json.decodeFromString(TeamJournalNote.serializer(), row.getJSONObject("observation").toString())
                val sha = MessageDigest.getInstance("SHA-256").digest(media).joinToString("") { "%02x".format(it) }
                check(note.photos.single().sha256 == sha && note.photos.single().size == media.size)
                val events = row.getJSONArray("events")
                check(events.length() == step)
                val messages = (0 until events.length()).mapNotNull { i ->
                    val event = events.getJSONObject(i)
                    val action = event.getJSONObject("update")
                    if (action.isNull("comment")) null else TeamComment("Hugo Vidal", action.getString("comment"))
                }
                val treatment = when (row.getString("status")) {
                    "a_traiter" -> Treatment.OPEN
                    "en_cours" -> Treatment.DOING
                    "traite" -> Treatment.DONE
                    else -> error("État imprévu")
                }
                val owner = if (row.isNull("assignee")) null else UUID.fromString(row.getString("assignee"))
                val item = TeamRecord(scope, UUID.fromString(row.getString("id")), step, note, row.getString("author"),
                    treatment, owner, messages)
                state.value = JournalBoard(scope.principal, scope.generation, listOf(grant), listOf(item))
            }
        }

        override suspend fun update(scope: TeamJournalScope, id: UUID, expected: Int, change: TeamAction) {
            val record = checkNotNull(state.value).records.single()
            check(record.id == id && record.scope == scope && record.revision == expected)
            val action = JSONObject()
            when (change) {
                is TeamAction.Assign -> action.put("assignee", checkNotNull(change.member).toString())
                is TeamAction.Comment -> action.put("comment", change.message)
                is TeamAction.Treat -> action.put("state", when (change.status) {
                    Treatment.OPEN -> "a_traiter"
                    Treatment.DOING -> "en_cours"
                    Treatment.DONE -> "traite"
                })
            }
            withContext(Dispatchers.IO) {
                val temp = File(folder, "action.tmp")
                temp.writeText(JSONObject().put("id", id.toString()).put("revision", expected).put("change", action).toString())
                check(temp.renameTo(File(folder, "action-" + expected + ".json")))
            }
            refresh(expected + 1)
        }
    }

    private fun waitFor(tag: String) {
        compose.waitUntil(45000) { compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
    }
    private fun tap(tag: String) {
        waitFor(tag)
        compose.onNodeWithTag(tag, useUnmergedTree = true).performClick()
        compose.waitForIdle()
    }

    @Test fun reception_par_un_second_compte_et_retour_du_traitement() {
        Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("echange_local") == "actif")
        val db = Room.inMemoryDatabaseBuilder(context, ForestryDatabase::class.java).build()
        try {
            db.openHelper.writableDatabase.execSQL("INSERT INTO forets(foretId,nom,proprietaireNom,createdAt,updatedAt) VALUES('foret-test','Forêt domaniale de Lanmary','Essai',10,20)")
            val identity = BusinessReadIdentityFixture().apply { login(null); login(member.toString()) }
            val repo = FieldRepositoryImpl(db, identity, BusinessReadAccess(identity, db.parcelSyncDao())) { 1797856200000L }
            val relay = Relay()
            runBlocking { relay.refresh(0) }
            assertEquals(0, runBlocking { repo.entries(target,repo.captureAccess()).size })
            compose.setContent {
                CompositionLocalProvider(LocalTeamJournal provides relay) {
                    ForestryCounterTheme(themeMode = ThemeMode.LIGHT) { FieldJournalScreen(repo,target,onBack={}) }
                }
            }
            tap("journal_team_map")
            waitFor("journal_bitmap")
            compose.onNodeWithText("Piste nord").assertIsDisplayed()
            tap("team_follow")
            tap("team_assign")
            tap("team_person_" + member)
            fun after(n: Int) {
                compose.waitUntil(45000) { relay.state.value?.records?.single()?.revision == n }
                compose.waitForIdle()
            }
            after(1)
            tap("team_status_DOING")
            after(2)
            tap("team_comment")
            waitFor("team_message")
            compose.onNodeWithTag("team_message").performTextInput("Passage dégagé.")
            Espresso.closeSoftKeyboard()
            tap("team_submit")
            after(3)
            tap("team_status_DONE")
            after(4)
            val item = relay.state.value!!.records.single()
            assertEquals(member, item.assigned)
            assertEquals(Treatment.DONE, item.status)
            assertEquals("Passage dégagé.", item.comments.single().text)
            assertEquals("Un tronc bloque le passage.", item.note.text)
            compose.waitForIdle()
            Thread.sleep(800)
            val bitmap = checkNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
            File(folder,"Retour-GSIE.png").outputStream().use { check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)) }
            bitmap.recycle()
            runBlocking { relay.refresh(5) }
            waitFor("field_add")
            compose.onNodeWithTag("journal_team_map").assertDoesNotExist()
            compose.onNodeWithText("Piste nord").assertDoesNotExist()
            assertEquals(0,runBlocking { repo.entries(target,repo.captureAccess()).size })
        } finally { db.close() }
    }
}
