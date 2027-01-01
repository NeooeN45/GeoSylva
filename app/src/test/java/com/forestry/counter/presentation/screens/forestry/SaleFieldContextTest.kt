package com.forestry.counter.presentation.screens.forestry

import com.forestry.counter.domain.calculation.SynthesisSurface
import org.junit.Assert.*
import org.junit.Test

class SaleFieldContextTest {
    @Test fun calculeSurLaSurfaceDeReleveNonArrondie() {
        val surface = SynthesisSurface(169892.15942382813, "ENTIRE_PARCEL")
        val rate = requireNotNull(surface.wholeLotRate(169892.16046, 4.65, false))
        assertEquals(4.65 / 16.989215942382813, rate, 1e-12)
    }

    @Test fun bloqueTouteExtrapolationSurPlacetteSurfaceIncertaineOuArchive() {
        val surface = SynthesisSurface(10000.0, "ENTIRE_PARCEL")
        assertNull(surface.wholeLotRate(10000.0, 4.65, true))
        assertNull(surface.wholeLotRate(9999.0, 4.65, false))
        assertNull(surface.wholeLotRate(Double.NaN, 4.65, false))
        assertNull(surface.wholeLotRate(10000.0, Double.POSITIVE_INFINITY, false))
        assertNull(surface.copy(reason = "CIRCULAR_PLOT").wholeLotRate(10000.0, 4.65, false))
        assertNull(SynthesisSurface(null, "CHANGED_PARCEL_AREA").wholeLotRate(10000.0, 4.65, false))
    }
}
