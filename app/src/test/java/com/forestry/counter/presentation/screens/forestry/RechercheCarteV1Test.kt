package com.forestry.counter.presentation.screens.forestry

import com.forestry.counter.domain.model.Parcelle
import com.forestry.counter.domain.model.Tige
import com.forestry.counter.domain.usecase.maps.MapTreeContent
import com.forestry.counter.domain.model.Placette
import com.forestry.counter.domain.usecase.maps.ForestScopeChoice
import com.forestry.counter.domain.usecase.maps.ForestScopeKind
import com.forestry.counter.domain.usecase.maps.MapDataScope
import com.quintessences.geosylva.cartography.mapbox.MapboxStyles
import com.quintessences.geosylva.cartography.mapbox.MapFailureReason
import com.quintessences.geosylva.cartography.mapbox.MapRenderStatus
import org.junit.Assert.*
import org.junit.Test

class RechercheCarteV1Test {
    private val forest = ForestScopeChoice("f", "Forêt de Bessède", ForestScopeKind.CANONICAL)
    private fun parcel(id: String) = Parcelle(id, "groupe", "f", "23", 16.99, null, null, null, null,
        null, null, null, null, null, null, null, 4326, null)
    private fun plot(n: Int) = Placette("id$n", "p", "Placette $n", "CIRCLE", null, 500.0, null)
    private val rows = listOf(plot(10), plot(2), plot(1), plot(3).copy(deletedAt = 2L),
        plot(4).copy(type = "ENTIRE_PARCEL"),plot(5).copy(parcelleId = "autre"))
    private val catalog = searchForests(listOf(forest), listOf(parcel("p")), rows, mapOf("f" to "Dordogne (24)"))
    private fun results(text: String, kind: ZoneFilter = ZoneFilter.ALL) = searchZones(catalog,text,kind)

    @Test fun nomsSansAccentEtOrdreNaturel() {
        val group = results("bessede").single().parcels.single()
        assertEquals(listOf("id1","id2","id10"),group.plots.map { it.id })
        assertEquals(listOf("id4"),group.whole.map { it.id })
        assertEquals(1,results("dordogne").size)
    }
    @Test fun numeroExactEtFiltre() {
        assertEquals("id2", results("2").single().parcels.single().plots.single().id)
        assertEquals("id1", results("Placette 01").single().parcels.single().plots.single().id)
        assertEquals(3,results("23",ZoneFilter.PARCEL).single().parcels.single().plots.size)
        assertTrue(results("23",ZoneFilter.FOREST).isEmpty())
        assertTrue(results("placette 23").isEmpty())
        assertTrue(results("aucune").isEmpty())
    }
    @Test fun pasDeFusionDesHomonymesNiDesAnciensParents() {
        val other=forest.copy(id="groupe")
        val list=searchForests(listOf(forest,other),listOf(parcel("p"),parcel("q"),parcel("r").copy(deletedAt=1)),rows,emptyMap())
        assertEquals(2,list.single { it.forest==forest }.parcels.size)
        assertTrue(list.single { it.forest==other }.parcels.isEmpty())
        assertEquals("p",searchZones(list,"placette 2",ZoneFilter.PLOT).single().parcels.single().parcel.id)
    }
    @Test fun numerosDePlacetteDeParcelleEtDeDepartementDistincts() {
        assertTrue(results("placette 24").isEmpty())
        assertTrue(results("parcelle 24").isEmpty())
        assertEquals("id2", results("parcelle 23 placette 2").single().parcels.single().plots.single().id)
        assertTrue(results("parcelle 2 placette 23").isEmpty())
        assertTrue(results("24",ZoneFilter.PLOT).isEmpty())
        assertTrue(results("24",ZoneFilter.PARCEL).isEmpty())
    }

    @Test fun groupeHistoriqueNeRecuperePasLeParentCanonique() {
        val legacy=forest.copy(kind=ForestScopeKind.LEGACY_GROUP)
        val list=searchForests(listOf(legacy),listOf(parcel("p"),parcel("g").copy(foretId=null,forestId="f")),rows,emptyMap())
        assertEquals("g",list.single().parcels.single().parcel.id)
    }
    @Test fun tigesLimiteesAuParentAffiche() {
        val tree=Tige("a","p","id2","CHE",30.0,null,null,null,null,note=null,produit=null,fCoef=null,valueEur=null)
        val ready=MapTreeContent.Ready(MapDataScope.Plot("id2"),listOf(tree,tree.copy(id="b",parcelleId="supprimee"),
            tree.copy(id="c",placetteId=null)))
        assertEquals(listOf("a"),ready.inSearch(catalog.single().parcels).trees.map{it.id})
        val all=ready.copy(scope=MapDataScope.AllForests)
        assertEquals(listOf("a","c"),all.inSearch(catalog.single().parcels).trees.map{it.id})
        assertTrue(all.inSearch(emptyList()).trees.isEmpty())
    }

    @Test fun filtreDeZoneEtRetraitDuParent() {
        val chosen=catalog.target(MapDataScope.Plot("id2"))
        assertEquals("p",chosen?.parcel?.id)
        assertEquals("f",chosen?.forest?.id)
        assertNull(catalog.target(MapDataScope.Plot("id3")))
        assertNull(catalog.target(MapDataScope.Forest("absent")))
        assertNull(catalog.target(MapDataScope.Free))
        assertEquals(MapDataScope.AllForests,catalog.target(MapDataScope.AllForests)?.scope)
    }
    @Test fun satelliteNatifEtContourSansTuilesDistantes() {
        assertSame(MapboxStyles.Satellite,searchMapStyle(false,false))
        val plain=searchMapStyle(true,true)
        assertTrue(plain.isInlineJson)
        assertNull(plain.demSourceUrl)
        assertFalse(plain.document.contains("://"))
    }
    @Test fun repliLimiteAuxErreursDeFondEtSansBoucle() {
        for(reason in listOf(MapFailureReason.STYLE,MapFailureReason.SOURCE,MapFailureReason.TILE)) {
            val failure = MapRenderStatus.Failed(reason)
            assertTrue(SearchBase.SATELLITE.needsContour(failure))
            assertFalse(SearchBase.CONTOUR.needsContour(failure))
            assertFalse(SearchBase.LEGACY.needsContour(failure))
        }
        assertFalse(SearchBase.SATELLITE.needsContour(MapRenderStatus.ConfigurationRequired))
        assertFalse(SearchBase.SATELLITE.needsContour(MapRenderStatus.Loading("satellite")))
        assertFalse(SearchBase.SATELLITE.needsContour(MapRenderStatus.Ready("satellite")))
    }

    @Test fun cadrageDeSecoursSurLesSeulesTigesDeLaPlacette() {
        val tree = Tige("a","p","id2","CHE",30.0,null,"POINT Z (0.82 45.24 132)",null,null,
            note=null,produit=null,fCoef=null,valueEur=null)
        val box = requireNotNull(plotFocus(plot(2),listOf(tree,tree.copy(id="b",parcelleId="autre",gpsWkt="POINT (2 44)"),
            tree.copy(id="c",placetteId="id1",gpsWkt="POINT (3 44)"))))
        assertEquals(.82,box.center.longitude,1e-8)
        assertEquals(45.24,box.center.latitude,1e-8)
    }

    @Test fun leCadrageDeLaPlacetteRespecteSonCentre() {
        val point=plot(1).copy(centerWkt="POINT (0.82 45.24)")
        val box=requireNotNull(plotFocus(point,emptyList()))
        assertEquals(.82,box.center.longitude,1e-8)
        assertEquals(45.24,box.center.latitude,1e-8)
        assertNull(plotFocus(point.copy(centerWkt=null),emptyList()))
        assertNull(plotCenter(point.copy(type="ENTIRE_PARCEL")))
        assertNull(plotCenter(point.copy(centerWkt="POINT (222 45)")))
    }
    @Test fun cadrageSansTigesSurLeVraiMultipolygone() {
        val shape=java.io.File("src/androidTest/assets/journal-lanmary-23.geojson").readText()
        val group=searchForests(listOf(forest),listOf(parcel("p").copy(shape=shape)), rows,emptyMap()).single()
        val frame=searchBounds(group.parcels)
        assertNotNull(frame)
        assertEquals(.82156,requireNotNull(frame).center.longitude,.002)
        assertEquals(45.242,frame.center.latitude,.002)
        assertNull(searchBounds(catalog.single().parcels))
    }
}
