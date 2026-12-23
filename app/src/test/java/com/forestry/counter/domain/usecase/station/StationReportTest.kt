package com.forestry.counter.domain.usecase.station

import com.forestry.counter.data.local.entity.StationEntity
import com.forestry.counter.domain.model.station.*
import com.forestry.counter.presentation.screens.forestry.forStorage
import org.junit.Assert.*
import org.junit.Test

class StationReportTest {
    private val point = StationPoint(0.82,45.24,"A",pack = "24",edition = "24.1",altitude = 129,slope = 6.1,
        direction = 338.0,commune = "Antonne-et-Trigonant",ser = "F15 · Périgord",guideReview = true)
    private val blank = StationObservation(id = "a",parcelleId = "p",survey = StationSurvey(point = point))

    @Test fun les_estimations_ne_deviennent_pas_des_mesures() {
        val row = blank.forStorage(false)
        assertNull(row.altitudeM)
        assertNull(row.pentePct)
        assertNull(row.profondeurSolCm)
        assertEquals(Drainage.INCONNU,row.drainage)
        assertEquals(TestHCl.NON_REALISE,row.testHcl)
        assertFalse(requireNotNull(row.survey).ready)
        val text = row.stationReport().toString()
        assertTrue(text.contains("129 m"))
        assertTrue(text.contains("Station non déterminée"))
        assertFalse(text.contains("3/5"))
    }

    @Test fun aucune_fiche_v2_ne_declenche_le_moteur_historique() {
        assertTrue(runCatching { StationDiagnosticEngine.diagnose(blank) }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { StationDiagnosticEngine.diagnose(blank.copy(survey = null,surveyUnreadable = true)) }.isFailure)
    }

    @Test fun absence_de_schema_date_illisible_et_controle_de_profondeur() {
        val line = StationEntity.fromDomain(blank)
        for (invalid in listOf("{}", """{"schema":2,"fields":{"date":"2026-02-31"}}""",
            """{"schema":2,"fields":{"fin":"45","gley":"Observé","pg":"60"}}""")) {
            val archive = line.copy(surveyJson = invalid).toDomain()
            assertTrue(archive.surveyUnreadable)
            assertNull(archive.survey)
            assertFalse(archive.stationReport().toString().contains("Ancien relevé"))
        }
    }

    @Test fun rapport_pondere_avec_une_plante_incertaine_et_sans_chemin_prive() {
        val s = StationSurvey(point = point,
            fields = mapOf("fin" to "18","eg" to "10","tex" to "Limoneuse","fin2" to "45","eg2" to "30","tex2" to "Argileuse","pente" to "0"),
            plants = listOf(StationPlant("1","Houx","Ilex aquifolium","Arbustive")),
            photos = listOf(DiagnosticPhoto("content://chemin/long")))
        val row = blank.copy(survey = s).forStorage(false)
        assertEquals(0.0,requireNotNull(row.pentePct),0.0)
        assertTrue(row.especesIndicatrices.isEmpty())
        val text = row.stationReport().toString()
        assertTrue(text.contains("21,0 %"))
        assertTrue(text.contains("À vérifier"))
        assertFalse(text.contains("content://"))
        assertNull(row.profondeurSolCm)
    }

    @Test fun hors_couverture_connue_la_fiche_ne_pretend_pas_avoir_verifie_les_guides() {
        assertFalse(StationSurvey().limit().contains("99"))
        assertFalse(StationSurvey(point = point.copy(guideReview = false)).limit().contains("99"))
        assertTrue(StationSurvey(point = point).limit().contains("99"))
    }
}
