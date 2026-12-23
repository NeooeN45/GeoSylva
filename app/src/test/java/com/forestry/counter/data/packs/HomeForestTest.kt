package com.forestry.counter.data.packs

import com.forestry.counter.domain.model.Foret
import com.forestry.counter.domain.model.Parcelle
import org.junit.Assert.*
import org.junit.Test
import org.locationtech.jts.io.WKTReader

class HomeForestTest {
    private val reader = WKTReader()
    private fun box(a: Int, b: Int) = reader.read("POLYGON (($a 0,$b 0,$b 100,$a 100,$a 0))")
    private val oak = "Forêt fermée de chênes décidus purs"
    private val pine = "Forêt fermée à mélange de pins purs"
    private val mixed = "Forêt fermée à mélange de conifères prépondérants et feuillus"

    @Test fun formationsDuPack() {
        for (label in listOf(oak, "Peupleraie", "Hêtre pur", "Feuillus", "Châtaignier pur")) {
            assertEquals(HomeForestType.FEUILLUS, HomeForestType.classify(label))
        }
        for (label in listOf(pine, "Pin maritime", "Sapin ou épicéa", "Douglas", "Mélèze")) {
            assertEquals(HomeForestType.RESINEUX, HomeForestType.classify(label))
        }
        for (label in listOf(mixed, "Feuillus prépondérants et conifères", "Feuillus et résineux")) {
            assertEquals(HomeForestType.MIXTE, HomeForestType.classify(label))
        }
        for (label in listOf("Lande", "Forêt fermée sans couvert arboré", "Indéterminé", "Pelouse", "")) {
            assertNull(HomeForestType.classify(label))
        }
    }

    @Test fun surfaceCumuleePlutotQueNombreDeDossiers() {
        val area = HomeForestAreas(listOf(box(0, 40), box(40, 50), box(50, 60)))
        area.add(mixed, box(-20, 40))
        area.add(oak, box(40, 100))
        assertEquals(HomeForestType.MIXTE, area.result().dominant)
        assertEquals(4000.0, area.result().squareMetres.getValue(HomeForestType.MIXTE), .001)
    }

    @Test fun contourEtPeuplementComptesUneSeuleFois() {
        val area = HomeForestAreas(listOf(box(0, 90), box(0, 40), box(0, 40)))
        area.add(oak, box(0, 35))
        area.add(oak, box(10, 40))
        area.add(pine, box(40, 130))
        val result = area.result()
        assertEquals(4000.0, result.squareMetres.getValue(HomeForestType.FEUILLUS), .001)
        assertEquals(5000.0, result.squareMetres.getValue(HomeForestType.RESINEUX), .001)
        assertEquals(HomeForestType.RESINEUX, result.dominant)
    }

    @Test fun trousEtIlotsRespectes() {
        val shape = reader.read("POLYGON ((0 0,100 0,100 100,0 100,0 0),(5 5,95 5,95 95,5 95,5 5))")
        val area = HomeForestAreas(listOf(shape, box(200, 220)))
        area.add(pine, box(0, 200))
        area.add(oak, box(200, 230))
        assertEquals(HomeForestType.FEUILLUS, area.result().dominant)
        assertEquals(1900.0, area.result().squareMetres.getValue(HomeForestType.RESINEUX), .001)
    }

    @Test fun egaliteEtAbsenceDeClasseGardentLaBrume() {
        val area = HomeForestAreas(listOf(box(0, 100)))
        area.add("Lande", box(0, 40))
        area.add(oak, box(120, 140))
        assertNull(area.result().dominant)
        area.add(pine, box(40, 70))
        area.add(mixed, box(70, 100))
        assertNull(area.result().dominant)
    }

    @Test fun nePasUtiliserUnNomUneSurfaceOuUneProjectionInconnue() {
        val raw = "POLYGON ((0.8 45.2,0.81 45.2,0.81 45.21,0.8 45.21,0.8 45.2))"
        val forest = Foret("f", "Chênes", "", null, null, null, null, null, null, "24", null)
        val parcel = Parcelle("p", "f", null, "Pins", 33.0, raw, null, null, null, null,
            null, null, null, null, null, null, 4326, null)
        fun shapes(f: Foret, p: Parcelle) = homeForestDossiers(listOf(f), listOf(p)).flatMap { it.projected() }
        assertTrue(shapes(forest, parcel.copy(srid = 2154)).isEmpty())
        assertTrue(shapes(forest, parcel.copy(foretId = "autre")).isEmpty())
        assertTrue(shapes(forest.copy(deletedAt = 1), parcel).isEmpty())
        assertTrue(shapes(forest, parcel.copy(deletedAt = 1)).isEmpty())
        assertEquals(1, shapes(forest.copy(shape = "inconnu"), parcel).size)
        assertEquals(1, shapes(forest.copy(shape = raw), parcel).size)
        assertTrue(shapes(forest, parcel).single().area > 800000.0)
    }
}
