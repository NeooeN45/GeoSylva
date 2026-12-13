package com.forestry.counter.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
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
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp)) {
                    FamilyCubagePanel(current.value, { sent = it })
                }
            }
        }
        compose.onNodeWithText("Chêne sessile").assertExists()
        compose.onNodeWithText("Pin maritime").assertExists()
        compose.onNodeWithTag("family_default_FEUILLUS").assertIsOn()
        compose.onNodeWithTag("family_default_RESINEUX").assertIsOff()
        compose.onNodeWithTag("family_confirm").assertIsNotEnabled()
        compose.onNodeWithTag("family_d130").performScrollTo().performClick()
        compose.onNodeWithTag("family_confirm").performScrollTo().assertIsEnabled().performClick()
        compose.runOnIdle {
            assertEquals(19.5, requireNotNull(FamilyCubage.confirm(source, current.value, sent)).totalM3, 1e-12)
            current.value = FamilyCubage.open(source, memory)
        }
        compose.onNodeWithTag("family_d130").assertIsOff()
        compose.onNodeWithTag("family_confirm").assertIsNotEnabled()
    }

    @Test fun choix_sans_defaut_limite_aux_familles_observees() {
        val single = source.copy(trees = source.trees.take(1))
        val opening = FamilyCubage.open(single)
        var sent = emptyMap<CubageFamily, FamilySelection>()
        compose.setContent {
            MaterialTheme {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp)) {
                    FamilyCubagePanel(opening, { sent = it })
                }
            }
        }
        compose.onNodeWithTag("family_series_RESINEUX").assertDoesNotExist()
        compose.onNodeWithTag("family_series_FEUILLUS").performScrollTo().performClick()
        compose.onNodeWithTag("family_series_RAPID").performClick()
        compose.onNodeWithTag("family_number_FEUILLUS").performScrollTo().performClick()
        compose.onNodeWithTag("family_number_1").performClick()
        compose.onNodeWithTag("family_default_FEUILLUS").performScrollTo().performClick()
        compose.onNodeWithTag("family_confirm").assertIsNotEnabled()
        compose.onNodeWithTag("family_d130").performScrollTo().performClick()
        compose.onNodeWithTag("family_confirm").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(mapOf(CubageFamily.FEUILLUS to
                FamilySelection(FamilyTariff(SchaefferSeries.RAPID, 1), true, DefaultAction.SET)), sent)
        }
    }
}
