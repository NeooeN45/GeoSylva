package com.forestry.counter.presentation.screens.field

import com.forestry.counter.domain.field.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class ObservationGuideTest {
    @Test fun les_neuf_guides_ne_declarent_rien_par_defaut() {
        assertEquals(9, JournalPreset.entries.size)
        JournalPreset.entries.forEach { model ->
            val g = ObservationGuide(model)
            assertEquals("", g.text)
            assertEquals(3, g.plan.choices.distinct().size)
            assertTrue(g.copy(answer = 1).text.contains(g.plan.choices[1], ignoreCase = true))
        }
    }

    @Test fun compte_et_libelle_chablis() {
        val g = ObservationGuide(JournalPreset.WINDFALL, "1", "chêne pédonculé", 2, "Dégager la piste nord.")
        assertEquals("1 tige au sol (chêne pédonculé). Passage bloqué. Dégager la piste nord.", g.text)
        assertTrue(g.copy(count = "2").text.startsWith("2 tiges au sol"))
        for (invalid in listOf("-2", "0", "00", "1.5", "100000")) assertFalse(g.copy(count = invalid).valid)
        assertEquals("Essence — pin.", ObservationGuide(JournalPreset.WINDFALL, value = "pin").text)
    }

    @Test fun changement_de_mode_sans_perte() {
        val form = FieldEntryForm(kind = FieldEntryKind.ACCESS, vehicle = "Grumier", title = "Piste")
        assertFalse(form.canSwitchObservation(FieldEntryKind.NOTE))
        assertEquals(form, form.freeObservation(FieldEntryKind.NOTE))
        assertFalse(form.copy(correctionOf = "1").canSwitchObservation(FieldEntryKind.ACCESS))
        val now = Instant.parse("2026-12-21T11:24:00Z")
        val survey = FieldEntryForm(title = "Suivi").choosePreset(JournalPreset.SURVEY, "23", now)
        assertEquals("Suivi", survey.choosePreset(JournalPreset.WINDFALL, "23", now).title)
        assertNull(survey.freeObservation(FieldEntryKind.NOTE).activity)
        assertFalse(survey.copy(durationMinutes = "30").canSwitchObservation(FieldEntryKind.ACCESS))
    }

    @Test fun date_ambigue_ou_inexistante_refusee_et_date_vide_possible() {
        val f = FieldEntryForm(zone = "Europe/Paris")
        assertTrue(f.validObservationDate())
        assertFalse(f.copy(observed = "29/03/2026 02:15").validObservationDate())
        assertFalse(f.copy(observed = "25/10/2026 02:15").validObservationDate())
        assertTrue(f.copy(observed = "21/12/2026 14:25").validObservationDate())
    }
}
