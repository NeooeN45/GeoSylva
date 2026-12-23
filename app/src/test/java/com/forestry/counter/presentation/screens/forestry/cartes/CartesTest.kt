package com.forestry.counter.presentation.screens.forestry.cartes

import com.forestry.counter.data.packs.*
import com.forestry.counter.domain.location.ParcelBounds
import org.junit.Assert.*
import org.junit.Test

class CartesTest {
    @Test fun should_cover_every_pack_layer_once_outside_shortcuts() {
        val all = themes.drop(1).flatMap { it.keys }
        assertEquals(14, all.size)
        assertEquals(14, all.toSet().size)
        assertTrue(themes.first().keys.all { it in all })
    }

    @Test fun should_keep_choices_after_preview_and_preserve_other_opacities() {
        val a = LayerChoices().toggle("cadastre").opacity("cadastre", 0.41f)
        assertEquals(setOf("routes", "cadastre", "onf_parcels"), a.visible)
        assertTrue(a.copy(preview = true).visible.isEmpty())
        assertEquals(a, a.copy(preview = true).copy(preview = false))
        assertEquals(0.41f, a.toggle("cadastre").toggle("cadastre").alpha("cadastre"))
        assertEquals(0.9f, a.alpha("routes"))
        assertEquals(1f, a.opacity("routes", 2f).alpha("routes"))
        assertEquals(a, a.opacity("routes", Float.NaN))
        assertEquals(a, a.toggle("inconnue"))
    }

    @Test fun should_not_query_onf_when_profile_is_not_eligible() {
        assertFalse(canReadAtlasLayer("onf_parcels", false))
        assertTrue(canReadAtlasLayer("onf_parcels", true))
        assertTrue(canReadAtlasLayer("public_forests", false))
        assertFalse(canReadAtlasLayer("arbitraire", true))
    }

    @Test fun should_match_slope_boundaries_and_discard_absent_values() {
        assertEquals(listOf(0, 1, 2, 3, 4), listOf(9.9, 10.0, 20.0, 30.0, 40.0).map(::slopeBand))
        assertNull(slopeBand(null))
        assertNull(slopeBand(Double.NaN))
        assertNull(slopeBand(-1.0))
    }

    @Test fun should_keep_distinct_forest_types() {
        assertNotEquals(vegetationBand("Forêt fermée à mélange de feuillus et conifères"),
            vegetationBand("Forêt fermée de pin sylvestre pur"))
        assertNotEquals(vegetationBand("Forêt fermée de feuillus purs en îlots"), vegetationBand("Lande"))
    }

    @Test fun should_sum_consecutive_taps_in_metres() {
        val a = com.quintessences.geosylva.cartography.mapbox.MapCoordinate(.82156,45.24212)
        val b = a.copy(latitude = a.latitude + .001)
        assertEquals(0.0, distanceMetres(emptyList()), .0001)
        assertEquals(0.0, distanceMetres(listOf(a)), .0001)
        assertEquals(111.195, distanceMetres(listOf(a,b)), .01)
        assertEquals(222.390, distanceMetres(listOf(a,b,a)), .01)
    }

    @Test fun should_keep_selection_legible_and_hide_it_during_comparison() {
        val item = AtlasItem(com.mapbox.geojson.Point.fromLngLat(.82156,45.24212), "23",
            anchor = com.mapbox.geojson.Point.fromLngLat(.82156,45.24212))
        val selected = AtlasTarget("onf_parcels", item)
        fun scene(choices: LayerChoices) = atlasScene("test", 2L, choices, selected, emptyMap(),
            listOf(selected), true, false, emptyList()).overlay
        val label = scene(LayerChoices()).features.single { it.label == "23" }
        assertEquals("#FFFFFF", label.style.labelColorHex)
        assertEquals("#165038", label.style.colorHex)
        assertTrue(scene(LayerChoices(preview = true)).features.isEmpty())
        assertTrue(scene(LayerChoices().toggle("onf_parcels")).features.isEmpty())
    }

    @Test fun should_cover_all_four_lambert_corners() {
        val bounds = ParcelBounds(.818,45.239,.826,45.246)
        val box = projectedWindow(bounds)
        for (x in listOf(bounds.west, bounds.east)) for (y in listOf(bounds.south,bounds.north)) {
            val (east,north) = com.forestry.counter.domain.location.Lambert93Converter.toL93(x,y)
            assertTrue(east in box[0]..box[2] && north in box[1]..box[3])
        }
    }
}
