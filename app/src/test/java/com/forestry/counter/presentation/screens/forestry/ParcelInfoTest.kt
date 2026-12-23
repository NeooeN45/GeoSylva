package com.forestry.counter.presentation.screens.forestry

import com.forestry.counter.domain.location.*
import com.forestry.counter.domain.model.Parcelle
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class ParcelInfoTest {
    private val carre = "POLYGON ((0 45, 0.01 45, 0.01 45.01, 0 45.01, 0 45))"
    private val parcelle = Parcelle(
        id = "23", forestId = "foret", name = "23", surfaceHa = 16.989215942382813,
        shape = "libellé", geometrieIgnWkt = carre, srid = 4326, slopePct = null, altitudeM = null,
        access = null, aspect = null, samplingMode = null, tolerancePct = null, remarks = null,
        objectifType = null, objectifVal = null, sampleAreaM2 = null, targetSpeciesCsv = null,
        source = "référence", codeInseeCommune = "24011"
    )
    private val forme = requireNotNull(ParcelFootprint.read(parcelle))

    @Test fun contour_metrique_et_intersections_sans_sommer_les_doublons() {
        assertTrue(forme.area in 870000.0..880000.0)
        assertTrue(forme.perimeter in 3790.0..3810.0)
        val demi = ParcelGeometry.fromWkt("POLYGON ((0 45,0.005 45,0.005 45.01,0 45.01,0 45))")
        val voisin = ParcelGeometry.fromWkt("POLYGON ((0.01 45,0.02 45,0.02 45.01,0.01 45.01,0.01 45))")
        val part = requireNotNull(forme.intersect(demi))
        assertEquals(50.0, forme.coverage(listOf(part, part)), 0.01)
        assertNull(forme.intersect(voisin))
    }

    @Test fun les_trous_et_les_iles_sont_respectes() {
        val wkt = "MULTIPOLYGON (((0 45,0.01 45,0.01 45.01,0 45.01,0 45)," +
            "(0.002 45.002,0.008 45.002,0.008 45.008,0.002 45.008,0.002 45.002))," +
            "((0.02 45,0.021 45,0.021 45.001,0.02 45.001,0.02 45)))"
        val contour = requireNotNull(ParcelFootprint.read(parcelle.copy(geometrieIgnWkt = wkt)))
        assertEquals(2, contour.parts)
        assertEquals(1, contour.holes)
        assertNull(contour.intersect(ParcelGeometry.fromWkt("POLYGON ((0.003 45.003,0.004 45.003,0.004 45.004,0.003 45.004,0.003 45.003))")))
        assertNull(ParcelFootprint.read(parcelle.copy(srid = 2154)))
        assertNull(ParcelFootprint.read(parcelle.copy(geometrieIgnWkt = null)))
        assertNull(ParcelFootprint.read(parcelle.copy(deletedAt = 123)))
    }

    @Test fun exposition_vers_le_bas_et_pas_de_valeur_inventee() {
        val ouest = requireNotNull(terrainSample(45.0, 1200) { x, _ -> 160 + x })
        assertEquals(6, ouest.direction)
        assertEquals(1.524, ouest.slope, 0.002)
        assertEquals(0, terrainSample(45.0, 1200) { _, y -> 160 + y * 4 }?.direction)
        assertEquals(0.0, requireNotNull(terrainSample(45.0, 1200) { _, _ -> 7 }).slope, 0.0)
        assertNull(terrainSample(45.0, 1200) { x, _ -> if (x == 1) -32768 else 0 })
    }

    @Test fun les_valeurs_calculees_ne_deviennent_pas_des_observations() {
        val draft = ParcelDraft(parcelle, Locale.FRANCE)
        assertEquals("16,99", draft.surface)
        assertEquals(parcelle, draft.applyTo(parcelle))
        val terrain = draft.copy(slope = "9,2", notes = "Passage à pied", mode = "FIXED_AREA")
        val modifiee = terrain.applyTo(parcelle)
        assertEquals(9.2, modifiee.slopePct ?: 0.0, 0.0)
        assertEquals("Passage à pied", modifiee.remarks)
        assertEquals(16.989215942382813, modifiee.surfaceHa ?: 0.0, 0.0)
        assertEquals(parcelle.geometrieIgnWkt, modifiee.geometrieIgnWkt)
        assertEquals(parcelle.source, modifiee.source)
        assertNull(ParcelDraft(modifiee, Locale.FRANCE).copy(slope = null).applyTo(modifiee).slopePct)
    }

    @Test fun valeurs_incoherentes_refusees_sans_transformer_le_signe() {
        val draft = ParcelDraft(parcelle, Locale.FRANCE)
        for (invalid in listOf("-10", "9..5", "1e10", "NaN", "5 4", "Infinity")) {
            assertFalse(draft.copy(slope = invalid).valid)
        }
        assertFalse(draft.copy(tolerance = "101").valid)
        assertFalse(draft.copy(surface = "-1").valid)
        assertFalse(draft.copy(name = "   ").valid)
        assertTrue(draft.copy(altitude = "-2,5", slope = "110.5", tolerance = "0").valid)
        assertNull(draft.applyTo(parcelle).samplingMode)
        assertEquals(17.123456789, draft.copy(surface = null).applyTo(parcelle, 17.123456789).surfaceHa ?: 0.0, 0.0)
        assertNull(draft.copy(surface = "").applyTo(parcelle, 17.123456789).surfaceHa)
    }
}
