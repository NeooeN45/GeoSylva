package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.forestry.counter.domain.model.Parcelle
import com.forestry.counter.domain.model.Foret
import com.forestry.counter.domain.model.StationEnvironnementale
import com.quintessences.geosylva.cartography.ui.dialog.*
import java.util.Locale

internal enum class InfoPage(val title: Int) {
    OVERVIEW(R.string.parcelle_defaults_title), DATA(R.string.parcel_info_title_data),
    FIELD(R.string.parcel_info_title_field), IDENTITY(R.string.parcel_info_identity),
    CADASTRE(R.string.parcel_info_cadastre), RELIEF(R.string.parcel_info_terrain),
    VEGETATION(R.string.parcel_info_vegetation), ACCESS(R.string.parcel_info_water),
    NATURE(R.string.parcel_info_nature), SOURCES(R.string.parcel_info_sources);

    val tab get() = if (this == OVERVIEW || this == FIELD) this else DATA
    val isDetail get() = this != tab
}

internal val infoGreen: Color @Composable get() = if (darkParcels) Color(0xFFB4E6C1) else Color(0xFF125335)
internal val infoTint: Color @Composable get() = if (darkParcels) Color(0xFF2D4035) else Color(0xFFE9F1E3)
internal val infoGrey: Color @Composable get() = if (darkParcels) Color(0xFFC6CFC6) else Color(0xFF48584D)

internal val directions = listOf(
    R.string.parcel_info_north, R.string.parcel_info_northeast, R.string.parcel_info_east,
    R.string.parcel_info_southeast, R.string.parcel_info_south, R.string.parcel_info_southwest,
    R.string.parcel_info_west, R.string.parcel_info_northwest,
)

internal data class ParcelCardInfo(
    val parcel: Parcelle, val forest: Foret?, val parent: String?, val count: PlotSummary?,
    val map: ParcelMapInfo, val loading: Boolean, val locale: Locale, val department: ForestDepartment?,
    val suggestionAspect: String?, val draft: ParcelDraft, val station: StationEnvironnementale?,
) {
    val municipality get() = parcel.nomCommune?.takeIf { it.isNotBlank() }
        ?: map.locality?.takeIf { parcel.codeInseeCommune == null || parcel.codeInseeCommune == it.insee }?.municipality
    val suggestedRelief get() = map.relief?.takeUnless { it.partial }
    fun format(n: Double, digits: Int = 2) = displayNumber(n, digits, locale)
    val mapSurface get() = map.footprint?.let { format(it.area / 10000.0, if (it.area < 100) 4 else 2) }
    val mapAltitude get() = suggestedRelief?.let { format(it.mean, 0) }
        ?: station?.altitudeM?.takeIf { it.isFinite() && it in -500.0..9000.0 }?.let { format(it, 1) }
    val mapSlope get() = suggestedRelief?.let { format(it.slope, 1) }
        ?: station?.slopePct?.takeIf { it.isFinite() && it >= 0.0 }?.let { format(it, 1) }
    val zones get() = buildList {
        if (station?.znieffType1 == true) add("ZNIEFF I")
        if (station?.znieffType2 == true) add("ZNIEFF II")
        if (!station?.natura2000Code.isNullOrBlank() || !station?.natura2000Nom.isNullOrBlank()) add("Natura 2000")
    }
}

@Composable
internal fun ParcelInfoDialog(
    parcel: Parcelle, forest: Foret?, parent: String?, count: PlotSummary?, allowOnf: Boolean,
    busy: Boolean, error: String?, dismiss: () -> Unit, station: StationEnvironnementale? = null,
    save: (Parcelle) -> Unit,
) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val source = remember(context) { ParcelInfoSource(context) }
    var draft by remember(parcel) { mutableStateOf(ParcelDraft(parcel, locale)) }
    val geometry = if (parcel.geometrieIgnWkt.isNullOrBlank() && parcel.shape.orEmpty() != draft.shape)
        parcel.copy(shape = draft.shape) else parcel
    // Une activation automatique doit actualiser les suggestions sans réinitialiser la saisie.
    val packs = remember(context) { com.forestry.counter.domain.usecase.pack.PackManager.getInstance(context.applicationContext) }
    val packState by packs.packState.collectAsState()
    val result = key(geometry, allowOnf, packState.activePacks) {
        val lookup by produceState<ParcelMapInfo?>(null) {
            if (geometry != parcel) kotlinx.coroutines.delay(330)
            value = source.load(geometry, allowOnf)
        }
        lookup
    }
    val map = result ?: ParcelMapInfo()
    val dep = remember(result, forest, parcel) {
        val catalog = ForestDepartments(map.departments)
        val insee = parcel.codeInseeCommune?.trim()?.uppercase()
        val code = insee?.takeIf { it.length == 5 }?.let { it.take(if (it.startsWith("97") || it.startsWith("98")) 3 else 2) }
        catalog.resolve(code) ?: catalog.resolve(map.locality?.department) ?: catalog.resolve(map.territorialMatch)
            ?: catalog.resolve(forest?.departement)
    }
    val usable = map.relief?.takeUnless { it.partial }
    val aspect = if (usable == null) station?.aspectLabel?.takeIf { it.isNotBlank() }
        else usable.dominant?.let { stringResource(directions[it]) }
    val info = ParcelCardInfo(geometry, forest, parent, count, map, result == null, locale, dep, aspect, draft, station)
    InfoFrame(info, busy, error, dismiss, { draft = it }) {
        save(draft.applyTo(parcel, info.map.footprint?.area?.div(10000.0)))
    }
}

@Composable
private fun InfoFrame(info: ParcelCardInfo, busy: Boolean, error: String?, dismiss: () -> Unit,
    change: (ParcelDraft) -> Unit, save: () -> Unit) {
    var page by rememberSaveable { mutableStateOf(InfoPage.OVERVIEW) }
    val navigate: (InfoPage) -> Unit = { if (!busy) page = it }
    val back = { if (page.isDetail) navigate(InfoPage.DATA) else dismiss() }
    GeoContextDialog(
        kind = GeoDialogKind.EDIT, bodyOwnsScroll = true,
        onDismissRequest = { if (!busy) back() },
        title = { FrameTitle(page, busy, dismiss) },
        icon = {
            if (page.isDetail) {
                IconButton(onClick = { navigate(InfoPage.DATA) }, enabled = !busy, modifier = Modifier.testTag("infos_retour")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                }
            } else Icon(Icons.Default.Edit, null)
        },
        dismissButton = { GeoDialogDismissButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) } },
        confirmButton = {
            GeoDialogConfirmButton(onClick = save, enabled = !busy && info.draft.valid) {
                Text(stringResource(R.string.save))
            }
        },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 566.dp).testTag("infos_fiche")) {
                if (page != InfoPage.OVERVIEW) InfoTabs(page.tab, navigate)
                if (error != null || !info.draft.valid) {
                    Text(error ?: stringResource(R.string.parcel_info_validate),
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                InfoBody(page, info, change, navigate)
            }
        },
    )
}

@Composable
private fun FrameTitle(page: InfoPage, busy: Boolean, dismiss: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(page.title), Modifier.weight(1f), fontSize = 19.sp, fontWeight = FontWeight.Bold)
        IconButton(onClick = dismiss, enabled = !busy, modifier = Modifier.testTag("infos_fermer")) {
            Icon(Icons.Default.Close, stringResource(R.string.close))
        }
    }
}

@Composable
private fun InfoBody(page: InfoPage, info: ParcelCardInfo, change: (ParcelDraft) -> Unit, navigate: (InfoPage) -> Unit) {
    val dataScroll = rememberScrollState()
    key(page) {
        val scroll = if (page == InfoPage.DATA) dataScroll else rememberScrollState()
        if (page == InfoPage.CADASTRE) ParcelCadastre(info) else {
            Column(Modifier.fillMaxWidth().verticalScroll(scroll).testTag("infos_contenu")) {
                when (page) {
                    InfoPage.OVERVIEW, InfoPage.DATA -> ParcelInformation(info, page, navigate)
                    InfoPage.FIELD -> ParcelTerrainForm(info, change)
                    else -> ParcelInfoDetail(page, info, change, navigate)
                }
            }
        }
    }
}

@Composable
private fun InfoTabs(active: InfoPage, navigate: (InfoPage) -> Unit) {
    val tabs = listOf(InfoPage.OVERVIEW to R.string.parcel_info_overview,
        InfoPage.DATA to R.string.parcel_info_data, InfoPage.FIELD to R.string.parcel_info_field)
    Row(Modifier.fillMaxWidth().selectableGroup(), verticalAlignment = Alignment.Bottom) {
        for ((target, label) in tabs) {
            val current = active == target
            Column(Modifier.weight(1f).selectable(selected = current, role = Role.Tab, onClick = { navigate(target) })
                .testTag("infos_" + target.name)) {
                Box(Modifier.fillMaxWidth().heightIn(min = 46.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(label), color = if (current) infoGreen else infoGrey,
                        fontSize = 15.sp, fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                        textAlign = TextAlign.Center)
                }
                HorizontalDivider(thickness = if (current) 3.dp else 1.dp, color = if (current) infoGreen else infoGrey.copy(alpha = 0.24f))
            }
        }
    }
}

@Composable
private fun ParcelInformation(info: ParcelCardInfo, page: InfoPage, go: (InfoPage) -> Unit) {
    val overview = page == InfoPage.OVERVIEW
    InfoIdentity(info, go)
    InfoSurface(info, overview, go)
    if (overview) InfoTabs(page, go)
    if (info.loading) LinearProgressIndicator(Modifier.fillMaxWidth().testTag("infos_chargement"))
    if (info.map.failed || !info.map.context?.incomplete.isNullOrEmpty()) InfoNote(stringResource(R.string.parcel_info_error), true)
    if (overview) {
        InfoRelief(info, go)
    } else {
        InfoNote(stringResource(R.string.parcel_info_automatic))
        InfoLink(InfoPage.IDENTITY, Icons.Default.Map, info.forest?.sourceForestId ?: info.parent, go, Color(0xFF82561A))
    }
    InfoLink(InfoPage.CADASTRE, Icons.Default.Layers, cadastralSummary(info), go, Color(0xFF82561A))
    if (!overview) InfoLink(InfoPage.RELIEF, Icons.Default.Terrain, info.map.relief?.let {
        stringResource(R.string.parcel_info_terrain_grid, it.samples, it.intervals + 1)
    } ?: stringResource(R.string.parcel_info_no_elevation), go, Color(0xFF18627B))
    InfoLink(InfoPage.VEGETATION, Icons.Default.Forest, info.parcel.targetSpeciesCsv?.takeIf { it.isNotBlank() }
        ?.let { stringResource(R.string.parcel_info_veg_goal) }
        ?: info.map.context?.layers?.get("vegetation")?.keys?.firstOrNull(), go)
    InfoLink(InfoPage.ACCESS, Icons.Default.Route, info.draft.access.ifBlank {
        info.map.context?.nearest?.get("routes")?.let { proximityLabel(info, it) }
            ?: stringResource(R.string.parcel_info_verify) }, go, Color(0xFF18627B))
    InfoLink(InfoPage.NATURE, Icons.Default.Eco, info.zones.joinToString(" · ").ifBlank {
        info.parcel.nomSer ?: info.parcel.codeSer ?: info.station?.nomSer ?: info.station?.codeSer
            ?: info.map.context?.layers?.get("ser")?.keys?.firstOrNull()
    }, go)
    TextButton(onClick = { go(InfoPage.SOURCES) }, modifier = Modifier.fillMaxWidth().testTag("infos_SOURCES")) {
        Icon(Icons.Default.Layers, null, Modifier.size(20.dp), tint = infoGreen)
        Spacer(Modifier.width(10.dp))
        Text(stringResource(R.string.parcel_info_sources), Modifier.weight(1f), color = infoGreen, fontSize = 14.sp)
    }
}

@Composable
private fun InfoIdentity(info: ParcelCardInfo, go: (InfoPage) -> Unit) {
    val compact = LocalConfiguration.current.screenWidthDp < 365
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(onClick = { go(InfoPage.IDENTITY) }, shape = RoundedCornerShape(15.dp),
            modifier = Modifier.testTag("infos_vignette")) {
            ParcelThumbnail(info.parcel, compact = compact, smallInfo = !compact)
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val name = info.draft.name.trim().ifBlank { info.parcel.name }
                Text(parcelTitle(info.parcel.copy(name = name)), fontSize = 21.sp, lineHeight = 24.sp,
                    fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
                IconButton(onClick = { go(InfoPage.FIELD) }, modifier = Modifier.size(37.dp).testTag("infos_modifier")) {
                    Icon(Icons.Default.Edit, stringResource(R.string.parcel_info_edit), Modifier.size(17.dp), tint = infoGreen)
                }
            }
            info.parent?.let { InfoSubtitle(it) }
            val location = info.municipality?.let { city -> info.department?.let {
                stringResource(R.string.parcel_info_location, city, it.code) } ?: city
            } ?: info.department?.let { stringResource(R.string.parcel_info_location, it.name, it.code) }
            if (location != null) Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.LocationOn, null, Modifier.size(16.dp), tint = infoGrey)
                Spacer(Modifier.width(3.dp))
                InfoSubtitle(location)
            }
        }
    }
}

@Composable
private fun InfoSubtitle(value: String) {
    Text(value, fontSize = 14.sp, lineHeight = 19.sp, color = infoGrey, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun InfoSurface(info: ParcelCardInfo, overview: Boolean, go: (InfoPage) -> Unit) {
    val ha = if (info.draft.surface == info.draft.initialSurface) info.parcel.surfaceHa else info.draft.surface?.let(::parcelDecimal)
    val area = parcelArea(ha ?: info.map.footprint?.area?.div(10000.0))
    val perimeter = info.map.footprint?.perimeter?.let {
        val km = it >= 1000
        stringResource(when {
            km && overview -> R.string.parcel_info_bound_km
            km -> R.string.parcel_info_km
            overview -> R.string.parcel_info_bound_m
            else -> R.string.parcel_info_m
        }, if (km) info.format(it / 1000) else info.format(it, 0))
    } ?: "—"
    val count = info.count?.let {
        when {
            it.points == 0 && it.whole > 0 -> stringResource(R.string.parcel_info_whole)
            it.points == 1 -> stringResource(R.string.parcel_info_plot_one)
            it.points == 0 -> stringResource(R.string.parcel_info_plot_zero)
            else -> stringResource(R.string.parcel_info_plot_many, it.points)
        }
    } ?: "—"
    Surface(onClick = { go(InfoPage.IDENTITY) }, color = Color.Transparent, contentColor = LocalContentColor.current,
        modifier = Modifier.fillMaxWidth().testTag("infos_mesures")) {
        Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(color = infoTint, shape = RoundedCornerShape(24.dp)) {
                Text(area, Modifier.padding(horizontal = 10.dp, vertical = 3.dp), fontWeight = FontWeight.Bold,
                    fontSize = 16.sp, lineHeight = 20.sp, color = infoGreen)
            }
            Text(perimeter, Modifier.weight(1.45f), textAlign = TextAlign.Center, fontSize = 14.sp, lineHeight = 17.sp)
            Box(Modifier.width(1.dp).height(18.dp).background(infoGrey.copy(alpha = 0.32f)))
            Text(count, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 14.sp, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun InfoRelief(info: ParcelCardInfo, go: (InfoPage) -> Unit) {
    val draft = info.draft
    val field = !draft.slope.isNullOrBlank() || !draft.altitude.isNullOrBlank() || !draft.aspect.isNullOrBlank()
    val h = draft.altitude ?: info.mapAltitude
    val pct = draft.slope ?: info.mapSlope
    val direction = draft.aspect ?: info.suggestionAspect
    val origin = when {
        info.loading -> R.string.loading
        field && (info.suggestedRelief != null || info.mapAltitude != null || info.mapSlope != null || info.suggestionAspect != null) -> R.string.parcel_info_origin
        info.suggestedRelief != null -> R.string.parcel_info_origin_map
        info.mapAltitude != null || info.mapSlope != null || info.suggestionAspect != null -> R.string.parcel_info_alt_origin
        field -> R.string.parcel_info_origin_field
        info.map.relief != null -> R.string.parcel_info_partial
        else -> R.string.parcel_info_no_elevation
    }
    Surface(onClick = { go(InfoPage.RELIEF) }, color = Color.Transparent, contentColor = LocalContentColor.current,
        modifier = Modifier.fillMaxWidth().testTag("infos_RELIEF")) {
        Column(Modifier.padding(vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.parcel_info_terrain), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(stringResource(origin), Modifier.weight(1f), textAlign = TextAlign.End, color = infoGrey, fontSize = 12.sp)
            }
            Spacer(Modifier.height(6.dp))
            InfoMetrics(listOf(R.string.parcel_info_mean_alt to h?.takeIf(String::isNotBlank)?.let { stringResource(R.string.parcel_info_m, it) },
                R.string.parcel_info_mean_slope to pct?.takeIf(String::isNotBlank)?.let { stringResource(R.string.parcel_info_pct, it) },
                R.string.parcelle_aspect to direction), icons = true)
        }
    }
}

@Composable
internal fun InfoMetrics(rows: List<Pair<Int, String?>>, icons: Boolean = false) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp), color = infoTint) {
        Row(Modifier.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            rows.forEachIndexed { index, (title, value) ->
                if (index > 0) Box(Modifier.width(1.dp).height(28.dp).background(infoGrey.copy(alpha = 0.22f)))
                Column(Modifier.weight(1f).padding(horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (icons) Icon(listOf(Icons.Default.Terrain, Icons.Default.TrendingUp, Icons.Default.Explore)[index],
                        null, Modifier.size(23.dp), tint = if (darkParcels) infoGreen
                            else listOf(Color(0xFF166084), Color(0xFF9B660D), infoGreen)[index])
                    Text(stringResource(title), textAlign = TextAlign.Center, color = infoGrey, fontSize = 12.sp, lineHeight = 17.sp)
                    Text(value?.ifBlank { null } ?: "—", color = infoGreen, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center, lineHeight = 20.sp)
                }
            }
        }
    }
}

@Composable
private fun InfoLink(page: InfoPage, icon: ImageVector, label: String?, go: (InfoPage) -> Unit, color: Color = Color(0xFF386831)) {
    val tint = if (darkParcels) infoGreen else color
    Surface(onClick = { go(page) }, color = Color.Transparent, contentColor = LocalContentColor.current,
        modifier = Modifier.fillMaxWidth().testTag("infos_" + page.name)) {
        Column {
            Row(Modifier.heightIn(min = 56.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(Modifier.size(40.dp), shape = RoundedCornerShape(12.dp),
                    color = if (darkParcels) infoTint else color.copy(alpha = 0.12f)) {
                    Icon(icon, null, Modifier.padding(8.dp), tint = tint)
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(page.title), fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 20.sp)
                    Text(label?.ifBlank { null } ?: stringResource(R.string.parcel_info_missing),
                        color = infoGrey, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(20.dp), tint = infoGrey)
            }
            HorizontalDivider(color = infoGrey.copy(alpha = 0.18f))
        }
    }
}
