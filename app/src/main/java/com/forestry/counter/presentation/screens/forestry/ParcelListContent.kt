package com.forestry.counter.presentation.screens.forestry

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.forestry.counter.R
import com.forestry.counter.domain.location.ParcelGeometry
import com.forestry.counter.domain.location.ParcelFootprint
import com.forestry.counter.domain.model.Parcelle
import com.forestry.counter.presentation.utils.localizeDefaultName
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

internal val darkParcels: Boolean @Composable get() = MaterialTheme.colorScheme.background.luminance() < 0.5f
internal val parcelPaper: Color @Composable get() =
    if (darkParcels) MaterialTheme.colorScheme.surfaceContainer else Color(0xFFFCFBF5)
internal val parcelInk: Color @Composable get() =
    if (darkParcels) MaterialTheme.colorScheme.onSurface else Color(0xFF142D24)
internal val panel = RoundedCornerShape(18.dp)

internal fun parcelOutline(parcel: Parcelle): List<List<ParcelGeometry.OutlinePoint>>? =
    ParcelFootprint.geometry(parcel)?.normalizedOutline()

internal fun orderedParcels(input: List<Parcelle>, sort: ParcelleSort): List<Parcelle> {
    val name = compareBy<Parcelle> { it.name.lowercase(Locale.ROOT) }.thenBy { it.id }
    val order = when (sort) {
        ParcelleSort.NAME -> name
        ParcelleSort.SURFACE -> compareByDescending<Parcelle> { it.surfaceHa }.then(name)
        ParcelleSort.UPDATED_AT -> compareByDescending<Parcelle> { it.updatedAt }.then(name)
    }
    return input.filter { it.deletedAt == null }.sortedWith(order)
}

@Composable
internal fun parcelTitle(parcel: Parcelle): String {
    val name = parcel.name.trim()
    return if (name.isNotEmpty() && name.all { it.isDigit() }) stringResource(R.string.parcel_list_number, name)
        else localizeDefaultName(name)
}

@Composable
internal fun parcelArea(hectares: Double?): String {
    val area = hectares?.takeIf { it.isFinite() && it > 0.0 }
        ?: return stringResource(R.string.forest_list_area_unknown)
    val locale = LocalConfiguration.current.locales[0]
    val number = remember(locale, area) {
        NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = if (area < 0.01) 4 else 2 }.format(area)
    }
    return stringResource(R.string.parcel_list_area, number)
}

@Composable
internal fun ParcelListContent(
    title: String,
    parcels: List<Parcelle>,
    background: Any?,
    plotCounts: (String) -> Flow<PlotSummary>,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onMap: () -> Unit,
    onJournal: (() -> Unit)?,
    onSynthesis: () -> Unit,
    onDetails: () -> Unit,
    onOpen: (Parcelle) -> Unit,
    onEdit: (Parcelle) -> Unit,
    onDelete: (Parcelle) -> Unit,
) {
    var sort by rememberSaveable { mutableStateOf(ParcelleSort.NAME) }
    var selectingSort by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<String?>(null) }
    val ordered = remember(parcels, sort) { orderedParcels(parcels, sort) }
    val active = selected?.let { id -> ordered.firstOrNull { it.id == id } }
    LaunchedEffect(active, ordered.size) {
        if (active == null) selected = null
        if (ordered.size < 2) selectingSort = false
    }

    ParcelListScaffold(background, "parcelles_", R.string.parcel_list_new, onAdd) { compact ->
        item {
            ParcelHeader(title, background != null, onBack)
        }
        item {
            ParcelTools(compact, onMap, onJournal, onSynthesis, onDetails)
        }
        if (ordered.isEmpty()) item {
            Surface(Modifier.fillMaxWidth().testTag("parcelles_vide"), shape = panel, color = parcelPaper,
                contentColor = parcelInk, shadowElevation = 3.dp) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.parcelles_empty_title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.parcelles_empty_desc), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        if (ordered.size > 1) item {
            Surface(onClick = { selectingSort = true },
                modifier = Modifier.fillMaxWidth().testTag("parcelles_tri"),
                shape = RoundedCornerShape(15.dp), color = parcelPaper, contentColor = parcelInk) {
                Row(Modifier.heightIn(min = 50.dp).padding(horizontal = 14.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(pluralStringResource(R.plurals.parcel_list_count, ordered.size, ordered.size),
                        Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    Icon(Icons.AutoMirrored.Filled.Sort, null, Modifier.size(19.dp))
                    Text(stringResource(R.string.parcel_list_sort_label, stringResource(sort.label)),
                        Modifier.weight(1.3f, fill = false), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        items(ordered, key = { it.id }) { parcel ->
            val flow = remember(parcel.id, plotCounts) { plotCounts(parcel.id) }
            val count by flow.collectAsStateWithLifecycle(initialValue = null)
            ParcelDossier(parcel, count, compact, { onOpen(parcel) }, { selected = parcel.id })
        }
    }
    if (selectingSort && ordered.size > 1) {
        ParcelSheet(stringResource(R.string.parcel_list_sort), { selectingSort = false }) {
            ParcelleSort.entries.forEach { option ->
                val current = sort == option
                SheetAction(stringResource(option.label), "ordre_" + option.name,
                    if (current) Icons.Filled.Check else null, highlighted = current) {
                    sort = option
                    selectingSort = false
                }
            }
        }
    }
    if (active != null) {
        ParcelSheet(parcelTitle(active), { selected = null }) {
            SheetAction(stringResource(R.string.parcel_list_edit), "modifier", Icons.Filled.Edit) {
                selected = null
                onEdit(active)
            }
            SheetAction(stringResource(R.string.delete_parcelle), "supprimer", Icons.Filled.Delete, destructive = true) {
                selected = null
                onDelete(active)
            }
        }
    }
}


/** Cadre commun aux deux niveaux. La liste reste défilable jusqu’au bouton fixe. */
@Composable
internal fun ParcelListScaffold(
    background: Any?, tag: String, @StringRes addLabel: Int, onAdd: () -> Unit,
    content: LazyListScope.(compact: Boolean) -> Unit,
) {
    BoxWithConstraints(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        contentAlignment = Alignment.TopCenter,
    ) {
        if (background != null) ParcelBackdrop(background)
        val margin = if (maxWidth < 380.dp) 12.dp else 18.dp
        val scale = LocalDensity.current.fontScale * MaterialTheme.typography.titleMedium.fontSize.value / 18f
        val compact = (minOf(640.dp, maxWidth) - margin * 2).value / scale < 340f
        // Garder le menu général de 56 dp et ses 36 dp de marge hors des cibles de la liste.
        val reserve = maxOf(104.dp, WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding() + 12.dp)
        Column(Modifier.widthIn(max = 640.dp).fillMaxSize().padding(bottom = reserve)) {
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f).testTag(tag + "liste"),
                contentPadding = PaddingValues(start = margin, end = margin, top = 22.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                content(compact)
            }
            Surface(
                onClick = onAdd, shape = panel, shadowElevation = 6.dp,
                modifier = Modifier.padding(horizontal = margin).padding(top = 8.dp).fillMaxWidth().testTag(tag + "ajout"),
                color = if (darkParcels) MaterialTheme.colorScheme.primaryContainer else Color(0xFFCDECD3),
                contentColor = if (darkParcels) MaterialTheme.colorScheme.onPrimaryContainer else Color(0xFF10382B),
            ) {
                Row(Modifier.heightIn(min = 58.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Add, null)
                    Text(stringResource(addLabel), style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private val ParcelleSort.label: Int get() = when (this) {
    ParcelleSort.NAME -> R.string.sort_by_name
    ParcelleSort.SURFACE -> R.string.sort_by_surface
    ParcelleSort.UPDATED_AT -> R.string.parcel_list_latest
}

@Composable
internal fun ParcelBackdrop(background: Any) {
    Box(Modifier.fillMaxSize().background(Color(0xFF193D31))) {
        AsyncImage(model = background, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        val shade = Color(0xFF091F17)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to shade.copy(alpha = 0.84f),
            0.15f to shade.copy(alpha = if (darkParcels) 0.65f else 0.48f),
            0.68f to shade.copy(alpha = if (darkParcels) 0.54f else 0.18f),
            0.86f to shade.copy(alpha = if (darkParcels) 0.62f else 0.22f),
            1f to shade.copy(alpha = 0.85f),
        )))
    }
}

@Composable
internal fun ParcelHeader(
    title: String, photo: Boolean, onBack: () -> Unit,
    @StringRes headingId: Int = R.string.parcelles_title, tag: String = "parcelles_",
) {
    val color = if (photo) Color.White else parcelInk
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Surface(onClick = onBack, modifier = Modifier.size(50.dp).testTag(tag + "retour"),
            shape = panel, color = if (photo) Color(0xD91F3C33) else parcelPaper, contentColor = color,
            border = if (photo) BorderStroke(1.dp, Color.White.copy(alpha = 0.55f)) else null) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), Modifier.padding(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(stringResource(headingId), Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = color)
            Text(title, style = MaterialTheme.typography.labelMedium, letterSpacing = 0.sp,
                fontWeight = FontWeight.Bold, color = color)
        }
    }
}

private data class ParcelTool(
    val tag: String,
    @StringRes val label: Int,
    val icon: ImageVector,
    val tint: Color,
    val click: () -> Unit,
)

@Composable
internal fun ParcelTools(
    compact: Boolean, map: (() -> Unit)?, journal: (() -> Unit)?, synthesis: (() -> Unit)?,
    details: (() -> Unit)? = null, tag: String = "parcelles_",
) {
    val tools = listOfNotNull(
        map?.let { ParcelTool("carte", R.string.parcel_list_tools_map, mapIcon, Color(0xFF174E3A), it) },
        journal?.let { ParcelTool("journal", R.string.parcel_list_tools_journal, notebookIcon, Color(0xFF12617B), it) },
        synthesis?.let { ParcelTool("synthese", R.string.parcel_list_tools_synthesis, barsIcon, Color(0xFF976613), it) },
        details?.let { ParcelTool("details", R.string.parcel_list_tools_details, detailsIcon, Color(0xFF194B3C), it) },
    )
    if (tools.isEmpty()) return
    Surface(Modifier.fillMaxWidth(), shape = panel, color = parcelPaper, contentColor = parcelInk, shadowElevation = 4.dp) {
        Column(Modifier.padding(6.dp)) {
            tools.chunked(if (compact) 2 else tools.size).forEachIndexed { index, row ->
                if (index > 0) HorizontalDivider(color = parcelInk.copy(alpha = 0.13f))
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                    row.forEachIndexed { i, tool ->
                        if (i > 0) Box(Modifier.width(1.dp).height(44.dp).background(parcelInk.copy(alpha = 0.17f)))
                        Surface(onClick = tool.click, shape = RoundedCornerShape(12.dp), color = Color.Transparent,
                            contentColor = parcelInk, modifier = Modifier.weight(1f).fillMaxHeight().testTag(tag + tool.tag)) {
                            Column(Modifier.heightIn(min = 82.dp).padding(horizontal = 2.dp, vertical = 9.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterVertically),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(tool.icon, null, Modifier.size(31.dp),
                                    tint = if (darkParcels) Color(0xFFA8D8B9) else tool.tint)
                                val description = if (tool.tag == "synthese") stringResource(R.string.parcel_list_tools_label) else null
                                Text(stringResource(tool.label),
                                    modifier = if (description != null) Modifier.semantics { contentDescription = description } else Modifier,
                                    style = MaterialTheme.typography.titleSmall, letterSpacing = 0.sp,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ParcelDossier(parcel: Parcelle, count: PlotSummary?, compact: Boolean, open: () -> Unit, menu: () -> Unit) {
    val points = count?.points ?: 0
    val whole = count?.whole ?: 0
    val label = when {
        whole > 0 && points > 0 -> stringResource(R.string.plots_both)
        whole > 0 -> pluralStringResource(R.plurals.plots_surveys_link, whole, whole)
        points > 0 -> pluralStringResource(R.plurals.parcel_list_plot_count, points, points)
        else -> stringResource(R.string.parcel_list_plot_list)
    }
    ParcelCover(parcel, compact, parcelTitle(parcel), parcel.surfaceHa, null, label,
        if (whole > 0) Icons.Filled.EditNote else targetIcon, "parcelles_", parcel.id, open, menu)
}

@Composable
internal fun ParcelCover(
    parcel: Parcelle, compact: Boolean, title: String, area: Double?, subtitle: String?,
    label: String, icon: ImageVector, tag: String, id: String, open: () -> Unit, menu: () -> Unit,
) {
    val dark = darkParcels
    Surface(Modifier.fillMaxWidth(), shape = panel, color = parcelPaper, contentColor = parcelInk, shadowElevation = 4.dp) {
        Column {
            Row(Modifier.fillMaxWidth().padding(end = 4.dp), verticalAlignment = Alignment.Top) {
                Row(Modifier.weight(1f).clickable(onClick = open)
                    .padding(start = 15.dp, top = 16.dp, bottom = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(if (compact) 9.dp else 14.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    ParcelThumbnail(parcel, compact)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(title, style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold)
                        if (!subtitle.isNullOrBlank()) {
                            Text(subtitle, style = MaterialTheme.typography.bodyMedium)
                        }
                        Surface(shape = RoundedCornerShape(16.dp),
                            color = if (dark) Color(0xFF283D32) else Color(0xFFD8EBD9),
                            contentColor = if (dark) Color(0xFFB7E9CA) else Color(0xFF174730)) {
                            Text(parcelArea(area), Modifier.padding(horizontal = 11.dp, vertical = 3.dp),
                                style = if (area == null || compact) MaterialTheme.typography.labelMedium
                                    else MaterialTheme.typography.titleSmall, letterSpacing = 0.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                IconButton(onClick = menu, modifier = Modifier.padding(top = 8.dp, end = 5.dp).size(48.dp)
                    .testTag(tag + "menu_" + id)) {
                    Box(Modifier.size(35.dp).background(if (dark) Color(0xFF293C32) else Color(0xFFE2ECDB), CircleShape),
                        contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.MoreVert, stringResource(R.string.parcel_list_menu, title))
                    }
                }
            }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = parcelInk.copy(alpha = 0.16f))
            Row(Modifier.fillMaxWidth().testTag(tag + "ouvrir_" + id).clickable(onClick = open)
                .heightIn(min = 56.dp).padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, Modifier.size(25.dp), tint = if (dark) Color(0xFFA8D8B9) else Color(0xFF1D4B38))
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(22.dp))
            }
        }
    }
}

@Composable
internal fun ParcelThumbnail(parcel: Parcelle, compact: Boolean, smallInfo: Boolean = false) {
    val dark = darkParcels
    val border = if (dark) Color(0xFFB0DEBF) else Color(0xFF805310)
    val interior = if (dark) Color(0xFF467356) else Color(0xFFE2C17D)
    val tint = if (dark) Color(0xFF263B31) else Color(0xFFF4E8C9)
    val width = if (smallInfo) 76.dp else if (compact) 54.dp else 86.dp
    // Le premier état ne doit jamais montrer la forme du dossier précédent.
    key(parcel.id, parcel.srid, parcel.geometrieIgnWkt, parcel.shape) {
        val rings by produceState<List<List<ParcelGeometry.OutlinePoint>>?>(initialValue = null) {
            value = withContext(Dispatchers.Default) { parcelOutline(parcel) }
        }
        val outline = rings
        val label = stringResource(if (outline == null) R.string.parcel_list_no_shape else R.string.parcel_list_shape)
        val tag = if (outline == null) "parcelles_sans_contour_" else "parcelles_contour_"
        Surface(Modifier.size(width).testTag(tag + parcel.id).semantics { contentDescription = label },
            shape = RoundedCornerShape(if (compact) 11.dp else 16.dp), color = tint) {
            if (outline == null) {
                Icon(mapIcon, null, Modifier.padding(width * 0.25f), tint = border)
            } else {
                val side = with(LocalDensity.current) { width.toPx() }
                val path = remember(outline, side) {
                    Path().apply {
                        fillType = PathFillType.EvenOdd
                        outline.forEach { ring ->
                            ring.forEachIndexed { index, point ->
                                val x = side * (0.12f + 0.76f * point.x.toFloat())
                                val y = side * (0.12f + 0.76f * point.y.toFloat())
                                if (index == 0) moveTo(x, y) else lineTo(x, y)
                            }
                            close()
                        }
                    }
                }
                Canvas(Modifier.fillMaxSize()) {
                    val contours = Path().apply {
                        for (i in -2..5) {
                            val y = side * i * 0.24f
                            moveTo(0f, y)
                            cubicTo(side * 0.35f, y - side * 0.32f, side * 0.6f, y + side * 0.31f,
                                side, y - side * 0.1f)
                        }
                    }
                    drawPath(contours, border.copy(alpha = 0.12f), style = Stroke(1.dp.toPx()))
                    drawPath(path, interior)
                    drawPath(path, border, style = Stroke(if (compact) 1.15.dp.toPx() else 1.45.dp.toPx(),
                        join = StrokeJoin.Round))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ParcelSheet(title: String, dismiss: () -> Unit, tag: String = "parcelles_", content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = parcelPaper, contentColor = parcelInk) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().align(Alignment.CenterHorizontally)
            .verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, Modifier.padding(bottom = 10.dp).semantics { heading() },
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            content()
            OutlinedButton(onClick = dismiss, modifier = Modifier.padding(top = 10.dp).fillMaxWidth()
                .heightIn(min = 50.dp).testTag(tag + "fermer"), shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = parcelInk)) {
                Text(stringResource(R.string.cancel))
            }
        }
    }
}

@Composable
internal fun SheetAction(
    label: String, tag: String, icon: ImageVector?, highlighted: Boolean = false, destructive: Boolean = false,
    prefix: String = "parcelles_",
    click: () -> Unit,
) {
    val dark = darkParcels
    val textColor = when {
        destructive -> if (dark) Color(0xFFFFB4AB) else Color(0xFF982D25)
        highlighted -> if (dark) Color(0xFFB7E9CA) else Color(0xFF174730)
        else -> parcelInk
    }
    val tint = when {
        destructive -> if (dark) Color(0xFF452B28) else Color(0xFFFBEAE6)
        highlighted -> if (dark) Color(0xFF283D32) else Color(0xFFD8EBD9)
        else -> parcelInk.copy(alpha = 0.055f)
    }
    Surface(onClick = click, shape = RoundedCornerShape(14.dp), color = tint, contentColor = textColor,
        modifier = Modifier.fillMaxWidth().testTag(prefix + tag)) {
        Row(Modifier.heightIn(min = 58.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (icon != null) Icon(icon, null, Modifier.size(22.dp)) else Spacer(Modifier.size(22.dp))
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            if (!highlighted && icon != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(20.dp))
        }
    }
}

private fun toolIcon(name: String, data: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
    addPath(pathData = PathParser().parsePathString(data).toNodes(), stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.65f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
}.build()

private val mapIcon = toolIcon("Carte", "M2 5L8.7 2L15.3 5L22 2V19L15.3 22L8.7 19L2 22Z M8.7 2V19 M15.3 5V22")
private val notebookIcon = toolIcon("Journal", "M5 4Q5 2 7 2H19Q21 2 21 4V20Q21 22 19 22H7Q5 22 5 20 M2 7H7 M2 12H7 M2 17H7 M11 7H17 M11 12H17 M11 17H15")
private val barsIcon = toolIcon("Synthèse", "M2 15H6V22H2Z M10 9H14V22H10Z M18 2H22V22H18Z")
private val detailsIcon = toolIcon("Détails", "M12 2A10 10 0 1 1 11.99 2Z M12 11V17 M12 7V7.5")
private val targetIcon = toolIcon("Placettes", "M12 4A8 8 0 1 1 11.99 4Z M12 9A3 3 0 1 1 11.99 9Z M12 1V4 M12 20V23 M1 12H4 M20 12H23")
