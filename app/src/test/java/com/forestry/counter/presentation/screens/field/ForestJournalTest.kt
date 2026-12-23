package com.forestry.counter.presentation.screens.field

import com.forestry.counter.domain.field.*
import java.time.*
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class ForestJournalTest {
    private val forest = FieldTarget(FieldTargetKind.FOREST, "foret")
    private val today = LocalDate.of(2026, 12, 21)
    @Test fun les_neuf_categories_survivent_a_la_reouverture_et_a_un_titre_personnalise() {
        for (preset in JournalPreset.entries) {
            val created = FieldEntryForm(zone="UTC").choosePreset(preset, "Parcelle 23", now)
            val named = created.copy(title = "Suivi de printemps", durationMinutes = if (created.activity != null) "22" else "")
            val payload = FieldCodec.json.encodeToString(FieldEntryForm.serializer(), named.validate(forest))
            val saved = FieldCodec.json.decodeFromString(FieldEntryForm.serializer(), payload).validate(forest)
            assertEquals(preset, saved.preset())
            assertEquals("Suivi de printemps", saved.title)
            val row = entry(21, saved)
            assertEquals(listOf(row), journalResults(listOf(row), forest, JournalQuery(preset.title), now))
        }
    }

    @Test fun reprise_des_anciens_carnets_et_changement_de_categorie() {
        val old = FieldCodec.json.encodeToString(FieldEntryForm.serializer(), note)
        assertFalse(old.contains("journalTemplate"))
        assertNull(FieldCodec.json.decodeFromString(FieldEntryForm.serializer(),old).journalTemplate)
        val incident = FieldEntryForm(zone = "UTC").choosePreset(JournalPreset.WINDFALL, "23", now)
        val changed = incident.choosePreset(JournalPreset.GAME, "23", now)
        assertEquals("Dégâts de gibier · 23", changed.title)
        assertEquals("Texte modifié", incident.copy(title="Texte modifié").choosePreset(JournalPreset.GAME,"23",now).title)
        assertNull(changed.selectFieldEntryKind(FieldEntryKind.NOTE).journalTemplate)
        assertTrue(runCatching { incident.copy(kind = FieldEntryKind.ACCESS).validate(forest) }.isFailure)
        assertTrue(runCatching { incident.validate(FieldTarget(FieldTargetKind.WOOD_OBJECT,UUID(0,40).toString())) }.isFailure)
    }

    @Test fun ordre_des_liens_meme_si_horloge_recule() {
        val first = entry(11)
        val middle = entry(12, note.copy(correctionOf=first.id, correctionReason="Titre")).copy(recordedAt=first.recordedAt)
        val active = entry(13, note.copy(correctionOf=middle.id, correctionReason="Suivi")).copy(recordedAt=first.recordedAt - 1000)
        val chain = journalCorrectionHistory(listOf(middle, active, first), active.id)
        assertEquals(listOf(active,middle,first),journalHistoryForDisplay(chain,setOf(active.id)))
    }
    private val now = Instant.parse("2026-12-21T11:00:00Z")
    private val note = FieldEntryForm(title = "Régénération", notes = "Chênes sous couvert", zone = "Europe/Paris")
    private fun entry(id: Long, form: FieldEntryForm = note) =
        FieldEntry(UUID(0, id).toString(), forest, form, now.toEpochMilli() + id, "tech")
    private val older = entry(1, note.copy(observed = "20/12/2026 17:00", title = "Avant travaux",
        kind = FieldEntryKind.BEFORE, notes = "Terrain humide", latitude = "0", longitude = "0"))
    private val recent = entry(2, note.copy(photoIds = listOf(UUID(0, 10).toString())))
    private val original = entry(3, note.copy(title = "Titre remplacé"))
    private val last = entry(4, note.copy(correctionOf = original.id, correctionReason = "Titre"))
    private val all = listOf(original, older, recent, last)
    private fun result(q: JournalQuery) = journalResults(all, forest, q, today.atStartOfDay(ZoneOffset.UTC).toInstant())

    @Test fun ordre_et_filtre_sur_le_constat_sinon_sur_enregistrement() {
        assertEquals(listOf(last,recent,older), result(JournalQuery()))
        assertEquals(listOf(older,recent,last), result(JournalQuery(oldest = true)))
        assertEquals(listOf(last,recent), result(JournalQuery(today = true)))
        assertEquals(listOf(older), result(JournalQuery(kind = FieldEntryKind.BEFORE)))
    }
    @Test fun accents_ordre_des_mots_et_ancienne_version() {
        assertEquals(listOf(last,recent), result(JournalQuery(" COUVERT  regeneration ")))
        assertTrue(result(JournalQuery("remplace")).isEmpty())
        assertEquals(listOf(older), result(JournalQuery("etat avant")))
    }
    @Test fun raccourcis_et_criteres_cumules() {
        assertEquals(listOf(recent), result(JournalQuery(quick = JournalQuick.PHOTO)))
        assertEquals(listOf(older), result(JournalQuery(quick = JournalQuick.LOCATION)))
        assertTrue(result(JournalQuery("humide", quick = JournalQuick.LOCATION, today = true)).isEmpty())
    }
    @Test fun autre_cible_ne_masque_pas_une_version() {
        val other = last.copy(target = FieldTarget(FieldTargetKind.PARCEL, "foret"))
        assertEquals(listOf(original), journalResults(listOf(original, other),forest,JournalQuery(),now))
    }
    @Test fun heure_du_lieu_et_constat_modifiables_sans_mesures_inventees() {
        val draft = FieldEntryForm(zone = "Europe/Paris").withPreset(JournalPreset.WINDFALL, "Parcelle 23", now)
        assertEquals("21/12/2026 12:00", draft.observed)
        assertEquals("Chablis · Parcelle 23", draft.title)
        assertEquals(FieldEntryKind.INCIDENT, draft.kind)
        assertTrue(draft.notes.isBlank() && draft.latitude.isBlank() && draft.longitude.isBlank())
        draft.validate(forest)
    }
    @Test fun aucune_ecrasement_sur_saisie_correction_ou_brouillon_metier() {
        val f = note.copy(observed = "20/12/2026 16:40",latitude="0",longitude="1",locationSource="GPS",accuracyM="8",photoIds=recent.form.photoIds)
        assertEquals(f.copy(kind=FieldEntryKind.INCIDENT),f.withPreset(JournalPreset.WINDFALL,"Lanmary", now))
        listOf(last.form, f.copy(vehicle="4×4",kind=FieldEntryKind.ACCESS), f.copy(kind=FieldEntryKind.INCOMING,quantity="4")).forEach {
            assertEquals(it,it.withPreset(JournalPreset.SURVEY,"Lanmary",now))
        }
    }
    @Test fun aucune_duree_inventee_ni_date_ambigue() {
        val visit=FieldEntryForm(zone="Europe/Paris").withPreset(JournalPreset.SURVEY,"A".repeat(220),Instant.parse("2026-10-25T00:15:00Z"))
        assertEquals(FieldActivity.SURVEY,visit.activity)
        assertTrue(visit.durationMinutes.isBlank() && visit.observed.isBlank())
        assertTrue(visit.title.length <= 200)
    }
}
