package com.forestry.counter.presentation.screens.forestry

import android.app.Activity
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import coil.compose.AsyncImage
import com.forestry.counter.domain.calculation.*
import com.forestry.counter.domain.model.SurveyPurpose
import java.util.Locale

internal data class BalanceColors(
    val paper: Color, val ink: Color, val muted: Color, val edge: Color, val green: Color, val onGreen: Color,
    val pale: Color, val faint: Color, val amber: Color, val oak: Color, val pine: Color, val water: Color,
)
private val day = BalanceColors(
    Color.White, Color(0xFF14291E), Color(0xFF4B5E53), Color(0xFFD7DFD6), Color(0xFF124C35), Color.White,
    Color(0xFFEAF1E4), Color(0xFFF5F7F2), Color(0xFF994411), Color(0xFF517426), Color(0xFF0E5959), Color(0xFFE5EFEF),
)
private val night = BalanceColors(
    Color(0xFF111C17), Color(0xFFF0F3EC), Color(0xFFBBCABF), Color(0xFF394A40), Color(0xFFA7DFB4), Color(0xFF0C2919),
    Color(0xFF213629), Color(0xFF192720), Color(0xFFFFC08B), Color(0xFFABCE83), Color(0xFF78C7CA), Color(0xFF1E383A),
)

internal val balanceColors: BalanceColors
    @Composable get() = if (cubageLight) day else night

internal val balanceCompact: Boolean
    @Composable get() = LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale < 346

/** En deçà de cette largeur, trois colonnes coupent les mots « Trituration » et « Simulation ». */
internal val saleStacked: Boolean
    @Composable get() = LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale < 265

internal fun balanceNumber(value: Double, decimals: Int = 3) =
    String.format(Locale.FRANCE, "%.${decimals}f", value)
internal fun percent(value: Double) = balanceNumber(value, 1) + " %"
internal fun FamilyTariff.fullTitle() = "${series.label} n° $number"
internal fun FamilyTariff.shortTitle() = if (series == SchaefferSeries.RAPID) "Rapide n° $number" else "Lent n° $number"

@Composable
internal fun BalanceHeading(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.semantics { heading() }, color = balanceColors.ink, fontWeight = FontWeight.Bold,
        fontSize = 19.sp, letterSpacing = (-.3).sp, lineHeight = 24.sp)
}

@Composable
internal fun BalanceNote(text: String, modifier: Modifier = Modifier, warning: Boolean = false) {
    Text(text, modifier, fontSize = 14.sp, lineHeight = 19.sp, letterSpacing = 0.sp,
        color = if (warning) balanceColors.amber else balanceColors.muted)
}

@Composable
internal fun BalanceLabel(text: String, modifier: Modifier = Modifier, color: Color = balanceColors.ink) {
    Text(text, modifier, color = color, fontSize = 16.sp, lineHeight = 20.sp,
        letterSpacing = (-.1).sp, fontWeight = FontWeight.Bold)
}

@Composable
internal fun BalanceAction(
    title: String, tag: String, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit,
) {
    val c = balanceColors
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag(tag), enabled = enabled,
        shape = RoundedCornerShape(15.dp),
        colors = ButtonDefaults.buttonColors(containerColor = c.green, contentColor = c.onGreen,
            disabledContainerColor = c.edge, disabledContentColor = c.muted)) {
        Icon(icon, null, Modifier.size(21.dp))
        Spacer(Modifier.width(10.dp))
        Text(title, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold,
            letterSpacing = 0.sp, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun BalanceRow(
    title: String, icon: ImageVector, tag: String, detail: String? = null,
    enabled: Boolean = true, selected: Boolean? = null, value: String? = null, onClick: () -> Unit,
) {
    val c = balanceColors
    val shape = RoundedCornerShape(15.dp)
    val below = value != null && balanceCompact
    val action = if (selected == null) Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        else Modifier.selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(shape)
        .background(if (selected == true) c.pale else c.faint)
        .border(1.dp, if (selected == true) c.green else c.edge, shape).testTag(tag)
        .then(action)
        .padding(horizontal = 13.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, Modifier.size(22.dp), tint = c.green)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BalanceLabel(title)
            if (!detail.isNullOrBlank()) BalanceNote(detail)
            if (value != null && below) BalanceLabel(value, color = c.green)
        }
        if (value != null && !below) BalanceLabel(value, color = c.green)
        if (selected == null) Icon(Icons.Default.ChevronRight, null, Modifier.size(21.dp), tint = c.green)
    }
}

@Composable
internal fun BalanceSegment(
    items: List<String>, index: Int, tag: String, expanded: Boolean = false, selected: (Int) -> Unit,
) {
    val c = balanceColors
    Box(Modifier.selectableGroup()) {
        Box(Modifier.matchParentSize().padding(vertical = 3.dp).clip(CircleShape)
            .background(c.faint).border(1.dp, c.edge, CircleShape))
        Row(Modifier.padding(horizontal = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            items.forEachIndexed { i, label ->
                val active = index == i
                val size = if (expanded) Modifier.weight(1f) else Modifier
                Box(size.testTag("${tag}_$i").selectable(active, role = Role.RadioButton) { selected(i) }
                    .widthIn(min = 55.dp).heightIn(min = 48.dp).padding(vertical = 6.dp)
                    .clip(CircleShape).background(if (active) c.green else Color.Transparent)
                    .padding(horizontal = 11.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center) {
                    Text(label, color = if (active) c.onGreen else c.ink, fontSize = 14.sp, lineHeight = 17.sp,
                        fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
internal fun BalanceBanner(parcel: String, plot: String, purpose: SurveyPurpose, sale: Boolean = false, open: () -> Unit) {
    val compact = LocalConfiguration.current.screenHeightDp < 730
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(Color(0xFF344937))
        .testTag("balance_banner").clickable(role = Role.Button, onClickLabel = "Consulter la fiche", onClick = open)) {
        val aspect = if (compact) 4.2f else 3.14f
        Spacer(Modifier.fillMaxWidth().aspectRatio(aspect))
        AsyncImage("file:///android_asset/syntheses/bandeaux.png", null, Modifier.matchParentSize(),
            alignment = if (purpose == SurveyPurpose.MARKING) Alignment.BottomCenter else Alignment.TopCenter,
            contentScale = ContentScale.Crop)
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
            0f to Color(0xDB061B0E), .53f to Color(0x74081910), 1f to Color.Transparent)))
        if (sale && !balanceCompact) {
            Row(Modifier.align(Alignment.BottomEnd).padding(10.dp).background(Color(0xD91B3326), CircleShape)
                .padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).background(Color(0xFFFFB75D), CircleShape))
                Text("  À couper", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp)
            }
        }
        Column(Modifier.align(Alignment.BottomStart).padding(end = if (sale && !balanceCompact) 107.dp else 0.dp)
            .padding(horizontal = 15.dp, vertical = if (compact) 8.dp else 13.dp)) {
            Text(parcel, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 25.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis, letterSpacing = (-.25).sp)
            Text(plot, color = Color.White, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Au retour d’une fenêtre de saisie, reprendre le contraste du bilan dès le retour du focus. */
@Composable
internal fun BalanceSystemBars() {
    val view = LocalView.current
    val window = (view.context as? Activity)?.window ?: return
    val focused = LocalWindowInfo.current.isWindowFocused
    val light = cubageLight
    val bars = remember(window, view) { WindowCompat.getInsetsController(window, view) }
    DisposableEffect(bars) {
        val navigation = bars.isAppearanceLightNavigationBars
        onDispose { bars.isAppearanceLightNavigationBars = navigation }
    }
    // Le thème principal gère la barre d’état hors de cette page.
    if (focused) SideEffect {
        bars.isAppearanceLightStatusBars = light
        bars.isAppearanceLightNavigationBars = light
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BalanceSheet(
    title: String, dismiss: () -> Unit, footer: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = balanceColors
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // La fenêtre Android peut reprendre la langue du système. Les libellés et les
    // pluriels du panneau doivent reprendre celle de la synthèse qui l’a ouvert.
    val source = LocalContext.current
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = sheet, containerColor = c.paper, contentColor = c.ink,
        scrimColor = if (cubageLight) Color(0x40112417) else Color(0x52000000),
        modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top)),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), dragHandle = null) {
        CubageWindow()
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.padding(top = 9.dp, bottom = 5.dp).size(40.dp, 4.dp).background(c.edge, CircleShape))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (leading != null) { leading(); Spacer(Modifier.width(10.dp)) }
                BalanceHeading(title, Modifier.weight(1f))
                IconButton(dismiss, Modifier.size(48.dp).testTag("balance_dismiss")) { Icon(Icons.Default.Close, "Fermer") }
            }
            Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                CompositionLocalProvider(LocalContext provides source) { content() }
            }
            if (footer != null) {
                Spacer(Modifier.height(6.dp))
                footer()
            }
        }
    }
}
