package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.R
import com.forestry.counter.data.packs.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.style.TextAlign
import com.forestry.counter.domain.calculation.pricing.FrenchRegion
import com.forestry.counter.presentation.utils.DateTimeFormatter as DisplayDates

@Composable
internal fun InfoHeading(label: Int) {
    Text(stringResource(label), Modifier.padding(top = 12.dp, bottom = 6.dp),
        fontWeight = FontWeight.Bold, fontSize = 17.sp)
}

@Composable
internal fun InfoNote(value: String, warn: Boolean = false) {
    val warning = warn && !darkParcels
    Surface(color = if (warning) Color(0xFFFAEFD8) else infoTint, shape = RoundedCornerShape(13.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(value, Modifier.padding(12.dp), color = if (warning) Color(0xFF774A0F) else infoGreen,
            fontSize = 13.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun InfoRow(title: Int, value: String?, optional: Boolean = false) {
    if (optional && value.isNullOrBlank()) return
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(title), Modifier.weight(1f), color = infoGrey, fontSize = 14.sp, lineHeight = 18.sp)
        Text(value?.takeIf(String::isNotBlank) ?: stringResource(R.string.parcel_info_unknown),
            Modifier.weight(1.05f), fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End)
    }
    HorizontalDivider(color = infoGrey.copy(alpha = 0.18f))
}

@Composable
private fun Next(label: Int, target: InfoPage, navigate: (InfoPage) -> Unit) {
    TextButton(onClick = { navigate(target) }, modifier = Modifier.fillMaxWidth().testTag("infos_vers_" + target.name)) {
        Text(stringResource(label), Modifier.weight(1f), color = infoGreen)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = infoGreen)
    }
}

@Composable
internal fun ParcelInfoDetail(page: InfoPage, info: ParcelCardInfo, change: (ParcelDraft) -> Unit, go: (InfoPage) -> Unit) {
    when (page) {
        InfoPage.IDENTITY -> ParcelIdentityDetail(info, change)
        InfoPage.RELIEF -> ReliefDetail(info)
        InfoPage.SOURCES -> SourcesDetail(info)
        InfoPage.VEGETATION -> {
            if (info.map.context == null) InfoRow(R.string.parcel_info_veg_map, stringResource(R.string.parcel_info_missing))
            else {
                InfoNote(stringResource(R.string.parcel_ctx_basis))
                Distribution(info, "vegetation", R.string.parcel_info_veg_map)
                Distribution(info, "anciennete", R.string.parcel_ctx_older)
            }
            InfoRow(R.string.parcel_info_veg_goal, info.parcel.targetSpeciesCsv)
            InfoNote(stringResource(R.string.parcel_info_veg_warn))
        }
        InfoPage.ACCESS -> {
            InfoRow(R.string.parcel_info_access, info.draft.access)
            if (info.map.context != null) AccessDetails(info, info.map.context)
            else {
                InfoRow(R.string.parcel_info_road, stringResource(R.string.parcel_info_missing))
                InfoRow(R.string.parcel_info_hydro, stringResource(R.string.parcel_info_missing))
                InfoNote(stringResource(R.string.parcel_info_scope), true)
            }
        }
        InfoPage.NATURE -> StationDetail(info)
        else -> return
    }
    if (page in listOf(InfoPage.ACCESS, InfoPage.RELIEF, InfoPage.IDENTITY))
        Next(R.string.parcel_info_manual, InfoPage.FIELD, go)
    if (page != InfoPage.SOURCES) Next(R.string.parcel_info_sources, InfoPage.SOURCES, go)
}

@Composable
private fun ParcelIdentityDetail(info: ParcelCardInfo, change: (ParcelDraft) -> Unit) {
    val p = info.parcel
    InfoRow(R.string.name, info.draft.name)
    InfoRow(R.string.parcel_info_forest, info.parent)
    InfoRow(R.string.parcel_info_forest_id, info.forest?.sourceForestId, true)
    InfoRow(R.string.parcel_info_territory, info.municipality)
    InfoRow(R.string.parcel_info_insee, p.codeInseeCommune ?: info.map.locality?.insee)
    InfoRow(R.string.parcel_info_department, info.department?.let { it.name + " · " + it.code } ?: info.forest?.departement)
    InfoRow(R.string.parcel_info_region, info.department?.code?.let { FrenchRegion.fromDepartment(it)?.labelFr })
    info.count?.let {
        InfoRow(R.string.parcel_info_plot_count, it.points.toString())
        if (it.whole > 0) InfoRow(R.string.parcel_info_survey_count, it.whole.toString())
    }
    InfoNote(stringResource(R.string.parcel_info_indication))
    InfoHeading(R.string.parcel_info_identity)
    val f = info.map.footprint
    if (f == null) InfoNote(stringResource(if (info.loading) R.string.loading else R.string.parcel_info_no_geometry))
    else {
        InfoRow(R.string.parcel_info_surface, stringResource(R.string.parcel_info_sq, info.format(f.area)))
        InfoRow(R.string.parcel_info_boundary, stringResource(R.string.parcel_info_m, info.format(f.perimeter)))
        InfoRow(R.string.parcel_info_polygon, f.parts.toString())
        InfoRow(R.string.parcel_info_holes, f.holes.toString())
        InfoRow(R.string.parcel_info_point, info.format(f.inside.second, 6) + "° · " + info.format(f.inside.first, 6) + "°")
        InfoRow(R.string.parcel_info_projection, if (f.lambert) "Lambert-93" else stringResource(R.string.parcel_info_approx))
    }
    if (info.map.context != null) Distribution(info, "lieux", R.string.parcel_ctx_local)
    ParcelCoordinates(info, change)
    for (layer in listOf(ParcelLayer.FORESTS, ParcelLayer.ONF)) {
        val records = info.map.layers[layer] ?: continue
        if (records.items.isEmpty()) continue
        InfoHeading(layer.title)
        LayerNotice(records)
        records.items.forEach { item -> RecordDetails(info, item) }
    }
}

@Composable
private fun ParcelCoordinates(info: ParcelCardInfo, change: (ParcelDraft) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { open = !open }, modifier = Modifier.testTag("parcelles_donnees_contour")) {
        Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
        Text(stringResource(R.string.parcel_info_vertices))
    }
    if (open) {
        val official = info.parcel.geometrieIgnWkt?.takeIf(String::isNotBlank)
        OutlinedTextField(
            value = official ?: info.draft.shape, readOnly = official != null, maxLines = 4,
            onValueChange = { change(info.draft.copy(shape = it)) },
            label = { Text(stringResource(R.string.parcelle_shape)) },
            modifier = Modifier.fillMaxWidth().testTag("infos_contour"),
        )
    }
}

@Composable
private fun ReliefDetail(info: ParcelCardInfo) {
    info.map.context?.field?.let { field ->
        field.laser?.let { InfoNote(it.laserNote()) }
        InfoNote(field.weatherNote())
    }
    val r = info.map.relief
    if (r == null) {
        InfoNote(stringResource(if (info.loading) R.string.loading else R.string.parcel_info_terrain_absent))
        InfoRow(R.string.parcel_info_alt, info.draft.altitude ?: info.mapAltitude)
        InfoRow(R.string.parcel_info_slope, info.draft.slope ?: info.mapSlope)
        InfoRow(R.string.parcelle_aspect, info.draft.aspect ?: info.suggestionAspect)
        if (info.station != null) InfoNote(stringResource(R.string.parcel_info_site_origin))
        return
    }
    InfoNote(stringResource(R.string.parcel_info_terrain_grid, r.samples, r.intervals + 1))
    if (info.map.context != null) InfoNote(stringResource(R.string.parcel_ctx_terrain))
    if (r.partial) InfoNote(stringResource(R.string.parcel_info_terrain_part), true)
    InfoHeading(R.string.parcel_info_alt)
    InfoMetrics(listOf(
        R.string.parcel_info_min to stringResource(R.string.parcel_info_m, r.min.toString()),
        R.string.parcel_info_mean to stringResource(R.string.parcel_info_m, info.format(r.mean, 1)),
        R.string.parcel_info_max to stringResource(R.string.parcel_info_m, r.max.toString()),
    ))
    InfoRow(R.string.parcel_info_mean_slope, stringResource(R.string.parcel_info_pct, info.format(r.slope, 1)))
    InfoRow(R.string.parcel_info_p90, stringResource(R.string.parcel_info_pct, info.format(r.p90, 1)))
    InfoRow(R.string.parcel_info_exposure, r.dominant?.let { stringResource(directions[it]) } ?: "—")
    InfoHeading(R.string.parcel_info_orientations)
    (r.directions + r.flat).forEachIndexed { index, n ->
        val fraction = n.toFloat() / r.samples
        InfoRow(directions.getOrNull(index) ?: R.string.parcel_info_flat,
            stringResource(R.string.parcel_info_pct, info.format(fraction * 100.0, 1)))
        LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth(), color = infoGreen, trackColor = infoTint)
    }
    InfoNote(stringResource(R.string.parcel_info_terrain_calc))
}

private val ParcelLayer.title: Int get() = when (this) {
    ParcelLayer.CADASTRE -> R.string.parcel_info_cadastre
    ParcelLayer.FORESTS -> R.string.parcel_info_public
    ParcelLayer.ONF -> R.string.parcel_info_onf
}

@Composable
private fun LayerNotice(layer: ParcelLayerInfo) {
    val msg = when {
        layer.failed -> R.string.parcel_info_error
        !layer.available -> R.string.parcel_info_unavailable
        layer.limited -> R.string.parcel_info_limited
        layer.items.isEmpty() -> R.string.parcel_info_none
        else -> null
    }
    if (msg != null) InfoNote(stringResource(msg), layer.failed || layer.limited)
    if (layer.excluded > 0) InfoRow(R.string.parcel_info_excluded, layer.excluded.toString())
}

@Composable
private fun parcelRecordOrigin(source: String?): String? = when (source?.trim()?.lowercase()) {
    "manual" -> stringResource(R.string.forest_list_manual)
    "import" -> stringResource(R.string.forest_list_import)
    "sync" -> stringResource(R.string.forest_list_sync)
    "gps" -> "GPS"
    else -> source // Conserver les références détaillées fournies par les jeux de données.
}

@Composable
private fun parcelLocationMode(mode: String?): String? = when (mode?.trim()?.uppercase()) {
    "MAP_CADASTRE" -> stringResource(R.string.parcel_info_cadastre)
    "MAP_ONF" -> stringResource(R.string.parcel_info_onf)
    "GPS_IGN" -> "GPS · IGN"
    else -> mode
}

@Composable
private fun SourcesDetail(info: ParcelCardInfo) {
    val p = info.parcel
    InfoNote(stringResource(R.string.parcel_info_derived))
    InfoRow(R.string.parcel_info_source_ref, parcelRecordOrigin(p.source))
    info.map.context?.let { details ->
        InfoHeading(R.string.dept_context)
        InfoNote(stringResource(R.string.parcel_ctx_avail, "Dordogne · v" + details.version))
        details.sources.forEach { Text(it, fontSize = 13.sp, lineHeight = 18.sp,
            modifier = Modifier.padding(vertical = 5.dp)) }
    }
    StationDate(info)
    InfoRow(R.string.parcel_info_geometry_status, parcelLocationMode(p.localisationMode), true)
    InfoRow(R.string.parcel_info_department, DepartmentTimberPack.ATTRIBUTION)
    InfoRow(R.string.parcel_info_terrain, info.map.relief?.let {
        stringResource(R.string.parcel_info_terrain_grid, it.samples, it.intervals + 1)
    } ?: stringResource(R.string.parcel_info_no_elevation))
    if (info.loading) InfoNote(stringResource(R.string.parcel_info_pack_loading))
    else if (info.map.footprint == null) InfoNote(stringResource(R.string.parcel_info_no_geometry))
    info.map.layers.forEach { (key, layer) ->
        InfoHeading(key.title)
        LayerNotice(layer)
        if (layer.available) {
            layer.coverage?.let { InfoRow(R.string.parcel_info_coverage, stringResource(R.string.parcel_info_pct, info.format(it))) }
            layer.sources.forEach { Text(it, fontSize = 13.sp, lineHeight = 18.sp) }
        }
    }
    InfoNote(stringResource(R.string.parcel_info_absent))
}

@Composable
internal fun cadastralSummary(info: ParcelCardInfo): String {
    val layer = info.map.cadastre
    val known = listOfNotNull(info.parcel.sectionCadastrale, info.parcel.numeroCadastral).joinToString(" · ")
    return when {
        layer.items.size == 1 -> stringResource(R.string.parcel_info_match)
        layer.items.size > 1 -> stringResource(R.string.parcel_info_matches, layer.items.size)
        known.isNotBlank() -> known
        info.loading -> stringResource(R.string.loading)
        layer.limited -> stringResource(R.string.parcel_info_partial)
        layer.available -> stringResource(R.string.parcel_info_none)
        else -> stringResource(R.string.parcel_info_no_cadastre)
    }
}

@Composable
internal fun ParcelCadastre(info: ParcelCardInfo) {
    var query by rememberSaveable { mutableStateOf("") }
    val layer = info.map.cadastre
    val hits = remember(layer, query) {
        val q = query.replace(" ", "").replace("·", "")
        layer.items.filter { it.id.contains(q, true) || it.label.replace(" · ", "").contains(q, true) }
    }
    LazyColumn(Modifier.fillMaxWidth().testTag("infos_cadastre_liste")) {
        item { StoredReference(info) }
        if (info.loading) item { InfoNote(stringResource(R.string.parcel_info_pack_loading)) }
        else if (info.map.footprint == null) item { InfoNote(stringResource(R.string.parcel_info_no_geometry)) }
        else item { LayerNotice(layer) }
        if (layer.items.isNotEmpty()) item {
            InfoMetrics(listOf(R.string.parcel_info_results to layer.items.size.toString(),
                R.string.parcel_info_coverage to layer.coverage?.let { stringResource(R.string.parcel_info_pct, info.format(it, 1)) }))
            InfoNote(stringResource(R.string.parcel_info_explain), true)
            OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true,
                label = { Text(stringResource(R.string.parcel_info_find)) }, shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("infos_filtre"))
            if (hits.isEmpty()) InfoNote(stringResource(R.string.parcel_info_no_result))
        }
        items(hits, key = { it.id }) { item -> RecordDetails(info, item) }
    }
}

@Composable
private fun StoredReference(info: ParcelCardInfo) {
    val p = info.parcel
    val id = listOfNotNull(p.sectionCadastrale, p.numeroCadastral).joinToString(" · ")
    val area = p.contenanceCadastraleHa ?: info.station?.surfaceCadastraleHa
    val nature = p.natureCadastraleCode ?: info.station?.natureCadastraleCode
    if (id.isBlank() && area == null && nature.isNullOrBlank()) return
    InfoHeading(R.string.parcel_info_record_ref)
    InfoRow(R.string.parcel_info_code, id, true)
    InfoRow(R.string.parcel_info_total, area?.let { parcelArea(it) }, true)
    InfoRow(R.string.parcel_info_nature_code, nature, true)
}

@Composable
private fun StationDate(info: ParcelCardInfo) {
    val station = info.station ?: return
    InfoHeading(R.string.parcel_info_station)
    val format = DisplayDates.displayDate(info.locale)
    InfoRow(R.string.parcel_info_date, station.fetchedAt?.takeIf { it > 0 }?.let { format.format(java.util.Date(it)) })
}

@Composable
private fun StationDetail(info: ParcelCardInfo) {
    val station = info.station
    StationDate(info)
    val ser = if (!info.parcel.codeSer.isNullOrBlank() || !info.parcel.nomSer.isNullOrBlank())
        listOfNotNull(info.parcel.codeSer, info.parcel.nomSer) else listOfNotNull(station?.codeSer, station?.nomSer)
    if (ser.isNotEmpty() || info.map.context == null) InfoRow(R.string.parcel_info_ser, ser.joinToString(" · "))
    if (info.map.context != null) {
        Distribution(info, "ser", R.string.parcel_info_ser)
        Distribution(info, "zonages", R.string.parcel_ctx_zones)
        InfoNote(stringResource(R.string.parcel_ctx_context))
    }
    if (info.zones.isEmpty() && info.map.context == null) InfoNote(stringResource(R.string.parcel_info_no_zones) + " · ZNIEFF / Natura 2000")
    if (info.zones.isNotEmpty()) {
        InfoNote(info.zones.joinToString(" · "))
        InfoRow(R.string.parcel_info_id, listOfNotNull(station?.natura2000Code, station?.natura2000Nom).joinToString(" · "), true)
    }
    if (station != null) {
        if (station.isForetAncienne) InfoRow(R.string.parcel_info_old_forest, stringResource(R.string.parcel_info_yes))
        InfoRow(R.string.parcel_info_fire, station.risqueIncendieZone, true)
        InfoRow(R.string.parcel_info_flood, station.risqueInondation, true)
        InfoRow(R.string.parcel_info_soil_texture, station.soilTexture, true)
        InfoRow(R.string.parcel_info_soil_drain, station.soilDrainage, true)
        InfoRow(R.string.parcel_info_soil_ph, station.soilPhTerrain?.let { info.format(it) }, true)
        InfoRow(R.string.parcel_info_depth, station.soilProfondeurCm?.toString(), true)
        InfoRow(R.string.parcel_info_bedrock, station.rocheMere, true)
        InfoRow(R.string.parcel_info_climate, station.climateType, true)
        InfoRow(R.string.parcel_info_temperature, station.tempMoyC?.let { info.format(it) }, true)
        InfoRow(R.string.parcel_info_rain, station.precipMmAn?.let { info.format(it) }, true)
    }
    InfoNote(stringResource(R.string.parcel_info_ecology), true)
}

@Composable
private fun RecordDetails(info: ParcelCardInfo, record: ParcelOverlap) {
    var expanded by rememberSaveable(record.id) { mutableStateOf(false) }
    Surface(onClick = { expanded = !expanded }, color = Color.Transparent, contentColor = LocalContentColor.current,
        modifier = Modifier.fillMaxWidth().testTag("infos_ref_" + record.id)) {
        Row(Modifier.heightIn(min = 50.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
            Text(record.label, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(stringResource(R.string.parcel_info_sq, info.format(record.area)), color = infoGreen, fontSize = 14.sp)
        }
    }
    if (expanded) {
        if (record.area < 100.0) InfoNote(stringResource(R.string.parcel_info_small), true)
        InfoRow(R.string.parcel_info_id, record.id)
        InfoRow(R.string.parcel_info_forest, record.forest, true)
        InfoRow(R.string.parcel_info_territory, record.municipality, true)
        InfoRow(R.string.parcel_info_insee, record.insee, true)
        InfoRow(R.string.parcel_info_sheet, record.sheet, true)
        InfoRow(R.string.parcel_info_total, record.registeredArea?.let { stringResource(R.string.parcel_info_sq, info.format(it)) }, true)
        info.map.footprint?.let {
            InfoRow(R.string.parcel_info_fraction, stringResource(R.string.parcel_info_pct, info.format(record.area * 100 / it.area, 3)))
        }
    }
    HorizontalDivider(color = infoGrey.copy(alpha = 0.18f))
}

@Composable
internal fun proximityLabel(info: ParcelCardInfo, item: Proximity): String =
    if (item.metres <= 0.01) stringResource(R.string.parcel_ctx_touches, item.label)
    else stringResource(R.string.parcel_ctx_distance, item.label, info.format(item.metres, 1))

@Composable
private fun Distribution(info: ParcelCardInfo, key: String, title: Int) {
    val context = info.map.context ?: return
    InfoHeading(title)
    val shares = context.layers[key]
    when {
        shares == null -> InfoNote(stringResource(R.string.parcel_info_unavailable))
        shares.isEmpty() -> InfoNote(stringResource(R.string.parcel_ctx_none))
        else -> shares.forEach { (name, value) -> Share(info, name, value) }
    }
}

@Composable
private fun Share(info: ParcelCardInfo, name: String, percent: Double) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f).padding(end = 10.dp), fontSize = 14.sp, lineHeight = 19.sp)
        Text(stringResource(R.string.parcel_info_pct, if (percent < 0.1) "< " + info.format(0.1, 1)
            else info.format(percent, 1)), color = infoGreen, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
    LinearProgressIndicator(progress = { (percent / 100).toFloat().coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().height(4.dp), color = infoGreen, trackColor = infoTint)
}

@Composable
private fun AccessDetails(info: ParcelCardInfo, context: ParcelContext) {
    context.field?.river?.let { InfoNote(it.waterNote()) }
    InfoNote(stringResource(R.string.parcel_ctx_roadnote))
    for ((key, title) in listOf("routes" to R.string.parcel_ctx_road, "eau" to R.string.parcel_ctx_line,
        "plans_eau" to R.string.parcel_ctx_water)) {
        val label = context.nearest[key]?.let { proximityLabel(info, it) }
        InfoRow(title, label ?: stringResource(if (key in context.incomplete)
            R.string.parcel_info_unavailable else R.string.parcel_ctx_range))
    }
    InfoHeading(R.string.parcel_ctx_tools)
    Text(stringResource(R.string.parcel_ctx_model), fontSize = 13.sp, lineHeight = 18.sp, color = infoGrey)
    for ((key, title) in listOf("porteur" to R.string.parcel_ctx_forwarder, "skidder" to R.string.parcel_ctx_skidder)) {
        InfoHeading(title)
        val shares = context.machines[key]
        if (shares.isNullOrEmpty()) InfoNote(stringResource(R.string.parcel_info_unavailable))
        else shares.forEach { (category, percent) ->
            val label = when (category) {
                0 -> stringResource(R.string.parcel_info_unknown)
                1 -> stringResource(R.string.parcel_ctx_inaccessible)
                2 -> stringResource(R.string.parcel_ctx_steep)
                else -> listOf("0–250 m", "250–500 m", "500–1 000 m", "1 000–1 500 m",
                    "1 500–2 000 m", "> 2 000 m")[category - 3]
            }
            Share(info, label, percent)
        }
    }
    InfoNote(stringResource(R.string.parcel_ctx_warning), true)
}
