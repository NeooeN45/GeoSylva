package com.forestry.counter.presentation.screens.home

import com.forestry.counter.R
import com.forestry.counter.data.packs.HomeForestType
import com.forestry.counter.domain.journey.ProfessionProfile
import org.junit.Assert.*
import org.junit.Test

class HomeForestPreferenceTest {
    @Test fun lesPrioritesRestentPersonnelles() {
        for (profile in listOf(ProfessionProfile.PRIVATE_TECHNICIAN, ProfessionProfile.PUBLIC_TECHNICIAN, ProfessionProfile.TECHNICIAN)) {
            assertTrue(automaticForestEnabled(true, null, profile))
            assertFalse(automaticForestEnabled(false, null, profile))
            assertFalse(automaticForestEnabled(true, "content://photos/1", profile))
        }
        assertFalse(automaticForestEnabled(true, null, ProfessionProfile.WORKSITE_SUPERVISOR))
        assertFalse(automaticForestEnabled(true, null, ProfessionProfile.OWNER))
    }

    @Test fun chaqueTypeDisposeDeSaPropreImage() {
        assertEquals(R.drawable.forest_background, HomeBackground().drawable)
        assertEquals(R.drawable.accueil_foret_mixte, HomeBackground(type = HomeForestType.MIXTE).drawable)
        assertEquals(4, (HomeForestType.entries.map { HomeBackground(type = it).drawable } + HomeBackground().drawable).distinct().size)
    }
}
