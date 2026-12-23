package com.quintessences.geosylva.cartography.mapbox

import com.mapbox.geojson.Point
import com.mapbox.geojson.LineString
import org.junit.Assert.*
import org.junit.Test

class FondsPrioriteTest {
    private val point = Point.fromLngLat(.8,45.2)
    private fun forme(nom: String, priorite: Boolean, tirets: List<Double> = emptyList()) =
        MapOverlayFeature(MapFeatureKey("exemple",nom),
            LineString.fromLngLats(listOf(point,Point.fromLngLat(.801,45.201))),
            MapOverlayStyle(lineDashArray = tirets,foreground = priorite))

    @Test fun mesureContinueAuDessusDesSentiersEtDesLimites() {
        val fond = forme("route",false)
        val mesure = forme("mesure",true)
        val piste = forme("piste",false,listOf(3.0,2.0))
        val scene = MapOverlayScene("carte",0,listOf(fond,mesure,piste))
        val groupes = groupesDeTraits(scene)
        assertEquals(3,groupes.size)
        assertTrue(groupes.last().premierPlan)
        assertTrue(groupes.last().tirets.isEmpty())
        val natif = requireNotNull(overlayFeatureCollection(scene).features())
        assertEquals(groupes.last().cle,natif[1].getStringProperty("gs_dash"))
        assertEquals("3.0,2.0",natif[2].getStringProperty("gs_dash"))
        assertEquals("",natif[0].getStringProperty("gs_dash"))
    }

    @Test fun lesNumerosDeMesureSontServisAvantLesEtiquettesAccessoires() {
        val lieux = (0 until 120).map {
            MapOverlayFeature(MapFeatureKey("lieux",it.toString()),point,label = "Lieu $it")
        }
        val pointDeMesure = MapOverlayFeature(MapFeatureKey("mesure","m1"),point,
            MapOverlayStyle(foreground = true),label = "1")
        val origine = MapOverlayScene("dossier",3,lieux+pointDeMesure)
        assertEquals(pointDeMesure,imagePriority(origine).first())
        val choisi = MapOverlayScene("dossier",4,lieux+pointDeMesure,lieux[31].key)
        val ordre = imagePriority(choisi)
        assertEquals(lieux[31],ordre.first())
        assertEquals(pointDeMesure,ordre[1])
        assertEquals(121,ordre.toSet().size)
        val sansPriorite = MapOverlayScene("dossier",5,lieux)
        assertSame(sansPriorite.features,imagePriority(sansPriorite))
    }
}
