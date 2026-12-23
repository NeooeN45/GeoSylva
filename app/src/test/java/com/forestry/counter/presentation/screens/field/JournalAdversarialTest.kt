package com.forestry.counter.presentation.screens.field

import com.forestry.counter.domain.field.FieldActivity
import com.forestry.counter.domain.field.FieldEntry
import com.forestry.counter.domain.field.FieldEntryForm
import com.forestry.counter.domain.field.FieldEntryKind
import com.forestry.counter.domain.field.FieldTarget
import com.forestry.counter.domain.field.FieldTargetKind
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JournalAdversarialTest {
    private val parcel = FieldTarget(FieldTargetKind.PARCEL, "23")
    private val plot = FieldTarget(FieldTargetKind.PLOT, "23")
    private val now = Instant.parse("2026-03-28T23:40:00Z")
    private val note = FieldEntryForm(title = "Suivi de la lisière", zone = "Europe/Paris")

    private fun entry(number: Long, form: FieldEntryForm, target: FieldTarget = parcel) =
        FieldEntry(UUID(0L, number).toString(), target, form, now.toEpochMilli(), "TEST")

    @Test fun les_carnets_forestiers_ne_remplacent_pas_ceux_des_chantiers_ou_des_bois() {
        val scopes = FieldTargetKind.entries.filter { FieldTarget(it, UUID(0L, 1L).toString()).isForestJournal }
        assertEquals(setOf(FieldTargetKind.FOREST, FieldTargetKind.PARCEL, FieldTargetKind.PLOT), scopes.toSet())
        assertEquals("Parcelle 23", parcel.caption(" Parcelle 23 "))
        assertEquals("Placette 12", plot.caption("Plot 12"))
        assertEquals("Toute la parcelle", plot.caption("Toute la parcelle"))
        assertEquals("Sentier 12", plot.caption("Sentier 12"))
    }

    @Test fun correction_a_la_meme_milliseconde_et_homonymes_ne_fusionnent_pas() {
        val first = entry(1, note)
        val sameTitle = entry(2, note)
        val last = entry(3, note.copy(correctionOf = first.id, correctionReason = "Précision"))
        val otherScope = entry(4, note.copy(correctionOf = last.id, correctionReason = "Autre lieu"), plot)
        val rows = listOf(otherScope, last, sameTitle, first)
        val current = journalResults(rows, parcel, JournalQuery(), now)
        assertEquals(setOf(last, sameTitle), current.toSet())
        val history = journalCorrectionHistory(rows, first.id)
        assertEquals(listOf(last, first), journalHistoryForDisplay(history, current.map { it.id }.toSet()))
        assertEquals(history, journalCorrectionHistory(rows.reversed(), last.id))
        assertTrue(journalCorrectionHistory(rows, "absent").isEmpty())
    }

    @Test fun filtrer_apres_correction_ne_ressuscite_pas_un_ancien_point_ou_une_photo_retiree() {
        val first = entry(1, note.copy(
            latitude = "45,2", longitude = "0,8", photoIds = listOf(UUID(0L, 30L).toString()),
            notes = "Repère provisoire",
        ))
        val last = entry(2, note.copy(correctionOf = first.id, correctionReason = "Mauvais emplacement"))
        val rows = listOf(first, last)
        val queries = listOf(JournalQuery(quick = JournalQuick.PHOTO), JournalQuery(quick = JournalQuick.LOCATION),
            JournalQuery(text = "provisoire"))
        queries.forEach { assertTrue(journalResults(rows, parcel, it, now).isEmpty()) }
        assertEquals(listOf(last), journalResults(rows, parcel, JournalQuery(), now))
    }

    @Test fun recherche_composee_sur_les_champs_d_acces_et_l_apostrophe() {
        val road = entry(1, note.copy(
            kind = FieldEntryKind.ACCESS, title = "Route d’accès", restriction = "Barrière fermée", vehicle = "Tracteur",
        ))
        val unrelated = entry(2, road.form.copy(restriction = "Barrière ouverte"))
        val words = JournalQuery(text = " tracteur   D'ACCES\tferme\u0301e ", kind = FieldEntryKind.ACCESS)
        assertEquals(listOf(road), journalResults(listOf(road, unrelated), parcel, words, now))
    }

    @Test fun le_jour_civil_depend_du_fuseau_du_constat_meme_avant_minuit_utc() {
        val paris = entry(1, note.copy(observed = "28/03/2026 18:20"))
        val montreal = entry(2, paris.form.copy(zone = "America/Toronto"))
        val query = JournalQuery(today = true)
        assertEquals(listOf(montreal), journalResults(listOf(paris, montreal), parcel, query, now))
        assertEquals(listOf(montreal, paris), journalResults(listOf(paris, montreal), parcel, JournalQuery(), now))
    }

    @Test fun un_constat_historique_non_interpretable_ne_devient_pas_une_mesure_valide() {
        val missingHour = entry(1, note.copy(observed = "29/03/2026 02:15"))
        val invalidZone = entry(2, note.copy(zone = "Inconnu", observed = "28/03/2026 16:00"))
        for (row in listOf(missingHour, invalidZone)) {
            val result = journalEntryDate(row)
            assertFalse(result.observed)
            assertEquals(row.recordedAt, result.millis)
        }
        assertEquals(LocalDate.of(2026, 3, 29), journalEntryDate(missingHour).day)
        assertEquals(LocalDate.of(2026, 3, 28), journalEntryDate(invalidZone).day)
    }

    @Test fun un_changement_manuel_de_categorie_conserve_la_provenance_du_point() {
        val point = note.copy(
            latitude = "45,2", longitude = "0,8", locationSource = "GPS", accuracyM = "9,5",
            photoIds = listOf(UUID(0L, 31L).toString()),
        )
        assertEquals(point.copy(kind = FieldEntryKind.ACCESS), point.selectFieldEntryKind(FieldEntryKind.ACCESS))
    }

    @Test fun le_modele_ne_transforme_pas_un_deplacement_en_visite_de_terrain() {
        val travel = note.copy(
            kind = FieldEntryKind.ACTIVITY, observed = "28/03/2026 17:00",
            activity = FieldActivity.TRAVEL, durationMinutes = "15", equipment = "Véhicule",
        )
        assertEquals(travel, travel.withPreset(JournalPreset.SURVEY, "23", now))
        assertFalse(travel.allowsPreset(JournalPreset.ACCESS))
        assertEquals(travel, travel.withPreset(JournalPreset.ACCESS, "23", now))
    }

    @Test fun les_modeles_ne_remplacent_ni_les_corrections_ni_les_informations_de_bois() {
        val locked = listOf(
            note.copy(correctionOf = UUID(0L, 32L).toString(), correctionReason = "Reprise"),
            note.copy(kind = FieldEntryKind.QUALITY, product = "Grume", defects = "Fente"),
            note.copy(kind = FieldEntryKind.REMAINING, quantity = "12"),
        )
        for (preset in JournalPreset.entries) for (draft in locked) {
            assertFalse(draft.allowsPreset(preset))
            assertEquals(draft, draft.withPreset(preset, "23", now))
        }
    }

    @Test fun un_modele_conserve_une_date_en_cours_et_ne_fabrique_pas_un_fuseau() {
        val partial = note.copy(observed = "28/03/")
        val missing = note.copy(zone = "")
        assertEquals(partial, partial.withPreset(JournalPreset.HABITAT, "23", now))
        assertEquals(missing, missing.withPreset(JournalPreset.HABITAT, "23", now))
    }

    @Test fun aucun_modele_ne_convertit_un_conseil_en_constat_et_un_second_appui_est_sans_effet() {
        for (preset in JournalPreset.entries) {
            val filled = FieldEntryForm(zone = "Europe/Paris").withPreset(preset, "", now)
            assertEquals(preset.kind, filled.kind)
            assertEquals(preset.title, filled.title)
            assertTrue(filled.notes.isEmpty() && filled.photoIds.isEmpty() && !filled.hasPoint())
            assertEquals("29/03/2026 00:40", filled.observed)
            assertEquals(filled, filled.withPreset(preset, "", now.plusSeconds(180)))
        }
    }

    @Test fun un_nom_long_ne_laisse_pas_de_caractere_unicode_incomplet_dans_le_titre() {
        val preset = JournalPreset.WINDFALL
        val prefix = preset.title + " · "
        val place = "A".repeat(199 - prefix.length) + "\uD83C\uDF33"
        val title = FieldEntryForm(zone = "UTC").withPreset(preset, place, now).title
        assertTrue(title.length <= 200)
        assertEquals(title, String(title.toByteArray(Charsets.UTF_8), Charsets.UTF_8))
    }
}
