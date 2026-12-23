package com.forestry.counter.presentation.screens.forestry.cartes

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.forestry.counter.data.packs.AtlasItem
import com.mapbox.geojson.Point
import com.quintessences.geosylva.cartography.mapbox.*
import org.junit.Assert.*
import org.junit.Test

class ParcelLabelClearanceTest {
    private val map = Rect(32f, 300f, 1048f, 1900f)
    private val controls = Rect(917f, 1337f, 1043f, 1750f)
    private val badge = Size(72f, 54f)

    @Test fun should_move_the_entire_badge_clear_of_zoom_on_parcel_28() {
        val anchor = Offset(927f, 1379f)
        val moved = parcelLabelPosition(anchor, badge, controls, map, 20f) { it.x in 740f..960f }
        assertEquals(Offset(861f, 1379f), moved)
    }

    @Test fun should_keep_unobstructed_numbers_in_place_without_a_geometry_lookup() {
        val anchor = Offset(780f, 927f)
        assertEquals(anchor, parcelLabelPosition(anchor, badge, controls, map, 20f) { error("Inutile") })
    }

    @Test fun should_use_another_edge_when_the_nearest_would_leave_the_parcel() {
        val moved = parcelLabelPosition(Offset(906f, 1360f), badge, controls, map, 20f) { it.x > 900f }
        assertEquals(Offset(906f,1290f), moved)
    }

    @Test fun should_protect_recenter_and_adapt_to_left_side_controls() {
        val left = Rect(37f, 500f, 163f, 912f)
        val moved = parcelLabelPosition(Offset(177f, 822f), Size(116f, 92f), left, map, 16f) { true }
        assertEquals(Offset(237f,822f), moved)
    }

    @Test fun should_retain_selection_and_restore_the_original_anchor_when_the_menu_opens() {
        val key = MapFeatureKey("labels", "42")
        val original = Point.fromLngLat(.821,45.242)
        val alternate = Point.fromLngLat(.820,45.242)
        val feature = MapOverlayFeature(key, original, label = "28")
        val parcel = AtlasTarget("onf_parcels", AtlasItem(original, "28"))
        val base = AtlasScene(MapOverlayScene("test", 0L, listOf(feature), key), mapOf(key to parcel))
        val moved = base.withLabelPositions(mapOf(key to alternate), 1L)
        assertSame(parcel, moved.targets[key])
        assertEquals(key, moved.overlay.selectedKey)
        assertEquals(alternate, moved.overlay.features.single().geometry)
        assertEquals("28", moved.overlay.features.single().label)
        val hidden = base.withLabelPositions(mapOf(key to null), 2L)
        assertTrue(hidden.overlay.features.isEmpty())
        assertNull(hidden.overlay.selectedKey)
        val restored = base.withLabelPositions(emptyMap(), 3L)
        assertSame(feature, restored.overlay.features.single())
        assertEquals(key, restored.overlay.selectedKey)
    }

    @Test fun should_never_move_a_number_into_another_parcel_or_under_a_panel() {
        val center = Offset(975f, 1690f)
        assertNull(parcelLabelPosition(center, badge, controls, map, 20f) { it.x > 932f && it.y in 1640f..1740f })
    }
}
