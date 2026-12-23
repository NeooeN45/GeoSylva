package com.forestry.counter.ui

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.forestry.counter.R
import com.forestry.counter.data.preferences.ThemeMode
import com.forestry.counter.data.packs.offline.OfflinePackRemoval
import com.forestry.counter.domain.model.Parcelle
import com.forestry.counter.domain.model.Placette
import com.forestry.counter.presentation.components.AppMiniDialog
import com.forestry.counter.presentation.components.SurveyMissingHeightsDialog
import com.forestry.counter.presentation.screens.forestry.PlacetteDeleteDialog
import com.forestry.counter.presentation.screens.packs.offline.OfflinePackRemovalSheet
import com.forestry.counter.presentation.screens.forestry.PlacetteListContent
import com.forestry.counter.presentation.screens.forestry.PlotAreaDialog
import com.forestry.counter.presentation.theme.ForestryCounterTheme
import com.quintessences.geosylva.cartography.ui.dialog.*
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Boîte réelle sur la liste de démonstration. Aucune écriture dans les dossiers du technicien. */
@RunWith(AndroidJUnit4::class)
class ContextDialogUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val appels = mutableListOf<String>()
    private val parcelle = Parcelle(
        id = "23", forestId = "foret", foretId = "foret", name = "23", surfaceHa = 16.9892,
        shape = null, slopePct = null, aspect = null, access = null, altitudeM = null,
        objectifType = null, objectifVal = null, tolerancePct = null, samplingMode = null,
        sampleAreaM2 = null, targetSpeciesCsv = null, srid = 4326, remarks = null,
    )
    private val placettes = (1..2).map {
        Placette("id$it", parcelle.id, "Placette $it", "CIRC", sqrt(500.0 / PI), 500.0, null)
    }

    private fun ouvrir(
        mode: ThemeMode = ThemeMode.LIGHT, echelle: Float = 1f, dialogue: @Composable () -> Unit,
    ) {
        compose.setContent {
            val config = Configuration(LocalConfiguration.current).apply {
                setLocale(Locale.FRANCE)
                fontScale = echelle
            }
            CompositionLocalProvider(
                LocalContext provides LocalContext.current.createConfigurationContext(config),
                LocalConfiguration provides config,
                LocalDensity provides Density(LocalDensity.current.density, echelle),
            ) {
                ForestryCounterTheme(themeMode = mode) {
                    PlacetteListContent(parcelle, "Lanmary", placettes, R.drawable.diagnostics_foret_perigord,
                        onBack = {}, onAdd = {}, onMap = {}, onJournal = {}, onSynthesis = {},
                        onOpen = {}, onEdit = {}, onDelete = {})
                    dialogue()
                }
            }
        }
        verifierAppels()
    }

    private fun verifierAppels(vararg attendus: String) {
        compose.runOnIdle { assertEquals(attendus.toList(), appels.toList()) }
    }

    private fun action(texte: String): SemanticsNodeInteraction {
        val bouton = compose.onNodeWithText(texte)
        if (!bouton.isDisplayed()) bouton.performScrollTo()
        return bouton.assertIsDisplayed()
    }

    @Test fun le_composant_respecte_la_condition_d_activation_et_transmet_le_nom_apres_confirmation() {
        ouvrir {
            var nom by remember { mutableStateOf("Placette 1") }
            AppMiniDialog(
                title = "Modifier la placette", icon = Icons.Default.Edit,
                onDismissRequest = { appels += "fermer" }, dismissText = "Annuler",
                confirmText = "Enregistrer", confirmEnabled = nom.isNotBlank(),
                onConfirm = { appels += "enregistrer $nom" },
            ) {
                Text("Nom")
                OutlinedTextField(nom, { nom = it }, Modifier.fillMaxWidth(),
                    singleLine = true, shape = RoundedCornerShape(12.dp))
                GeoDialogNotice { Text("Le périmètre et le plan d’échantillonnage sont conservés.") }
            }
        }
        val champ = compose.onNode(hasSetTextAction()).assertIsDisplayed().assertTextContains("Placette 1")
        action("Annuler").assertIsEnabled()
        action("Enregistrer").assertIsEnabled()
        captureCubage(compose, "dialogue-modifier-clair")
        champ.performTextReplacement("")
        action("Enregistrer").assertIsNotEnabled().performTouchInput { click() }
        verifierAppels()
        champ.performTextReplacement("Placette des hêtres")
        champ.assertTextContains("Placette des hêtres")
        verifierAppels()
        action("Enregistrer").assertIsEnabled().performClick()
        verifierAppels("enregistrer Placette des hêtres")
    }

    @Test fun la_lecture_en_sombre_propose_seulement_compris() {
        ouvrir(ThemeMode.DARK) {
            PlotAreaDialog(placettes.first().copy(rayonM = null)) { appels += "compris" }
        }
        compose.onNodeWithText("500 m²").assertIsDisplayed()
        compose.onNodeWithText("12,62 m").assertIsDisplayed()
        compose.onNodeWithText("Annuler").assertDoesNotExist()
        action("Compris").assertIsEnabled()
        captureCubage(compose, "dialogue-surface-sombre")
        action("Compris").performClick()
        verifierAppels("compris")
    }

    private fun ouvrirSuppression() {
        ouvrir {
            AppMiniDialog(
                title = "Supprimer la placette", icon = Icons.Default.Delete,
                description = "Supprimer la placette « Placette 1 » ?",
                confirmText = "Supprimer", confirmIsDestructive = true,
                dismissText = "Annuler", onDismiss = { appels += "annuler" },
                onDismissRequest = { appels += "fermer" }, onConfirm = { appels += "supprimer" },
                warning = "Toutes les tiges seront supprimées.",
            )
        }
        compose.onNodeWithText("Toutes les tiges seront supprimées.").assertIsDisplayed()
        action("Annuler").assertIsEnabled()
        action("Supprimer").assertIsEnabled()
    }

    @Test fun annuler_ne_supprime_pas_et_utilise_le_rappel_explicite() {
        ouvrirSuppression()
        captureCubage(compose, "dialogue-supprimer-clair")
        action("Annuler").performClick()
        verifierAppels("annuler")
    }

    @Test fun confirmer_la_suppression_appelle_uniquement_la_suppression() {
        ouvrirSuppression()
        action("Supprimer").performClick()
        verifierAppels("supprimer")
    }

    @Test fun sans_rappel_dedie_annuler_utilise_la_demande_de_fermeture() {
        ouvrir {
            AppMiniDialog(
                title = "Modifier la placette", dismissText = "Annuler", confirmText = "Enregistrer",
                onDismissRequest = { appels += "fermer" }, onConfirm = { appels += "enregistrer" },
            )
        }
        action("Annuler").performClick()
        verifierAppels("fermer")
    }

    @Test fun le_texte_a_160_pour_cent_defile_et_les_trois_actions_restent_accessibles() {
        ouvrir(echelle = 1.6f) {
            AppMiniDialog(
                title = "Observations de terrain", animationsEnabled = false,
                confirmText = "Enregistrer", onConfirm = { appels += "enregistrer" },
                neutralText = "Consulter", onNeutral = { appels += "consulter" },
                dismissText = "Annuler", onDismissRequest = { appels += "fermer" },
            ) {
                repeat(30) { Text("Observation ${it + 1} sur le couvert forestier.") }
                Text("Fin des observations")
            }
        }
        compose.onNodeWithText("Fin des observations").performScrollTo().assertIsDisplayed()
        action("Annuler").assertIsEnabled()
        action("Enregistrer").assertIsEnabled()
        verifierAppels()
        action("Consulter").assertIsEnabled().performClick()
        verifierAppels("consulter")
    }

    @Test fun une_placette_hexagonale_ne_recoit_pas_de_rayon_meme_si_une_ancienne_valeur_subsiste() {
        ouvrir {
            PlotAreaDialog(placettes.first().copy(type = "HEX")) { appels += "fermer" }
        }
        compose.onNodeWithText("Rayon").assertDoesNotExist()
        compose.onNodeWithText("500 m²").assertIsDisplayed()
        action("Compris").performClick()
        verifierAppels("fermer")
    }

    @Test fun le_menu_surface_ouvre_la_bonne_placette_et_referme_sans_mutation() {
        ouvrir { }
        compose.onNodeWithTag("placettes_menu_id2").performClick()
        compose.onNodeWithTag("placettes_surface").performClick()
        compose.onNodeWithText("12,62 m").assertIsDisplayed()
        action("Compris").performClick()
        compose.onNodeWithText("Compris").assertDoesNotExist()
        verifierAppels()
    }

    @Test fun le_releve_actif_bloque_la_suppression_et_autorise_le_retour() {
        ouvrir(ThemeMode.DARK) {
            PlacetteDeleteDialog(
                name = "Placette 2", hasActiveSurvey = true, canDelete = false, busy = false,
                onDismiss = { appels += "annuler" }, onConfirm = { appels += "effacer" },
            )
        }
        action("Supprimer").assertIsNotEnabled().performTouchInput { click() }
        verifierAppels()
        compose.onNodeWithText("Clôturez le relevé en cours", substring = true).assertIsDisplayed()
        captureCubage(compose, "dialogue-releve-bloque")
        action("Annuler").assertIsEnabled().performClick()
        verifierAppels("annuler")
    }

    @Test fun le_retrait_d_une_carte_indisponible_ne_peut_pas_etre_valide() {
        ouvrir {
            OfflinePackRemovalSheet(
                removals = listOf(OfflinePackRemoval("test", "region", "empreinte", "READY", null)),
                packs = emptyList(), onConfirm = { appels += "retirer" }, onDismiss = { appels += "retour" },
            )
        }
        compose.onNodeWithTag("offline_removal_confirm").assertIsDisplayed().assertIsNotEnabled()
        compose.onNodeWithText("Contenu indisponible", substring = true).assertIsDisplayed()
        captureCubage(compose, "dialogue-carte-bloquee")
        compose.onNodeWithTag("offline_removal_cancel").assertIsEnabled().performClick()
        verifierAppels("retour")
    }

    @Test fun les_actions_de_hauteur_restent_distinctes_quand_le_texte_est_agrandi() {
        ouvrir(ThemeMode.LIGHT, echelle = 1.3f) {
            SurveyMissingHeightsDialog(
                "Chêne sessile", "", listOf(25, 30, 35),
                onDismiss = { appels += "retour" }, onConfigure = { appels += "configurer" },
                onMeasure = { appels += "mesurer" }, onSnooze = { appels += "reporter" },
                onSkip = { appels += "ignorer" },
            )
        }
        action("Ignorer pour le moment").assertIsEnabled()
        action("Configurer les hauteurs").assertIsEnabled()
        captureCubage(compose, "dialogue-hauteurs")
        action("Configurer les hauteurs").performClick()
        verifierAppels("configurer")
    }

    @Test fun une_fenetre_tres_basse_ne_masque_pas_la_saisie_ni_sa_confirmation() {
        ouvrir {
            GeoContextDialog(
                kind = GeoDialogKind.EDIT,
                modifier = Modifier.heightIn(max = 136.dp),
                onDismissRequest = { appels += "fermer" },
                title = { Text("Nom du relevé") },
                text = { OutlinedTextField("Lanmary", {}, Modifier.fillMaxWidth()) },
                confirmButton = { GeoDialogConfirmButton({ appels += "valider" }) { Text("Valider") } },
            )
        }
        compose.onNode(hasSetTextAction()).performScrollTo().assertIsDisplayed()
        action("Valider").performClick()
        verifierAppels("valider")
    }

    @Test fun une_liste_defilante_et_une_action_conditionnelle_vide_restent_praticables() {
        ouvrir {
            GeoContextDialog(
                kind = GeoDialogKind.INFO,
                bodyOwnsScroll = true,
                onDismissRequest = { appels += "fermer" },
                title = { Text("Liste des sources") },
                text = { LazyColumn(Modifier.testTag("sources_test")) { items(80) { Text("Source $it") } } },
                confirmButton = {},
                dismissButton = { GeoDialogDismissButton({ appels += "retour" }) { Text("Fermer") } },
            )
        }
        compose.onNodeWithTag("sources_test").performScrollToIndex(79)
        compose.onNodeWithText("Source 79").assertIsDisplayed()
        action("Fermer").performClick()
        verifierAppels("retour")
    }
}
