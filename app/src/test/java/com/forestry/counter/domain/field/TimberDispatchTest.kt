package com.forestry.counter.domain.field

import java.math.BigDecimal
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TimberDispatchTest {
    private fun id(number: Int) = UUID(0L, number.toLong()).toString()

    private val cheneB = SortProduct("Chêne sessile", "Sciage", "B", "8.400")
    private val cheneC = cheneB.copy(grade = "C", volume = "3.600")
    private val pinB = SortProduct("Pin maritime", "Sciage", "B", "7.500")
    private val produits = listOf(cheneB, cheneC, pinB)
    private val plan = TimberDispatch(id(1), id(2), "Lot 01", "Sous écorce", "1", produits)

    private fun ligne(numero: Int, quantite: String) = ReceiptLine(
        id = id(100 + numero), objectId = id(200 + numero), depotId = id(3),
        observationId = id(300 + numero), observationRevision = 1,
        quantity = quantite, unit = FieldQuantityUnit.SOLID_M3,
        convention = plan.convention, conventionVersion = plan.version,
    )

    private fun reception(vararg lignes: ReceiptLine) = SavedReceipt(
        id = id(4), siteId = plan.siteId, revision = 2, status = ReceiptStatus.VALIDATED,
        form = ReceiptForm(
            title = "Réception du lot 01", observed = "14/12/2026 10:00",
            zone = "Europe/Paris", lines = lignes.toList(),
        ).validate(complete = true),
        recordedAt = 1797238800000L, recordedBy = "Conducteur",
    )

    private fun affectation(piece: SavedReceipt, ligne: ReceiptLine, produit: SortProduct) =
        LineAssignment(piece.id, piece.revision, ligne.id, produit.species, produit.product, produit.grade)

    private val piece = reception(ligne(1, "8,100"), ligne(2, "3.8"), ligne(3, "7"))
    private val affectations = piece.form.lines.zip(produits) { ligne, produit ->
        affectation(piece, ligne, produit)
    }
    private val suivi = plan.copy(assignments = affectations)

    private fun verifierVolume(attendu: String, obtenu: BigDecimal) {
        assertEquals("Volume attendu $attendu m³, obtenu $obtenu m³", 0, BigDecimal(attendu).compareTo(obtenu))
    }

    @Test fun le_lot_de_reference_est_rapproche_par_essence_produit_et_qualite() {
        val bilan = suivi.checked().balance(listOf(piece))
        verifierVolume("19.500", bilan.planned)
        verifierVolume("18.900", bilan.received)
        verifierVolume("-0.600", bilan.difference)
        verifierVolume("8.100", bilan.byProduct.getValue(cheneB))
        verifierVolume("3.800", bilan.byProduct.getValue(cheneC))
        verifierVolume("7.000", bilan.byProduct.getValue(pinB))
        assertEquals(0, bilan.pending)
        assertEquals(0, bilan.incompatible)
    }

    @Test fun les_lignes_sans_affectation_restent_en_attente_sans_repartition_automatique() {
        val partiel = plan.copy(assignments = listOf(affectations[1]))
        val bilan = partiel.checked().balance(listOf(piece))
        verifierVolume("3.800", bilan.received)
        verifierVolume("3.800", bilan.byProduct.getValue(cheneC))
        assertEquals(2, bilan.pending)
        assertEquals(0, bilan.incompatible)
    }

    @Test fun une_affectation_exige_la_piece_la_revision_et_la_ligne_exactes() {
        val variantes = listOf(
            piece.copy(id = id(5)),
            piece.copy(revision = piece.revision + 1),
            piece.copy(form = piece.form.copy(lines = listOf(ligne(4, "8.100"))).validate(true)),
        )
        for (autre in variantes) {
            val bilan = suivi.balance(listOf(autre))
            verifierVolume("0", bilan.received)
            assertEquals(autre.form.lines.size, bilan.pending)
        }
    }

    @Test fun les_autres_chantiers_et_les_pieces_non_validees_sont_hors_perimetre() {
        val exclusions = listOf(
            piece.copy(siteId = id(5)),
            piece.copy(status = ReceiptStatus.READY),
            piece.copy(status = ReceiptStatus.DRAFT),
            piece.copy(status = ReceiptStatus.CANCELLED, cancellationReason = "Erreur de lot"),
        )
        for (exclusion in exclusions) {
            val bilan = suivi.balance(listOf(exclusion))
            verifierVolume("0", bilan.received)
            assertEquals(0, bilan.pending)
            assertEquals(0, bilan.incompatible)
        }
    }

    @Test fun une_affectation_ne_force_ni_conversion_ni_changement_de_convention_ou_de_version() {
        val mixte = reception(
            ligne(1, "8.100").copy(unit = FieldQuantityUnit.APPARENT_M3),
            ligne(2, "3.800").copy(convention = "Sur écorce"),
            ligne(3, "7.000").copy(conventionVersion = "2"),
            ligne(4, "0.001").copy(unit = FieldQuantityUnit.TONNE),
            ligne(5, "1").copy(conventionVersion = ""),
            ligne(6, "2"),
        )
        val bilan = suivi.balance(listOf(mixte))
        verifierVolume("0", bilan.received)
        assertEquals(5, bilan.incompatible)
        assertEquals(1, bilan.pending)
    }

    @Test fun la_version_absente_des_deux_cotes_est_compatible() {
        val sansVersion = reception(ligne(1, "2.75").copy(conventionVersion = ""))
        val bilan = plan.copy(version = "", assignments = affectations.take(1))
            .checked().balance(listOf(sansVersion))
        verifierVolume("2.75", bilan.received)
        assertEquals(0, bilan.incompatible)
    }

    @Test fun plusieurs_lignes_peuvent_depasser_le_prevu_sans_ecretage() {
        val lot = reception(ligne(1, "9,999"), ligne(2, "10.002"))
        val liens = lot.form.lines.map { affectation(lot, it, cheneB) }
        val bilan = plan.copy(assignments = liens).checked().balance(listOf(lot))
        verifierVolume("20.001", bilan.byProduct.getValue(cheneB))
        verifierVolume("20.001", bilan.received)
        verifierVolume("0.501", bilan.difference)
    }

    @Test fun un_changement_de_prevision_conserve_les_affectations_et_les_volumes_recus() {
        val nouvelleLigne = cheneB.copy(volume = "9.000")
        val revision = suivi.revise(listOf(pinB, nouvelleLigne, cheneC))
        assertEquals(affectations.toSet(), revision.assignments.toSet())
        val bilan = revision.balance(listOf(piece))
        verifierVolume("20.100", bilan.planned)
        verifierVolume("18.900", bilan.received)
        verifierVolume("-1.200", bilan.difference)
        verifierVolume("8.100", bilan.byProduct.getValue(nouvelleLigne))
        verifierVolume("19.500", suivi.balance(emptyList()).planned)
    }

    @Test fun un_produit_affecte_ne_peut_pas_disparaitre_ou_changer_de_qualite() {
        assertThrows(IllegalArgumentException::class.java) { suivi.revise(listOf(cheneB, pinB)) }
        assertThrows(IllegalArgumentException::class.java) {
            suivi.revise(listOf(cheneB, cheneC.copy(grade = "A"), pinB))
        }
    }

    @Test fun une_annulation_libere_la_qualite_sans_supprimer_la_piece() {
        val annulee = piece.copy(status = ReceiptStatus.CANCELLED, revision = 3, cancellationReason = "Test")
        val planActif = suivi.currentOnly(listOf(annulee)).revise(listOf(cheneB, pinB))
        assertEquals(emptyList<LineAssignment>(), planActif.assignments)
        verifierVolume("0", planActif.balance(listOf(annulee)).received)
        assertEquals(3, piece.form.lines.size)
        assertEquals(suivi, suivi.currentOnly(listOf(piece)))
    }

    @Test fun les_prix_sont_refuses_dans_le_nom_du_chantier() {
        assertThrows(IllegalArgumentException::class.java) { checkDispatchLabel("Lanmary 1 500 €", 200) }
        checkDispatchLabel("Lanmary · Parcelle 23", 200)
    }

    @Test fun deux_lignes_de_prevision_du_meme_produit_ne_sont_pas_deux_produits() {
        assertThrows(IllegalArgumentException::class.java) {
            plan.copy(products = produits + cheneB.copy(volume = "0.001")).checked()
        }
    }

    @Test fun presenter_deux_fois_la_meme_piece_ne_double_jamais_les_volumes() {
        val bilan = try {
            suivi.balance(listOf(piece, piece.copy()))
        } catch (_: IllegalArgumentException) {
            // Le refus explicite d'une liste de pièces incohérente protège aussi le total.
            return
        }
        verifierVolume("18.900", bilan.received)
        verifierVolume("8.100", bilan.byProduct.getValue(cheneB))
    }

    @Test fun une_ligne_de_reception_ne_peut_pas_etre_affectee_deux_fois() {
        val premier = affectations.first()
        for (doublon in listOf(premier, premier.copy(grade = "C"))) {
            assertThrows(IllegalArgumentException::class.java) {
                suivi.copy(assignments = affectations + doublon).checked()
            }
        }
    }

    @Test fun aucune_affectation_vers_un_produit_absent_du_plan() {
        val horsPlan = affectations.first().copy(grade = "A")
        assertThrows(IllegalArgumentException::class.java) {
            plan.copy(assignments = listOf(horsPlan)).checked()
        }
    }

    @Test fun le_plan_technique_refuse_un_prix_dans_un_libelle_de_produit() {
        assertThrows(IllegalArgumentException::class.java) {
            plan.copy(products = listOf(cheneB.copy(product = "Sciage 120 €"))).checked()
        }
    }

    @Test fun un_plan_vide_ou_un_volume_non_positif_ou_invalide_est_refuse() {
        assertThrows(IllegalArgumentException::class.java) { plan.copy(products = emptyList()).checked() }
        for (invalide in listOf("", "0", "-1", "NaN", "1e3")) {
            assertThrows(IllegalArgumentException::class.java) {
                plan.copy(products = listOf(cheneB.copy(volume = invalide))).checked()
            }
        }
    }
}
