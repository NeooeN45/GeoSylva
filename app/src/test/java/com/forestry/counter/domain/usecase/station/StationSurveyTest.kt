package com.forestry.counter.domain.usecase.station

import com.forestry.counter.data.local.entity.StationEntity
import com.forestry.counter.domain.model.station.*
import org.junit.Assert.*
import org.junit.Test

class StationSurveyTest {
    @Test fun saisie_manuelle_et_suggestion_ne_sont_pas_interchangeables() {
        val f = mapOf("grains" to "Non", "doux" to "Oui", "colle" to "Non")
        val auto = StationRules.change(f, "tex", "Limoneuse", true)
        assertNull(StationRules.change(auto, "colle", "Oui")["tex"])
        val manual = StationRules.change(auto, "tex", "Sableuse")
        assertEquals("Sableuse", StationRules.change(manual, "colle", "Oui")["tex"])
        assertFalse(StationRules.change(mapOf("pox" to "32"), "rouille", "Non vu").has("pox"))
    }

    @Test fun aller_retour_complet_y_compris_separateurs() {
        val survey = StationSurvey(
            fields = mapOf("pente" to "0", "ph" to "5,5", "zph" to "12", "protocole" to "pH eau"),
            plants = listOf(StationPlant("id","Nom, local","Latin","Herbacée","Confirmée","9,8")),
            photos = listOf(DiagnosticPhoto("content://exemple/2","Sol | humide ;; état","Sol")),
            notes = "abc | \n;;"
        )
        val obs = StationObservation(id = "a",parcelleId = "p",survey = survey)
        val ligne = StationEntity.fromDomain(obs)
        assertEquals(survey, ligne.toDomain().survey)
        assertEquals(listOf("Nom, local"), ligne.toDomain().especesIndicatrices)
        assertTrue(ligne.copy(surveyJson = "{").toDomain().surveyUnreadable)
        assertTrue(ligne.copy(surveyJson = """{"schema":999}""").toDomain().surveyUnreadable)
    }

    @Test fun la_ligne_historique_reste_lisible_sans_creer_une_visite() {
        val old = StationObservation(id = "old", parcelleId = "p", notes = "Ancien relevé", especesIndicatrices = listOf("Houx"))
        val ligne = StationEntity.fromDomain(old)
        assertNull(ligne.surveyJson)
        assertEquals(old, ligne.toDomain())
    }

    @Test fun des_photos_ne_valident_pas_une_texture_inconnue() {
        val photos = listOf(DiagnosticPhoto("a"), DiagnosticPhoto("b"))
        val s = StationSurvey(fields = mapOf("fin" to "25","tex" to "Indéterminée"), photos = photos)
        assertFalse(s.ready)
        assertTrue(s.copy(fields = s.fields + ("tex" to "Sableuse")).ready)
        assertFalse(s.copy(fields = s.fields + ("tex" to "Sableuse"), photos = listOf(photos[0],photos[0])).ready)
    }
}
