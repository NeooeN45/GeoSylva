package com.forestry.counter.domain.model

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class IbpZoneTest {
    private val terrain = IbpZone(
        methode = MethodeIbp.PLEIN, cas = 1, surfaceM2 = 20_000.0, mesures = mapOf(
            "A" to IbpMesure(listOf("Acer","Carpinus","Fagus","Fraxinus","Tilia"), listOf(75.0)),
            "B" to IbpMesure(listOf("0","1","2","3"), cas = 1),
            "C" to comptage(1,1), "D" to comptage(6,0), "E" to comptage(5,1),
            "F" to IbpMesure(valeurs = List(15){ when(it) { 0 -> 6.0; 1,2 -> 2.0; else -> 0.0 } }),
            "G" to IbpMesure(valeurs = listOf(5.1)), "H" to IbpMesure(listOf("ANCIENNE")),
            "I" to IbpMesure(listOf("0")), "J" to IbpMesure(listOf("1","2"),listOf(22.0,25.0))
        )
    )
    private fun comptage(g: Int, m: Int) = IbpMesure(valeurs = listOf(g.toDouble(), m.toDouble()), cas = 1)

    @Test fun parcoursEtPersistance() {
        val notes = terrain.reponses()
        assertEquals(31, notes.scoreTotal)
        assertEquals(19, notes.scoreA)
        assertEquals(12, notes.scoreB)
        assertEquals(terrain, Json.decodeFromString(IbpAnswers.serializer(),
            Json.encodeToString(IbpAnswers.serializer(), notes)).zone)
        assertFalse(Json.decodeFromString(IbpAnswers.serializer(), """{"schemaVersion":3,"e1":5}""").isCurrentMethod)
        assertEquals(-1, terrain.copy(surfaceM2 = null).reponses().scoreTotal)
        assertEquals(-1, terrain.copy(cas = 2).reponses().scoreTotal)
        assertEquals(-1, terrain.copy(methode = MethodeIbp.INCONNUE).reponses().scoreTotal)
        for (c in "ABCDEFGHIJ") assertEquals(-1, terrain.copy(mesures = terrain.mesures - c.toString()).reponses().scoreTotal)
    }

    @Test fun rejetteLesMesuresIncompletesOuIncoherentes() {
        fun verifier(f: String, m: IbpMesure) {
            assertFalse(terrain.copy(mesures=terrain.mesures + (f to m)).reponses().isComplete)
        }
        verifier("A", IbpMesure(listOf("Acer")))
        verifier("A", IbpMesure(listOf("Olea"),listOf(80.0)))
        verifier("B", IbpMesure(emptyList(), cas=1))
        verifier("C", IbpMesure(valeurs=listOf(1.0),cas=1))
        verifier("E", IbpMesure(valeurs=listOf(1.1,2.0),cas=1))
        verifier("G", IbpMesure(valeurs=listOf(Double.NaN)))
        verifier("J", IbpMesure(listOf("0","1"),listOf(18.0)))
        assertEquals(2,terrain.copy(mesures=terrain.mesures + ("J" to IbpMesure(listOf("0","1"),listOf(20.0,21.0)))).reponses().hc)
    }

    @Test fun groupeCumuleLesMesuresAvantLesSeuils() {
        fun placette(m2:Double, couvert:Double, herbacee:Double, g:Double, h:String) = terrain.copy(
            methode=MethodeIbp.SYSTEMATIQUE, surfaceM2=m2, groupe="Chênaie",
            mesures=terrain.mesures + mapOf(
                "A" to IbpMesure(terrain.mesures.getValue("A").choix,listOf(couvert)),
                "B" to IbpMesure(valeurs=listOf(herbacee,25.0,10.0,0.0,0.0), cas=1),
                "C" to comptage(1,0), "G" to IbpMesure(valeurs=listOf(g)),
                "H" to IbpMesure(listOf(h)), "J" to IbpMesure(listOf("0","1"),listOf(10.0,11.0))
            )
        )
        val premier = placette(2500.0,100.0,80.0,4.0,"ANCIENNE")
        val second = placette(7500.0,20.0,0.0,0.0,"RECENTE")
        assertFalse(premier.reponses().isComplete)
        val resultat = IbpCnpf.groupe(listOf(premier,second))
        assertEquals(listOf(2,1,2,5,5,2,5,2,2,2), IbpCriterionId.ALL.map(resultat::get))
        assertFalse(IbpCnpf.groupe(listOf(premier)).isComplete)
        assertFalse(IbpCnpf.groupe(listOf(premier,second.copy(groupe="Autre"))).isComplete)
        assertFalse(IbpCnpf.groupe(listOf(premier,second.copy(cas=3))).isComplete)
        assertFalse(IbpCnpf.groupe(listOf(premier,second.copy(mesures=second.mesures - "D"))).isComplete)
    }

    @Test fun absenceExpliciteEtDonneesManquantesSontDistinctes() {
        assertEquals(0, terrain.copy(mesures = terrain.mesures + ("C" to comptage(0,0))).reponses().bms)
        assertEquals(-1, terrain.copy(mesures = terrain.mesures - "C").reponses().bms)
        assertEquals(2,IbpCriterionData.scoreGFromPct(.5f,IbpGrowthConditions.SUBALPINE))
        assertEquals(2,IbpCriterionData.scoreIJ(listOf("mare","mare")))
    }

    @Test fun lectureProtegeLesArchivesEtRecalculeLesNotesDeTerrain() {
        val ok = terrain.reponses()
        assertEquals(ok,ok.copy(e1 = 0,vs = 5).lectureTerrain())
        assertEquals(0,ok.copy(schemaVersion = 15).lectureTerrain().schemaVersion)
        assertEquals(0,ok.copy(zone = terrain.copy(cas = 6)).lectureTerrain().schemaVersion)
        val roche = IbpMesure(listOf("12"),listOf(41.0))
        assertEquals(0,ok.copy(zone = terrain.copy(mesures = mapOf("J" to roche))).lectureTerrain().schemaVersion)
        val archive = ok.copy(schemaVersion = 3,vs = 5).lectureTerrain()
        assertEquals(5,archive.vs)
        assertTrue(archive.zone == null)
    }

    @Test fun genresDeLaFicheEtDerogations() {
        val socle = "Abies Acer Alnus Arbutus Betula Carpinus Castanea Celtis Cupressus Fagus Fraxinus Juglans Juniperus Larix Malus Ostrya Pinus Picea Populus Prunus Pyrus Salix Sorbus Tamarix Taxus Tilia Ulmus"
            .split(" ").toSet() + setOf("Quercus deciduae","Quercus sempervirens")
        val etendu = socle + setOf("Ceratonia","Cercis","Olea","Phillyrea","Pistacia")
        for (cas in 1..4) {
            val genres = if (cas == 2 || cas == 4) etendu else socle
            assertEquals(genres,GenresIbp.autorises(cas).keys)
            assertEquals(5,IbpCnpf.a(genres.size,50.0,cas))
        }
    }

    @Test fun seuilsDuLineaire() {
        val morts = listOf(8 to 8, 8 to 9, 9 to 0, 14 to 0, 15 to 0)
        assertEquals(listOf(0,1,2,2,5),morts.map { (g,m) -> IbpCnpf.boisLineaire(g,m,1000.0,false) })
        assertEquals(2,IbpCnpf.boisLineaire(19,0,1000.0,true))
        assertEquals(5,IbpCnpf.boisLineaire(10,0,500.0,true))
        assertEquals(-1,IbpCnpf.boisLineaire(1,1,0.0,true))
        fun f(vararg n:Int) = IbpCnpf.fLineaire(List(15) { n.getOrNull(it) ?: 0 },1000.0)
        assertEquals(0,f(100,4))
        assertEquals(1,f(7,5))
        assertEquals(2,f(7,7,1))
        assertEquals(5,f(7,7,7,4))
        val ligne = terrain.copy(surfaceM2=null,longueurM=1000.0)
        assertFalse(ligne.renseignee("G"))
        val visite = ligne.copy(mesures=ligne.mesures + ("G" to IbpMesure(choix=listOf("LISIERE"),lineaire=true)))
        assertEquals(2,visite.reponses().vs)
        assertEquals(visite.reponses(),visite.reponses().lectureTerrain())
    }

    @Test fun limitesDesMoyennesEtDesCumuls() {
        fun visite(a:Double,b:Double,g:Double,j:Double) = terrain.copy(
            methode = MethodeIbp.SYSTEMATIQUE, surfaceM2=3333.0, groupe="A",
            mesures=terrain.mesures + mapOf(
                "A" to IbpMesure(terrain.mesures.getValue("A").choix,listOf(a)),
                "B" to IbpMesure(valeurs=listOf(b,45.0,45.0,45.0,45.0),cas=1),
                "G" to IbpMesure(valeurs=listOf(g)),
                "J" to IbpMesure(listOf("0"),listOf(j))
            )
        )
        val debut = visite(21.2,0.6,0.3,2.1)
        val fin = visite(78.8,39.4,1.7,14.3)
        val resultat = IbpCnpf.groupe(listOf(debut,fin))
        assertEquals(5,resultat.e1)
        assertEquals(5,resultat.e2)
        assertEquals(5,resultat.vs)
        assertEquals(0,IbpCnpf.groupe(listOf(debut,fin,visite(50.0,20.0,1.0,3.6))).hc)
        val partiel = terrain.copy(methode=MethodeIbp.PARTIEL, surfaceM2=10000.0,
            lisiereHorsZoneM=50.0, peuplementM2=20000.0,
            mesures=terrain.mesures + ("G" to IbpMesure(valeurs=listOf(0.5))))
        assertEquals(5,partiel.reponses().vs)
    }
}
