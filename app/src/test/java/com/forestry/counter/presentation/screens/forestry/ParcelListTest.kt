package com.forestry.counter.presentation.screens.forestry

import com.forestry.counter.domain.model.Parcelle
import org.junit.Assert.*
import org.junit.Test

class ParcelListTest {
    private fun parcel(name: String, surface: Double?, shape: String?) = Parcelle(
        id = name, forestId = "foret", foretId = "foret", name = name, surfaceHa = surface, shape = shape,
        slopePct = null, aspect = null, access = null, altitudeM = null, objectifType = null,
        objectifVal = null, tolerancePct = null, samplingMode = null, sampleAreaM2 = null,
        targetSpeciesCsv = null, srid = 4326, remarks = null,
    )

    private val rectangular = "POLYGON ((0 59.99,0.02 59.99,0.02 60.01,0 60.01,0 59.99))"
    private val item = parcel("23", 16.99, rectangular)

    @Test fun echelle_locale_conserve_nord_en_haut_et_corrige_la_longitude() {
        val contour = checkNotNull(parcelOutline(item)).single()
        assertEquals(5, contour.size)
        assertEquals(contour.first(), contour.last())
        assertEquals(0.25, contour[0].x, 1e-7)
        assertEquals(1.0, contour[0].y, 1e-7)
        assertEquals(0.75, contour[2].x, 1e-7)
        assertEquals(0.0, contour[2].y, 1e-7)
    }

    @Test fun morceaux_disjoints_et_enclave_gardent_leur_position_relative() {
        val boundary = "MULTIPOLYGON (((0 0,4 0,4 4,0 4,0 0),(1 1,1 2,2 2,2 1,1 1)),((6 0,8 0,8 2,6 2,6 0)))"
        val rings = checkNotNull(parcelOutline(item.copy(geometrieIgnWkt = boundary)))
        assertEquals(listOf(5, 5, 5), rings.map { it.size })
        assertTrue(rings[1].all { it.x > rings[0].minOf { p -> p.x } && it.x < rings[0].maxOf { p -> p.x } })
        assertTrue(rings[2].minOf { it.x } > rings[0].maxOf { it.x })
        assertTrue(rings.flatten().all { it.x in -1e-9..1.000000001 && it.y in -1e-9..1.000000001 })
    }

    @Test fun geojson_et_wkt_donnent_le_meme_tracé() {
        val geo = """{"type":"Polygon","coordinates":[[[0,59.99],[0.02,59.99],[0.02,60.01],[0,60.01],[0,59.99]]]}"""
        assertEquals(parcelOutline(item), parcelOutline(item.copy(shape = geo)))
    }

    @Test fun aucun_rectangle_invente_pour_un_contour_absent_invalide_ou_un_srid_inconnu() {
        listOf<String?>(null, "", "triangle", "POINT (0 1)", "POLYGON ((0 0,0 1,1 0))",
            "POLYGON ((0 0,2 2,0 2,2 0,0 0))", "{}", "POLYGON ((0 0,1 0,1 92,0 0))").forEach {
            assertNull(it, parcelOutline(item.copy(shape = it)))
        }
        assertNull(parcelOutline(item.copy(srid = 2154)))
        assertNull(parcelOutline(item.copy(srid = null)))
        assertNull(parcelOutline(item.copy(deletedAt = 1)))
        assertEquals(parcelOutline(item), parcelOutline(item.copy(geometrieIgnWkt = " ")))
    }

    @Test fun le_tri_ne_modifie_pas_les_dossiers_et_ignore_les_suppressions() {
        val input = listOf(item.copy(updatedAt = 1), parcel("11", null, null).copy(updatedAt = 3),
            parcel("A", 30.0, null).copy(updatedAt = 2), parcel("B", 40.0, null).copy(deletedAt = 1))
        assertEquals(listOf("11", "23", "A"), orderedParcels(input, ParcelleSort.NAME).map { it.id })
        assertEquals(listOf("A", "23", "11"), orderedParcels(input, ParcelleSort.SURFACE).map { it.id })
        assertEquals(listOf("11", "A", "23"), orderedParcels(input, ParcelleSort.UPDATED_AT).map { it.id })
        assertEquals(4, input.size)
    }

    @Test fun la_virgule_francaise_est_acceptee_sans_arrondir_la_donnee_stockee() {
        assertEquals(16.99, parcelDecimal("16,99")!!, 1e-9)
        assertEquals(item.surfaceHa, parcelDecimal("16.99"))
        assertNull(parcelDecimal("NaN"))
        assertNull(parcelDecimal("Infinity"))
        assertNull(parcelDecimal("1,2.4"))
    }
}
