package com.forestry.counter.presentation.screens.field

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.forestry.counter.R
import com.forestry.counter.presentation.screens.forestry.CubageWindow
import com.quintessences.geosylva.cartography.ui.dialog.GeoContextDialog
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogConfirmButton
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogKind
import java.math.BigDecimal

internal fun BigDecimal.cubicNumber(): String = stripTrailingZeros().let {
    it.setScale(maxOf(3, it.scale())).toPlainString().replace('.', ',')
}

internal fun BigDecimal.cubicLabel() = cubicNumber() + " m³"

@Composable
internal fun timberLight() = MaterialTheme.colorScheme.surface.luminance() > .5f

@Composable
internal fun timberInk() = if (timberLight()) Color(0xFF005742) else MaterialTheme.colorScheme.primary

@Composable
internal fun TimberCard(content: @Composable ColumnScope.() -> Unit) {
    val palette = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, palette.outline.copy(.43f)),
        color = if (timberLight()) Color.White else palette.surfaceContainer) {
        Column(content = content)
    }
}

@Composable
internal fun TimberAction(label: String, tag: String, enabled: Boolean, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag(tag), enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = timberInk())) {
        Text(label, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f, fill = false))
        Icon(Icons.Default.ChevronRight, null, Modifier.padding(start = 4.dp))
    }
}

@Composable
internal fun TimberHeading(text: String, badge: String? = null, warm: Boolean = false) {
    val palette = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().heightIn(min = 42.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), fontSize = 19.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold,
            color = timberInk())
        if (badge != null) {
            val bg = if (!timberLight()) palette.surfaceVariant else if (warm) Color(0xFFFFE6B2) else Color(0xFFC9EBFF)
            val fg = if (!timberLight()) palette.onSurfaceVariant else if (warm) Color(0xFF803600) else Color(0xFF00508A)
            Text(badge, Modifier.widthIn(max = 132.dp).background(bg, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp), color = fg, fontSize = 14.sp,
                lineHeight = 17.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun TimberPage(
    manager: Boolean, location: String, subtitle: String, back: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = MaterialTheme.colorScheme
    val accent = timberInk()
    val light = timberLight()
    val tint = if (light) Color(0xFFE7F3E7) else palette.surfaceContainerHigh
    val title = stringResource(if (manager) R.string.dispatch_track else R.string.dispatch_sale)
    var help by remember { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize(), color = if (light) Color(0xFFFFFEFC) else palette.surface) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 640.dp).fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp).padding(bottom = 16.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 80.dp).padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    IconButton(back, Modifier.testTag("dispatch_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), tint = accent)
                    }
                    Column(Modifier.weight(1f).padding(start = 3.dp)) {
                        Text(stringResource(if (manager) R.string.dispatch_manager else R.string.dispatch_technician),
                            color = accent, fontSize = 16.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold)
                        Text(title, fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)
                    }
                    IconButton({ help = true }) {
                        Icon(Icons.AutoMirrored.Outlined.HelpOutline, stringResource(R.string.dispatch_open_help), tint = accent)
                    }
                }
                Box(Modifier.fillMaxWidth().heightIn(min = 94.dp).clip(RoundedCornerShape(15.dp)),
                    contentAlignment = Alignment.CenterStart) {
                    Image(painterResource(if (manager) R.drawable.chantier_grumes else R.drawable.cubage_sous_bois),
                        null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                    Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
                        0f to tint, .47f to tint, .61f to tint.copy(.92f), .8f to tint.copy(0f))))
                    Column(Modifier.fillMaxWidth(.65f).padding(start = 14.dp, top = 12.dp, bottom = 12.dp)) {
                        Text(location, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
                        Text(subtitle, fontSize = 19.sp, lineHeight = 23.sp, color = accent, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(9.dp))
                content()
            }
        }
        if (help) GeoContextDialog(
            kind = GeoDialogKind.INFO,
            onDismissRequest = { help = false }, title = { Text(title) },
            text = { Text(stringResource(if (manager) R.string.dispatch_track_help else R.string.dispatch_sale_help)) },
            confirmButton = { GeoDialogConfirmButton({ help = false }) { Text(stringResource(R.string.close)) } })
    }
}

@Composable
internal fun TimberOverlay(onClose: () -> Unit, panel: Boolean = false, content: @Composable () -> Unit) {
    val host = WindowInsets.safeDrawing
    Dialog(onDismissRequest = onClose, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        CubageWindow()
        val background = if (panel) Color.Transparent else MaterialTheme.colorScheme.surface
        Box(Modifier.fillMaxSize().background(background).windowInsetsPadding(host.union(WindowInsets.safeDrawing))) {
            content()
        }
    }
}

@Composable
internal fun dispatchPlot(name: String): String =
    if (name.isNotBlank() && name.all { it.isDigit() }) stringResource(R.string.plot_default_prefix) + " " + name else name
