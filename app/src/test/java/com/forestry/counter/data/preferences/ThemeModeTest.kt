package com.forestry.counter.data.preferences

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.preferencesOf
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeModeTest {
    private val key = UserPreferencesManager.THEME_MODE

    @Test fun sansChoixLePremierAffichageEtLaLectureDesReglagesSontClairs() {
        assertEquals(ThemeMode.LIGHT, ThemeMode.DEFAULT)
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromPreferences(emptyPreferences()))
    }

    @Test fun unChoixExpliciteSurvitAuxMisesAJour() {
        for (mode in ThemeMode.entries) {
            assertEquals(mode, ThemeMode.fromPreferences(preferencesOf(key to mode.name)))
        }
    }

    @Test fun unePreferenceInconnueRevientAuClairSansEchecDeLecture() {
        for (value in listOf("", "SOMBRE", "auto", "dark", " DARK ")) {
            assertEquals(ThemeMode.LIGHT, ThemeMode.fromPreferences(preferencesOf(key to value)))
        }
        val incompatible = preferencesOf(booleanPreferencesKey(key.name) to true)
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromPreferences(incompatible))
    }
}
