package com.forestry.counter.domain.location

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Parcelle 23 de Lanmary, même contour que le parcours Android. Les placettes 1 et 2 existent déjà. */
class GridLanmaryTest {
    private val parcel = run {
        val path = "src/androidTest/assets/journal-lanmary-23.geojson"
        val fixture = File(path).takeIf { it.isFile } ?: File("app", path)
        ParcelGeometry.fromGeoJson(fixture.readText())
    }

    @Test
    fun `la grille de référence donne seize centres et douze cercles entièrement intérieurs`() {
        val preview = grid()
        val samples = preview.footprints
        assertEquals(16, samples.size)
        assertEquals(16, samples.map { it.center }.distinct().size)
        assertTrue(samples.all { parcel.contains(it.center) })
        assertEquals(107.456993, preview.neighborDistanceM, 1e-6)
        assertEquals(listOf(3, 4, 5, 17), boundaryNumbers(preview))
        assertEquals(12, samples.count { !it.crossesBoundary })

        // Le détail de la placette 5 doit ouvrir le même point que sur la carte de référence.
        val fifth = samples[5 - FIRST_NUMBER].center
        assertEquals(0.82087375, fifth.longitude, 1e-8)
        assertEquals(45.24207509, fifth.latitude, 1e-8)
        assertEquals(5.9, PlotSamplingGeometry.distanceToBoundaryM(parcel, fifth), 0.05)
    }

    @Test
    fun `la maille change la densité sans changer les dimensions des cercles`() {
        val cases = listOf(
            Triple(0.5, 34, 75.983569),
            Triple(1.5, 11, 131.607401),
            Triple(2.0, 8, 151.967137),
        )
        for ((cellHa, count, spacing) in cases) {
            val preview = grid(cellHa = cellHa)
            assertEquals(count, preview.footprints.size)
            assertEquals(count, preview.cells.size)
            assertEquals(spacing, preview.neighborDistanceM, 1e-6)
            // Le contour est un polygone inscrit à 48 côtés pour une cible de 500 m².
            preview.footprints.forEach { assertEquals(498.5733, it.geometry.areaSquareMetres, 0.5) }
        }
    }

    @Test
    fun `la surface modifie les bordures sans déplacer ni réordonner les centres`() {
        val initial = grid()
        val small = grid(areaM2 = 50.0)
        val large = grid(areaM2 = 1_000.0)
        for (preview in listOf(small, large)) {
            assertEquals(initial.footprints.map { it.center }, preview.footprints.map { it.center })
            assertEquals(initial.neighborDistanceM, preview.neighborDistanceM, 0.0)
        }
        assertEquals(listOf(3, 4, 17), boundaryNumbers(small))
        assertEquals(listOf(3, 4, 5, 13, 17), boundaryNumbers(large))
    }

    private fun grid(cellHa: Double = 1.0, areaM2: Double = 500.0) =
        PlotSamplingGeometry.grid(parcel, cellHa, SampleFootprintShape.CIRCLE, areaM2, rotationDeg = 0.0)

    private fun boundaryNumbers(preview: SamplingGridPreview) =
        preview.footprints.mapIndexedNotNull { index, sample ->
            if (sample.crossesBoundary) FIRST_NUMBER + index else null
        }

    private companion object {
        const val FIRST_NUMBER = 3
    }
}
