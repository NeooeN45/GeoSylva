package com.forestry.counter.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forestry.counter.R
import com.forestry.counter.presentation.components.FieldHeightEntry
import com.forestry.counter.presentation.components.TreeHeightMeasureDialog
import com.forestry.counter.presentation.utils.parseHeightInputMean
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Aucun dossier métier. Les angles signés sont injectés dans les champs de production. */
@RunWith(AndroidJUnit4::class)
class TreeHeightCaptureTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = InstrumentationRegistry.getInstrumentation().targetContext
    private var result: Double? = null

    private fun demarrer() {
        compose.setContent {
            MaterialTheme {
                TreeHeightMeasureDialog(skipWaistWarning = false, onDismiss = {},
                    onResult = { result = it }, onSkipWarningForever = {}, target = "TEST · Ø 30 cm")
            }
        }
        compose.onNodeWithTag("ouvrir_viseur").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextReplacement("20")
        compose.onNodeWithContentDescription(app.getString(R.string.field_technical)).performScrollTo().performClick()
        compose.onNodeWithText(app.getString(R.string.field_no_sensor)).performScrollTo().performClick()
        compose.onNodeWithTag("ouvrir_viseur").assertIsEnabled().performClick()
        compose.onNodeWithTag("angle_valider").assertIsNotEnabled()
    }

    private fun viser(valeur: String) {
        compose.onNode(hasSetTextAction()).performTextReplacement(valeur)
        compose.onNodeWithTag("angle_valider").assertIsEnabled().performClick()
    }

    @Test fun deux_angles_signes_valident_seulement_apres_controle() {
        demarrer()
        viser("45")
        compose.onNode(hasSetTextAction()).performTextReplacement("4,29")
        compose.onNodeWithText("±").performScrollTo().performClick()
        compose.onNodeWithTag("angle_valider").performClick()
        compose.runOnIdle { assertNull(result) }
        compose.onNodeWithTag("reporter_hauteur").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(21.5, checkNotNull(result), 0.002) }
    }

    @Test fun aucune_hauteur_minimale_fictive_et_reprise_des_angles() {
        demarrer()
        compose.onNode(hasSetTextAction()).performTextReplacement("90")
        compose.onNodeWithTag("angle_valider").assertIsNotEnabled()
        viser("5")
        viser("6")
        compose.onNodeWithTag("reporter_hauteur").assertIsNotEnabled()
        compose.onNodeWithContentDescription(app.getString(R.string.field_retake)).performClick()
        compose.onNodeWithTag("angle_valider").assertIsNotEnabled()
        viser("45")
        viser("0")
        compose.onNodeWithTag("reporter_hauteur").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(20.0, checkNotNull(result), 0.00001) }
    }

    @Test fun correction_au_clavier_apres_report_conserve_les_deux_chiffres() {
        var value by mutableStateOf("21,5")
        var camera by mutableStateOf(true)
        compose.setContent {
            MaterialTheme {
                FieldHeightEntry(
                    species = "TEST", classes = listOf(30), diameter = 30, count = 1,
                    measuredCount = 0, tariff = "TEST", required = true, value = value,
                    modified = setOf(30), canSave = true, measured = camera,
                    onEdit = { text -> value = text; camera = false }, onChoose = {},
                    onMeasure = {}, onFillBlanks = {}, onSave = {}, onDismiss = {}
                )
            }
        }
        compose.onNodeWithTag("hauteur_touche_2").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("hauteur_touche_5").performScrollTo().performClick()
        compose.runOnIdle { assertEquals("25",value) }
    }

    @Test fun clavier_de_classe_et_brouillons_independants() {
        val heights = mutableStateMapOf(30 to "18,34", 40 to "")
        var selected by mutableStateOf(40)
        var saved: Map<Int,String>? = null
        compose.setContent {
            val value = heights[selected].orEmpty()
            MaterialTheme {
                FieldHeightEntry(
                    species = "TEST", classes = listOf(30,40), diameter = selected, count = 1,
                    measuredCount = 0, tariff = "TEST", required = true, value = value,
                    modified = setOf(40), canSave = parseHeightInputMean(value).first != null,
                    measured = false, onEdit = { heights[selected] = it }, onChoose = { selected = it },
                    onMeasure = {}, onFillBlanks = {}, onSave = { saved = heights.toMap() }, onDismiss = {}
                )
            }
        }
        fun touche(k: Char) { compose.onNodeWithTag("hauteur_touche_$k").performScrollTo().performClick() }
        compose.onNodeWithTag("hauteur_valider").assertIsNotEnabled()
        "90".forEach(::touche)
        compose.onNodeWithTag("hauteur_valider").assertIsNotEnabled()
        "xx21,5".forEach(::touche)
        compose.onNodeWithText(app.getString(R.string.field_number,30)).performClick()
        compose.runOnIdle { assertEquals(30,selected) }
        compose.onNodeWithText(app.getString(R.string.field_number,40)).performClick()
        compose.onNodeWithTag("hauteur_valider").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(mapOf(30 to "18,34",40 to "21,5"),saved) }
    }
}
