package com.forestry.counter.presentation.screens.forestry

import com.forestry.counter.domain.model.Essence
import org.junit.Assert.assertEquals
import org.junit.Test

class EssenceSelectionTest {
    private val sessile = Essence("CH_SESSILE", "Chêne sessile", "Feuillu", null)
    private val pedoncule = Essence("CH_PEDONCULE", "Chêne pédonculé", "Feuillu", null)
    private val sapin = Essence("SAPIN_PECTINE", "Sapin pectiné", "Résineux", null)
    private val essences = listOf(sapin, sessile, pedoncule)

    @Test
    fun rechercheParNomOuCodeSansAccents() {
        assertEquals(listOf(sessile, pedoncule), rechercherEssences(essences, "chene"))
        assertEquals(listOf(pedoncule), rechercherEssences(essences, "ch_pedoncule"))
        assertEquals(listOf(sapin), rechercherEssences(essences, "pectine sapin"))
    }

    @Test
    fun rechercheTolereUneFauteSansAfficherLeCatalogueEnCasDEchec() {
        assertEquals(listOf(sessile, pedoncule), rechercherEssences(essences, "cheene"))
        assertEquals(emptyList<Essence>(), rechercherEssences(essences, "truc inconnu"))
        assertEquals(essences, rechercherEssences(essences, " "))
    }
}
