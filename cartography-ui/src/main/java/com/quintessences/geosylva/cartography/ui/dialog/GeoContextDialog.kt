package com.quintessences.geosylva.cartography.ui.dialog

import android.os.Build
import android.view.ViewTreeObserver
import android.view.WindowManager.LayoutParams
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider

/** Le rôle vient de l'action métier, indépendamment de sa traduction. */
enum class GeoDialogKind { EDIT, INFO, SENSITIVE }

private val LocalKind = staticCompositionLocalOf { GeoDialogKind.INFO }
private val dark: Boolean
    @Composable get() = MaterialTheme.colorScheme.surface.luminance() < 0.35f
private val ink: Color
    @Composable get() = if (dark) Color(0xFFF5F6F2) else Color(0xFF17211A)
private val green: Color
    @Composable get() = if (dark) Color(0xFFBAEBC5) else Color(0xFF124E30)
private val brick: Color
    @Composable get() = if (dark) Color(0xFFFFB49A) else Color(0xFF9B351C)

@Composable
private fun tint(sensitive: Boolean): Color = if (sensitive) {
    if (dark) Color(0xFF503229) else Color(0xFFFCE4D5)
} else {
    if (dark) Color(0xFF2E4438) else Color(0xFFE4EDE0)
}

/**
 * Cadre commun aux fenêtres courtes de GeoSylva et des cartes.
 * Les listes paresseuses et les formulaires déjà défilants reçoivent une hauteur finie.
 * Les actions restent visibles. Si le clavier laisse très peu de place, le cadre entier défile.
 */
@Composable
fun GeoContextDialog(
    kind: GeoDialogKind,
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    bodyOwnsScroll: Boolean = false,
) {
    val hostBars = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false,
        ),
    ) {
        GeoDialogViewport(hostBars, onDismissRequest) {
            CompositionLocalProvider(LocalKind provides kind) {
                MaterialTheme(shapes = MaterialTheme.shapes.copy(extraSmall = RoundedCornerShape(10.dp))) {
                    BoxWithConstraints(
                        modifier
                            .widthIn(max = 544.dp).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        val compact = maxHeight < 430.dp
                        val short = maxHeight < 280.dp
                        val frameScroll = rememberScrollState()
                        val titleScroll = rememberScrollState()
                        val actionScroll = rememberScrollState()
                        val bodyScroll = rememberScrollState()
                        val side = if (maxWidth < 346.dp || compact) 16.dp else 22.dp
                        val gap = if (compact) 8.dp else 16.dp
                        val titleBounds = if (short) Modifier else
                            Modifier.heightIn(max = maxHeight * 0.28f).verticalScroll(titleScroll)
                        val actionBounds = if (short) Modifier else
                            Modifier.heightIn(max = maxHeight * 0.43f).verticalScroll(actionScroll)
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(if (compact) 20.dp else 26.dp),
                            color = if (dark) Color(0xFF242726) else Color(0xFFFCFBF6),
                            contentColor = ink,
                            shadowElevation = 10.dp,
                        ) {
                            Column(
                                Modifier.then(if (short) Modifier.verticalScroll(frameScroll) else Modifier)
                                    .padding(horizontal = side, vertical = gap)
                            ) {
                                if (title != null || icon != null) {
                                    Row(
                                        Modifier.fillMaxWidth().then(titleBounds).semantics { heading() },
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    ) {
                                        DialogBadge(kind, compact, icon)
                                        ProvideTextStyle(MaterialTheme.typography.titleLarge.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = MaterialTheme.typography.titleLarge.fontSize * 0.92f,
                                        )) { title?.invoke() }
                                    }
                                    HorizontalDivider(Modifier.padding(top = gap), color = ink.copy(alpha = 0.23f))
                                }
                                if (text != null) {
                                    val bounds = when {
                                        short && bodyOwnsScroll -> Modifier.heightIn(max = 280.dp)
                                        short -> Modifier
                                        else -> Modifier.weight(1f, fill = false)
                                    }
                                    Box(
                                        bounds.fillMaxWidth().padding(vertical = gap)
                                            .then(if (bodyOwnsScroll || short) Modifier else Modifier.verticalScroll(bodyScroll))
                                    ) {
                                        ProvideTextStyle(MaterialTheme.typography.bodyLarge, text)
                                    }
                                } else {
                                    Spacer(Modifier.height(gap))
                                }
                                DialogActions(Modifier.fillMaxWidth().then(actionBounds)) {
                                    dismissButton?.invoke()
                                    confirmButton()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * La fenêtre Compose peut réactiver le déplacement automatique après une recomposition.
 * À partir d’Android 11, nous réservons nous-mêmes la place du clavier. Éviter qu’Android
 * déplace en plus le titre derrière la barre d’état au premier appui sur le dernier champ.
 * Seule la fenêtre temporaire du dialogue est concernée.
 */
@Composable
private fun AlignDialogWindow() {
    val view = LocalView.current
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
    DisposableEffect(view) {
        val window = (view.parent as? DialogWindowProvider)?.window
        fun align() {
            if (window == null) return
            val attributes = window.attributes
            val mode = dialogSoftInputMode(attributes.softInputMode)
            if (attributes.fitInsetsTypes != 0 || attributes.softInputMode != mode) {
                attributes.fitInsetsTypes = 0
                attributes.softInputMode = mode
                window.attributes = attributes
            }
        }
        align()
        val beforeDraw = ViewTreeObserver.OnPreDrawListener { align(); true }
        view.viewTreeObserver.addOnPreDrawListener(beforeDraw)
        onDispose {
            if (view.viewTreeObserver.isAlive) view.viewTreeObserver.removeOnPreDrawListener(beforeDraw)
        }
    }
}

/** Remplace uniquement les bits d’ajustement. La visibilité du clavier et la navigation restent intactes. */
internal fun dialogSoftInputMode(current: Int): Int {
    val otherFlags = current and LayoutParams.SOFT_INPUT_MASK_ADJUST.inv()
    return otherFlags or LayoutParams.SOFT_INPUT_ADJUST_NOTHING
}

/** Réserver la plus grande emprise des barres système et du clavier pendant sa transition. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GeoDialogViewport(
    hostBars: WindowInsets,
    onDismissRequest: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    AlignDialogWindow()
    val dismiss by rememberUpdatedState(onDismissRequest)
    val view = LocalView.current
    val density = LocalDensity.current
    var top by remember { mutableIntStateOf(0) }
    val target = WindowInsets.imeAnimationTarget
    val keyboard = WindowInsets.isImeVisible || target.getBottom(density) > 0
    val clearance = if (keyboard && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        with(density) { top.toDp() } + 8.dp
    } else 0.dp
    Box(Modifier.fillMaxSize().onGloballyPositioned {
        val location = IntArray(2)
        view.getLocationOnScreen(location)
        top = location[1].coerceAtLeast(0)
    }) {
        if (onDismissRequest != null) {
            Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { dismiss?.invoke() } })
        }
        Box(
            modifier = Modifier.fillMaxSize().windowInsetsPadding(hostBars.union(WindowInsets.safeDrawing).union(target))
                .padding(bottom = clearance),
            contentAlignment = Alignment.Center,
        ) { content() }
    }
}

@Composable
private fun DialogBadge(kind: GeoDialogKind, compact: Boolean, icon: (@Composable () -> Unit)?) {
    val sensitive = kind == GeoDialogKind.SENSITIVE
    Surface(
        modifier = Modifier.size(if (compact) 38.dp else 48.dp),
        shape = RoundedCornerShape(14.dp),
        color = if (sensitive) tint(true) else if (dark) Color(0xFF304F3B) else Color(0xFFD3E8D3),
        contentColor = if (sensitive) brick else green,
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (icon != null) icon()
            else Icon(
                when (kind) {
                    GeoDialogKind.EDIT -> Icons.Filled.Edit
                    GeoDialogKind.INFO -> Icons.Outlined.Info
                    GeoDialogKind.SENSITIVE -> Icons.Outlined.WarningAmber
                },
                contentDescription = null, modifier = Modifier.size(28.dp),
            )
        }
    }
}

/** Mesurer les libellés traduits évite aussi de réserver une colonne à une action conditionnelle absente. */
@Composable
private fun DialogActions(modifier: Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { children, constraints ->
        val width = constraints.maxWidth
        val gap = 10.dp.roundToPx()
        val half = (width - gap).coerceAtLeast(0) / 2
        val inline = children.size == 2 && children.all { it.maxIntrinsicWidth(Constraints.Infinity) <= half }
        val slots = children.map { it.measure(Constraints.fixedWidth(if (inline) half else width)) }
        val height = if (inline) slots.maxOf { it.height }
            else slots.sumOf { it.height } + gap * (slots.size - 1).coerceAtLeast(0)
        layout(width, height) {
            var top = 0
            slots.forEachIndexed { index, placeable ->
                if (inline) placeable.placeRelative(index * (half + gap), (height - placeable.height) / 2)
                else {
                    placeable.placeRelative(0, top)
                    top += placeable.height + gap
                }
            }
        }
    }
}

@Composable
fun GeoDialogConfirmButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val accent = if (LocalKind.current == GeoDialogKind.SENSITIVE) brick else green
    Button(
        onClick = onClick, modifier = modifier.heightIn(min = 52.dp), enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = accent,
            contentColor = if (dark) Color(0xFF102016) else Color.White,
            disabledContainerColor = ink.copy(alpha = 0.11f),
            disabledContentColor = ink.copy(alpha = 0.55f),
        )
    ) { DialogActionLabel(content) }
}

@Composable
fun GeoDialogDismissButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    color: Color? = null, content: @Composable RowScope.() -> Unit,
) {
    val accent = color ?: green
    OutlinedButton(
        onClick = onClick, modifier = modifier.heightIn(min = 52.dp), enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = if (enabled) 0.78f else 0.25f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
    ) { DialogActionLabel(content) }
}

@Composable
private fun DialogActionLabel(content: @Composable RowScope.() -> Unit) {
    // Un libellé court doit centrer ses glyphes dans sa propre largeur.
    // Pour les libellés longs, la largeur disponible reste la limite de retour à la ligne.
    ProvideTextStyle(MaterialTheme.typography.titleMedium.copy(
        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
    )) {
        Row(
            modifier = Modifier.width(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

@Composable
fun GeoDialogInset(sensitive: Boolean = false, content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
        color = tint(sensitive), contentColor = ink,
    ) { Box(Modifier.padding(12.dp)) { content() } }
}

@Composable
fun GeoDialogNotice(sensitive: Boolean = false, content: @Composable () -> Unit) {
    GeoDialogInset(sensitive) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (sensitive) Icons.Outlined.WarningAmber else Icons.Outlined.Info,
                contentDescription = null, tint = if (sensitive) brick else green,
            )
            ProvideTextStyle(MaterialTheme.typography.bodyMedium, content)
        }
    }
}
