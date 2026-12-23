package com.forestry.counter.ui

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.forestry.counter.data.preferences.ThemeMode
import com.forestry.counter.presentation.screens.onboarding.ProfessionSelectionScreen
import com.forestry.counter.presentation.theme.ForestryCounterTheme
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Écran de production avec préférences simulées. Aucun enregistrement sur le téléphone. */
@RunWith(AndroidJUnit4::class)
class ProfessionSelectionUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val saved = mutableListOf<Pair<String, String?>>()
    private val current = mutableStateOf<String?>(null)
    private val saving = mutableStateOf(false)
    private val failed = mutableStateOf(false)
    private val theme = mutableStateOf(ThemeMode.LIGHT)

    private fun ouvrir(code: String? = null, texte: String? = null, taille: Float = 1f, compact: Boolean = false) {
        current.value = code
        compose.setContent {
            val config = Configuration(LocalConfiguration.current).apply { setLocale(Locale.FRANCE) }
            CompositionLocalProvider(
                LocalContext provides LocalContext.current.createConfigurationContext(config),
                LocalConfiguration provides config,
                LocalDensity provides Density(LocalDensity.current.density, taille),
            ) {
                ForestryCounterTheme(themeMode = theme.value) {
                    Box(if (compact) Modifier.size(360.dp, 680.dp) else Modifier) {
                        ProfessionSelectionScreen(
                            initialCode = current.value,
                            initialCustomText = texte,
                            isSaving = saving.value,
                            saveFailed = failed.value,
                            onComplete = { profil, libre -> saved.add(profil to libre) },
                        )
                    }
                }
            }
        }
    }

    private fun carte(nom: String) = compose.onNodeWithText(nom)
    private fun continuer() = compose.onNodeWithText("Continuer")

    private fun verifierLibelle(nom: String) {
        val textes = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(nom, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(textes) }
        val rendu = textes.single()
        assertEquals(nom, nom.length, rendu.getLineEnd(rendu.lineCount - 1, visibleEnd = true))
        for (ligne in 1 until rendu.lineCount) {
            val debut = rendu.getLineStart(ligne)
            assertTrue("Mot coupé dans « $nom » à la position $debut",
                nom[debut - 1].isWhitespace() || nom[debut].isWhitespace())
        }
    }

    @Test fun dix_cartes_un_seul_choix_et_validation_explicite_dans_les_deux_themes() {
        ouvrir()
        compose.onAllNodes(isSelectable()).assertCountEquals(10)
        compose.onAllNodes(isSelected()).assertCountEquals(0)
        continuer().assertIsNotEnabled()
        listOf("Technicien forestier", "Technicien ONF", "Technicien CNPF", "Agent DDT").forEach {
            carte(it).assertDoesNotExist()
        }
        carte("Technicien privé").performClick().assertIsSelected()
        val conducteur = carte("Conducteur de travaux forestiers")
        conducteur.performScrollTo().performClick().assertIsSelected()
        carte("Technicien privé").assertIsNotSelected()
        compose.onAllNodes(isSelected()).assertCountEquals(1)
        captureCubage(compose, "metiers-clair")
        compose.runOnIdle { theme.value = ThemeMode.DARK }
        conducteur.assertIsSelected()
        captureCubage(compose, "metiers-sombre")
        compose.runOnIdle { assertEquals(0, saved.size) }
        continuer().assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(listOf("conducteur_travaux_forestiers" to null), saved) }
    }

    @Test fun anciens_codes_precis_et_nouveaux_codes_rouvrent_la_bonne_carte() {
        ouvrir()
        listOf("forestier_onf", "forestier_ddt", "technicien_public").forEach {
            compose.runOnIdle { current.value = it }
            carte("Technicien public").assertIsSelected()
            carte("Technicien privé").assertIsNotSelected()
        }
        listOf("forestier_cnpf", "technicien_prive").forEach {
            compose.runOnIdle { current.value = it }
            carte("Technicien privé").assertIsSelected()
            carte("Technicien public").assertIsNotSelected()
        }
        compose.runOnIdle { assertEquals(0, saved.size) }
        continuer().performClick()
        carte("Technicien public").performClick()
        continuer().performClick()
        compose.runOnIdle { assertEquals(listOf("technicien_prive" to null, "technicien_public" to null), saved) }
    }

    @Test fun chaque_metier_reste_accessible_sur_un_ecran_compact_et_conserve_son_code() {
        ouvrir(compact = true)
        val attendus = linkedMapOf(
            "Technicien public" to "technicien_public",
            "Technicien privé" to "technicien_prive",
            "Expert forestier indépendant" to "expert_forestier",
            "Exploitant forestier" to "exploitant_forestier",
            "Conducteur de travaux forestiers" to "conducteur_travaux_forestiers",
            "Commerce et valorisation des bois" to "commerce_bois",
            "Propriétaire forestier" to "proprietaire_forestier",
            "Étudiant en foresterie" to "etudiant",
            "Chercheur / Enseignant" to "chercheur_enseignant",
        )
        attendus.keys.forEach { nom ->
            carte(nom).performScrollTo().assertIsDisplayed().performClick().assertIsSelected()
            verifierLibelle(nom)
            continuer().assertIsDisplayed().performClick()
        }
        compose.runOnIdle { assertEquals(attendus.values.toList(), saved.map { it.first }) }
    }

    @Test fun une_lecture_tardive_et_une_erreur_ne_font_pas_perdre_la_saisie() {
        ouvrir()
        carte("Autre").performScrollTo().performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("Élagueur")
        compose.runOnIdle { current.value = "forestier_onf" }
        continuer().performClick()
        compose.runOnIdle { failed.value = true }
        compose.onNodeWithText("Réessayez pour continuer.", substring = true).assertIsDisplayed()
        carte("Autre").assertIsSelected()
        compose.onNode(hasSetTextAction()).assertTextContains("Élagueur")
        continuer().assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(List(2) { "autre" to "Élagueur" }, saved) }
    }

    @Test fun confirmer_un_ancien_profil_conserve_le_code_exact_jusqu_a_un_changement_de_secteur() {
        ouvrir()
        val codes = listOf("forestier_cnpf", "forestier_ddt", "forestier_onf")
        codes.forEach { code ->
            compose.runOnIdle { current.value = code }
            continuer().assertIsEnabled().performClick()
        }
        carte("Technicien public").performClick()
        continuer().performClick()
        carte("Technicien privé").performClick()
        continuer().performClick()
        compose.runOnIdle {
            assertEquals(codes + listOf("forestier_onf", "technicien_prive"), saved.map { it.first })
        }
    }

    @Test fun aucun_secteur_invente_et_aucun_double_envoi_pendant_la_sauvegarde() {
        ouvrir()
        listOf("technicien_forestier", "forestier_onf_cnpf", "code_inconnu").forEach {
            compose.runOnIdle { current.value = it }
            compose.onAllNodes(isSelected()).assertCountEquals(0)
            continuer().assertIsNotEnabled()
        }
        carte("Technicien privé").performClick()
        compose.runOnIdle { saving.value = true }
        carte("Technicien public").assertIsNotEnabled()
        continuer().assertIsNotEnabled()
        compose.runOnIdle { assertEquals(0, saved.size) }
    }

    @Test fun autre_est_accessible_en_grands_caracteres_et_exige_un_metier() {
        ouvrir(taille = 1.6f)
        listOf("Technicien public", "Technicien privé", "Exploitant forestier",
            "Propriétaire forestier", "Étudiant en foresterie", "Chercheur / Enseignant").forEach { nom ->
            carte(nom).performScrollTo().assertIsDisplayed()
            verifierLibelle(nom)
        }
        carte("Autre").performScrollTo().performClick()
        val field = compose.onNode(hasSetTextAction()).assertIsDisplayed()
        field.performTextReplacement("   ")
        continuer().assertIsNotEnabled()
        field.performTextReplacement("  Arboriste  ")
        continuer().assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf("autre" to "Arboriste"), saved) }
    }

    @Test fun autre_retrouve_le_texte_saisi_et_ne_le_transmet_pas_a_un_autre_metier() {
        ouvrir("autre", "Arboriste")
        compose.onNode(hasSetTextAction()).assertTextContains("Arboriste")
        carte("Technicien public").performClick()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        continuer().performClick()
        compose.runOnIdle { assertEquals(listOf("technicien_public" to null), saved) }
    }
}
