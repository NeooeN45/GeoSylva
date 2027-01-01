package com.forestry.counter.presentation.screens.forestry

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.R
import com.forestry.counter.domain.model.Parcelle
import com.forestry.counter.domain.model.Placette
import com.forestry.counter.domain.model.PlotNumbering
import com.forestry.counter.presentation.components.AppMiniDialog
import com.forestry.counter.presentation.utils.DateTimeFormatter as DisplayDates
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogInset
import java.text.NumberFormat
import java.util.Date
import kotlin.math.PI
import kotlin.math.sqrt

private const val PLOT_TAG = "placettes_"

private fun Placette.surveyName() = name.orEmpty().trim().takeUnless {
    it.isEmpty() || it in listOf("Placette", "Plot", "Toute la parcelle", "Entire parcel")
}

internal data class PlotLabel(val title: String, val detail: String?, val full: String)

/** Même désignation dans la liste, Explorer, les menus et la confirmation de suppression. */
internal fun plotLabels(context: Context, rows: List<Placette>): Map<String, PlotLabel> {
    fun join(left: String, right: String?) = if (right == null) left else context.getString(R.string.plots_pair, left, right)
    fun label(title: String, detail: String?) = PlotLabel(title, detail, join(title, detail))
    fun PlotLabel.withDetail(value: String) = label(title, detail?.let { join(it, value) } ?: value)
    val result = rows.associateTo(mutableMapOf()) { plot ->
        val name = plot.name.orEmpty().trim()
        val title = when {
            plot.type == "ENTIRE_PARCEL" -> context.getString(R.string.plot_whole_card)
            PlotNumbering.isStandard(name) ->
                context.getString(R.string.placette_default_name_format, PlotNumbering.number(name))
            name.isNotEmpty() -> name
            else -> context.getString(R.string.plots_unnamed)
        }
        plot.id to label(title, if (plot.type == "ENTIRE_PARCEL") plot.surveyName() else null)
    }
    val homonyms = rows.groupBy { result.getValue(it.id).full }.values.filter { it.size > 1 }
    if (homonyms.isEmpty()) return result
    val date = DisplayDates.displayDateTime(context.resources.configuration.locales[0], withSeconds = true)
    for (group in homonyms) {
        for (row in group) if (row.createdAt > 0) {
            result[row.id] = result.getValue(row.id).withDetail(date.format(Date(row.createdAt)))
        }
        // Des lots historiques portent parfois le même nom et la même seconde de création.
        for (ties in group.groupBy { result.getValue(it.id).full }.values) {
            if (ties.size < 2) continue
            val ids = ties.map { it.id }.distinct()
            var length = 4
            while (ids.map { it.take(length) }.toSet().size < ids.size) length++
            for (id in ids) {
                result[id] = result.getValue(id).withDetail(context.getString(R.string.plots_ref, id.take(length)))
            }
        }
    }
    return result
}

@Composable
internal fun PlacetteListContent(
    parent: Parcelle, forestName: String?, rows: List<Placette>, background: Any?,
    onBack: () -> Unit, onAdd: () -> Unit, onMap: (() -> Unit)?, onJournal: (() -> Unit)?,
    onSynthesis: (() -> Unit)?, onOpen: (Placette) -> Unit, onEdit: (Placette) -> Unit,
    onDelete: (Placette) -> Unit,
) {
    var byDate by rememberSaveable(parent.id) { mutableStateOf(false) }
    var selectingSort by remember(parent.id) { mutableStateOf(false) }
    var selected by remember(parent.id) { mutableStateOf<String?>(null) }
    var areaId by rememberSaveable(parent.id) { mutableStateOf<String?>(null) }
    val (whole, points) = remember(rows, parent.id, byDate) {
        PlotNumbering.partitions(rows.filter { it.parcelleId == parent.id }, byDate)
    }
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val labels = remember(context, locale, rows, parent.id, java.util.TimeZone.getDefault().id) { plotLabels(context, whole + points) }
    val active = selected?.let { id -> whole.find { it.id == id } ?: points.find { it.id == id } }
    LaunchedEffect(active, points.size) {
        if (active == null) selected = null
        if (points.size < 2) selectingSort = false
    }
    val hasSurveys = whole.isNotEmpty()
    val heading = if (hasSurveys) R.string.plots_surveys else R.string.placettes_title
    val add = if (hasSurveys) R.string.plots_new_survey else R.string.plots_add
    val title = parcelTitle(parent)
    val forest = forestName?.trim()?.removePrefix("Forêt domaniale de ")?.takeIf { it.isNotBlank() }
    val contextLine = if (forest == null) title else stringResource(R.string.plots_pair, title, forest)
    ParcelListScaffold(background, PLOT_TAG, add, onAdd) { compact ->
        item { ParcelHeader(contextLine, background != null, onBack, heading, PLOT_TAG) }
        item { ParcelTools(compact, onMap, onJournal, onSynthesis, tag = PLOT_TAG) }
        if (!hasSurveys && points.isEmpty()) item {
            Surface(Modifier.fillMaxWidth().testTag("placettes_vide"), shape = panel, color = parcelPaper,
                contentColor = parcelInk, shadowElevation = 3.dp) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.plots_empty_title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.plots_empty_desc), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        items(whole, key = { it.id }) { survey ->
            val area = survey.surfaceM2?.takeIf { it.isFinite() && it > 0 }?.div(10_000.0) ?: parent.surfaceHa
            val label = labels.getValue(survey.id)
            ParcelCover(parent, compact, label.title, area, label.detail,
                stringResource(R.string.plots_open_survey), Icons.Filled.EditNote, PLOT_TAG, survey.id,
                { onOpen(survey) }, { selected = survey.id })
        }
        if (points.size > 1) item {
            Surface(onClick = { selectingSort = true }, modifier = Modifier.fillMaxWidth().testTag("placettes_tri"),
                shape = RoundedCornerShape(15.dp), color = parcelPaper, contentColor = parcelInk) {
                Row(Modifier.heightIn(min = 50.dp).padding(horizontal = 14.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(pluralStringResource(R.plurals.plot_count, points.size, points.size),
                        Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(Modifier.weight(1.5f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Filled.Sort, null, Modifier.size(19.dp))
                        val sort = if (byDate) R.string.parcel_list_latest else R.string.sort_by_name
                        Text(stringResource(R.string.parcel_list_sort_label, stringResource(sort)),
                            Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelMedium)
                        Icon(Icons.Filled.KeyboardArrowDown, null, Modifier.size(19.dp))
                    }
                }
            }
        }
        items(points, key = { it.id }) { plot ->
            PlotRow(plot, labels.getValue(plot.id), { onOpen(plot) }, { selected = plot.id })
        }
    }

    if (selectingSort && points.size > 1) {
        ParcelSheet(stringResource(R.string.plots_sort), { selectingSort = false }, PLOT_TAG) {
            SheetAction(stringResource(R.string.sort_by_name), "ordre_nom", if (!byDate) Icons.Filled.Check else null,
                highlighted = !byDate, prefix = PLOT_TAG) {
                byDate = false
                selectingSort = false
            }
            SheetAction(stringResource(R.string.parcel_list_latest), "ordre_date", if (byDate) Icons.Filled.Check else null,
                highlighted = byDate, prefix = PLOT_TAG) {
                byDate = true
                selectingSort = false
            }
        }
    }
    areaId?.let { id ->
        points.find { it.id == id }?.let { plot ->
            PlotAreaDialog(plot, onDismiss = { areaId = null })
        }
    }
    if (active != null) {
        val survey = active.type == "ENTIRE_PARCEL"
        ParcelSheet(labels.getValue(active.id).full, { selected = null }, PLOT_TAG) {
            SheetAction(stringResource(if (survey) R.string.plots_edit_survey else R.string.plots_edit),
                "modifier", Icons.Filled.Edit, prefix = PLOT_TAG) {
                selected = null
                onEdit(active)
            }
            if (!survey) {
                SheetAction(stringResource(R.string.placette_info_dialog_title),
                    "surface", Icons.Outlined.Info, prefix = PLOT_TAG) {
                    selected = null
                    areaId = active.id
                }
            }
            SheetAction(stringResource(if (survey) R.string.plots_delete_survey else R.string.delete_placette),
                "supprimer", Icons.Filled.Delete, destructive = true, prefix = PLOT_TAG) {
                selected = null
                onDelete(active)
            }
        }
    }
}

@Composable
internal fun PlotAreaDialog(plot: Placette, onDismiss: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val format = remember(locale) { NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 2 } }
    val circular = plot.type == "CIRC"
    val measured = plot.rayonM?.takeIf { circular && it.isFinite() && it > 0.0 }
    val area = plot.surfaceM2?.takeIf { it.isFinite() && it > 0.0 }
        ?: measured?.let { PI * it * it }?.takeIf { it.isFinite() && it > 0.0 }
    val radius = measured ?: area?.takeIf { circular }?.let { sqrt(it / PI) }
    AppMiniDialog(
        title = stringResource(R.string.placette_info_dialog_title),
        icon = Icons.Outlined.Info,
        description = if (radius != null) stringResource(R.string.plots_area_explanation) else null,
        onDismissRequest = onDismiss,
        confirmText = stringResource(R.string.diag_compris),
        onConfirm = onDismiss,
    ) {
        GeoDialogInset {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AreaLine(stringResource(R.string.plots_area_label),
                    if (area != null) stringResource(R.string.plots_area, format.format(area))
                    else stringResource(R.string.plots_no_area))
                if (radius != null) {
                    HorizontalDivider()
                    AreaLine(stringResource(R.string.plots_radius_label),
                        stringResource(R.string.plots_radius_value, format.format(radius)))
                }
            }
        }
    }
}

@Composable
private fun AreaLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, Modifier.weight(0.42f))
        Text(value, Modifier.weight(0.58f), fontWeight = FontWeight.Bold,
            textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}

@Composable
private fun PlotRow(plot: Placette, label: PlotLabel, open: () -> Unit, menu: () -> Unit) {
    val title = label.title
    val dark = darkParcels
    val ordinal = PlotNumbering.number(plot.name)
    val type = stringResource(when (plot.type) {
        "CIRC" -> R.string.sampling_mode_circular
        "FIXED_AREA" -> R.string.sampling_mode_fixed_area
        "HEX" -> R.string.sampling_shape_hexagon
        else -> R.string.plots_other
    })
    val locale = LocalConfiguration.current.locales[0]
    val area = remember(locale, plot.surfaceM2) {
        plot.surfaceM2?.takeIf { it.isFinite() && it > 0 }?.let {
            NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 2 }.format(it)
        }
    }
    val details = if (area == null) type else stringResource(R.string.plots_pair, type, stringResource(R.string.plots_area, area))
    Surface(Modifier.fillMaxWidth(), shape = panel, color = parcelPaper, contentColor = parcelInk, shadowElevation = 4.dp) {
        Row(Modifier.fillMaxWidth().padding(end = 9.dp), verticalAlignment = Alignment.Top) {
            Row(Modifier.weight(1f).testTag("placettes_ouvrir_" + plot.id).clickable(onClick = open)
                .heightIn(min = 90.dp).padding(start = 22.dp, top = 14.dp, bottom = 14.dp, end = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                // Le nom porte toujours le numéro complet. Un nom libre ne reçoit pas de rang fictif.
                if (ordinal != null && ordinal <= 99999) {
                    Surface(shape = CircleShape,
                        border = BorderStroke(1.dp, if (dark) Color(0xFF52745F) else Color(0xFFB4CFAD)),
                        color = if (dark) Color(0xFF293F34) else Color(0xFFE2EEDC),
                        contentColor = if (dark) Color(0xFFC1E2C6) else Color(0xFF254D37)) {
                        Box(Modifier.defaultMinSize(minWidth = 40.dp, minHeight = 40.dp)
                            .padding(horizontal = 7.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
                            Text(ordinal.toString(), style = if (ordinal < 100) MaterialTheme.typography.titleLarge
                                else MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp)
                        }
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    label.detail?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    Text(details, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                        color = if (dark) Color(0xFFA8D8B9) else Color(0xFF44624D))
                }
            }
            IconButton(onClick = menu, modifier = Modifier.padding(top = 9.dp).size(48.dp)
                .testTag("placettes_menu_" + plot.id)) {
                Box(Modifier.size(35.dp).background(if (dark) Color(0xFF293C32) else Color(0xFFE2ECDB), CircleShape),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.MoreVert, stringResource(R.string.parcel_list_menu, label.full))
                }
            }
        }
    }
}
