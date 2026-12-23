package com.forestry.counter.ui

import com.forestry.counter.domain.field.*
import com.forestry.counter.presentation.screens.field.*
import com.mapbox.geojson.MultiPolygon
import com.quintessences.geosylva.cartography.mapbox.*
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow

/** Dossiers simulés, réservés à l'APK d'instrumentation. Aucune connexion GSIE. */
internal class TeamJournalFixture(
    private val source: FieldTarget, val author: String, generation: Long, private val image: ByteArray, geojson: String,
) : TeamJournalWorkspace {
    private val lena = TeamMember(UUID(0, 12), "Léa Martin")
    val hugo = TeamMember(UUID(0, 13), "Hugo Vidal")
    val works = TeamJournalScope(author, generation, UUID(0, 3), UUID(0, 4), UUID(0, 5), UUID(0, 6), source, "Équipe Travaux")
    val survey = works.copy(team = UUID(0, 14), label = "Équipe Inventaire")
    private val grants = listOf(
        JournalGrant(works, true, true, true, listOf(lena, hugo, TeamMember(UUID.fromString(author), "Camille (moi)"))),
        JournalGrant(survey, true, true, true, listOf(TeamMember(UUID(0, 15), "Maya Roussel"), TeamMember(UUID(0, 16), "Loïc Bernard"))),
    )
    private val pic = UUID(0, 18).toString()
    private val hash = MessageDigest.getInstance("SHA-256").digest(image).joinToString("") { "%02x".format(it) }
    private val images = mutableMapOf(UUID(0,23) to mapOf(pic to image))
    private fun record(index: Long, team: TeamJournalScope, preset: JournalPreset, title: String, text: String,
                       x: Double, y: Double, status: Treatment): TeamRecord {
        val note = TeamJournalNote(UUID(0,100 + index).toString(), preset.kind.name, title, text, 1797856200000,
            "21/12/2026 10:15", "Europe/Paris", TeamPosition(y, x, "MANUAL", null),
            if (index == 23L) listOf(TeamPhoto(pic, "image/png", image.size, hash)) else emptyList(),
            "", "", null, "", "", preset.name)
        return TeamRecord(team, UUID(0,index), 0, note, lena.id.toString(), status,
            if (team == works) lena.id else null,
            if (index == 23L) listOf(TeamComment("Léa Martin", "Je passe par le nord demain matin. Je confirmerai si la piste est libre.")) else emptyList())
    }

    private val records = listOf(
        record(23, works, JournalPreset.WINDFALL, "Chablis sur la piste nord", "Un tronc bloque le passage.", 0.8202319,45.2426452, Treatment.OPEN),
        record(24, works, JournalPreset.ACCESS, "Accès du versant est", "Barrière à contrôler.", 0.8267152,45.2427246, Treatment.DOING),
        record(31, survey, JournalPreset.REGENERATION, "Semis sous couvert", "Jeunes plants au bord du sentier.",0.8188919,45.2394949, Treatment.DONE),
        record(20, survey, JournalPreset.DECLINE, "Suivi du peuplement", "Retour de visite à programmer.",0.8247726,45.2465057,Treatment.OPEN),
        record(37, works, JournalPreset.ACCESS, "Chemin du vallon", "Portance vérifiée.",0.8143512,45.2372387,Treatment.DONE),
    )
    private val geometry = MapOverlayScene("demo-lanmary",1,listOf(
        MapOverlayFeature(MapFeatureKey("parcelles","23"), MultiPolygon.fromJson(geojson),
            MapOverlayStyle("#8DF4C4", lineWidth=2.8, strokeWidth=1.1, strokeColorHex="#164832", fillOpacity=.12),
            selectable = false)))
    val data = MutableStateFlow<JournalBoard?>(JournalBoard(author, generation, grants, records, geometry))
    override fun board(target: FieldTarget) = data.also { check(target == source) }
    override suspend fun authorized(target: FieldTarget) = board(target).value?.grants?.filter { it.publish }?.map { it.scope }.orEmpty()
    override suspend fun send(scope: TeamJournalScope, note: TeamJournalNote, photos: Map<String, ByteArray>): UUID {
        val board = checkNotNull(data.value)
        check(scope in authorized(source))
        val id = UUID(0, 70)
        images[id] = photos
        data.value = board.copy(records = board.records + TeamRecord(scope, id, 0, note, author))
        return id
    }
    override suspend fun update(scope: TeamJournalScope, id: UUID, expected: Int, change: TeamAction) {
        val board = checkNotNull(data.value)
        val current = board.records.single { it.scope == scope && it.id == id && it.revision == expected }
        check(board.authorize(current, change))
        val updated = when (change) {
            is TeamAction.Assign -> current.copy(assigned = change.member)
            is TeamAction.Treat -> current.copy(status = change.status)
            is TeamAction.Comment -> current.copy(comments = current.comments + TeamComment("Camille", change.message))
        }
        data.value = board.copy(records = board.records.map { if (it.id == id) updated.copy(revision = expected + 1) else it })
    }
    override suspend fun attachment(scope: TeamJournalScope, id: UUID, photoId: String): ByteArray {
        check(data.value?.records?.any { it.id == id && it.scope == scope } == true)
        return images.getValue(id).getValue(photoId)
    }
}
