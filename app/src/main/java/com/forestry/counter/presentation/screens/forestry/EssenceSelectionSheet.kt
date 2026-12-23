package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.outlined.ImageNotSupported
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import coil.compose.AsyncImage
import com.forestry.counter.R
import com.forestry.counter.domain.model.Essence
import com.quintessences.geosylva.cartography.ui.dialog.GeoContextDialog
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogConfirmButton
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogKind
import java.text.Normalizer
import java.util.Locale

private enum class FamilleEssence { TOUTES, FEUILLUS, RESINEUX }

// Raccourcis de la maquette. Les candidats viennent exclusivement du relevé ouvert.
private val codesFrequents = listOf(
    "CH_SESSILE", "PIN_MARITIME", "HETRE_COMMUN", "DOUGLAS_VERT", "CHATAIGNIER", "EPICEA_COMMUN",
)

private val Essence.clePhoto get() = code.trim().uppercase(Locale.ROOT)

// Libellés du ministère chargé des forêts, instruction 2025-59, p. 39.
// https://info.agriculture.gouv.fr/boagri/instruction-2025-59/telechargement#page=39
// Une photo de Pinus nigra sans indication du taxon ne suffit pas à les illustrer.
private fun Essence.nomLatin(photo: EssencePhoto?): String? = when (clePhoto) {
    "PIN_NOIR_AUTR" -> "Pinus nigra subsp. nigra"
    "PIN_LARICIO" -> "Pinus nigra var. corsicana"
    "PIN_SALZMANN" -> "Pinus nigra subsp. salzmannii"
    else -> photo?.nomLatin
}

@Composable
internal fun EssenceSelectionSheet(
    title: String,
    candidates: List<Essence>,
    loading: Boolean = false,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var family by rememberSaveable { mutableStateOf(FamilleEssence.TOUTES) }
    var showPhotoCredits by rememberSaveable { mutableStateOf(false) }
    var previewCode by rememberSaveable { mutableStateOf<String?>(null) }
    val assets = LocalContext.current.assets
    val photos by produceState<Map<String, EssencePhoto>>(initialValue = emptyMap(), key1 = assets) {
        value = chargerPhotosEssences(assets)
    }
    val inFamily = remember(candidates, family) {
        if (family == FamilleEssence.TOUTES) candidates
        else candidates.filter { it.famille() == family }
    }
    val matches = remember(inFamily, query, photos) { rechercherEssences(inFamily, query, photos) }
    val frequentes = remember(matches, query, family) {
        if (query.isBlank() && family == FamilleEssence.TOUTES) {
            codesFrequents.mapNotNull { code -> matches.firstOrNull { it.clePhoto == code } }
        } else emptyList()
    }
    val autres = remember(frequentes, matches) {
        if (frequentes.isEmpty()) matches else matches.filterNot { it in frequentes }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val colors = MaterialTheme.colorScheme
        val fond = colors.surfaceContainerLowest
        val clair = fond.luminance() > 0.5f
        val vert = if (clair) Color(0xFF00563F) else colors.primary
        val view = LocalView.current
        val focus = LocalFocusManager.current
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let { window ->
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = clair
                    isAppearanceLightNavigationBars = clair
                }
            }
        }
        Surface(Modifier.fillMaxSize(), color = fond, contentColor = colors.onSurface) {
            BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                val echelle = LocalDensity.current.fontScale * MaterialTheme.typography.bodyMedium.fontSize.value / 16f
                val largeur = maxWidth.value / echelle
                val colonnes = when {
                    largeur < 320f -> 1
                    largeur < 590f -> 2
                    largeur < 800f -> 3
                    else -> 4
                }
                val petitEcran = maxHeight.value / echelle < 430f
                val grille = rememberLazyGridState()
                LaunchedEffect(query, family) { grille.scrollToItem(0) }
                val changerFamille: (FamilleEssence) -> Unit = {
                    family = it
                    focus.clearFocus()
                }
                val credits: () -> Unit = {
                    focus.clearFocus()
                    showPhotoCredits = true
                }
                Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 54.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                        }
                        Text(
                            title, Modifier.weight(1f).semantics { heading() }.padding(horizontal = 4.dp),
                            style = if (largeur < 345f) MaterialTheme.typography.titleMedium
                                else MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        IconButton(onClick = credits, enabled = photos.isNotEmpty()) {
                            Icon(Icons.Outlined.Info, stringResource(R.string.essence_photo_credits))
                        }
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it.take(100) },
                        placeholder = { Text(stringResource(R.string.essence_field_search)) },
                        modifier = Modifier.fillMaxWidth().testTag("essence-recherche"),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        trailingIcon = if (query.isNotEmpty()) {
                            {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Default.Close, stringResource(R.string.cd_clear))
                                }
                            }
                        } else null,
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedBorderColor = colors.outline.copy(alpha = 0.7f),
                            unfocusedContainerColor = colors.onSurface.copy(alpha = 0.025f),
                            focusedBorderColor = vert,
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                    )
                    Spacer(Modifier.height(10.dp))
                    if (!petitEcran) EssenceFamilyFilters(family, vert, largeur < 270f, changerFamille)
                    Text(stringResource(R.string.wood_original), style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 5.dp))
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(colonnes),
                        modifier = Modifier.fillMaxWidth().weight(1f).testTag("essence-grille"),
                        state = grille,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                        contentPadding = PaddingValues(top = if (petitEcran) 0.dp else 8.dp, bottom = 16.dp),
                    ) {
                        if (petitEcran) item(span = { GridItemSpan(maxLineSpan) }) {
                            EssenceFamilyFilters(family, vert, largeur < 270f, changerFamille)
                        }
                        if (loading || matches.isEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                                    if (loading) CircularProgressIndicator()
                                    else Text(stringResource(
                                        if (query.isBlank()) R.string.essence_selection_empty
                                        else R.string.search_no_result,
                                    ), color = colors.onSurfaceVariant)
                                }
                            }
                        } else {
                            if (frequentes.isNotEmpty()) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    EssenceSection(stringResource(R.string.essence_field_frequent))
                                }
                            }
                            items(frequentes, key = { it.code }) { essence ->
                                EssenceSelectionCard(essence, photos[essence.clePhoto], onSelect) {
                                    focus.clearFocus()
                                    previewCode = essence.code
                                }
                            }
                            if (autres.isNotEmpty() && frequentes.isNotEmpty()) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    EssenceSection(stringResource(R.string.essence_field_other))
                                }
                            }
                            items(autres, key = { it.code }) { essence ->
                                EssenceSelectionCard(essence, photos[essence.clePhoto], onSelect) {
                                    focus.clearFocus()
                                    previewCode = essence.code
                                }
                            }
                        }
                        if (!petitEcran && photos.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                            TextButton(onClick = credits, modifier = Modifier.padding(bottom = 24.dp)) {
                                Text(
                                    stringResource(R.string.essence_photo_credits),
                                    textDecoration = TextDecoration.Underline, color = vert,
                                    style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    if (showPhotoCredits) {
        val credits = remember(matches, photos, candidates) {
            matches.ifEmpty { candidates }.mapNotNull { essence ->
                photos[essence.clePhoto]?.let { essence.name to it }
            }
        }
        EssencePhotoCredits(credits, onDismiss = { showPhotoCredits = false })
    }
    val preview = previewCode?.let { code -> matches.firstOrNull { it.code == code } }
    if (preview != null) {
        photos[preview.clePhoto]?.let { photo ->
            EssencePhotoPreview(preview, photo, onDismiss = { previewCode = null }) {
                previewCode = null
                onSelect(preview.code)
            }
        }
    }
}

@Composable
private fun EssenceSection(titre: String) {
    Text(
        titre, Modifier.semantics { heading() }.padding(start = 2.dp, top = 5.dp, bottom = 2.dp),
        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
    )
}

@Composable
private fun EssenceFamilyFilters(
    selected: FamilleEssence,
    vert: Color,
    liste: Boolean,
    onSelect: (FamilleEssence) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val forme = RoundedCornerShape(12.dp)
    val contraste = if (vert.luminance() > 0.4f) Color.Black else Color.White
    @Composable fun Filtre(family: FamilleEssence, modifier: Modifier) {
        val actif = family == selected
        val label = when (family) {
            FamilleEssence.TOUTES -> R.string.essence_selection_all
            FamilleEssence.FEUILLUS -> R.string.essence_selection_broadleaves
            FamilleEssence.RESINEUX -> R.string.essence_selection_conifers
        }
        Box(
            modifier.heightIn(min = 48.dp).clip(forme)
                .background(if (actif) vert else Color.Transparent)
                .selectable(actif, role = Role.Tab, onClick = { onSelect(family) }),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(label), textAlign = TextAlign.Center,
                color = if (actif) contraste else colors.onSurface,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (actif) FontWeight.Bold else FontWeight.Normal,
            )
        }
    }
    Surface(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        color = colors.onSurface.copy(alpha = 0.025f),
        border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.7f)),
        shape = forme,
    ) {
        if (liste) {
            Column { FamilleEssence.entries.forEach { Filtre(it, Modifier.fillMaxWidth()) } }
        } else {
            Row(Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                FamilleEssence.entries.forEachIndexed { index, family ->
                    if (index > 0) {
                        val voisinActif = selected.ordinal == index || selected.ordinal == index - 1
                        Box(Modifier.width(1.dp).height(24.dp)
                            .background(if (voisinActif) Color.Transparent else colors.outline))
                    }
                    Filtre(family, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}

@Composable
private fun EssenceSelectionCard(
    essence: Essence,
    photo: EssencePhoto?,
    onSelect: (String) -> Unit,
    onPreview: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val forme = RoundedCornerShape(13.dp)
    var erreur by remember(photo) { mutableStateOf(false) }
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("essence-carte-${essence.code}"),
        onClick = { onSelect(essence.code) },
        shape = forme,
        color = colors.surfaceContainerLowest,
        contentColor = colors.onSurface,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column {
            Box(
                Modifier.fillMaxWidth().aspectRatio(1.58f)
                    .clip(RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp))
                    .background(colors.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                ForestIllustration(essence.clePhoto, Modifier.fillMaxSize()) {
                    if (photo != null && !erreur) {
                        AsyncImage(model = photo.uri, contentDescription = null, contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(), onError = { erreur = true })
                    } else {
                        Icon(Icons.Outlined.ImageNotSupported, stringResource(R.string.essence_field_unavailable),
                            tint = colors.onSurfaceVariant)
                    }
                }
                if (photo != null && !erreur) {
                    IconButton(onClick = onPreview, modifier = Modifier.align(Alignment.BottomEnd)) {
                        Icon(Icons.Default.ZoomIn, stringResource(R.string.essence_field_zoom, essence.name),
                            modifier = Modifier.background(Color.Black.copy(alpha = 0.46f), CircleShape)
                                .padding(4.dp).size(23.dp), tint = Color.White)
                    }
                }
            }
            Column(Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) {
                Text(
                    if (essence.clePhoto == "DOUGLAS_VERT" && essence.name == "Douglas vert") "Douglas"
                    else essence.name,
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                )
                Text(
                    essence.nomLatin(photo) ?: essence.code, style = MaterialTheme.typography.bodySmall,
                    fontStyle = if (essence.nomLatin(photo) == null) FontStyle.Normal else FontStyle.Italic,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EssencePhotoPreview(
    essence: Essence,
    photo: EssencePhoto,
    onDismiss: () -> Unit,
    onSelect: () -> Unit,
) {
    var zoom by remember(photo) { mutableFloatStateOf(1f) }
    var offset by remember(photo) { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val transformation = rememberTransformableState { facteur, mouvement, _ ->
        zoom = (zoom * facteur).coerceIn(1f, 4f)
        val dx = size.width * (zoom - 1f) / 2f
        val dy = size.height * (zoom - 1f) / 2f
        offset = Offset(
            (offset.x + mouvement.x).coerceIn(-dx, dx),
            (offset.y + mouvement.y).coerceIn(-dy, dy),
        )
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.padding(12.dp).widthIn(max = 660.dp).fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
        ) {
            BoxWithConstraints {
                val hauteur = (maxHeight * 0.54f).coerceAtMost(500.dp)
                LazyColumn {
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                essence.name, Modifier.weight(1f).semantics { heading() },
                                style = MaterialTheme.typography.titleMedium,
                            )
                            IconButton(onDismiss) { Icon(Icons.Default.Close, stringResource(R.string.close)) }
                        }
                    }
                    item {
                        Box(
                            Modifier.fillMaxWidth().height(hauteur).clipToBounds()
                                .background(Color.Black).onSizeChanged { size = it }
                                .transformable(state = transformation, canPan = { zoom > 1f }),
                        ) {
                            AsyncImage(
                                photo.uri, stringResource(R.string.essence_field_preview, essence.name),
                                Modifier.fillMaxSize().graphicsLayer {
                                    scaleX = zoom
                                    scaleY = zoom
                                    translationX = offset.x
                                    translationY = offset.y
                                },
                                contentScale = ContentScale.Fit,
                            )
                        }
                    }
                    item {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                            EssenceAttribution(photo)
                            Button(onClick = onSelect, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.essence_field_select, essence.name))
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EssenceAttribution(photo: EssencePhoto) {
    val uriHandler = LocalUriHandler.current
    Text(photo.taxon, style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic)
    Text("${photo.auteur} · ${photo.licence}", style = MaterialTheme.typography.bodySmall)
    if (photo.note.isNotBlank()) Text(photo.note, style = MaterialTheme.typography.bodySmall)
    FlowRow {
        if (photo.source.startsWith("https://")) {
            TextButton(onClick = { uriHandler.openUri(photo.source) }) {
                Text(stringResource(R.string.essence_photo_source))
            }
        }
        if (photo.licenceUrl.startsWith("https://")) {
            TextButton(onClick = { uriHandler.openUri(photo.licenceUrl) }) {
                Text(stringResource(R.string.essence_photo_licence))
            }
        }
    }
}

@Composable
private fun EssencePhotoCredits(credits: List<Pair<String, EssencePhoto>>, onDismiss: () -> Unit) {
    GeoContextDialog(
        kind = GeoDialogKind.INFO,
        bodyOwnsScroll = true,
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.essence_photo_credits)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(credits) { (name, photo) ->
                    Column {
                        Text(name, style = MaterialTheme.typography.titleSmall)
                        EssenceAttribution(photo)
                    }
                }
            }
        },
        confirmButton = { GeoDialogConfirmButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

private val accents = Regex("\\p{M}+")
private val separateurs = Regex("[^\\p{L}\\p{N}]+")

private fun motsDeRecherche(text: String): List<String> =
    accents.replace(Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD), "")
        .replace("œ", "oe").split(separateurs).filter(String::isNotEmpty)

private fun Essence.famille(): FamilleEssence? = when (motsDeRecherche(categorie.orEmpty()).firstOrNull()) {
    "feuillu", "feuillus" -> FamilleEssence.FEUILLUS
    "resineux", "conifere", "coniferes" -> FamilleEssence.RESINEUX
    else -> null
}

internal fun rechercherEssences(
    essences: List<Essence>,
    query: String,
    photos: Map<String, EssencePhoto> = emptyMap(),
): List<Essence> {
    val terms = motsDeRecherche(query)
    if (terms.isEmpty()) return essences
    val indexed = essences.map { essence ->
        val latin = essence.nomLatin(photos[essence.clePhoto]).orEmpty()
        essence to motsDeRecherche("${essence.name} ${essence.code} $latin")
    }
    val direct = indexed.filter { (_, words) -> terms.all { term -> words.any { term in it } } }
    if (direct.isNotEmpty()) return direct.map { it.first }
    return indexed.filter { (_, words) ->
        terms.all { term ->
            words.any { word ->
                term in word || (term.length >= 4 && distanceDeRecherche(term, word) <= if (term.length >= 8) 2 else 1)
            }
        }
    }.map { it.first }
}

private fun distanceDeRecherche(a: String, b: String): Int {
    val costs = IntArray(b.length + 1) { it }
    for (i in a.indices) {
        var diagonal = costs[0]
        costs[0] = i + 1
        for (j in b.indices) {
            val previous = costs[j + 1]
            costs[j + 1] = minOf(previous + 1, costs[j] + 1, diagonal + if (a[i] == b[j]) 0 else 1)
            diagonal = previous
        }
    }
    return costs.last()
}
