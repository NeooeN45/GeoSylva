package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.R
import com.forestry.counter.domain.location.PlotOutsidePreview
import com.forestry.counter.domain.location.PlotSamplingGeometry
import com.forestry.counter.domain.location.SampleFootprintShape
import com.forestry.counter.presentation.components.PlotMarkerEditor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.sqrt
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import java.util.Locale

internal data class GridTheme(
    val ink: Color, val secondary: Color, val paper: Color, val soft: Color, val border: Color,
    val green: Color, val pale: Color, val action: Color, val onAction: Color,
    val blue: Color, val ice: Color, val ochre: Color, val honey: Color,
)

@Composable
internal fun gridTheme(): GridTheme {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.4f
    return remember(dark) {
        if (dark) GridTheme(Color(0xFFEFF8F1),Color(0xFFC0D0C8),Color(0xFF182822),Color(0xFF1E332B),
            Color(0xFF365144),Color(0xFFA4E7C4),Color(0xFF253E33),Color(0xFFA1E5C4),Color(0xFF092B1B),
            Color(0xFFADDDE6),Color(0xFF253D40),Color(0xFFFFD696),Color(0xFF413426))
        else GridTheme(Color(0xFF132F23),Color(0xFF425F51),Color.White,Color(0xFFF4F8F4),
            Color(0xFFD7E3DA),Color(0xFF146449),Color(0xFFE3F2EA),Color(0xFF116143),Color.White,
            Color(0xFF226177),Color(0xFFE3F0F3),Color(0xFF894800),Color(0xFFFFF1D9))
    }
}

internal fun gridNumber(x: Double, decimals: Int = 2): String = String.format(Locale.FRANCE, "%.${decimals}f", x)
internal fun gridCount(n: Int) = if (n > 1) "$n placettes" else "$n placette"

@Composable
internal fun GridHeader(
    t: GridTheme, form: CreatePlacetteFormState, forest: String?, back: () -> Unit, help: () -> Unit,
    change: (PlotScope) -> Unit, page: GridPage, enabled: Boolean, modifier: Modifier,
) {
    var menu by remember { mutableStateOf(false) }
    val parent = form.parent
    val caption = listOfNotNull(
        forest?.removePrefix("Forêt domaniale de ")?.takeIf { it.isNotBlank() },
        parent?.name?.let { if (it.startsWith("Parcelle", true)) it else "Parcelle $it" },
        parent?.surfaceHa?.takeIf { it.isFinite() && it > 0 }?.let { gridNumber(it) + " ha" },
    ).joinToString(" · ")
    Surface(modifier.statusBarsPadding().padding(12.dp).fillMaxWidth(), shape = RoundedCornerShape(32.dp),
        shadowElevation = 4.dp, color = t.paper, contentColor = t.ink) {
        Row(Modifier.heightIn(min = 60.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(back, enabled = enabled) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
            Column(Modifier.weight(1f).clickable(enabled = enabled && page == GridPage.PLAN,
                onClickLabel = "Changer de méthode") { menu = true }.padding(vertical = 7.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Grille automatique", fontWeight = FontWeight.Bold, fontSize = 18.sp,
                        modifier = Modifier.weight(1f, fill = false), lineHeight = 21.sp)
                    if (page == GridPage.PLAN) Icon(Icons.Default.KeyboardArrowDown, null, Modifier.size(19.dp))
                }
                Text(caption, fontSize = 13.sp, lineHeight = 17.sp, color = t.secondary, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
                DropdownMenu(menu, { menu = false }) {
                    PlotScope.entries.forEach { scope ->
                        DropdownMenuItem(text = { Text(stringResource(scopeLabel(scope))) },
                            onClick = { menu = false; change(scope) })
                    }
                }
            }
            if (page == GridPage.PLAN) IconButton(help, enabled = enabled) {
                Icon(Icons.Default.Info, "Comprendre la grille", Modifier.size(22.dp))
            } else Spacer(Modifier.width(13.dp))
        }
    }
}

@Composable
internal fun GridLayerMenu(modifier: Modifier, satellite: Boolean, switch: () -> Unit, tight: Boolean,
    cells: Boolean, toggleCells: () -> Unit, settings: () -> Unit, showSettings: Boolean) {
    val t = gridTheme()
    var menu by remember { mutableStateOf(false) }
    val label = if (satellite) "Satellite" else "Plan"
    Box(modifier) {
        Surface(onClick = { menu = true }, shape = CircleShape, shadowElevation = 4.dp,
            color = t.paper, contentColor = t.green) {
            Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Icon(Icons.Default.Layers, if (tight) "Affichage · $label" else null, Modifier.size(20.dp))
                if (!tight) {
                    Text(label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Icon(Icons.Default.KeyboardArrowDown, null, Modifier.size(17.dp))
                }
            }
        }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem(text = { Text(if (satellite) "Afficher le plan" else "Afficher le satellite") },
                onClick = { menu = false; switch() })
            DropdownMenuItem(text = { Text(if (cells) "Masquer la maille" else "Afficher la maille") },
                onClick = { menu = false; toggleCells() })
            if (showSettings) DropdownMenuItem(text = { Text("Couleur des repères") },
                onClick = { menu = false; settings() })
        }
    }
}

@Composable
internal fun GridMapZoom(modifier: Modifier, horizontal: Boolean, onZoom: (Double) -> Unit, onFit: () -> Unit) {
    val t = gridTheme()
    val content: @Composable () -> Unit = {
        IconButton({ onZoom(1.0) }) { Icon(Icons.Default.Add, stringResource(R.string.pack_map_zoom_in)) }
        GridSeparator(horizontal, t)
        IconButton({ onZoom(-1.0) }) { Icon(Icons.Default.Remove, stringResource(R.string.pack_map_zoom_out)) }
        GridSeparator(horizontal, t)
        IconButton(onFit) { Icon(Icons.Default.CenterFocusStrong, stringResource(R.string.geographic_map_recenter)) }
    }
    Surface(modifier, shape = RoundedCornerShape(24.dp), color = t.paper, contentColor = t.ink, shadowElevation = 4.dp) {
        if (horizontal) Row(verticalAlignment = Alignment.CenterVertically) { content() }
        else Column(horizontalAlignment = Alignment.CenterHorizontally) { content() }
    }
}

@Composable
private fun GridSeparator(horizontal: Boolean, t: GridTheme) {
    Box((if (horizontal) Modifier.size(1.dp, 24.dp) else Modifier.size(26.dp, 1.dp)).background(t.border))
}
