package com.forestry.counter.data.packs

import com.forestry.counter.domain.location.ParcelFootprint
import com.forestry.counter.domain.location.ParcelReliefReader
import com.forestry.counter.domain.model.Parcelle
import java.io.RandomAccessFile
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ParcelInfoSourceTest {
    @get:Rule val folder = TemporaryFolder()

    private fun text(name: String) = requireNotNull(javaClass.getResourceAsStream("/infos-parcelle/" + name))
        .bufferedReader().use { it.readText() }

    private val parcel = Parcelle(
        id = "23", forestId = "foret", name = "23", surfaceHa = null, shape = text("23.wkt").trim(),
        srid = 4326, slopePct = null, altitudeM = null, access = null, aspect = null, samplingMode = null,
        tolerancePct = null, remarks = null, objectifType = null, objectifVal = null, sampleAreaM2 = null,
        targetSpeciesCsv = null,
    )

    private val footprint = requireNotNull(ParcelFootprint.read(parcel))

    @Test fun lanmary_les_92_candidats_donnent_25_intersections_et_les_mesures_onf() = runBlocking {
        assertEquals(169892.1594, footprint.area, 0.02)
        assertEquals(3982.8473, footprint.perimeter, 0.01)
        assertEquals(5, footprint.parts)
        assertTrue(footprint.contains(footprint.inside.first, footprint.inside.second))
        val records = text("cadastre.jsonl").lineSequence().filter { it.isNotBlank() }.map {
            val f = Json.parseToJsonElement(it).jsonObject
            val props = f.getValue("properties").jsonObject
            OfflineForestryFeature(
                "ign", props.getValue("idu").jsonPrimitive.content, "cadastre", null,
                f.getValue("geometry").toString(), props.toString(), "", "test", "1",
                "department:24", "2026", "IGN · DGFiP",
            )
        }.toList()
        assertEquals(92, records.size)
        val layer = footprint.overlaps(OfflineForestryResult(records, true, setOf("department:24"), false, true))
        assertEquals(25, layer.items.size)
        assertEquals(5, layer.items.count { it.area < 100.0 })
        assertEquals(98.10, layer.coverage ?: 0.0, 0.01)
        assertEquals("240110000E0273", layer.items.first().id)
        assertEquals(67214.95, layer.items.first().area, 0.05)
        assertEquals(114890.0, layer.items.first().registeredArea ?: 0.0, 0.01)
        assertFalse(layer.limited)
        val info = ParcelMapInfo(layers = mapOf(ParcelLayer.CADASTRE to layer))
        assertEquals("Antonne-et-Trigonant", info.locality?.municipality)
        assertNull(info.copy(layers = mapOf(ParcelLayer.CADASTRE to layer.copy(limited = true))).locality)
        assertNull(info.copy(layers = mapOf(ParcelLayer.CADASTRE to layer.copy(
            items = layer.items + layer.items.first().copy(insee = "24000")))).locality)
    }

    @Test fun fichier_absent_tronque_ou_valeurs_vides_ne_donnent_pas_un_relief_plat() = runBlocking {
        val reader = ParcelReliefReader(listOf(folder.root))
        assertNull(reader.read(footprint))
        val file = folder.newFile("N45E000.hgt")
        file.writeBytes(ByteArray(42))
        assertNull(reader.read(footprint))
        RandomAccessFile(file, "rw").use { hgt ->
            hgt.setLength(1201L * 1201 * 2)
            for (row in 900..920) {
                hgt.seek(2L * (row * 1201 + 970))
                for (col in 970..1000) hgt.writeShort(Short.MIN_VALUE.toInt())
            }
            assertNull(reader.read(footprint))
            for (row in 900..920) {
                hgt.seek(2L * (row * 1201 + 970))
                for (col in 970..1000) hgt.writeShort(150 + (col - 980) * 3)
            }
        }
        val model = requireNotNull(reader.read(footprint))
        assertEquals(28, model.samples)
        assertEquals(6, model.dominant)
        assertFalse(model.partial)
        assertEquals(4.59, model.slope, 0.02)
    }
}
