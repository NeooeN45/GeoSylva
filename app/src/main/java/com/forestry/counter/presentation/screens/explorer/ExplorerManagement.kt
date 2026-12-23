package com.forestry.counter.presentation.screens.explorer

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.R
import com.forestry.counter.domain.journey.NavigationAccessDecision
import com.forestry.counter.presentation.navigation.JourneyNavigation

private val panelShape = RoundedCornerShape(22.dp)
private val tileShape = RoundedCornerShape(20.dp)

private data class Entry(
    @StringRes val title: Int,
    @StringRes val hint: Int,
    val path: String,
    val ink: Color = Color(0xFF274D3D),
    val tile: Color = Color(0xFFE9EEE8),
)

/** Les sept tracés de la V2 sont locaux. Les quatre bornes font partie du dessin de la parcelle. */
private val entries = mapOf(
    ExplorerCategory.FORETS to Entry(R.string.journey_forests, R.string.explorer_forest_hint,
        "M8 2L2 10H5L1.5 16H6V21H10V16H14.5L11 10H14Z M15 4L20 11H17L22 17H16 M16 17V21H13",
        Color(0xFF174C36), Color(0xFFE1EEE5)),
    ExplorerCategory.PARCELLES to Entry(R.string.journey_parcels, R.string.explorer_parcels_hint,
        "M5.7 6.6L15.3 4.2 M17.5 5.5L20 15.3 M18.7 17.5L8.7 20 M6.5 18.6L4.1 8.8 " +
            "M2 7a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0 -3.6 0 M15 3.8a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0 -3.6 0 " +
            "M18.5 17a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0 -3.6 0 M5.2 20.3a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0 -3.6 0",
        Color(0xFF644323), Color(0xFFF0E6D6)),
    ExplorerCategory.PLACETTES to Entry(R.string.journey_plots, R.string.explorer_plots_hint,
        "M12 23C10 20 4 14 4 9a8 8 0 1 1 16 0c0 5-6 11-8 14Z M8.7 9a3.3 3.3 0 1 0 6.6 0a3.3 3.3 0 1 0 -6.6 0",
        Color(0xFF214F66), Color(0xFFE0EBF0)),
    ExplorerCategory.DIAGNOSTICS to Entry(R.string.journey_diagnostics, R.string.explorer_diagnostics_hint,
        "M3 3V21H21 M6 15L11 10L14 13L20 6 M16 6H20V10", Color(0xFF514167), Color(0xFFEDE7F1)),
    ExplorerCategory.ARBRES to Entry(R.string.explorer_trees, R.string.explorer_trees_hint,
        "M2 15L15 2L22 9L9 22Z M7 10L10 13 M11 6L14 9 M4 13L6 15"),
    ExplorerCategory.SYNTHESE to Entry(R.string.explorer_summary, R.string.explorer_summary_hint,
        "M5 2H15L20 7V22H5Z M15 2V8H20 M8 12H17 M8 16H17 M8 8H11"),
    ExplorerCategory.CALCULS to Entry(R.string.calculator, R.string.explorer_calculator_hint,
        "M5 2H19V22H5Z M8 6H16 M8.5 10H9 M12 10H12.5 M15.5 10H16 M8.5 14H9 M12 14H12.5 M15.5 14H16 M8.5 18H9 M12 18H12.5 M15.5 18H16"),
)

@Composable
internal fun ExplorerManagement(
    access: NavigationAccessDecision,
    onChooseProfession: () -> Unit,
    modifier: Modifier,
    onOpen: (ExplorerCategory) -> Unit,
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val paper = if (dark) MaterialTheme.colorScheme.surfaceContainer else Color(0xFFFAF9F4)
    val ink = if (dark) MaterialTheme.colorScheme.onSurface else Color(0xFF162720)
    val categories = JourneyNavigation.categories(access)
    val tools = JourneyNavigation.tools(access)
    BoxWithConstraints(modifier.fillMaxSize().testTag("journey_explorer"), contentAlignment = Alignment.TopCenter) {
        val margin = if (maxWidth < 380.dp) 14.dp else 20.dp
        val width = minOf(maxWidth, 620.dp) - margin * 2
        val columns = if (width.value / LocalDensity.current.fontScale >= 316f) 2 else 1
        Column(
            Modifier.widthIn(max = 620.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = margin, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(shape = panelShape, color = paper, contentColor = ink, shadowElevation = 2.dp) {
                Text(stringResource(R.string.explorer_title),
                    Modifier.fillMaxWidth().semantics { heading() }.padding(horizontal = 20.dp, vertical = 18.dp),
                    style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                categories.chunked(columns).forEach { row ->
                    // N'égaliser que les cartes côte à côte. Sur une colonne, laisser le texte
                    // agrandi déterminer la hauteur plutôt que d'arrondir sa mesure intrinsèque.
                    val paired = row.size == 2
                    Row(Modifier.fillMaxWidth().then(if (paired) Modifier.height(IntrinsicSize.Min) else Modifier),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { category ->
                            val entry = entries.getValue(category)
                            Surface(
                                onClick = { onOpen(category) },
                                modifier = Modifier.weight(1f).then(if (paired) Modifier.fillMaxHeight() else Modifier)
                                    .testTag("explorer_${category.name}")
                                    .semantics { role = Role.Button },
                                shape = tileShape, color = paper, contentColor = ink, shadowElevation = 2.dp,
                            ) {
                                Column(Modifier.padding(14.dp)) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween) {
                                        EntryIcon(entry, dark, small = false)
                                        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(18.dp), tint = ink.copy(alpha = 0.8f))
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    EntryLabel(entry, dark, small = false)
                                }
                            }
                        }
                    }
                }
            }
            if (tools.isNotEmpty()) {
                Surface(shape = panelShape, color = paper, contentColor = ink, shadowElevation = 2.dp) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                        Text(stringResource(R.string.explorer_tools_title),
                            Modifier.semantics { heading() }.padding(start = 16.dp, end = 16.dp, top = 9.dp, bottom = 3.dp),
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        tools.forEachIndexed { index, category ->
                            if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = ink.copy(alpha = 0.12f))
                            val entry = entries.getValue(category)
                            Row(
                                Modifier.fillMaxWidth().testTag("explorer_${category.name}")
                                    .clickable(role = Role.Button) { onOpen(category) }
                                    .heightIn(min = 64.dp).padding(horizontal = 15.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                EntryIcon(entry, dark, small = true)
                                Column(Modifier.weight(1f)) { EntryLabel(entry, dark, small = true) }
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(21.dp), tint = ink.copy(alpha = 0.8f))
                            }
                        }
                    }
                }
            }
            Surface(
                onClick = onChooseProfession, shape = RoundedCornerShape(50),
                color = paper, contentColor = ink, shadowElevation = 2.dp,
                modifier = Modifier.testTag("explorer_METIER").semantics { role = Role.Button },
            ) {
                Text(stringResource(R.string.journey_change_action), Modifier.padding(horizontal = 18.dp, vertical = 13.dp),
                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun EntryLabel(entry: Entry, dark: Boolean, small: Boolean) {
    Text(stringResource(entry.title),
        style = if (small) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(2.dp))
    Text(stringResource(entry.hint), style = MaterialTheme.typography.bodySmall,
        fontSize = 13.sp, lineHeight = 17.sp, letterSpacing = 0.sp,
        color = if (dark) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF455A50))
}

@Composable
private fun EntryIcon(entry: Entry, dark: Boolean, small: Boolean) {
    val outline = remember(entry) {
        ImageVector.Builder("Explorer", 24.dp, 24.dp, 24f, 24f).apply {
            addPath(pathData = PathParser().parsePathString(entry.path).toNodes(), stroke = SolidColor(Color.Black),
                strokeLineWidth = if (small) 1.7f else 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }.build()
    }
    Surface(Modifier.size(if (small) 36.dp else 40.dp), shape = RoundedCornerShape(13.dp),
        color = if (dark) MaterialTheme.colorScheme.surfaceContainerHighest else entry.tile) {
        Icon(outline, contentDescription = null, modifier = Modifier.padding(8.dp),
            tint = if (dark) MaterialTheme.colorScheme.primary else entry.ink)
    }
}
