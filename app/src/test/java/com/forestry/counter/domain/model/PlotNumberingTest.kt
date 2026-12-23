package com.forestry.counter.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sqrt

class PlotNumberingTest {
    private fun placette(id: String, nom: String? = "Placette $id") = Placette(
        id = id, parcelleId = "23", name = nom, type = "CIRC",
        rayonM = sqrt(500.0 / PI), surfaceM2 = 500.0, centerWkt = null,
        createdAt = 1L, updatedAt = 1L,
    )

    private fun releveEntier(id: String) = placette(id, "Relevé $id").copy(
        type = "ENTIRE_PARCEL", rayonM = null, surfaceM2 = 169892.0,
    )

    @Test
    fun extrait_un_numero_positif_isole_ou_en_fin_de_nom() {
        listOf("12", "Placette 12", "Plot 12", "Érables 12", "Placette 012").forEach {
            assertEquals(it, 12L, PlotNumbering.number(it))
        }
        listOf(null, "", "Placette", "0", "Plot 0", "Sud -1", "R2", "7 nord", "2,5").forEach {
            assertNull(it, PlotNumbering.number(it))
        }
    }

    @Test
    fun un_nom_libre_conserve_le_numero_et_une_correction_explicite_reste_possible() {
        assertEquals("Chênaie 3", PlotNumbering.editedName("Placette 3", " Chênaie "))
        assertEquals("Chênaie 3", PlotNumbering.editedName("Chênaie 3", ""))
        assertEquals("Chênaie 12", PlotNumbering.editedName("Placette 3", "Chênaie 12"))
        assertEquals("Versant nord", PlotNumbering.editedName("Chênaie", "Versant nord"))
        assertNull(PlotNumbering.editedName(null, ""))
        assertEquals(4L, PlotNumbering.nextNames(listOf("Placette 2", PlotNumbering.editedName("Plot 3", "Chênaie"))))
    }

    @Test
    fun un_identifiant_importe_hors_capacite_ne_bloque_ni_le_lot_ni_le_releve_entier() {
        val nombres = listOf("Plot 8", "Placette ${Long.MAX_VALUE}", "Repère 123456789012345678901")
        assertEquals(9L, PlotNumbering.nextNames(nombres))
        assertEquals(9L, PlotNumbering.nextNames(nombres + "Repère ${Long.MAX_VALUE - 499}"))
    }

    @Test
    fun enchaine_une_creation_isolee_puis_plusieurs_lots_sur_la_meme_parcelle() {
        val lignes = mutableListOf(placette("98").copy(parcelleId = "24"), releveEntier("99"))
        for ((premier, taille) in listOf(1L to 1, 2L to 3, 5L to 8)) {
            val debut = PlotNumbering.next(lignes, "23")
            assertEquals(premier, debut)
            repeat(taille) { lignes.add(placette((debut + it).toString())) }
        }
        assertEquals(13L, PlotNumbering.next(lignes, "23"))
        assertEquals(99L, PlotNumbering.next(lignes, "24"))
        assertEquals(1L, PlotNumbering.next(lignes, "25"))
    }

    @Test
    fun reserve_le_plus_grand_numero_meme_apres_suppression_et_conserve_les_trous() {
        val lignes = listOf(
            placette("a", "Plot 3"), placette("b", "Placette 1"),
            placette("c", "Placette 9").copy(deletedAt = 100L), placette("d", "Chênaie"),
        )
        assertEquals(10L, PlotNumbering.next(lignes, "23"))
        assertEquals(listOf("b", "a"), PlotNumbering.sorted(lignes).filter { it.id != "d" }.map { it.id })
        assertEquals(4L, PlotNumbering.next(lignes.take(2), "23"))
    }

    @Test
    fun trie_les_numeros_de_un_a_douze_en_melangeant_les_anciens_libelles() {
        val lignes = (12 downTo 1).map { numero ->
            val nom = when (numero % 3) {
                0 -> "Plot $numero"
                1 -> "Placette $numero"
                else -> numero.toString()
            }
            placette("id-$numero", nom)
        }
        assertEquals((1..12).map { "id-$it" }, PlotNumbering.sorted(lignes).map { it.id })
        assertEquals(13L, PlotNumbering.next(lignes, "23"))
    }

    @Test
    fun trie_naturellement_les_noms_personnalises_sans_modifier_leur_casse() {
        val entree = listOf(placette("a", "Érables 10"), placette("b", "érables 2"))
        assertEquals(entree.reversed(), PlotNumbering.sorted(entree))
    }

    @Test
    fun trie_par_date_decroissante_puis_par_numero_en_cas_degalite() {
        val recente = placette("11").copy(updatedAt = 100L)
        val lignes = listOf(placette("10"), recente, placette("2"))
        assertEquals(listOf("11", "2", "10"), PlotNumbering.sorted(lignes, byDate = true).map { it.id })
        assertEquals(listOf("2", "10", "11"), PlotNumbering.sorted(lignes).map { it.id })
    }

    @Test
    fun departage_les_homonymes_sans_perdre_de_dossier_ni_dependre_de_lordre_de_lecture() {
        val lignes = listOf(placette("z", "Placette 3"), placette("a", "Placette 3"))
        val resultat = PlotNumbering.sorted(lignes)
        assertEquals(2, resultat.size)
        assertEquals(lignes.toSet(), resultat.toSet())
        assertEquals(resultat, PlotNumbering.sorted(lignes.reversed()))
        assertEquals(4L, PlotNumbering.next(lignes, "23"))
    }

    @Test
    fun separe_les_releves_entiers_des_placettes_de_500_m2_et_masque_les_suppressions() {
        val entier = releveEntier("40")
        val une = placette("1")
        val deux = placette("2")
        val lignes = listOf(
            deux, entier, releveEntier("41").copy(deletedAt = 3L),
            une, placette("0", null).copy(deletedAt = 2L),
        )
        val (entiers, placettes) = PlotNumbering.partitions(lignes)
        assertEquals(listOf(entier), entiers)
        assertEquals(listOf(une, deux), placettes)
        assertEquals(placettes, PlotNumbering.sorted(lignes))
        assertEquals(3L, PlotNumbering.next(lignes, "23"))
        assertEquals(1L, PlotNumbering.next(entiers, "23"))
    }

    @Test
    fun reprend_apres_un_lot_de_cinq_cents_placettes() {
        val lot = (1..500).map { placette(it.toString()) }
        assertEquals(lot, PlotNumbering.sorted(lot.reversed()))
        assertEquals(501L, PlotNumbering.next(lot, "23"))
    }
}
