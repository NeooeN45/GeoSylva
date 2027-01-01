package com.forestry.counter.ui

import com.forestry.counter.R
import com.forestry.counter.presentation.theme.ForestryCounterTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forestry.counter.data.repository.DeperisSpecies
import com.forestry.counter.data.repository.DeperisSurvey
import com.forestry.counter.domain.diagnostic.*
import com.forestry.counter.domain.usecase.export.DeperisPdf
import com.forestry.counter.presentation.screens.forestry.DeperisVisit
import java.io.File
import java.util.UUID
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Positions, identifiants et scores simulés, sans aucun ajout aux dossiers de l’utilisateur. */
@RunWith(AndroidJUnit4::class)
class DeperisFieldTest {
    @get:Rule val compose = createComposeRule()
    private val device = InstrumentationRegistry.getInstrumentation()
    private val visit = UUID.randomUUID().toString()
    private val oak = DeperisSpecies("CH_SESSILE", "Chêne sessile", DeperisCriterion.MR)
    private val folder get() = device.targetContext.cacheDir
    private fun capture(name: String) {
        compose.waitForIdle()
        Thread.sleep(700)
        val image = checkNotNull(device.uiAutomation.takeScreenshot())
        try {
            File(folder, "test-deperis-$name.png").outputStream().use {
                check(image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally { image.recycle() }
    }

    private fun row(n: Int, mb: Int, mr: Int): DeperisRecord {
        val x = listOf(0.8200, 0.8210, 0.8199, 0.8214, 0.8205, 0.8201, 0.8211, 0.8206)[n - 1]
        val y = listOf(45.2421, 45.2420, 45.2416, 45.2415, 45.2412, 45.2408, 45.2407, 45.2404)[n - 1]
        val time = 1797152400000L + n * 60000L
        return DeperisRecord(DeperisTree(visit, "A0$n", oak.name, requireNotNull(Deperis.grade(mb, mr)),
            UUID.randomUUID().toString(), fixTime = time), time, oak.criterion, mb, mr, UUID.randomUUID().toString(), oak.code,
            CrownPosition(x, y, 4.0, time))
    }

    @Test fun visiteDeHuitArbresEtCarteSansModifierLesDossiers() {
        val records = listOf(0, 0, 1, 2, 3, 1, 3).mapIndexed { i, mb ->
            row(i + 1, mb, listOf(0, 0, 0, 0, 1, 1, 3)[i])
        }.reversed()
        val state = mutableStateOf(DeperisSurvey("Lanmary · Parcelle 23 · Placette 2", listOf(oak), records,
            shape = "POLYGON ((0.8193 45.2419,0.8208 45.2426,0.8221 45.2416,0.8216 45.2400,0.8198 45.2401,0.8193 45.2419))"))
        compose.setContent {
            ForestryCounterTheme {
                DeperisVisit(state.value, {}, { error("Aucune photo de démonstration") },
                    { _, _ -> error("Pas de clôture réelle") }, { true }) { v, tag, species, mb, mr, prior, picture, position ->
                    check(v == visit && tag == "A08" && species == oak && prior == null && picture == null && position == null)
                    state.value = state.value.copy(records = listOf(row(8, mb, mr)) + records)
                }
            }
        }
        val context = device.targetContext
        fun score(title: Int, code: String) = context.getString(R.string.deperis_select_score,
            context.getString(title) + " · " + code, 2)
        compose.onNodeWithText("A08").assertExists()
        compose.onNodeWithContentDescription(score(R.string.dep_mb, "MB")).performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.dep_save)).assertIsNotEnabled()
        compose.onNodeWithContentDescription(score(R.string.dep_mr, "MR")).performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.dep_degraded)).assertExists()
        capture("notation")
        compose.onNodeWithText(context.getString(R.string.dep_save)).performScrollTo().performClick()
        compose.waitUntil(10_000) { state.value.records.size == 8 }
        val rows = state.value.records
        assertEquals(37.5, requireNotNull(Deperis.summary(rows.map { it.tree.grade }).degradedPercent), 1e-8)
        val seal = DeperisSeal(visit, state.value.scope, 1797153000000L, deperisDigest(state.value.scope, rows))
        File(folder, "test-deperis-8.pdf").writeBytes(DeperisPdf.render(seal, rows))
        File(folder, "test-deperis-8.json").writeText(Json.encodeToString(rows))
        compose.onNodeWithText("A09").assertExists()
        compose.onNodeWithText(context.getString(R.string.dep_summary)).performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.dep_count, 8)).assertExists()
        Thread.sleep(3600)
        capture("bilan")
        compose.onNodeWithContentDescription(context.getString(R.string.dep_map)).performClick()
        compose.onNodeWithText("A08 · Chêne sessile").assertExists()
        Thread.sleep(9000)
        capture("carte")
        compose.onNodeWithText(context.getString(R.string.dep_detail)).performClick()
        compose.onNodeWithText(context.getString(R.string.deperis_grade, "D")).assertExists()
        compose.onNodeWithText(context.getString(R.string.close)).performClick()
        compose.onNodeWithText(context.getString(R.string.dep_located, 8, 8)).assertExists()
    }
}
