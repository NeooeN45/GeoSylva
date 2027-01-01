package com.forestry.counter.data.packs

import com.forestry.counter.domain.location.ParcelFootprint
import com.forestry.counter.domain.model.Parcelle
import org.junit.Assert.*
import org.junit.Test

class FieldReferencesTest {
    private fun text(name: String) = requireNotNull(javaClass.getResourceAsStream("/infos-parcelle/$name"))
        .bufferedReader().use { it.readText() }
    private val raw = text("references-24-2.json")
    private val refs = FieldReferences.decode(raw)
    private val parcel = Parcelle(
        id = "23", forestId = "foret", name = "23", surfaceHa = null, shape = text("23.wkt").trim(),
        srid = 4326, slopePct = null, altitudeM = null, access = null, aspect = null, samplingMode = null,
        tolerancePct = null, remarks = null, objectifType = null, objectifVal = null, sampleAreaM2 = null,
        targetSpeciesCsv = null,
    )
    private val footprint = requireNotNull(ParcelFootprint.read(parcel))

    @Test fun controleParUnCalculGeographiqueIndependant() {
        val site = refs.forParcel(footprint)
        assertEquals(169892.16, footprint.area, 0.4)
        assertEquals("Antonne-et-Trigonant", site.communes["24011"])
        assertEquals(7, refs.stations.size)
        assertEquals("24138004", site.station.code)
        assertEquals(14723.62, site.stationDistanceM, 1.0)
        assertEquals(108.2, site.station.rainMm, .001)
        assertEquals(9, refs.rivers.size)
        assertEquals("l'Isle", site.river?.label)
        assertEquals(2848.515, requireNotNull(site.river).metres, .1)
        assertEquals(133.8115, requireNotNull(site.laser).terrainM, .001)
        assertEquals(20.3694, requireNotNull(site.laser?.p95M), .001)
        assertEquals(121674, site.laser?.highCells)
    }

    @Test fun autreContourMemeNomNeReprendNiHauteurNiEauLocale() {
        val other = requireNotNull(ParcelFootprint.read(parcel.copy(
            shape = "POLYGON ((0.50 45.10, 0.51 45.10, 0.51 45.11, 0.50 45.11, 0.50 45.10))"
        )))
        val site = refs.forParcel(other)
        assertNull(site.laser)
        assertNull(site.river)
        val changed = requireNotNull(ParcelFootprint.read(parcel.copy(
            shape = parcel.shape!!.replace("0.821620654453181", "0.821620754453181")
        )))
        assertNull(refs.forParcel(changed).laser)
        assertNotNull(refs.forParcel(changed).river)
    }

    @Test fun neConclutPasAuBordDeLaCouverture() {
        val edge = refs.copy(extent = listOf(528500.0,6462000.0,530000.0,6464000.0))
        assertNull(edge.forParcel(footprint).river)
    }

    @Test fun controleMoisQualitePositionEtIdentite() {
        val s = refs.stations.first()
        val l = refs.surveys.single()
        for (invalid in listOf(
            refs.copy(month = "2026-10"),
            refs.copy(stations = listOf(s.copy(checked = 179))),
            refs.copy(stations = listOf(s.copy(days = 29))),
            refs.copy(stations = listOf(s.copy(lon = s.lat, lat = s.lon))),
            refs.copy(stations = listOf(s.copy(rainMm = -1.0))),
            refs.copy(stations = refs.stations + s),
            refs.copy(communes = refs.communes + ("24011" to "Mauvaise commune")),
            refs.copy(origins = refs.origins - "cog"),
            refs.copy(surveys = listOf(l.copy(coveragePct = 32.0))),
            refs.copy(surveys = listOf(l.copy(p95M = Double.NaN))),
            refs.copy(surveys = listOf(l, l)),
            refs.copy(rivers = listOf(refs.rivers.first().copy(lines = emptyList()))),
        )) assertTrue(runCatching { invalid.validate() }.isFailure)
        assertTrue(runCatching { FieldReferences.decode(raw.dropLast(1) + ",\"prix\":10}") }.isFailure)
        assertTrue(runCatching { FieldReferences.decode(raw.dropLast(1) + ",\"schema\":1}") }.isFailure)
    }

    @Test fun aucuneCommuneParDefautSiLeCadastreEstPartielOuAmbigu() {
        val site = refs.forParcel(footprint)
        val ctx = ParcelContext(emptyMap(), emptyMap(), emptyMap(), null, emptyList(), emptySet(), "24.2", site)
        val record = ParcelOverlap("idu","E",1.0,"ANCIEN LIBELLE","24011","24",null,null,null)
        fun locality(pct: Double, vararg items: ParcelOverlap) = ParcelMapInfo(
            layers = mapOf(ParcelLayer.CADASTRE to ParcelLayerInfo(available = true, coverage = pct, items = items.toList())),
            context = ctx).locality
        assertEquals("Antonne-et-Trigonant", locality(98.1, record)?.municipality)
        assertNull(locality(99.0, record.copy(insee = "24999")))
        assertNull(locality(99.0, record, record.copy(insee = "24001")))
        assertNull(locality(46.09, record))
        assertNull(locality(Double.NaN, record))
    }
}
