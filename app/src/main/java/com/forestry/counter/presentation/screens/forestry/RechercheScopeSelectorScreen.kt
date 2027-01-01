package com.forestry.counter.presentation.screens.forestry

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.data.packs.*
import com.forestry.counter.domain.location.ParcelFootprint
import com.forestry.counter.domain.location.ParcelGeometry
import com.forestry.counter.domain.model.*
import com.forestry.counter.domain.usecase.maps.*
import com.forestry.counter.domain.repository.CartographicStoreResult
import com.forestry.counter.presentation.screens.forestry.cartes.*
import java.text.Normalizer
import java.util.Locale
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

internal enum class ZoneFilter(val title: String) {
    ALL("Tout"), FOREST("Forêts"), PARCEL("Parcelles"), PLOT("Placettes")
}

internal data class SearchParcel(
    val parcel: Parcelle, val plots: List<Placette>, val whole: List<Placette>, val shape: AtlasItem?,
    val outline: List<List<ParcelGeometry.OutlinePoint>>?,
)
internal data class SearchForest(
    val forest: ForestScopeChoice, val department: String?, val parcels: List<SearchParcel>,
)

/** La hiérarchie suit le parent canonique. Le nom et le numéro ne servent jamais d'identifiant. */
internal fun searchForests(
    forests: List<ForestScopeChoice>, parcels: List<Parcelle>, plots: List<Placette>, departments: Map<String,String>,
): List<SearchForest> {
    val byParcel = plots.groupBy { it.parcelleId }
    val byForest = parcels.filter { it.deletedAt == null }.groupBy { it.foretId ?: it.forestId }
    return forests.map { forest ->
        val children = byForest[forest.id].orEmpty()
            .filter { it.foretId == null || forest.kind == ForestScopeKind.CANONICAL }.distinctBy { it.id }.map { parcel ->
            val (whole, points) = PlotNumbering.partitions(byParcel[parcel.id].orEmpty())
            val geometry = ParcelFootprint.geometry(parcel)
            val shape = geometry?.let {
                try { atlasParcel(it, parcel.name, parcel.id, parcel.surfaceHa) }
                catch (_: IllegalArgumentException) { null }
            }
            SearchParcel(parcel, points, whole, shape, geometry?.normalizedOutline())
        }.sortedWith(compareBy<SearchParcel> { PlotNumbering.number(it.parcel.name) ?: Long.MAX_VALUE }
            .thenBy { it.parcel.name }.thenBy { it.parcel.id })
        SearchForest(forest, departments[forest.id], children)
    }.sortedByDescending { f -> f.parcels.maxOfOrNull { it.parcel.updatedAt } ?: Long.MIN_VALUE }
}

private val nonWords = Regex("[^a-z0-9]+")
private val marks = Regex("\\p{M}+")
private fun String.words() = Normalizer.normalize(lowercase(Locale.ROOT),Normalizer.Form.NFD)
    .replace(marks,"").replace(nonWords," ").trim().split(' ').filter(String::isNotEmpty)

internal fun searchZones(list: List<SearchForest>, input: String, kind: ZoneFilter): List<SearchForest> {
    val terms = input.words()
    fun requested(prefix: String) = terms.zipWithNext().firstOrNull { it.first == prefix }?.second?.toLongOrNull()
    val parcelNo = requested("parcelle")
    val plotNo = requested("placette")
    val numerical = terms.any { it.toLongOrNull()!=null }
    fun matches(text: String): Boolean {
        val tokens = text.words()
        return terms.all { term ->
            val number = term.toLongOrNull()
            if (number != null) tokens.any { it.toLongOrNull() == number }
            else tokens.any { term in it }
        }
    }
    return list.mapNotNull { group ->
        val owner = group.forest.name + if (numerical) "" else " " + group.department.orEmpty()
        if (kind == ZoneFilter.FOREST) return@mapNotNull group.takeIf { matches(owner) }
        if (kind == ZoneFilter.ALL && matches(owner)) return@mapNotNull group
        val children = group.parcels.mapNotNull child@{ entry ->
            if (parcelNo != null && PlotNumbering.number(entry.parcel.name)!=parcelNo) return@child null
            val title = owner + " parcelle " + entry.parcel.name
            if (kind != ZoneFilter.PLOT && plotNo == null && matches(title)) return@child entry
            if (kind == ZoneFilter.PARCEL) return@child null
            val points = entry.plots.filter {
                val name = "placette " + it.name.orEmpty()
                (plotNo == null || PlotNumbering.number(it.name)==plotNo) &&
                    (matches(name) || matches(owner + " " + name) ||
                        ("parcelle" in terms && matches("$title $name")))
            }
            entry.copy(plots = points, whole = emptyList()).takeIf { points.isNotEmpty() }
        }
        group.copy(parcels = children).takeIf { children.isNotEmpty() }
    }
}

internal fun List<SearchForest>.target(scope: MapDataScope): RechercheScopeTarget? {
    if (scope == MapDataScope.AllForests) return RechercheScopeTarget(scope)
    for (group in this) {
        if (scope is MapDataScope.Forest && group.forest.id == scope.id)
            return RechercheScopeTarget(scope,group.forest)
        for (entry in group.parcels) {
            if (scope is MapDataScope.Parcel && entry.parcel.id == scope.id)
                return RechercheScopeTarget(scope,group.forest,entry.parcel)
            if (scope is MapDataScope.Plot) {
                val plot = entry.plots.find { it.id == scope.id } ?: entry.whole.find { it.id == scope.id }
                if (plot != null) return RechercheScopeTarget(scope,group.forest,entry.parcel,plot)
            }
        }
    }
    return null
}

/** L'appartenance à une placette ne remplace jamais le rattachement à la parcelle active. */
internal fun MapTreeContent.Ready.inSearch(parcels: List<SearchParcel>): MapTreeContent.Ready {
    val allowed = parcels.mapTo(hashSetOf()) { it.parcel.id }
    val plot = scope as? MapDataScope.Plot
    return copy(trees = trees.filter { tree ->
        tree.deletedAt == null && tree.parcelleId in allowed && (plot == null || tree.placetteId == plot.id)
    })
}

private data class SearchIndex(val state: RechercheScopeCatalogState, val list: List<SearchForest> = emptyList())

@OptIn(ExperimentalCoroutinesApi::class)
private fun searchIndex(app: ForestryCounterApplication, catalog: RechercheScopeCatalog) =
    catalog.states.flatMapLatest { state ->
        val access = state.access
        if (!state.loaded || access == null) return@flatMapLatest flowOf(SearchIndex(state))
        // Une ancienne forêt supprimée peut masquer un groupe du même identifiant.
        val authorized = state.forests.filter { forest ->
            forest.kind == ForestScopeKind.CANONICAL || run {
                val captured = app.cartographicScopeAuthority.capture(MapDataScope.Forest(forest.id))
                (captured as? CartographicStoreResult.Success)?.value?.binding?.kind == "LEGACY_FOREST_GROUP"
            }
        }
        combine(app.parcelleRepository.getAllParcelles(), app.placetteRepository.observeSearchPlots(),
            app.foretRepository.getAll()) { parcels, plots, forests ->
            val readable = parcels.filter { app.businessReadAccess.canReadParcelle(it.id,access) }
            val departments = forests.filter { it.deletedAt == null && app.businessReadAccess.canReadForest(it.foretId,access) }
                .associate { it.foretId to it.departmentTitle() }
            SearchIndex(state,searchForests(authorized,readable,plots,departments))
        }
    }.flowOn(Dispatchers.Default).catch { failure ->
        if (failure is CancellationException) throw failure
        emit(SearchIndex(RechercheScopeCatalogState(failed=true)))
    }

internal enum class SearchPanel { ZONES, RECORDS }
internal enum class SearchBase { SATELLITE, CONTOUR, LEGACY }

@Stable
internal class SearchSession(
    val groups: List<SearchForest>, val atlas: AtlasState,
    val fonds: SessionFonds = SessionFonds(libre = false),
) {
    var route by mutableStateOf<String?>(null)
    var chosenForest by mutableStateOf<String?>(null)
    // Le champ reste maître des frappes, y compris si le rendu de la carte est en retard.
    val saisie = TextFieldState()
    private var dernierTexteTraite = ""
    var query: String
        get() = saisie.text.toString()
        set(valeur) {
            dernierTexteTraite = valeur
            if (query != valeur) saisie.setTextAndPlaceCursorAtEnd(valeur)
        }
    fun apresSaisie() {
        // Une sélection ou une restauration peut aussi écrire dans ce champ.
        if (query != dernierTexteTraite) edit(query)
    }
    fun edit(text:String) {
        chosenForest = null
        manualView = false
        query = text
        panel = null
        failed = false
    }
    var filter by mutableStateOf(ZoneFilter.ALL)
    var panel by mutableStateOf<SearchPanel?>(null)
    val base get() = when {
        fonds.historique -> SearchBase.LEGACY
        fonds.incident || !fonds.choix.fond.distant -> SearchBase.CONTOUR
        else -> SearchBase.SATELLITE
    }
    val unavailable get() = fonds.incident
    var manualView = false
    var failed by mutableStateOf(false)
    var pending by mutableStateOf(false)
    var choose: (MapDataScope) -> Unit = {}
    val results by derivedStateOf {
        searchZones(groups,query,filter).filter { chosenForest == null || it.forest.id == chosenForest }
    }
    val selected get() = route?.let { groups.target(MapDataScope.fromLegacyKey(it)) }
    val current by derivedStateOf {
        val selected = selected
        if (selected == null) results else groups.filter { selected.forest == null || it.forest == selected.forest }
            .map { forest -> if (selected.parcel == null) forest else forest.copy(
                parcels = forest.parcels.filter { it.parcel.id == selected.parcel.id }) }
    }
    val parcels by derivedStateOf { current.flatMap { it.parcels } }
    val bounds by derivedStateOf { searchBounds(parcels) }
    fun back(exit: () -> Unit) {
        when {
            fonds.panneau != null -> fonds.retour()
            panel != null -> panel = null
            route != null -> { route = null; manualView = false }
            query.isNotEmpty() || filter != ZoneFilter.ALL -> { edit(""); filter = ZoneFilter.ALL }
            else -> exit()
        }
    }
}

/** Le seul point d'entrée de cette présentation est Carte puis Recherche. */
internal val LocalSearchSession = staticCompositionLocalOf<SearchSession?> { null }

@Composable
internal fun RechercheScopeSelectorScreen(app: ForestryCounterApplication, choisirZone: Boolean = false,
    onBack: () -> Unit) {
    val catalog = remember(app) { RechercheScopeCatalog(app.foretRepository, app.groupRepository,
        app.businessReadAccess,app.cartographicScopeAuthority) }
    var retry by remember { mutableIntStateOf(0) }
    val source = remember(catalog,retry) { searchIndex(app,catalog) }
    val index by key(source) { source.collectAsStateWithLifecycle(initialValue = SearchIndex(RechercheScopeCatalogState())) }
    val state = index.state
    BackHandler(onBack = onBack)
    if (!state.loaded || state.access?.let(app.businessReadAccess::isCurrent) != true ||
        state.scopeAccess?.let(app.cartographicScopeAuthority::isCurrent) != true) {
        Box(Modifier.fillMaxSize(),contentAlignment = Alignment.Center) {
            if (state.failed) Button({ retry++ }) { Text("Dossiers indisponibles · Réessayer") }
            else CircularProgressIndicator()
        }
        return
    }
    val dark = MaterialTheme.colorScheme.background.luminance() < .4f
    var proposerZone by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(choisirZone) }
    // Le contexte métier reste ouvert si le pack arrive, change de version ou est retiré.
    key(state.access, index.list) {
        val atlas = remember { AtlasState(AtlasCatalog(),null,false,dark) }
        val droits = requireNotNull(state.access)
        val memoire = androidx.lifecycle.viewmodel.compose.viewModel<RotationFonds>()
        val retour = remember { memoire.reprendre(droits.sessionGeneration,false,droits.ownershipEpoch) }
        val session = remember {
            SearchSession(index.list,atlas,retour?.fonds ?: SessionFonds(libre = false)).apply {
                if (retour != null) {
                    query = retour.requete
                    filter = retour.filtre
                    chosenForest = retour.foret?.takeIf { id -> groups.any { it.forest.id == id } }
                }
            }
        }
        auChangementDeFenetre(memoire,session) {
            RepriseFonds(droits.sessionGeneration,session.fonds,droits.ownershipEpoch,
                session.query,session.filter,session.chosenForest,session.route)
        }
        val work = rememberCoroutineScope()
        val latest by rememberUpdatedState(state)
        SideEffect {
            session.choose = choose@{ scope ->
                if (session.pending) return@choose
                val target = index.list.target(scope) ?: return@choose
                session.pending = true
                session.failed = false
                val displayed = latest
                work.launch {
                    try {
                        val route = catalog.resolve(displayed,target)
                        ensureActive()
                        if (route == null || displayed !== latest) session.failed = true else {
                            session.panel = null
                            session.manualView = false
                            session.route = route
                        }
                    } finally { session.pending = false }
                }
            }
        }
        // Une rotation redemande le dossier au catalogue qui vérifie les droits et la filiation.
        LaunchedEffect(session) {
            if (proposerZone && session.groups.isNotEmpty() && retour?.cible == null) {
                session.panel = SearchPanel.ZONES
            }
            proposerZone = false
            retour?.cible?.let { session.choose(MapDataScope.fromLegacyKey(it)) }
        }
        LaunchedEffect(session.route) {
            session.selected?.parcel?.let { app.noterParcelleCarte(droits, it.id) }
        }
        val back = { session.back(onBack) }
        BackHandler(onBack = back)
        CompositionLocalProvider(Palette provides remember(dark) { AtlasPalette(dark) }, LocalSearchSession provides session) {
            val route = session.route
            if (route == null) RecherchePreview(app,session,back)
            else key(route) {
                MapRechercheScreen(route,app.tigeRepository,app.essenceRepository,app.parcelleRepository,
                    app.userPreferences,app.cartographicMeasurementRepository,app.cartographicLayerRepository,
                    app.mapTraceController,app.offlineMapPackController,app.offlineTileManager,back,Modifier)
            }
        }
    }
}
