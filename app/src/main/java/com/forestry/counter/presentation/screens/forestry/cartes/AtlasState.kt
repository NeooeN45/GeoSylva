package com.forestry.counter.presentation.screens.forestry.cartes

import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.data.packs.*
import com.forestry.counter.domain.location.*
import com.forestry.counter.domain.model.Parcelle
import com.forestry.counter.domain.model.pack.GeoPackDescriptor
import com.forestry.counter.domain.usecase.pack.PackManager
import com.quintessences.geosylva.cartography.mapbox.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.util.UUID
import kotlin.math.*

internal enum class Sheet { LAYERS, LEGEND, SOURCES, OPTIONS, SEARCH, DETAIL, BASE }

internal data class AtlasCatalog(
    val parcels: Map<String, Parcelle> = emptyMap(),
    val targets: List<AtlasTarget> = emptyList(),
    val forest: AtlasTarget? = null,
    val access: com.forestry.counter.data.sync.hierarchy.BusinessReadAccess.AccessSnapshot? = null,
)

/** La même autorité locale que les dossiers. Ne jamais mémoriser les géométries d’un autre compte. */
@Composable
internal fun rememberAtlasCatalog(app: ForestryCounterApplication): AtlasCatalog? {
    val access = app.businessReadAccess
    val flow = remember(app) {
        val records = combine(app.parcelleRepository.getAllParcelles(),app.foretRepository.getAll()) { parcels, forests ->
            val names = forests.filter { it.deletedAt == null }.associateBy { it.foretId }
            val items = parcels.filter { it.deletedAt == null }.sortedByDescending { it.updatedAt }.mapNotNull { p ->
                currentCoroutineContext().ensureActive()
                val shape = ParcelFootprint.geometry(p) ?: return@mapNotNull null
                val item = atlasParcel(shape, p.name, p.id, p.surfaceHa)
                AtlasTarget("onf_parcels", item, names[p.foretId ?: p.forestId]?.nom)
            }
            val forest = names.values.sortedByDescending { it.updatedAt }.firstNotNullOfOrNull { f ->
                val raw = f.shape ?: return@firstNotNullOfOrNull null
                try {
                    val shape = if (raw.trim().startsWith("{")) ParcelGeometry.fromGeoJson(raw) else ParcelGeometry.fromWkt(raw)
                    AtlasTarget("public_forests", atlasParcel(shape, f.nom, f.foretId), f.nom)
                } catch (_: IllegalArgumentException) { null }
            }
            AtlasCatalog(parcels.associateBy { it.id }, items, forest)
        }.flowOn(Dispatchers.Default)
        access.observe(records, AtlasCatalog()) { value, token ->
            val permitted = value.parcels.filterValues { access.canReadParcelle(it.id,token) }
            value.copy(parcels = permitted, targets = value.targets.filter { it.item.id in permitted },
                forest = value.forest?.takeIf { access.canReadForest(it.item.id,token) }, access = token)
        }
    }
    val catalog by flow.collectAsStateWithLifecycle(initialValue = null)
    return catalog?.takeIf { it.access?.let(access::isCurrent) == true }
}

internal class AtlasState(val catalog: AtlasCatalog, val pack: GeoPackDescriptor?, val onf: Boolean,
    darkMode: Boolean, reprise: AtlasTarget? = null) {
    val scope = UUID.randomUUID().toString()
    val people = catalog.targets
    private val premiere = reprise ?: people.firstOrNull()
    val initial = premiere ?: catalog.forest
    private val anchor = initial?.item?.bounds?.center
    var satellite by mutableStateOf(true)
    var night by mutableStateOf(darkMode)
    var selected by mutableStateOf(premiere)
    var sheet by mutableStateOf<Sheet?>(null)
    var tab by mutableIntStateOf(0)
    var query by mutableStateOf("")
    var choices by mutableStateOf(LayerChoices(active = buildSet {
        if (people.isNotEmpty() || (onf && pack != null)) add("onf_parcels")
        if (pack != null) add("routes")
    }))
    var layers by mutableStateOf<Map<String, AtlasLayer>>(emptyMap())
    var loading by mutableStateOf(false)
    var loadError by mutableStateOf(false)
    var zoomCloser by mutableStateOf(false)
    var measuring by mutableStateOf(false)
    var points by mutableStateOf<List<MapCoordinate>>(emptyList())
    var retry by mutableIntStateOf(0)
    var frameIndex by mutableIntStateOf(0)
    var camera = anchor?.let { MapCameraPosition(it.longitude,it.latitude,14.0) } ?: MapCameraPosition(2.4,46.6,5.0)
    var bearing by mutableFloatStateOf(0f)
    var control by mutableStateOf<MapCameraCommand?>(null)
    var viewport by mutableStateOf<MapViewport?>(null)
    var frame by mutableStateOf<MapCameraFitCommand?>(null)
    var focusBounds by mutableStateOf(initial?.item?.bounds)
    var frameNeeded by mutableStateOf(initial != null)
    val title get() = selected?.owner ?: initial?.owner ?: pack?.name ?: "France"
    val activeSelection get() = selected?.takeIf { it.key in choices.visible && !measuring }
    val results get() = buildList {
        addAll(people)
        catalog.forest?.let { add(it) }
        for (k in listOf("onf_parcels","lieux","cadastre","public_forests"))
            layers[k]?.items?.forEach { add(AtlasTarget(k,it)) }
    }.distinctBy { it.key to it.item.id }
    val packKeys = pack?.forestryLayerCounts?.keys.orEmpty().filterTo(mutableSetOf()) { canReadAtlasLayer(it,onf) }
    fun name(key: String) = if (key == "onf_parcels" && (!onf || key !in packKeys)) "Mes parcelles"
        else definitions.getValue(key).label

    fun open(value: Sheet?) {
        choices = choices.copy(preview = false)
        sheet = value
        query = ""
    }

    fun pick(target: AtlasTarget) {
        selected = target
        choices = choices.copy(active = choices.active + target.key, preview = false)
        open(null)
        recenter()
    }

    fun recenter() {
        focusBounds = selected?.item?.bounds ?: initial?.item?.bounds
        val point = selected?.item?.anchor
        if (selected?.item?.bounds == null && point != null) {
            move(MapCameraPosition(point.longitude(),point.latitude(),max(camera.zoom,15.0)))
        } else if (focusBounds == null) move(MapCameraPosition(2.4,46.6,5.0))
        else { frameNeeded = true; frameIndex++ }
    }

    fun move(position: MapCameraPosition) {
        frame = null
        frameNeeded = false
        control = MapCameraCommand(UUID.randomUUID().toString(),position)
    }

    fun zoom(delta: Double) = move(camera.copy(zoom = (camera.zoom + delta).coerceIn(2.0,20.0),nativePose = null))

    fun tap(target: AtlasTarget?, coordinate: MapCoordinate) {
        when {
            sheet != null -> open(null)
            measuring -> points = points + coordinate
            target != null && target.item.id == selected?.item?.id && target.key == selected?.key -> open(Sheet.DETAIL)
            else -> selected = target
        }
    }

    fun stopMeasure() { measuring = false; points = emptyList() }
}

internal fun MapViewport.window(): ParcelBounds? {
    val b = bounds
    if (b.west >= b.east || b.south >= b.north || b.east-b.west > .09 ||
        b.north-b.south > .09 || !Lambert93Converter.isInFranceMetro(b.west,b.south) ||
        !Lambert93Converter.isInFranceMetro(b.east,b.north)) return null
    // Un léger débord limite les relectures lors des petits déplacements.
    val dx = (b.east-b.west)*.08
    val dy = (b.north-b.south)*.08
    return ParcelBounds(b.west-dx,b.south-dy,b.east+dx,b.north+dy)
}

@Composable
internal fun ReadAtlas(app: ForestryCounterApplication, state: AtlasState) {
    val store = remember(app) { OfflineForestryLayerStore(app) }
    val pack = state.pack ?: return
    val requested = state.choices.active + when (state.sheet) {
        Sheet.SEARCH -> setOf("onf_parcels","lieux","cadastre","public_forests")
        Sheet.LAYERS -> themes[state.tab].keys.toSet()
        else -> emptySet()
    }
    var cached by remember(state) { mutableStateOf<ParcelBounds?>(null) }
    LaunchedEffect(state, state.viewport?.bounds, requested, state.retry) {
        val viewport = state.viewport ?: return@LaunchedEffect
        val window = viewport.window()
        state.zoomCloser = window == null
        if (window == null) {
            state.layers = emptyMap()
            cached = null
            return@LaunchedEffect
        }
        val visible = viewport.bounds
        val hit = cached?.let { visible.west >= it.west && visible.east <= it.east &&
            visible.south >= it.south && visible.north <= it.north &&
            (it.east - it.west) < 1.65*(visible.east-visible.west) } == true
        val wanted = requested.intersect(state.packKeys)
        val missing = if (hit) wanted - state.layers.keys else wanted
        if (hit && missing.isEmpty()) return@LaunchedEffect
        delay(190)
        state.loading = true
        try {
            val result = store.readAtlas(pack, if (hit) cached ?: window else window,missing,state.onf)
            ensureActive()
            state.loadError = missing.isNotEmpty() && result.isEmpty()
            state.layers = if (hit) state.layers + result else result
            if (!hit) cached = window
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { state.loadError = true; state.layers = emptyMap(); cached = null }
        finally { state.loading = false }
    }
}
