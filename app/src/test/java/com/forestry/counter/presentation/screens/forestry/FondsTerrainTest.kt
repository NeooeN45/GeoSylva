package com.forestry.counter.presentation.screens.forestry

import com.forestry.counter.data.packs.*
import com.forestry.counter.domain.location.ParcelBounds
import com.quintessences.geosylva.cartography.mapbox.*
import org.junit.Assert.*
import org.junit.Test

class FondsTerrainTest {
    private val cellule = ParcelBounds(1.0,45.0,1.0+1.0/3600,45.0+1.0/3600)
    private fun courbes(a: Int, b: Int, c: Int, d: Int) = lignesNiveau(cellule, {}) { x,y ->
        when {
            x == 3600 && y == 162000 -> a
            x == 3601 && y == 162000 -> b
            x == 3601 && y == 162001 -> c
            x == 3600 && y == 162001 -> d
            else -> 0
        }
    }

    @Test fun deuxCourbesDeDixMetresSurUnVersantRegulier() {
        val lignes = courbes(105,125,125,105)
        assertEquals(setOf(110,120), lignes.keys)
        for ((z,segments) in lignes) {
            val ligne = segments.single()
            assertEquals(2,ligne.size)
            for (p in ligne) assertEquals(1.0+(z-105)/20.0/3600,p.longitude(),1e-10)
            assertEquals(1.0/3600, kotlin.math.abs(ligne[0].latitude()-ligne[1].latitude()),1e-10)
        }
    }

    @Test fun absenceDeDonneeEtPlateauNeCreentAucunRelief() {
        assertTrue(courbes(0,200,120,125).isEmpty())
        assertTrue(courbes(120,120,120,120).isEmpty())
        assertTrue(courbes(120,112,112,112).isEmpty())
    }

    private fun bords(a: Int,b: Int,c: Int,d: Int): Set<Set<String>> {
        val segments = courbes(a,b,c,d).getValue(110)
        assertEquals(2,segments.size)
        assertEquals(4,segments.flatten().distinct().size)
        return segments.map { paire -> paire.map { point ->
            when {
                kotlin.math.abs(point.longitude() - cellule.west) < 1e-10 -> "O"
                kotlin.math.abs(point.longitude() - cellule.east) < 1e-10 -> "E"
                kotlin.math.abs(point.latitude() - cellule.south) < 1e-10 -> "S"
                kotlin.math.abs(point.latitude() - cellule.north) < 1e-10 -> "N"
                else -> error("Le point doit appartenir à un bord")
            }
        }.toSet() }.toSet()
    }

    @Test fun selleSousLeNiveauIsoleLesDeuxSommetsEtNonLesCreux() {
        val sudOuest = setOf(setOf("S","O"),setOf("E","N"))
        val sudEst = setOf(setOf("S","E"),setOf("O","N"))
        assertEquals(sudOuest,bords(114,105,114,105))
        assertEquals(sudEst,bords(105,114,105,114))
        assertEquals(sudEst,bords(115,106,115,106))
        assertEquals(sudOuest,bords(106,115,106,115))
        // Ici la moyenne est supérieure à 110, mais le col bilinéaire est en dessous.
        assertEquals(sudOuest,bords(111,106,119,106))
    }

    @Test fun isoligneAuNiveauExactDuColCroiseLesBordsOpposes() {
        assertEquals(setOf(setOf("S","N"),setOf("E","O")),bords(115,105,115,105))
    }

    @Test fun aucuneLectureDepartementaleDansLeRendu() {
        assertThrows(IllegalArgumentException::class.java) {
            lignesNiveau(ParcelBounds(0.0,44.0,1.0,45.0),{}) { _,_ -> error("Lecture inattendue") }
        }
    }

    @Test fun echecDeCoucheOuDeCameraSansRepliPhoto() {
        for (raison in MapFailureReason.entries) {
            val statut = MapRenderStatus.Failed(raison)
            assertFalse(statut.panneDeFond(true))
            assertEquals(raison in setOf(MapFailureReason.STYLE,MapFailureReason.SOURCE,MapFailureReason.TILE),
                statut.panneDeFond(false))
        }
        assertFalse(MapRenderStatus.ConfigurationRequired.panneDeFond(false))
    }

    @Test fun rechercheMultiMotSansAccentNiPonctuation() {
        assertTrue(correspondCarte("CHATEAU DE LANMARY", termesCarte(" Lanmary château ")))
        assertTrue(correspondCarte("Cours d’eau", termesCarte("COURS d'eau")))
        assertFalse(correspondCarte("Lanmary", termesCarte("Château Lanmary")))
    }
}
