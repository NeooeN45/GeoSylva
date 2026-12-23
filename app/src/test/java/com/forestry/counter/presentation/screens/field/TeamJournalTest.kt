package com.forestry.counter.presentation.screens.field

import com.forestry.counter.domain.field.*
import com.forestry.counter.domain.repository.*
import java.lang.reflect.Proxy
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import org.junit.Assert.*
import org.junit.Test

class TeamJournalTest {
    private val point = FieldTarget(FieldTargetKind.PARCEL, "23")
    private val author = UUID(0, 1).toString()
    private val mediaId = UUID(0, 9).toString()
    private val old = FieldEntry(UUID(0, 6).toString(),point,FieldEntryForm(title = "Ancienne note privée"),0,author)
    private val current = FieldEntry(UUID(0, 8).toString(),point,
        FieldEntryForm(kind=FieldEntryKind.INCIDENT,title="Chablis · Parcelle 23",notes="Arbre couché",
            observed="21/12/2026 10:15",zone="Europe/Paris",latitude="45,242387",longitude="0,821620",
            journalTemplate=FieldJournalTemplate.WINDFALL,correctionOf=old.id,correctionReason="Motif privé",photoIds=listOf(mediaId)),1797856200000,author)
    private val access = object : FieldAccess {}
    private val bytes = "contenu de la photo de test".encodeToByteArray()
    private val media = FieldPhoto(mediaId,"","image/png",bytes.size,
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) })
    private val scope = TeamJournalScope(author,4,UUID(0,3),UUID(0,4),UUID(0,5),UUID(0,6),point,"Travaux")
    private var allowed = true
    private var duringRead: ()->Unit = {}
    private var rows = listOf(old,current)
    private val repo = Proxy.newProxyInstance(FieldRepository::class.java.classLoader,
        arrayOf(FieldRepository::class.java)) { _,method, args ->
        when (method.name) {
            "isCurrent" -> allowed && args[0] === access
            "entries" -> rows
            "photo" -> { duringRead(); media to bytes.copyOf() }
            else -> error("Lecture imprévue " + method.name)
        }
    } as FieldRepository
    private val channel = object : TeamJournalChannel {
        var active: TeamJournalScope? = scope
        var sent = 0
        override suspend fun authorized(target: FieldTarget) = listOfNotNull(active)
        override suspend fun send(scope: TeamJournalScope, note: TeamJournalNote, photos: Map<String,ByteArray>): UUID {
            assertEquals(active,scope)
            assertArrayEquals(bytes, photos.getValue(mediaId))
            sent++
            return UUID(0,30)
        }
    }
    private val sharing = TeamJournalClient(repo,channel)
    @Test fun accord_limite_a_une_version_sans_motif_ni_historique() = runBlocking {
        val preview = sharing.preview(access,scope,current.id)
        assertEquals(0,channel.sent)
        assertEquals(1,preview.photoCount)
        assertTrue(preview.hasPrecisePoint)
        assertEquals(UUID(0,30),sharing.confirm(preview))
        assertEquals(1,channel.sent)
        val serialized = FieldCodec.json.encodeToString(current.teamJournalNote(listOf(media)))
        assertFalse(serialized.contains("privé"))
        assertFalse(serialized.contains(old.id))
        val expected = checkNotNull(javaClass.getResourceAsStream("/team-journal-android.json")).bufferedReader().use { it.readText() }
        assertEquals(FieldCodec.json.parseToJsonElement(expected),FieldCodec.json.parseToJsonElement(serialized))
    }
    @Test fun refuser_version_remplacee_et_changement_dequipe() = runBlocking {
        assertTrue(runCatching { sharing.preview(access,scope,old.id) }.isFailure)
        val preview = sharing.preview(access,scope,current.id)
        channel.active = scope.copy(team=UUID(0,10))
        assertTrue(runCatching { sharing.confirm(preview) }.isFailure)
        assertEquals(0,channel.sent)
    }
    @Test fun changement_de_session_pendant_la_lecture_de_photo() = runBlocking {
        val preview = sharing.preview(access,scope,current.id)
        duringRead = { allowed = false }
        assertTrue(runCatching { sharing.confirm(preview) }.isFailure)
        assertEquals(0,channel.sent)
    }
    @Test fun ne_pas_envoyer_une_nouvelle_correction_sans_accord() = runBlocking {
        val preview = sharing.preview(access,scope,current.id)
        rows = rows + current.copy(id=UUID(0,20).toString(),form=current.form.copy(correctionOf=current.id))
        assertTrue(runCatching { sharing.confirm(preview) }.isFailure)
        assertEquals(0,channel.sent)
    }
    @Test fun refuser_le_mauvais_auteur_et_le_mauvais_dossier() = runBlocking {
        rows=listOf(current.copy(author="anonymous"))
        assertTrue(runCatching { sharing.preview(access,scope,current.id) }.isFailure)
        rows=listOf(current.copy(target=point.copy(id="24")))
        assertTrue(runCatching { sharing.preview(access,scope,current.id) }.isFailure)
        assertEquals(0,channel.sent)
    }

    @Test fun refus_apres_revocation_de_lequipe_et_sur_photo_modifiee() = runBlocking {
        val preview = sharing.preview(access,scope,current.id)
        duringRead = { channel.active = null }
        assertTrue(runCatching { sharing.confirm(preview) }.isFailure)
        channel.active = scope
        duringRead = {}
        val fresh = sharing.preview(access,scope,current.id)
        bytes[0] = 0
        assertTrue(runCatching { sharing.confirm(fresh) }.isFailure)
        assertEquals(0,channel.sent)
    }

    @Test fun un_seul_envoi_par_confirmation_et_aucun_champ_hors_categorie() = runBlocking {
        val preview = sharing.preview(access,scope,current.id)
        sharing.confirm(preview)
        assertTrue(runCatching { sharing.confirm(preview) }.isFailure)
        assertEquals(1,channel.sent)
        val sent = current.copy(form=current.form.copy(vehicle="Privé",equipment="Privé")).teamJournalNote(listOf(media))
        assertTrue(sent.vehicle.isBlank() && sent.equipment.isBlank())
        assertEquals("WINDFALL", sent.template)
    }

    private val member = TeamMember(UUID(0, 35), "Collègue")
    private val grant = JournalGrant(scope, true, true, true, listOf(member))
    private val record = TeamRecord(scope, UUID(0, 44), 0, current.teamJournalNote(listOf(media)), author)
    private val data = JournalBoard(author, 4L, listOf(grant), listOf(record))

    @Test fun refus_en_bloc_si_le_dossier_est_ambigu() {
        assertSame(data, data.forTarget(author, point))
        assertNull(data.forTarget(null, point))
        assertNull(data.forTarget(author, point.copy(id="24")))
        assertNull(data.copy(generation=7).forTarget(author, point))
        assertNull(data.copy(records=listOf(record.copy(scope=scope.copy(team=UUID(0,77))))).forTarget(author,point))
        assertNull(data.copy(grants=listOf(grant,grant)).forTarget(author,point))
        val moved = grant.copy(scope=scope.copy(team=UUID(0,77), folder=UUID(0,78)))
        assertNull(data.copy(grants=listOf(grant,moved)).forTarget(author,point))
    }

    @Test fun la_correction_suivante_reste_privee_et_observe_la_bonne_position() {
        val edited = current.copy(id=UUID(0,27).toString(),form=current.form.copy(correctionOf=current.id, title="Nouveau constat"))
        val all = data.points(listOf(old,current,edited))
        assertEquals(2, all.size)
        val privatePoint = all.single { TeamFilter(privateOnly=true).matches(it) }
        assertEquals(edited, privatePoint.local)
        assertEquals(45.242387, privatePoint.location!!.latitude, 0.000001)
        assertEquals(0.821620, privatePoint.location.longitude, 0.000001)
        assertEquals(record, all.single { TeamFilter(team=scope.team, status=Treatment.OPEN).matches(it) }.shared)
        assertTrue(all.none { TeamFilter(status=Treatment.DONE).matches(it) })
        assertEquals("Chablis", privatePoint.label)
    }

    @Test fun un_droit_de_lecture_seul_ne_permet_pas_de_modifier() {
        val readOnly = data.copy(grants = listOf(grant.copy(contribute=false, assign=false)))
        val changes = listOf(TeamAction.Assign(member.id),TeamAction.Treat(Treatment.DOING),TeamAction.Comment("Réglé"))
        changes.forEach {
            assertFalse(readOnly.authorize(record,it))
            assertTrue(data.authorize(record,it))
            assertFalse(data.authorize(record.copy(revision=9),it))
        }
        assertFalse(data.authorize(record, TeamAction.Assign(UUID(0,61))))
        assertFalse(data.authorize(record, TeamAction.Comment(" ")))
        assertFalse(data.authorize(record, TeamAction.Comment("z".repeat(801))))
    }
}
