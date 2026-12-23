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
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.layout.onSizeChanged
import com.forestry.counter.domain.location.SamplingGridLimitException
import com.forestry.counter.presentation.components.PlotMarkerPalette
import com.quintessences.geosylva.cartography.mapbox.MapOverlayStatus
import com.quintessences.geosylva.cartography.mapbox.MapRenderStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

internal enum class GridPage { PLAN, MESH, SHAPE, BOUNDARY, LIST, DETAIL, SUMMARY, HELP, DISPLAY }

private val gridEditorSaver = listSaver<PlotParameterDraft, String>(
    save = { listOf(it.name, it.radiusInput, it.areaInput, it.shape.name, it.measure.name, it.rotationInput) },
    restore = { PlotParameterDraft(it[0], it[1], it[2], SampleFootprintShape.valueOf(it[3]),
        FootprintSizeMeasure.valueOf(it[4]), it[5]) },
)

private data class GridCalculation(val requested: CreatePlacetteFormState, val result: CreatePlacetteFormState)

/** Un calcul d'édition ne remplace le lot du technicien qu'après « Appliquer ». */
@Composable
private fun proposedGrid(base: CreatePlacetteFormState, desired: CreatePlacetteFormState): CreatePlacetteFormState {
    if (desired === base) return base
    val cleared = remember(desired) {
        desired.copy(points = emptyList(), pointIds = emptyList(), gridSites = emptyList(), gridCells = emptyList(),
            gridPreviewReady = false, excludedBoundaryCount = 0, selectedPointId = null, neighborDistanceM = null,
            boundaryReviewConfirmed = false, excludeBoundary = false, error = null)
    }
    if (!cleared.canGenerate) return cleared
    val calculated by produceState<GridCalculation?>(null, desired) {
        delay(170)
        val result = try {
            withContext(Dispatchers.Default) { cleared.previewGrid(base.gridSites) }
        } catch (_: SamplingGridLimitException) {
            cleared.copy(error = PlotCreationError.POINT_LIMIT)
        } catch (_: IllegalArgumentException) {
            cleared.copy(error = PlotCreationError.GRID_UNSUPPORTED)
        }
        value = GridCalculation(desired, result)
    }
    return calculated?.takeIf { it.requested === desired }?.result ?: cleared.copy(isGenerating = true)
}

@Composable
internal fun AutomaticGridScreen(
    base: CreatePlacetteFormState, saved: Boolean, vm: CreatePlacetteViewModel, markers: PlotMarkerEditor,
    leave: () -> Unit, onCreated: () -> Unit, modifier: Modifier,
    onRender: (MapRenderStatus) -> Unit, onOverlay: (MapOverlayStatus) -> Unit,
    onOutside: (PlotOutsidePreview) -> Unit,
) {
    LaunchedEffect(saved) { if (saved) onCreated() }
    if (saved) return
    LaunchedEffect(base.geometry, base.canGenerate) {
        if (base.canGenerate && !base.isGenerating && !base.gridPreviewReady && base.error == null) vm.generateGrid()
    }
    val forestId = base.parent?.let { it.foretId ?: it.forestId }
    val forestName by produceState<String?>(null, forestId) {
        value = try { forestId?.let { vm.gridForestName(it) } }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { null }
    }
    val contour = remember(base.geometry) { base.geometry?.toGeoJson() }
    var page by rememberSaveable(contour, base.firstNumber) { mutableStateOf(GridPage.PLAN) }
    var origin by rememberSaveable(contour, base.firstNumber) { mutableStateOf(GridPage.PLAN) }
    var chosen by rememberSaveable(contour, base.firstNumber) { mutableStateOf<String?>(null) }
    var mesh by rememberSaveable { mutableStateOf(base.cellAreaInput) }
    var draft by rememberSaveable(stateSaver = gridEditorSaver) { mutableStateOf(PlotParameterDraft.from(base)) }
    var exclude by rememberSaveable(contour, base.firstNumber) { mutableStateOf<Boolean?>(null) }
    var cells by rememberSaveable { mutableStateOf(true) }
    var outside by remember { mutableStateOf<PlotOutsidePreview>(PlotOutsidePreview.NotRequested) }
    var prefix by rememberSaveable { mutableStateOf(base.name) }
    val editing = page == GridPage.MESH || page == GridPage.SHAPE
    val request = remember(base, editing, draft, mesh) {
        if (!editing || (mesh == base.cellAreaInput && draft == PlotParameterDraft.from(base))) base
        else base.copy(cellAreaInput = mesh, rotationInput = draft.rotationInput, areaInput = draft.areaInput,
            radiusInput = draft.radiusInput, footprintShape = draft.shape, sizeMeasure = draft.measure)
    }
    val proposal = proposedGrid(base, request)
    val reviewing = page == GridPage.BOUNDARY || page == GridPage.DETAIL && origin == GridPage.BOUNDARY
    val form = remember(proposal, reviewing) {
        if (reviewing && proposal.excludeBoundary) proposal.projectGrid(exclude = false) else proposal
    }
    val selected = chosen.takeIf { page == GridPage.DETAIL && it in form.pointIds }
    val enabled = !base.isSaving && !markers.saving && !markers.isOpen
    fun open(next: GridPage) {
        if (!enabled) return
        if (next == GridPage.MESH || next == GridPage.SHAPE) {
            mesh = base.cellAreaInput
            draft = PlotParameterDraft.from(base)
        }
        if (next == GridPage.BOUNDARY) exclude = when {
            base.excludeBoundary -> true
            base.boundaryReviewConfirmed -> false
            else -> null
        }
        if (next == GridPage.SUMMARY) prefix = base.name
        page = next
    }
    fun detail(id: String) {
        if (!enabled || editing || page !in setOf(GridPage.PLAN, GridPage.LIST, GridPage.BOUNDARY) || id !in form.pointIds) return
        origin = page
        chosen = id
        outside = PlotOutsidePreview.NotRequested
        page = GridPage.DETAIL
    }
    fun back() {
        when {
            base.isSaving || markers.saving -> Unit
            markers.isOpen -> markers.close()
            page == GridPage.DETAIL -> page = origin
            page != GridPage.PLAN -> page = GridPage.PLAN
            else -> leave()
        }
    }
    BackHandler { back() }
    LaunchedEffect(base.geometry, base.firstNumber) {
        if (page == GridPage.DETAIL && selected == null || reviewing && form.edgeWarningCount == 0) page = GridPage.PLAN
    }
    val theme = gridTheme()
    val footer = GridActions(
        open = { open(it) }, back = { back() }, detail = { detail(it) }, toggle = vm::toggleGridSite,
        edit = { draft = it }, mesh = { mesh = it }, decision = { exclude = it },
        apply = { if (form !== base) vm.applyGridPreview(base, form); page = GridPage.PLAN },
        review = { exclude?.let { vm.reviewGrid(base, it) }; page = GridPage.PLAN },
        restore = vm::restoreGridSites, save = { vm.saveGrid(base, prefix) }, retry = vm::generateGrid,
    )
    BoxWithConstraints(modifier.fillMaxSize().imePadding()) {
        val maxPanel = maxHeight * when {
            maxHeight < 500.dp || page == GridPage.SUMMARY -> .67f
            page == GridPage.PLAN -> .50f
            else -> .59f
        }
        val density = LocalDensity.current
        var controlTop by remember { mutableStateOf(109.dp) }
        Column(Modifier.fillMaxSize()) {
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                val tight = maxHeight < 411.dp
                val frames = remember(form.pointIds, form.firstNumber, form.gridSites, markers.color, maxHeight, maxWidth) {
                    PlotMarkers(
                        form.pointIds.mapIndexed { i, id -> id to form.pointNumber(i).toString() }.toMap(),
                        markers.color, form.gridSites.filter { it.footprint.crossesBoundary }.mapTo(mutableSetOf()) { it.id },
                        maxHeight < 470.dp || maxWidth < 370.dp || form.points.size > 24,
                    )
                }
                val focus = form.footprints.getOrNull(form.pointIds.indexOf(selected))
                GeographicSelectionMap(
                    EMPTY_SELECTION, null, focus?.geometry?.bounds ?: form.geometry?.bounds, {}, { _, _ -> },
                    Modifier.fillMaxSize(), plotPoints = form.points, parcelGeometry = form.geometry,
                    plotFootprints = if (focus != null) form.footprints else emptyList(),
                    gridCells = if (cells && focus == null) form.gridCells else emptyList(),
                    // La première composition précède le calcul des centres. La fonction de sélection
                    // doit suivre le lot courant, y compris après un retrait ou une nouvelle maille.
                    plotPointIds = form.pointIds, selectedPlotId = selected, onPlotSelected = { id -> detail(id) },
                    controlsTopPadding = controlTop, onMapRenderStatusChanged = onRender, onMapOverlayStatusChanged = onOverlay,
                    onOutsidePreviewChanged = { outside = it; onOutside(it) }, plotMarkers = frames,
                    foreground = { satellite, switch, _ ->
                        GridLayerMenu(Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = controlTop),
                            satellite, switch, tight, cells, { cells = !cells }, {
                                if (page == GridPage.PLAN) open(GridPage.DISPLAY)
                            }, page == GridPage.PLAN)
                    },
                )
                GridHeader(theme, form, forestName, { back() }, { if (!editing) open(GridPage.HELP) },
                    vm::updateScope, page, enabled, Modifier.onSizeChanged { size ->
                        controlTop = with(density) { size.height.toDp() }
                    })
            }
            Surface(Modifier.fillMaxWidth().heightIn(max = maxPanel), shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
                color = theme.paper, contentColor = theme.ink, shadowElevation = 8.dp) {
                if (markers.isOpen) PlotMarkerPalette(markers, Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp))
                else GridSheet(page, origin, form, selected, outside, draft, mesh, exclude, prefix, { prefix = it },
                    cells, { cells = !cells }, markers, theme, footer, base.gridSites.any { it.removed })
            }
        }
    }
}

internal class GridActions(
    val open: (GridPage) -> Unit, val back: () -> Unit, val detail: (String) -> Unit, val toggle: (String) -> Unit,
    val edit: (PlotParameterDraft) -> Unit, val mesh: (String) -> Unit, val decision: (Boolean) -> Unit,
    val restore: () -> Unit, val apply: () -> Unit, val review: () -> Unit, val save: () -> Unit, val retry: () -> Unit,
)
