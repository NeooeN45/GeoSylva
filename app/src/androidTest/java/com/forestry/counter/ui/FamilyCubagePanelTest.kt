package com.forestry.counter.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.forestry.counter.domain.calculation.CubageFamily
import com.forestry.counter.domain.calculation.DefaultAction
import com.forestry.counter.domain.calculation.FamilyCubage
import com.forestry.counter.domain.calculation.FamilyCubageSource
import com.forestry.counter.domain.calculation.FamilySelection
import com.forestry.counter.domain.calculation.FamilyTariff
import com.forestry.counter.domain.calculation.FamilyTariffMemory
import com.forestry.counter.domain.calculation.SchaefferSeries
import com.forestry.counter.domain.model.Essence
import com.forestry.counter.domain.model.InventaireSession
import com.forestry.counter.domain.model.MartelageStates
import com.forestry.counter.domain.model.Parcelle
import com.forestry.counter.domain.model.Placette
import com.forestry.counter.domain.model.Tige
import com.forestry.counter.presentation.screens.forestry.FamilyCubagePanel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FamilyCubagePanelTest {
    @get:Rule val compose = createComposeRule()

    private val source = FamilyCubageSource(
        Parcelle("P", "F", name = "Test", surfaceHa = 1.0, shape = null, slopePct = null, aspect = null,
            access = null, altitudeM = null, objectifType = null, objectifVal = null, tolerancePct = null,
            samplingMode = null, sampleAreaM2 = null, targetSpeciesCsv = null, srid = null, remarks = null),
        Placette("W", "P", "Test", "ENTIRE_PARCEL", null, 10_000.0, null),
        InventaireSession("S", "P", MartelageStates.TYPE, 10L, null, null, null, null, null, null,
            martelageState = MartelageStates.RUNNING, campaignId = "C", placetteId = "W"),
        List(20) { i ->
            Tige("t$i", "P", "W", if (i < 10) "CH_SESSILE" else "PIN_MARITIME",
                if (i < 10) 40.0 else 30.0, null, null, null, null, 11L, null, null, null, null, sessionId = "S")
        },
        listOf(Essence("CH_SESSILE", "Chêne sessile", "Feuillu", null),
            Essence("PIN_MARITIME", "Pin maritime", "Résineux", null)),
    )

    @Test fun deux_familles_avec_rappel_exigent_une_nouvelle_confirmation() {
        val rapid = FamilyTariff(SchaefferSeries.RAPID, 8)
        val slow = FamilyTariff(SchaefferSeries.SLOW, 10)
        val memory = mapOf(CubageFamily.FEUILLUS to FamilyTariffMemory(last = rapid, default = rapid),
            CubageFamily.RESINEUX to FamilyTariffMemory(last = slow))
        val current = mutableStateOf(FamilyCubage.open(source, memory))
        var sent = emptyMap<CubageFamily, FamilySelection>()
        compose.setContent {
            MaterialTheme {
                FamilyCubagePanel(current.value, { sent = it })
            }
        }
        tap("family_edit_FEUILLUS")
        compose.onNodeWithTag("family_default_FEUILLUS").assertIsOn()
        tap("family_number_12")
        tap("family_default_FEUILLUS")
        compose.onNodeWithTag("family_cancel").performClick()
        compose.onNodeWithTag("family_total").assertTextContains("19,500 m³")
        tap("family_edit_FEUILLUS")
        tap("family_number_9")
        tap("family_default_FEUILLUS")
        compose.onNodeWithTag("family_default_FEUILLUS").assertIsOn()
        tap("family_series_SLOW")
        compose.onNodeWithTag("family_default_FEUILLUS").assertIsOff()
        tap("family_default_FEUILLUS")
        tap("family_number_10")
        compose.onNodeWithTag("family_default_FEUILLUS").assertIsOff()
        compose.onNodeWithTag("family_cancel").performClick()
        tap("family_edit_RESINEUX")
        compose.onNodeWithTag("family_default_RESINEUX").assertIsOff()
        compose.onNodeWithTag("family_cancel").performClick()
        tap("family_review")
        compose.onNodeWithTag("family_confirm").assertIsNotEnabled()
        compose.onNodeWithTag("family_d130").performClick()
        compose.onNodeWithTag("family_confirm").assertIsEnabled().performClick()
        compose.runOnIdle {
            assertEquals(19.5, requireNotNull(FamilyCubage.confirm(source, current.value, sent)).totalM3, 1e-12)
            current.value = FamilyCubage.open(source, memory)
        }
        tap("family_review")
        compose.onNodeWithTag("family_d130").assertIsOff()
        compose.onNodeWithTag("family_confirm").assertIsNotEnabled()
    }

    private fun tap(tag: String) = compose.onNodeWithTag(tag).performScrollTo().performClick()

    @Test fun choix_sans_defaut_limite_aux_familles_observees() {
        val single = source.copy(trees = source.trees.take(1))
        val opening = FamilyCubage.open(single)
        var sent = emptyMap<CubageFamily, FamilySelection>()
        compose.setContent { MaterialTheme { FamilyCubagePanel(opening, { sent = it }) } }
        compose.onNodeWithTag("family_edit_RESINEUX").assertDoesNotExist()
        compose.onNodeWithTag("family_review").assertIsNotEnabled()
        tap("family_edit_FEUILLUS")
        compose.onNodeWithTag("family_save").assertIsNotEnabled()
        tap("family_series_RAPID")
        tap("family_number_1")
        tap("family_default_FEUILLUS")
        tap("family_save")
        tap("family_compare")
        compose.onNodeWithTag("family_tab_RESINEUX").assertDoesNotExist()
        tap("family_return")
        tap("family_review")
        compose.onNodeWithTag("family_confirm").assertIsNotEnabled()
        compose.onNodeWithTag("family_d130").performClick()
        compose.onNodeWithTag("family_confirm").performClick()
        compose.runOnIdle {
            assertEquals(mapOf(CubageFamily.FEUILLUS to
                FamilySelection(FamilyTariff(SchaefferSeries.RAPID, 1), true, DefaultAction.SET)), sent)
        }
    }

    @Test fun simulationIsoleeAjoutRetraitEtConfirmationSurLesMemesTiges() {
        val broad = CubageFamily.FEUILLUS
        val pine = CubageFamily.RESINEUX
        val base = FamilyTariff(SchaefferSeries.RAPID, 8)
        val slow = FamilyTariff(SchaefferSeries.SLOW, 10)
        val memory = mapOf(broad to FamilyTariffMemory(default = base), pine to FamilyTariffMemory(slow))
        val opening = FamilyCubage.open(source, memory)
        var sent = emptyMap<CubageFamily, FamilySelection>()
        compose.setContent { MaterialTheme { FamilyCubagePanel(opening, { sent = it }) } }
        tap("family_compare")
        tap("family_rate_SLOW_8")
        compose.onNodeWithTag("family_simulated").assertTextContains("19,944 m³")
        tap("family_tab_RESINEUX")
        tap("family_rate_RAPID_10")
        compose.onNodeWithTag("family_simulated").assertTextContains("18,429 m³")
        tap("family_tab_FEUILLUS")
        compose.onNodeWithTag("family_simulated").assertTextContains("19,944 m³")
        tap("family_return")
        compose.onNodeWithTag("family_total").assertTextContains("19,500 m³")
        tap("family_compare")
        tap("family_add")
        tap("family_series_SLOW")
        compose.onNodeWithTag("family_number_8").assertIsNotEnabled()
        tap("family_number_12")
        tap("family_save")
        compose.onNodeWithTag("family_simulated").assertTextContains("23,056 m³")
        tap("family_add")
        tap("family_remove")
        tap("family_drop_SLOW_12")
        compose.onNodeWithTag("family_rate_SLOW_12").assertDoesNotExist()
        tap("family_rate_SLOW_8")
        tap("family_apply")
        compose.onNodeWithTag("family_total").assertTextContains("19,944 m³")
        compose.runOnIdle { assertEquals(true, sent.isEmpty()) }
        tap("family_review")
        compose.onNodeWithTag("family_d130").performClick()
        compose.onNodeWithTag("family_confirm").performClick()
        compose.runOnIdle {
            assertEquals(slow, sent.getValue(pine).tariff)
            assertEquals(base, sent.getValue(broad).remember(memory.getValue(broad)).default)
            val actual = requireNotNull(FamilyCubage.confirm(source, opening, sent))
            assertEquals(19.944444444444443, actual.totalM3, 1e-12)
        }
    }

    @Test fun petitEcartNonNulEtArbresDeDeuxClasses() {
        val mixed = source.copy(trees = listOf(
            source.trees[0].copy(diamCm = 35.0), source.trees[1],
            source.trees.last().copy(diamCm = 15.0),
        ))
        val base = FamilyTariff(SchaefferSeries.RAPID, 10)
        val opening = FamilyCubage.open(mixed, CubageFamily.entries.associateWith { FamilyTariffMemory(last = base) })
        var skipped = false
        compose.setContent {
            MaterialTheme {
                FamilyCubagePanel(opening, { error("Une comparaison ne confirme aucun tarif") },
                    sector = "Parcelle 23", details = "Parcelle 23 · Placette 2", onSkip = { skipped = true })
            }
        }
        compose.onNodeWithTag("family_total").assertTextContains("2,379 m³")
        tap("family_compare")
        tap("family_add")
        tap("family_series_SLOW")
        tap("family_number_9")
        tap("family_save")
        compose.onNodeWithTag("family_simulated").assertTextContains("2,378 m³")
        compose.onNodeWithTag("family_rate_SLOW_9").assertTextContains("Baisse < 0,001 m³")
        tap("family_return")
        tap("family_help")
        compose.onNodeWithText("Parcelle 23 · Placette 2", substring = true).assertExists()
        compose.onNodeWithTag("family_skip").performClick()
        compose.runOnIdle { assertEquals(true, skipped) }
    }
}
