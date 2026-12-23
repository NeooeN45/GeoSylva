package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.forestry.counter.R
import com.forestry.counter.presentation.utils.ColorUtils
import java.text.NumberFormat
import java.util.Locale

private val dossierShape = RoundedCornerShape(18.dp)
private val paper: Color @Composable get() = if (night) MaterialTheme.colorScheme.surfaceContainer else Color(0xFFFCFBF5)
private val ink: Color @Composable get() = if (night) MaterialTheme.colorScheme.onSurface else Color(0xFF142820)
private val night: Boolean @Composable get() = MaterialTheme.colorScheme.background.luminance() < 0.5f

@Composable
internal fun ForestListContent(
    entries: List<ForestListEntry>?,
    backgroundEnabled: Boolean,
    loadFailed: Boolean,
    pending: Boolean,
    actionFailed: Boolean,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onLegacy: () -> Unit,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val photo = entries != null && backgroundEnabled
    BoxWithConstraints(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .background(if (photo) Color(0xFF193D31) else MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        if (photo) ForestBackdrop(entries.orEmpty())
        val margin = if (maxWidth < 380.dp) 12.dp else 18.dp
        val textScale = LocalDensity.current.fontScale * MaterialTheme.typography.titleMedium.fontSize.value / 18f
        val largeText = (minOf(640.dp, maxWidth) - margin * 2).value / textScale < 300f
        val short = maxHeight < 460.dp || maxHeight.value / textScale < 350f
        // Le menu flottant de MainScaffold mesure 56 dp et se trouve à 36 dp du bord.
        val reserve = maxOf(104.dp, WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding() + 12.dp)
        Column(Modifier.widthIn(max = 640.dp).fillMaxSize().padding(bottom = reserve)) {
            if (!short) ForestHeader(entries?.size, photo, onBack, Modifier.padding(horizontal = margin))
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f).testTag("forets_liste"),
                contentPadding = PaddingValues(start = margin, end = margin, top = 6.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (short) item { ForestHeader(entries?.size, photo, onBack) }
                if (entries.isNullOrEmpty()) {
                    item { ForestMessage(entries == null, loadFailed, onRetry) }
                }
                if (entries != null) {
                    items(entries, key = { "dossier_" + it.id }) { forest ->
                        ForestCard(forest, largeText, !pending) { onSelect(forest.id) }
                    }
                    item {
                        Surface(
                            onClick = onLegacy, enabled = !pending, shape = RoundedCornerShape(15.dp),
                            modifier = Modifier.padding(top = 3.dp).testTag("forets_archives"),
                            color = paper, contentColor = if (night) ink else Color(0xFF184032), shadowElevation = 3.dp,
                        ) {
                            Row(
                                Modifier.heightIn(min = 50.dp).padding(horizontal = 13.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp),
                            ) {
                                Icon(archiveIcon, null, Modifier.size(20.dp))
                                Text(stringResource(R.string.forest_list_legacy), Modifier.weight(1f, fill = false),
                                    style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(19.dp))
                            }
                        }
                    }
                }
            }
            if (entries != null) {
                if (actionFailed) {
                    Surface(Modifier.padding(horizontal = margin), color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer, shape = RoundedCornerShape(12.dp)) {
                        Text(stringResource(R.string.forest_list_action_error), Modifier.padding(12.dp))
                    }
                }
                Surface(
                    onClick = onAdd, enabled = !pending,
                    modifier = Modifier.padding(horizontal = margin).padding(top = 8.dp).fillMaxWidth().testTag("forets_ajout"),
                    shape = dossierShape, shadowElevation = 6.dp,
                    color = if (night) MaterialTheme.colorScheme.primaryContainer else Color(0xFFCDECD3),
                    contentColor = if (night) MaterialTheme.colorScheme.onPrimaryContainer else Color(0xFF10382B),
                ) {
                    Row(
                        Modifier.heightIn(min = 58.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Add, null, Modifier.size(24.dp))
                        Text(stringResource(R.string.forest_list_add), style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ForestBackdrop(entries: List<ForestListEntry>) {
    // Au retour de la création, une égalité conserve le dernier décor de cette entrée de navigation.
    var previous by rememberSaveable { mutableStateOf<String?>(null) }
    val department = remember(entries, previous) { leadingDepartment(entries, previous) }
    SideEffect { previous = department }
    val id = forestBackground(department)
    key(id) {
        var loaded by remember { mutableStateOf(false) }
        AsyncImage(
            model = id, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().then(if (loaded) Modifier.testTag("forets_fond_$id") else Modifier),
            onSuccess = { loaded = true },
        )
    }
    val shade = Color(0xFF091F17)
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
        0f to shade.copy(alpha = 0.84f),
        0.16f to shade.copy(alpha = if (night) 0.64f else 0.42f),
        0.68f to shade.copy(alpha = if (night) 0.54f else 0.18f),
        0.86f to shade.copy(alpha = if (night) 0.62f else 0.22f),
        1f to shade.copy(alpha = 0.85f),
    )))
}

@Composable
private fun ForestHeader(count: Int?, photo: Boolean, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(top = 22.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            onClick = onBack, modifier = Modifier.size(50.dp).testTag("forets_retour"),
            shape = dossierShape, color = if (photo) Color(0xD91F3C33) else paper,
            contentColor = if (photo) Color.White else ink,
            border = if (photo) androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.55f)) else null,
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), Modifier.padding(12.dp))
        }
        Column {
            Text(stringResource(R.string.forest_list_title), Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = if (photo) Color.White else ink)
            if (count != null && count > 0) {
                Text(pluralStringResource(R.plurals.forest_list_count, count, count), style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold, color = if (photo) Color.White else ink)
            }
        }
    }
}

@Composable
private fun ForestMessage(loading: Boolean, failed: Boolean, onRetry: () -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = dossierShape, color = paper, contentColor = ink, shadowElevation = 2.dp) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when {
                failed -> {
                    Text(stringResource(R.string.forest_list_load_error))
                    TextButton(onClick = onRetry, modifier = Modifier.testTag("forets_reessai")) {
                        Text(stringResource(R.string.retry))
                    }
                }
                loading -> {
                    CircularProgressIndicator(Modifier.size(28.dp))
                    Text(stringResource(R.string.forest_list_loading))
                }
                else -> {
                    Text(stringResource(R.string.forest_list_empty), style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.forest_list_empty_help), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun ForestCard(forest: ForestListEntry, largeText: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val department = forest.department
    val badge = if (department != null) stringResource(R.string.forest_list_department, department.name, department.code)
        else forest.rawDepartment ?: stringResource(R.string.forest_list_department_unknown)
    val (accent, tint) = when {
        night -> {
            val background = MaterialTheme.colorScheme.surfaceContainerHighest.compositeOver(paper)
            val foreground = MaterialTheme.colorScheme.primary.compositeOver(background)
            val readable = if (ColorUtils.hasSufficientContrast(foreground, background)) foreground
                else ColorUtils.getContrastingTextColor(background)
            readable to background
        }
        department == null -> Color(0xFF42534B) to Color(0xFFE9EDE9)
        else -> when (department.code.toIntOrNull()?.rem(3)) {
            1 -> Color(0xFF234F66) to Color(0xFFE2EEF2)
            2 -> Color(0xFF64431F) to Color(0xFFF3E8D7)
            else -> Color(0xFF174B36) to Color(0xFFDFEDDF)
        }
    }
    Surface(
        onClick = onClick, enabled = enabled, shape = dossierShape, shadowElevation = 4.dp,
        color = paper, contentColor = ink, modifier = Modifier.fillMaxWidth().testTag("forets_dossier_" + forest.id),
    ) {
        Row(
            Modifier.heightIn(min = 108.dp).padding(horizontal = 14.dp, vertical = 13.dp),
            horizontalArrangement = Arrangement.spacedBy(if (largeText) 5.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!largeText) {
                Surface(Modifier.size(42.dp).align(Alignment.Top), shape = RoundedCornerShape(13.dp), color = tint) {
                    Icon(forestIcon, null, Modifier.padding(9.dp), tint = accent)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(forest.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Surface(shape = RoundedCornerShape(12.dp), color = tint, contentColor = accent) {
                    Text(badge, Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall, letterSpacing = 0.sp, fontWeight = FontWeight.Bold)
                }
                Text(forestMetadata(forest), Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.labelSmall, letterSpacing = 0.sp,
                    fontWeight = FontWeight.Normal, color = if (night) MaterialTheme.colorScheme.onSurfaceVariant
                    else Color(0xFF45574F))
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(19.dp))
        }
    }
}

@Composable
private fun forestMetadata(forest: ForestListEntry): String {
    val locale = LocalConfiguration.current.locales[0]
    val area = forest.areaHa?.let { ha ->
        val number = remember(ha, locale) {
            NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 2 }.format(ha)
        }
        stringResource(R.string.forest_list_area, number)
    } ?: stringResource(R.string.forest_list_area_unknown)
    val source = when (forest.source?.lowercase(Locale.ROOT)) {
        null -> return area
        "manual" -> stringResource(R.string.forest_list_manual)
        "import" -> stringResource(R.string.forest_list_import)
        "sync" -> stringResource(R.string.forest_list_sync)
        "gps" -> "GPS"
        "onf-public-forest-extents-wfs-2026" -> "ONF 2026"
        else -> stringResource(R.string.forest_list_source, forest.source.orEmpty())
    }
    return stringResource(R.string.forest_list_metadata, area, source)
}

private fun outline(name: String, path: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
    addPath(pathData = PathParser().parsePathString(path).toNodes(), stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.7f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
}.build()

private val forestIcon = outline("Forêt",
    "M8 16C1 16 0 9 4.5 7.5C4 1 12 1 11.5 7.5C16 9 15 16 8 16Z M8 13V21 M3 21H21 " +
        "M15.5 6L18 2L22 9H20L23 14H15 M18 14V21")
private val archiveIcon = outline("Archives", "M2 3H22V8H2Z M4 8V21H20V8 M9 13H15")
