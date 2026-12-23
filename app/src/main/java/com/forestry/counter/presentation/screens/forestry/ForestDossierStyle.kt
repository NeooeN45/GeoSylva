package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.domain.model.*
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import com.forestry.counter.R

internal class ForestInk(dark: Boolean) {
    val page = if (dark) Color(0xff101b16) else Color(0xfff4f6f1)
    val card = if (dark) Color(0xff1d2923) else Color.White
    val ink = if (dark) Color(0xfff0f5ef) else Color(0xff172a22)
    val muted = if (dark) Color(0xffbacac0) else Color(0xff52645a)
    val line = if (dark) Color(0xff36463b) else Color(0xffdce4db)
    val button = if (dark) Color(0xff9adec1) else Color(0xff15583a)
    val onButton = if (dark) Color(0xff0a3623) else Color.White
    val quiet = if (dark) Color(0xff23352b) else Color(0xffecf2e9)
    val green = Tone(if (dark) Color(0xffa4deb6) else Color(0xff14633f), if (dark) Color(0xff274235) else Color(0xffe1f1e4))
    val blue = Tone(if (dark) Color(0xff9cccf4) else Color(0xff225982), if (dark) Color(0xff253b4c) else Color(0xffe4effa))
    val gold = Tone(if (dark) Color(0xfff2c487) else Color(0xff965513), if (dark) Color(0xff413527) else Color(0xfffbeed3))
    val red = Tone(if (dark) Color(0xffffb3a5) else Color(0xffa43120), if (dark) Color(0xff4a2926) else Color(0xffffebe4))
}

internal data class Tone(val text: Color, val fill: Color)
internal val LocalForestInk = staticCompositionLocalOf { ForestInk(false) }
internal val inkSet: ForestInk @Composable get() = LocalForestInk.current

@Composable
internal fun ForestStyles(content: @Composable () -> Unit) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    CompositionLocalProvider(LocalForestInk provides remember(dark) { ForestInk(dark) }, content = content)
}

@Composable
internal fun ForestCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(21.dp), color = inkSet.card,
        border = BorderStroke(1.dp, inkSet.line), shadowElevation = 1.dp) { Column(content = content) }
}

@Composable
internal fun ForestGlyph(icon: ImageVector, tone: Tone, small: Boolean = false) {
    Box(Modifier.size(if (small) 34.dp else 42.dp).background(tone.fill, RoundedCornerShape(32)),
        contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(if (small) 19.dp else 22.dp), tint = tone.text)
    }
}

@Composable
internal fun ForestTitle(text: String, detail: String? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(top = 3.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), color = inkSet.ink, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 22.sp)
        if (detail != null) Text(detail, color = inkSet.muted, fontSize = 14.sp)
    }
}

@Composable
internal fun ForestRow(
    title: String, detail: String?, icon: ImageVector, tone: Tone = inkSet.green,
    resume: Boolean = false, tall: Boolean = false, action: (() -> Unit)? = null,
) {
    val c = inkSet
    Row(Modifier.fillMaxWidth().then(if (action != null) Modifier.clickable(role = Role.Button, onClick = action) else Modifier)
        .heightIn(min = if (tall) 78.dp else 68.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        ForestGlyph(icon, tone)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = c.ink, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 19.sp)
            if (!detail.isNullOrBlank()) Text(detail, color = c.muted, fontSize = 14.sp, lineHeight = 18.sp,
                maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        if (resume) {
            Row(Modifier.background(c.green.fill, CircleShape).padding(horizontal = 11.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.PlayArrow, null, Modifier.size(17.dp), tint = c.green.text)
                Text("Reprendre", color = c.green.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        } else if (action != null) Icon(Icons.Outlined.ChevronRight, null, Modifier.size(19.dp), tint = c.muted)
    }
}

@Composable
internal fun ForestLine() = HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = inkSet.line)

@Composable
internal fun ForestButton(label: String, modifier: Modifier = Modifier, icon: ImageVector? = null,
    secondary: Boolean = false, plain: Boolean = false, danger: Boolean = false, enabled: Boolean = true, action: () -> Unit) {
    val c = inkSet
    Button(action, modifier.heightIn(min = 50.dp), enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = when { plain -> c.card; secondary -> c.green.fill; danger -> c.red.text; else -> c.button },
            contentColor = when { plain || secondary -> c.green.text; danger -> c.red.fill; else -> c.onButton }),
        border = if (plain) BorderStroke(1.dp, c.line) else null,
        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 8.dp)) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(label, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 19.sp, textAlign = TextAlign.Center)
    }
}

internal enum class ForestTab(val title: String, val image: ImageVector, val fraction: Float) {
    SUMMARY("Aperçu", Icons.Outlined.GridView, 0.99f),
    PARCELS("Parcelles", Icons.Outlined.Layers, 1.14f),
    MAP("Carte", Icons.Outlined.Map, 0.86f),
    DOCUMENTS("Documents", Icons.Outlined.FolderOpen, 1.38f),
    HISTORY("Historique", Icons.Outlined.History, 1.29f)
}

@Composable
internal fun ForestHeader(forest: Foret, reference: ForestManagementReference?, tab: ForestTab,
    back: () -> Unit, edit: () -> Unit, switch: (ForestTab) -> Unit) {
    val c = inkSet
    val compact = tab == ForestTab.MAP || androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 560
    val veil = Brush.verticalGradient(listOf(Color(0xb1071a10), Color(0x41081b10), Color(0xde02170b)))
    Box {
        Image(painterResource(R.drawable.cubage_sous_bois), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        Column(Modifier.fillMaxWidth().background(veil).statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 7.dp, bottom = 9.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                OutlinedIconButton(back, Modifier.size(48.dp), border = BorderStroke(1.dp, Color.White.copy(alpha = .46f)),
                    colors = IconButtonDefaults.outlinedIconButtonColors(containerColor = Color(0xb5143022), contentColor = Color.White)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour")
                }
                if (compact) Text(forest.nom, Modifier.weight(1f), fontSize = 16.sp, lineHeight = 19.sp,
                    fontWeight = FontWeight.Bold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                else Spacer(Modifier.weight(1f))
                Button(edit, Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(horizontal = 16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.card, contentColor = c.ink)) {
                    Icon(Icons.Outlined.Edit, null, Modifier.size(18.dp), tint = c.green.text)
                    Spacer(Modifier.width(7.dp))
                    Text("Modifier", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (!compact) {
                Spacer(Modifier.height(43.dp))
                Column(Modifier.padding(start = 19.dp, end = 18.dp, bottom = 10.dp)) {
                    Text(forest.nom, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 24.sp,
                        lineHeight = 28.sp, letterSpacing = (-0.5).sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.LocationOn, null, Modifier.size(17.dp), tint = Color.White)
                        Spacer(Modifier.width(4.dp))
                        Text(forest.departmentTitle() + (reference?.let { "  ·  ${it.area} aménagés" } ?: ""),
                            color = Color.White, fontSize = 14.sp, lineHeight = 18.sp)
                    }
                }
            }
            Spacer(Modifier.fillMaxWidth().height(20.dp).background(c.card, RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)))
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().background(c.card)) {
        val scroll = maxWidth.value < 355 * LocalDensity.current.fontScale
        Row(Modifier.fillMaxWidth().selectableGroup().then(if (scroll) Modifier.horizontalScroll(rememberScrollState()) else Modifier)) {
            ForestTab.entries.forEach { item ->
                val chosen = tab == item
                val color = if (chosen) c.green.text else c.muted
                Column((if (scroll) Modifier.widthIn(min = 68.dp) else Modifier.weight(item.fraction))
                    .selectable(chosen, role = Role.Tab) { switch(item) }.padding(horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(item.image, null, Modifier.size(21.dp), tint = color)
                    Text(item.title, Modifier.padding(top = 2.dp, bottom = 9.dp), color = color, maxLines = 1, fontSize = 13.sp,
                        lineHeight = 17.sp, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal)
                    Box(Modifier.fillMaxWidth(.83f).height(3.dp).background(if (chosen) color else Color.Transparent, CircleShape))
                }
            }
        }
    }
    HorizontalDivider(color = c.line)
}
