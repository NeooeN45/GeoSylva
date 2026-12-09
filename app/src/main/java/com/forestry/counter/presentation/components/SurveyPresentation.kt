package com.forestry.counter.presentation.components

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.forestry.counter.R
import com.forestry.counter.domain.model.SurveyPurpose

internal enum class SurveyTone(val light: Pair<Color, Color>, val dark: Pair<Color, Color>) {
    FOREST(Color(0xFFE3EFE5) to Color(0xFF285942), Color(0xFF303E35) to Color(0xFFCBDDCE)),
    INVENTORY(Color(0xFFE7F2EF) to Color(0xFF315D5A), Color(0xFF333E38) to Color(0xFFCBDDCE)),
    AMBER(Color(0xFFF5EBD9) to Color(0xFF734F20), Color(0xFF373B36) to Color(0xFFDBDCD7)),
    PROTOCOL(Color(0xFFEAF0F3) to Color(0xFF475E70), Color(0xFF323C36) to Color(0xFFD0DCD2)),
    DANGER(Color(0xFFF7E6E5) to Color(0xFF972E32), Color(0xFF493034) to Color(0xFFFFC2BF)),
}

@Composable
internal fun SurveyTone.colors(): Pair<Color, Color> =
    if (MaterialTheme.colorScheme.surface.luminance() < 0.4f) dark else light

internal val SurveyPurpose?.visualTone: SurveyTone
    get() = when (this) {
        SurveyPurpose.INVENTORY -> SurveyTone.INVENTORY
        SurveyPurpose.MARKING -> SurveyTone.AMBER
        else -> SurveyTone.FOREST
    }

internal val SurveyPurpose?.visualIcon: ImageVector
    get() = when (this) {
        SurveyPurpose.INVENTORY -> Icons.Outlined.Assignment
        SurveyPurpose.MARKING -> Icons.Outlined.Label
        else -> Icons.Outlined.Description
    }

internal val SurveyPurpose?.labelResource: Int
    get() = when (this) {
        SurveyPurpose.INVENTORY -> R.string.survey_preparation_inventory
        SurveyPurpose.MARKING -> R.string.survey_preparation_marking
        SurveyPurpose.COMBINED -> R.string.survey_preparation_combined
        null -> R.string.survey_history_unspecified_purpose
    }

@Composable
internal fun SurveyBadge(icon: ImageVector, tone: SurveyTone, modifier: Modifier = Modifier) {
    val (container, foreground) = tone.colors()
    Surface(modifier.size(40.dp), shape = RoundedCornerShape(11.dp), color = container, contentColor = foreground) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(21.dp))
        }
    }
}

/** Panneau de relevé à corps défilant et commandes accessibles quand le clavier est visible. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SurveyDialogPanel(
    title: String,
    icon: ImageVector,
    onDismiss: () -> Unit,
    busy: Boolean = false,
    subtitle: String? = null,
    tone: SurveyTone = SurveyTone.FOREST,
    actions: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dismiss by rememberUpdatedState(onDismiss)
    val panelMaxHeight = LocalConfiguration.current.screenHeightDp.dp * 0.88f
    Dialog(
        onDismissRequest = onDismiss,
        // Le même réglage conserve le redimensionnement avec le clavier avant Android 12.
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = !busy,
            dismissOnClickOutside = false, decorFitsSystemWindows = false),
    ) {
        val view = LocalView.current
        val density = LocalDensity.current
        var windowTop by remember { mutableIntStateOf(0) }
        val keyboardTarget = WindowInsets.imeAnimationTarget
        val keyboardVisible = WindowInsets.isImeVisible || keyboardTarget.getBottom(density) > 0
        val keyboardClearance = if (keyboardVisible && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            with(density) { windowTop.toDp() } + 8.dp
        } else 0.dp
        Box(Modifier.fillMaxSize().onGloballyPositioned {
            val location = IntArray(2)
            view.getLocationOnScreen(location)
            windowTop = location[1].coerceAtLeast(0)
        }) {
            if (!busy) Box(Modifier.matchParentSize().pointerInput(Unit) {
                detectTapGestures { dismiss() }
            })
            // Réserve la cible du clavier pendant la transition entre les claviers.
            // Sur Android 12+, la fenêtre peut être décalée de la barre d’état sans être redimensionnée.
            Box(
                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.union(keyboardTarget))
                    .padding(bottom = keyboardClearance),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 20.dp).widthIn(max = 420.dp)
                        .heightIn(max = panelMaxHeight)
                        .fillMaxWidth().testTag("survey_dialog_panel"),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shadowElevation = 12.dp,
                ) {
                    SurveyDialogContent(title, subtitle, icon, tone, actions, content)
                }
            }
        }
    }
}

@Composable
private fun SurveyDialogContent(
    title: String,
    subtitle: String?,
    icon: ImageVector,
    tone: SurveyTone,
    actions: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Column(
            Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SurveyBadge(icon, tone)
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                    subtitle?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
            content()
        }
        HorizontalDivider()
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp), content = actions)
    }
}
