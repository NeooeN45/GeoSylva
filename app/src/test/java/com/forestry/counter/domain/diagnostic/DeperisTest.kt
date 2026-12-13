package com.forestry.counter.domain.diagnostic

import org.junit.Assert.*
import org.junit.Test

class DeperisTest {
    @Test fun `suggestion de repère sans réutilisation ni débordement`() {
        assertEquals("A09", nextTreeTag("A08"))
        assertEquals("T100", nextTreeTag("T99"))
        assertNull(nextTreeTag("Sans numéro"))
        assertNull(nextTreeTag(Long.MAX_VALUE.toString()))
        assertNull(nextTreeTag("9".repeat(48)))
    }

    @Test fun `les 36 cases de la fiche du DSF distinguent mortalite et degradation`() {
        val expected = listOf("ABCDEF", "BBCDEF", "CCDDEF", "DDDEFF", "EEEFFF", "FFFFFM")
        for (branches in 0..5) for (loss in 0..5) {
            val grade = requireNotNull(Deperis.grade(branches, loss))
            assertEquals(expected[branches][loss], grade.name.first())
        }
        assertEquals(DeperisGrade.MORT, Deperis.grade(5, 5))
        assertEquals(DeperisGrade.F, Deperis.grade(5, 0))
    }

    @Test fun `une notation absente ou invalide reste indisponible`() {
        for (x in listOf(null, -1, 6, 12)) {
            assertNull(Deperis.grade(x, 0))
            assertNull(Deperis.grade(3, x))
        }
        assertNull(Deperis.criterion(null))
        assertNull(Deperis.criterion("Autre"))
        assertEquals(DeperisCriterion.MR, Deperis.criterion("Feuillu"))
        assertEquals(DeperisCriterion.MA, Deperis.criterion("Résineux"))
    }

    @Test fun `la ventilation porte sur les arbres vivants notes et distingue les morts`() {
        val summary = Deperis.summary(DeperisGrade.entries)
        assertEquals(6, summary.living)
        assertEquals(3, summary.degraded)
        assertEquals(2, summary.severelyDegraded)
        assertEquals(1, summary.dead)
        assertEquals(50.0, requireNotNull(summary.degradedPercent), 1e-10)
        assertNull(Deperis.summary(emptyList()).degradedPercent)
        assertNull(Deperis.summary(listOf(DeperisGrade.MORT)).degradedPercent)
    }
}
