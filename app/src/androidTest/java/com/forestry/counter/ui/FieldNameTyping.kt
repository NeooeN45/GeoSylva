package com.forestry.counter.ui

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.app.UiAutomation
import android.graphics.Rect
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.test.platform.app.InstrumentationRegistry

/**
 * Une seule prise de focus. Chaque lettre est saisie sur le clavier Android
 * et vérifiée avant la suivante, y compris au retrait du message de validation.
 * Aucun remplacement de texte, renvoi de touche ou clic de récupération.
 */
internal fun ComposeContentTestRule.saisirSansReprendreLeFocus(
    activity: Activity,
    input: SemanticsNodeInteraction,
    text: String
) {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val systeme = instrumentation.uiAutomation
    val options = systeme.serviceInfo.flags
    val physique = InstrumentationRegistry.getArguments().getString("modeClavier") == "physique"
    try {
        if (!physique) {
            systeme.serviceInfo = systeme.serviceInfo.apply {
                flags = options or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
                    AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
            }
        }
        systeme.waitForIdle(400L, 8_000L)
        input.assertIsFocused()
        text.forEachIndexed { index, lettre ->
            check(runOnIdle { activity.hasWindowFocus() }) { "Fenêtre inactive à la frappe ${index + 1}" }
            if (physique) {
                instrumentation.sendStringSync(lettre.toString())
            } else {
                systeme.saisirSurClavier(lettre)
            }
            val attendu = text.take(index + 1)
            try {
                waitUntil(3_000L) { input.texteSaisi() == attendu }
            } catch (e: ComposeTimeoutException) {
                throw AssertionError("Frappe ${index + 1}, attendu « $attendu », reçu « ${input.texteSaisi()} »", e)
            }
            input.assertIsFocused()
        }
    } finally {
        if (!physique) systeme.serviceInfo = systeme.serviceInfo.apply { flags = options }
    }
}

private fun SemanticsNodeInteraction.texteSaisi() =
    fetchSemanticsNode().config[SemanticsProperties.EditableText].text

private data class Touche(val nom: String, val zone: Rect)

/** Rechercher dans la fenêtre du clavier uniquement. La position des lettres dépend de la langue. */
private fun UiAutomation.attendreTouche(nom: String, accepte: (String, String) -> Boolean): Touche {
    val fin = SystemClock.uptimeMillis() + 5_000L
    do {
        val racine = windows.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }?.root
        if (racine != null) {
            fun trouver(noeud: AccessibilityNodeInfo): Touche? {
                val texte = (noeud.contentDescription ?: noeud.text)?.toString().orEmpty()
                val identifiant = noeud.viewIdResourceName.orEmpty().substringAfterLast('/')
                if (noeud.isVisibleToUser && noeud.isEnabled && noeud.isClickable && accepte(texte, identifiant)) {
                    val zone = Rect().also(noeud::getBoundsInScreen)
                    if (!zone.isEmpty) return Touche(texte, zone)
                }
                for (i in 0 until noeud.childCount) {
                    val enfant = noeud.getChild(i) ?: continue
                    trouver(enfant)?.let { return it }
                }
                return null
            }
            trouver(racine)?.let { return it }
        }
        SystemClock.sleep(50L)
    } while (SystemClock.uptimeMillis() < fin)
    error("Touche « $nom » introuvable sur le clavier Android visible")
}

private fun UiAutomation.saisirSurClavier(lettre: Char) {
    if (lettre == ' ') {
        toucher(attendreTouche("Espace") { texte, id ->
            id == "key_pos_space" || texte.lowercase() in setOf("espace", "space", " ")
        })
        return
    }
    val cible = lettre.toString()
    val touche = attendreTouche(cible) { texte, _ -> texte.equals(cible, ignoreCase = true) }
    if (touche.nom == cible) {
        toucher(touche)
    } else {
        toucher(attendreTouche("Majuscule") { texte, id ->
            id == "key_pos_shift" || texte.startsWith("Shift") || texte.startsWith("Maj")
        })
        toucher(attendreTouche(cible) { texte, _ -> texte == cible })
    }
}

private fun UiAutomation.toucher(touche: Touche) {
    val debut = SystemClock.uptimeMillis()
    for (action in intArrayOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
        val evenement = MotionEvent.obtain(debut, SystemClock.uptimeMillis(), action,
            touche.zone.exactCenterX(), touche.zone.exactCenterY(), 0)
        try {
            evenement.source = InputDevice.SOURCE_TOUCHSCREEN
            check(injectInputEvent(evenement, true)) { "Android a refusé la touche « ${touche.nom} »" }
        } finally {
            evenement.recycle()
        }
    }
}
