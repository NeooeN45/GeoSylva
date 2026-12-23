package com.forestry.counter.presentation.screens.field

import com.forestry.counter.domain.field.FieldEntryForm
import com.forestry.counter.domain.field.FieldJournalTemplate
import com.forestry.counter.domain.field.FieldTarget
import com.forestry.counter.domain.field.FieldTargetKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ObservationAdversarialTest {
    private val parcelle = FieldTarget(FieldTargetKind.PARCEL, "23")
    private val constat = FieldEntryForm(
        title = "Arbre habitat en lisière",
        notes = "Chêne sessile\nCavité à la base",
        observed = "21/12/2026 10:30",
        zone = "Europe/Paris",
        journalTemplate = FieldJournalTemplate.HABITAT,
        photoIds = listOf("00000000-0000-0000-0000-000000000001"),
        correctionOf = "00000000-0000-0000-0000-000000000002",
        correctionReason = "Repère vérifié sur place",
    )
    private val localise = constat.copy(
        latitude = "45,242", longitude = "0,821", accuracyM = "4,5", locationSource = "GPS",
    )

    @Test fun la_saisie_decimale_accepte_les_deux_separateurs_et_les_bornes_wgs84() {
        assertEquals(ObservationPoint(45.242, -0.821), observationPoint("45,242", "-0.821"))
        assertEquals(ObservationPoint(0.0, 0.0), observationPoint("0.0", "0,0"))
        assertEquals(ObservationPoint(90.0, -180.0), observationPoint("90", "-180"))
        assertEquals(ObservationPoint(-90.0, 180.0), observationPoint("-90", "180"))
    }

    @Test fun une_saisie_incomplete_ou_non_decimale_ne_cree_pas_de_point() {
        assertNull(observationPoint("", ""))
        for (invalide in listOf("", "  ", "NaN", "Infinity", "-Infinity", "0,8.1", "1e1", "45°")) {
            assertNull(invalide, observationPoint(invalide, "0"))
            assertNull(invalide, observationPoint("0", invalide))
        }
    }

    @Test fun la_saisie_hors_domaine_est_rejetee_avant_tout_arrondi() {
        for (latitude in listOf("-91", "90,0000000000000001", "-90.0000000000000001")) {
            assertNull(latitude, observationPoint(latitude, "0"))
        }
        for (longitude in listOf("181", "-180,0000000000000001", "180.0000000000000001")) {
            assertNull(longitude, observationPoint("0", longitude))
        }
    }

    @Test fun le_placement_sur_carte_remplace_le_gps_sans_conserver_sa_precision() {
        val point = ObservationPoint(-0.000001, 12.345678)
        val deplace = localise.withObservationPoint(point).validate(parcelle)
        assertEquals(point, observationPoint(deplace.latitude, deplace.longitude))
        assertEquals(constat.copy(latitude = deplace.latitude, longitude = deplace.longitude), deplace)
    }

    @Test fun une_nouvelle_mesure_gps_actualise_la_source_et_la_precision_uniquement_avec_le_point() {
        val point = ObservationPoint(45.2412, 0.8216, 3.75)
        val manuel = constat.copy(latitude = "45", longitude = "0")
        val mesure = manuel.withObservationPoint(point).validate(parcelle)
        assertEquals(point.copy(accuracy = null), observationPoint(mesure.latitude, mesure.longitude))
        assertEquals(3.75, FieldEntryForm.decimal(mesure.accuracyM).toDouble(), 0.0)
        assertEquals(constat.copy(
            latitude = mesure.latitude, longitude = mesure.longitude, accuracyM = mesure.accuracyM, locationSource = "GPS",
        ), mesure)
    }

    @Test fun retirer_le_point_efface_aussi_la_source_gps_et_sa_precision_sans_perdre_la_correction() {
        assertEquals(constat, localise.withObservationPoint(null))
        assertEquals(constat, constat.withObservationPoint(null))
    }

    @Test fun la_saisie_guidee_complete_les_notes_dans_l_ordre_sans_ligne_vide_initiale() {
        val ajout = "Diamètre de la cavité estimé à 8 cm"
        assertEquals(localise.copy(notes = ajout), localise.copy(notes = "").addObservationGuide(ajout))
        assertEquals(localise.copy(notes = localise.notes + "\n" + ajout), localise.addObservationGuide(ajout))
    }

    @Test fun une_suggestion_vide_ou_trop_longue_laisse_le_constat_intact() {
        assertEquals(localise, localise.addObservationGuide(" \t\n "))
        val vide = localise.copy(notes = "")
        assertEquals(vide, vide.addObservationGuide("é".repeat(5001)))
    }

    @Test fun la_limite_de_5000_inclut_le_saut_de_ligne_sans_tronquer_les_notes_ni_le_guide() {
        val plein = localise.copy(notes = "a".repeat(4997))
        assertEquals(plein.copy(notes = plein.notes + "\n8m"), plein.addObservationGuide("8m"))
        assertEquals(plein, plein.addObservationGuide("18m"))
    }

    @Test fun le_gps_accepte_un_age_de_zero_a_quinze_secondes_incluses() {
        assertTrue(observationFixValid(90.0, -180.0, 3.0, 0L))
        assertTrue(observationFixValid(-90.0, 180.0, 3.0, 15_000L))
        for (age in listOf(Long.MIN_VALUE, -1L, 15_001L, Long.MAX_VALUE)) {
            assertFalse("Âge de la position en ms $age", observationFixValid(45.0, 0.8, 3.0, age))
        }
    }

    @Test fun le_gps_exige_une_precision_finie_strictement_positive() {
        assertTrue(observationFixValid(45.0, 0.8, 0.01, 500L))
        for (precision in listOf(0.0, -0.1, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
            assertFalse("Précision en m $precision", observationFixValid(45.0, 0.8, precision, 500L))
        }
    }

    @Test fun le_gps_refuse_les_coordonnees_non_finies_ou_hors_domaine_meme_si_la_mesure_est_recente() {
        val nonFinis = listOf(Double.NaN, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY)
        for (latitude in nonFinis + listOf(-90.000001, 90.000001)) {
            assertFalse("Latitude $latitude", observationFixValid(latitude, 0.8, 3.0, 100L))
        }
        for (longitude in nonFinis + listOf(-180.000001, 180.000001)) {
            assertFalse("Longitude $longitude", observationFixValid(45.0, longitude, 3.0, 100L))
        }
    }
}
