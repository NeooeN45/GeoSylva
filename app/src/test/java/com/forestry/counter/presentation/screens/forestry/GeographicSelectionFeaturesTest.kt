package com.forestry.counter.presentation.screens.forestry

import androidx.compose.ui.geometry.Offset
import com.forestry.counter.data.preferences.PlotMarkerColor
import com.forestry.counter.domain.location.ParcelCoordinate
import com.forestry.counter.domain.location.ParcelGeometry
import com.forestry.counter.domain.location.SamplingFootprint
import com.forestry.counter.domain.location.PlotBoundaryDifference
import com.forestry.counter.domain.location.PlotOutsidePreview
import com.quintessences.geosylva.cartography.mapbox.MapOverlayFillPattern
import com.mapbox.geojson.Feature
import com.mapbox.geojson.FeatureCollection
import com.mapbox.geojson.Point
import com.mapbox.geojson.Polygon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GeographicSelectionFeaturesTest {
    @Test fun le_toucher_de_la_grille_suit_les_centres_visibles_et_le_plus_proche() {
        val points = mapOf("5" to Offset(418f, 1051f), "9" to Offset(476f, 949f))
        val click = Offset(416f, 1051f)
        assertEquals("5", gridHit(points, click, 63f))
        assertEquals("9", gridHit(points, Offset(456f, 985f), 63f))
        assertEquals(null, gridHit(points, Offset(12f, 12f), 63f))
        assertEquals(null, gridHit(points - "5", click, 63f))
        assertEquals(null, gridHit(emptyMap(), click, 63f))
    }

    @Test fun les_numeros_de_la_grille_suivent_les_identifiants_et_les_bordures() {
        val points = listOf(ParcelCoordinate(1.0, 1.0), ParcelCoordinate(1.2, 1.0))
        val features = geographicSelectionFeatures(collection(), null, points, null, emptyList(), emptyList(), plotPointIds = listOf("b", "a"))
        val markers = PlotMarkers(mapOf("b" to "3", "a" to "10"), PlotMarkerColor.SAGE, setOf("b"))
        val grid = features.withPlotMarkers(markers, null)
        assertEquals(listOf("3", "10"), grid.map { it.label })
        assertEquals(listOf("GRID_EDGE", "GRID_CIRCLE"), grid.map { it.style.labelBadge.name })
        assertEquals("#FBD489", grid.first().style.colorHex)
        assertEquals("#4B2900", grid.first().style.labelColorHex)
        assertEquals("#FFFFFF", grid.last().style.labelColorHex)
        assertEquals(features.map { it.geometry }, grid.map { it.geometry })
        assertTrue(grid.all { it.selectable })
        assertTrue(features.withPlotMarkers(markers.copy(compact = true), null).all { it.style.labelSize < 15 })
        assertTrue(features.withPlotMarkers(markers.copy(gridBoundaryIds = null), null)
            .all { it.style.labelBadge.name == "FILLED_CIRCLE" })
    }

    @Test fun `la palette conserve les codes de la V1 et revient à la sauge si la préférence est inconnue`() {
        assertEquals(PlotMarkerColor.SAGE, PlotMarkerColor.fromCode(null))
        assertEquals(PlotMarkerColor.SAGE, PlotMarkerColor.fromCode("#FF0000"))
        assertEquals(listOf("#456A55", "#1E6086", "#875E17", "#9A4939", "#704F79"),
            PlotMarkerColor.entries.map { it.hex })
        PlotMarkerColor.entries.forEach { assertEquals(it, PlotMarkerColor.fromCode(it.code)) }
    }

    @Test fun `la prévisualisation ne recolore ni les limites ni les empreintes en alerte`() {
        val parent = ParcelGeometry.fromWkt("POLYGON ((0 0,10 0,10 10,0 10,0 0))")
        val points = listOf(ParcelCoordinate(1.0, 1.0), ParcelCoordinate(9.0, 4.0))
        val footprint = ParcelGeometry.fromWkt("POLYGON ((8 2,12 2,12 6,8 6,8 2))")
        val outside = (PlotBoundaryDifference.outside(parent, footprint) as PlotOutsidePreview.Available).geometry
        val base = geographicSelectionFeatures(collection(), null, points, parent,
            listOf(SamplingFootprint(points[1], footprint, true)), listOf(parent), listOf("b", "a"), "a", outside)
        val numbers = mapOf("a" to "101", "b" to "100")
        val previews = PlotMarkerColor.entries.map { color ->
            val result = base.withPlotMarkers(PlotMarkers(numbers, color), "a")
            assertEquals(base.map { it.key }, result.map { it.key })
            assertEquals(base.map { it.geometry }, result.map { it.geometry })
            val markers = result.filter { it.key.featureId in numbers && it.selectable }
            assertEquals(listOf("100", "101"), markers.map { it.label })
            assertTrue(markers.all { it.style.colorHex == color.hex && it.style.labelColorHex == "#FFFFFF" })
            assertTrue(markers.last().style.labelSize > markers.first().style.labelSize)
            assertEquals(base.filterNot { it.selectable }, result.filterNot { it.selectable })
            result
        }
        assertEquals(5, previews.distinct().size)
    }

    @Test fun `une classe est rattachée à l’identifiant du point même après un tri`() {
        val points = listOf(ParcelCoordinate(0.82, 45.24), ParcelCoordinate(0.83, 45.25))
        val result = geographicSelectionFeatures(collection(), null, points, null, emptyList(), emptyList(),
            listOf("second", "premier"), "premier", pointBadges = mapOf(
                "premier" to ("A01" to "#0C553A"), "second" to ("A08" to "#AD5505")))
        val active = result.single { it.key.featureId == "premier" }
        val other = result.single { it.key.featureId == "second" }
        assertEquals("A01", active.label)
        assertEquals("#0C553A", active.style.colorHex)
        assertEquals("#FFFFFF", active.style.labelColorHex)
        assertEquals("A08", other.label)
        assertEquals("#AD5505", other.style.colorHex)
        assertTrue(result === result.withPlotMarkers(null, "premier"))
        assertTrue(active.style.labelSize > other.style.labelSize)
        assertTrue(active.selectable && other.selectable)
    }

    @Test fun `only the selected candidate outside difference receives a hatch pattern`() {
        val parent = ParcelGeometry.fromWkt("POLYGON ((0 0,10 0,10 10,0 10,0 0))")
        val footprint = ParcelGeometry.fromWkt("POLYGON ((8 2,12 2,12 6,8 6,8 2))")
        val outside = (PlotBoundaryDifference.outside(parent, footprint) as PlotOutsidePreview.Available).geometry
        val center = ParcelCoordinate(9.0, 4.0)
        val result = geographicSelectionFeatures(collection(), null, listOf(center), parent,
            listOf(SamplingFootprint(center, footprint, true)), emptyList(), listOf("candidate-edge"), "candidate-edge", outside)
        val hatch = result.single { it.style.fillPattern == MapOverlayFillPattern.HATCH }
        assertEquals("selection-plot-outside", hatch.key.layerId)
        assertEquals("candidate-edge", hatch.key.featureId)
        assertEquals(outside.toGeoJson(), hatch.geometry.toJson())
        assertFalse(hatch.selectable)
        assertEquals(footprint.toGeoJson(), result.single { it.key.layerId == "selection-plot-footprints" }.geometry.toJson())
    }
    @Test
    fun `parcel identity survives selection and label anchor avoids a hole`() {
        val id = "parcelle-\"nord\""
        val polygon = polygonWithHole()
        val feature = Feature.fromGeometry(polygon).apply {
            addStringProperty("parcel_id", id)
            addStringProperty("parcel_label", "Parcelle nord")
        }
        val result = geographicSelectionFeatures(collection(feature), id, emptyList(), null, emptyList(), emptyList())
        val parcel = result.single { it.key.layerId == "selection-parcels" }
        assertEquals(id, parcel.key.featureId)
        assertEquals("#117B43", parcel.style.colorHex)
        assertEquals(polygon.toJson(), parcel.geometry.toJson())
        val label = result.single { it.key.layerId == "selection-parcel-labels" }
        val anchor = label.geometry as Point
        val domain = ParcelGeometry.fromGeoJson(polygon.toJson())
        assertTrue(domain.contains(ParcelCoordinate(anchor.longitude(), anchor.latitude())))
        assertFalse(label.selectable)
        assertEquals(0.0, label.style.pointRadius, 0.0)
        assertEquals("Parcelle nord", label.label)
    }

    @Test
    fun `duplicate parcel identity fails instead of selecting a different feature`() {
        val first = Feature.fromGeometry(polygonWithHole()).apply { addStringProperty("parcel_id", "same-id") }
        val second = Feature.fromGeometry(polygonWithHole()).apply { addStringProperty("parcel_id", "same-id") }
        assertThrows(IllegalArgumentException::class.java) {
            geographicSelectionFeatures(collection(first, second), "same-id", emptyList(), null, emptyList(), emptyList())
        }
    }

    @Test
    fun `projected coordinates are rejected without a fabricated WGS84 rectangle`() {
        val polygon = Polygon.fromLngLats(listOf(listOf(
            Point.fromLngLat(700000.0, 6600000.0), Point.fromLngLat(700100.0, 6600000.0),
            Point.fromLngLat(700100.0, 6600100.0), Point.fromLngLat(700000.0, 6600000.0),
        )))
        val feature = Feature.fromGeometry(polygon).apply { addStringProperty("parcel_id", "projected") }
        assertThrows(IllegalArgumentException::class.java) {
            geographicSelectionFeatures(collection(feature), null, emptyList(), null, emptyList(), emptyList())
        }
    }

    @Test
    fun `explicit projected CRS is rejected even if numeric values look geographic`() {
        val feature = Feature.fromGeometry(polygonWithHole()).apply { addStringProperty("parcel_id", "declared-projected") }
        val raw = collection(feature).replaceFirst("{", "{\"crs\":{\"type\":\"name\",\"properties\":{\"name\":\"EPSG:2154\"}},")
        assertThrows(IllegalArgumentException::class.java) {
            geographicSelectionFeatures(raw, null, emptyList(), null, emptyList(), emptyList())
        }
    }

    @Test
    fun `planning keeps footprint warning grid and original centre without persisted identities`() {
        val geometry = ParcelGeometry.fromGeoJson(polygonWithHole().toJson())
        val centre = ParcelCoordinate(2.01, 46.01)
        val result = geographicSelectionFeatures(
            collection(), null, listOf(centre), geometry,
            listOf(SamplingFootprint(centre, geometry, crossesBoundary = true)), listOf(geometry),
        )
        val footprint = result.single { it.key.layerId == "selection-plot-footprints" }
        assertEquals("#6560A5", footprint.style.colorHex)
        assertEquals(geometry.toGeoJson(), footprint.geometry.toJson())
        val grid = result.single { it.key.layerId == "selection-grid-cells" }
        assertEquals(listOf(3.0, 2.0), grid.style.lineDashArray)
        val point = result.single { it.key.layerId == "selection-plot-points" }
        val marker = point.geometry as Point
        assertEquals(centre.longitude, marker.longitude(), 0.0)
        assertEquals(centre.latitude, marker.latitude(), 0.0)
        assertEquals("1", point.label)
        assertFalse(point.selectable)
    }

    @Test fun `planning selection uses stable candidate keys while labels follow display order`() {
        val first = ParcelCoordinate(2.01, 46.01)
        val retained = ParcelCoordinate(2.02, 46.02)
        val before = geographicSelectionFeatures(collection(), null, listOf(first, retained), null,
            emptyList(), emptyList(), listOf("candidate-a", "candidate-b"), "candidate-b")
        val after = geographicSelectionFeatures(collection(), null, listOf(retained), null,
            emptyList(), emptyList(), listOf("candidate-b"), "candidate-b")
        val original = before.single { it.key.featureId == "candidate-b" }
        val selected = after.single()
        assertEquals(original.key, selected.key)
        assertEquals(original.geometry, selected.geometry)
        assertTrue(selected.selectable)
        assertEquals("1", selected.label)
        assertEquals(10.0, selected.style.pointRadius, 0.0)
        assertThrows(IllegalArgumentException::class.java) {
            geographicSelectionFeatures(collection(), null, listOf(first, retained), null,
                emptyList(), emptyList(), listOf("same", "same"))
        }
    }

    private fun collection(vararg features: Feature): String = FeatureCollection.fromFeatures(features.toList()).toJson()

    private fun polygonWithHole(): Polygon = Polygon.fromLngLats(listOf(
        listOf(Point.fromLngLat(2.0, 46.0), Point.fromLngLat(2.1, 46.0), Point.fromLngLat(2.1, 46.1),
            Point.fromLngLat(2.0, 46.1), Point.fromLngLat(2.0, 46.0)),
        listOf(Point.fromLngLat(2.04, 46.04), Point.fromLngLat(2.04, 46.06),
            Point.fromLngLat(2.06, 46.06), Point.fromLngLat(2.06, 46.04), Point.fromLngLat(2.04, 46.04)),
    ))
}
