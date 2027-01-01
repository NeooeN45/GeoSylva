package com.forestry.counter.presentation.screens.packs

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.forestry.counter.R
import com.forestry.counter.domain.model.pack.GeoPackDescriptor
import com.forestry.counter.domain.model.pack.PackStatus
import com.forestry.counter.domain.usecase.pack.*
import com.forestry.counter.presentation.utils.DateTimeFormatter as DisplayDates
import com.forestry.counter.presentation.viewmodel.PackManagerViewModel
import java.util.Date
import kotlinx.serialization.json.*

@Composable
internal fun DepartmentUpdates(outlines: List<DepartmentOutline>, state: PackManager.PackState, busy: Boolean,
    lastCheck: Long, wifi: Boolean, automatic: Boolean, configure: (Boolean, Boolean) -> Unit, add: () -> Unit,
    details: (GeoPackDescriptor) -> Unit, prepare: (String) -> Unit, storage: () -> Unit) {
    val c = deptColors
    val offered = state.offers().associateBy { it.id }
    val updates = offered.values.filter { it.status == PackStatus.UPDATE_PENDING }.map { it.id }.toSet()
    val installed = state.activePacks.filter { it.departmentFile() }
        .sortedWith(compareByDescending<GeoPackDescriptor> { it.id in updates }.thenBy { it.codeINSEE })
    val fresh = !state.catalogFromCache && !state.catalogRefreshing && state.catalogIssue == null && state.catalogError == null
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        DeptTitle(stringResource(R.string.dept_updates), Modifier.weight(1f))
        if (updates.isNotEmpty()) DeptBadge(pluralStringResource(R.plurals.dept_available, updates.size, updates.size), true)
    }
    DeptNote(if (lastCheck == 0L) stringResource(R.string.dept_never)
        else stringResource(R.string.dept_date, DisplayDates.displayDateTime()
            .format(Date(lastCheck))), Modifier.padding(top = 6.dp, bottom = 15.dp))
    if (installed.isEmpty()) DeptNote(stringResource(R.string.dept_none), Modifier.padding(bottom = 14.dp))
    for (pack in installed) {
        val update = offered[pack.id]?.takeIf { it.id in updates }
        val outline = outlines.firstOrNull { it.code == pack.codeINSEE }
        DepartmentCard(pack, outline, update, fresh && offered[pack.id]?.version == pack.version, busy,
            { details(pack) }, { prepare(pack.id) })
        Spacer(Modifier.height(12.dp))
    }
    DeptButton(stringResource(R.string.dept_add), add, "add", !busy, Icons.Default.Add, outlined = true)
    DeptTitle(stringResource(R.string.dept_downloads), Modifier.padding(top = 17.dp, bottom = 5.dp), true)
    DeptSwitch(stringResource(R.string.dept_wifi), Icons.Default.Wifi, wifi, "wifi") { configure(it, automatic) }
    HorizontalDivider(color = c.line)
    DeptSwitch(stringResource(R.string.dept_auto), Icons.Default.Sync, automatic, "auto",
        stringResource(if (automatic) R.string.dept_weekly else R.string.dept_manual)) { configure(wifi, it) }
    Spacer(Modifier.height(16.dp))
    HorizontalDivider(color = c.line)
    Row(Modifier.fillMaxWidth().clickable(onClick = storage).testTag("dept_storage").padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).background(c.sky, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Storage, null, tint = c.sea)
        }
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(stringResource(R.string.dept_volume), fontWeight = FontWeight.Bold, color = c.ink, fontSize = 15.sp)
            val free = state.availableStorageBytes
            DeptNote(if (free != null) stringResource(R.string.dept_size, humanBytes(state.diskUsageBytes), humanBytes(free))
                else humanBytes(state.diskUsageBytes))
        }
        Icon(Icons.Default.ChevronRight, null, tint = c.muted)
    }
}

@Composable
private fun DepartmentCard(active: GeoPackDescriptor, outline: DepartmentOutline?, update: GeoPackDescriptor?,
    current: Boolean, busy: Boolean, showDetails: () -> Unit, prepare: () -> Unit) {
    val c = deptColors
    Surface(color = c.card, shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, c.line), shadowElevation = 2.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
            Row(Modifier.fillMaxWidth().clickable(onClick = showDetails).testTag("dept_details_" + active.codeINSEE)
                .padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                DeptIdentity(outline, active.codeINSEE, Modifier.weight(1f), update != null,
                    active.editionLabel() + " · " + active.sizeLabel())
                if (update == null && current) DeptBadge(stringResource(R.string.dept_current))
                Icon(Icons.Default.ChevronRight, null, Modifier.size(22.dp), tint = c.muted)
            }
            if (update != null) {
                HorizontalDivider(color = c.line)
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Layers, null, Modifier.size(17.dp), tint = c.muted)
                    Spacer(Modifier.width(6.dp))
                    Text(update.layersLabel(), color = c.ink, fontSize = 14.sp, lineHeight = 18.sp)
                }
                DeptNote(stringResource(R.string.dept_new, update.editionLabel()), Modifier.padding(top = 5.dp, bottom = 12.dp))
                DeptButton(stringResource(R.string.dept_update) + " · " + update.sizeLabel(), prepare,
                    "update_" + active.codeINSEE, !busy, Icons.Default.FileDownload)
                DeptNote(stringResource(R.string.dept_safe), Modifier.padding(vertical = 12.dp), Icons.Default.VerifiedUser)
            }
        }
    }
}

@Composable
internal fun PackFacts(pack: GeoPackDescriptor, outlines: List<DepartmentOutline>, showSources: Boolean = false) {
    DeptIdentity(outlines.firstOrNull { it.code == pack.codeINSEE }, pack.codeINSEE,
        Modifier.fillMaxWidth().padding(vertical = 10.dp), hint = pack.editionLabel() + " · " + pack.sizeLabel())
    DeptNote(pack.name, icon = Icons.Default.Layers)
    if (pack.forestryLayerCounts.isEmpty()) DeptNote(pack.layersLabel()) else {
        for ((key, count) in pack.forestryLayerCounts) {
            val label = when (key) {
                "cadastre" -> stringResource(R.string.dept_cadastre)
                "public_forests" -> stringResource(R.string.dept_forest)
                "onf_parcels" -> stringResource(R.string.dept_onf)
                "lieux" -> stringResource(R.string.parcel_ctx_local)
                "vegetation" -> stringResource(R.string.parcel_info_veg_map)
                "anciennete" -> stringResource(R.string.dept_old)
                "ser" -> stringResource(R.string.dept_ser)
                "zonages" -> stringResource(R.string.dept_zones)
                "routes" -> stringResource(R.string.dept_routes)
                "eau" -> stringResource(R.string.dept_topo)
                "plans_eau" -> stringResource(R.string.dept_water)
                "relief" -> stringResource(R.string.parcel_info_terrain)
                "porteur" -> stringResource(R.string.dept_porteur)
                "skidder" -> stringResource(R.string.dept_skidder)
                else -> key
            }
            DeptNote(when (key) {
                "relief", "porteur", "skidder" -> pluralStringResource(R.plurals.dept_rasters, count, label, count)
                "cadastre", "public_forests", "onf_parcels" -> "$label · $count"
                else -> pluralStringResource(R.plurals.dept_fragments, count, label, count)
            })
        }
        val excluded = pack.forestryQuarantinedCounts.values.sum()
        if (excluded > 0) DeptNote(stringResource(R.string.dept_excluded, excluded))
    }
    if (showSources) {
        val sources = remember(pack.signedManifest) {
            runCatching {
                val metadata = Json.parseToJsonElement(requireNotNull(pack.signedManifest).manifestJson).jsonObject
                val layers = metadata["layers"]?.jsonArray.orEmpty().map { it.jsonObject }
                layers.ifEmpty { listOf(metadata) }.mapNotNull { item ->
                    val credit = item["attribution"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    listOfNotNull(credit, item["source_edition"]?.jsonPrimitive?.contentOrNull,
                        item["licence"]?.jsonPrimitive?.contentOrNull).joinToString(" · ")
                }.distinct()
            }.getOrDefault(emptyList())
        }
        sources.forEach { DeptNote(it, Modifier.padding(top = 5.dp)) }
    }
    Spacer(Modifier.height(10.dp))
}
