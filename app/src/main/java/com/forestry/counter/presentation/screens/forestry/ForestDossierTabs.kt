package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.domain.model.*
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import com.forestry.counter.domain.location.ParcelFootprint
import com.forestry.counter.domain.location.ParcelCoordinate
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import java.util.Locale

@Composable
private fun RowScope.Figure(icon: ImageVector, tone: Tone, number: String, description: String, hectares: Boolean = false,
    action: () -> Unit) {
    Column(Modifier.weight(if (hectares) 1.22f else 1f).clickable(onClick = action), horizontalAlignment = Alignment.CenterHorizontally) {
        ForestGlyph(icon, tone, true)
        Text(buildAnnotatedString {
            append(number)
            if (hectares && number != "—") withStyle(SpanStyle(fontSize = 15.sp)) { append(" ha") }
        }, Modifier.padding(top = 3.dp), color = inkSet.ink, fontWeight = FontWeight.Bold,
            fontSize = if (number.length > 7) 18.sp else 22.sp, lineHeight = 26.sp)
        Text(description, color = inkSet.muted, fontSize = 13.sp, lineHeight = 17.sp)
    }
}

@Composable
internal fun ForestOverview(data: ForestDossier, forest: Foret, parcel: ForestParcel?,
    map: (ForestParcel) -> Unit, details: (ForestParcel) -> Unit,
    resume: (ForestSurvey) -> Unit, contacts: () -> Unit, parcels: () -> Unit, manage: () -> Unit) {
    val c = inkSet
    var surface by remember { mutableStateOf(false) }
    if (surface) ForestReferenceSheet(data, data.management, { surface = false }, parcels, manage)
    ForestCard {
        Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Figure(Icons.Outlined.SquareFoot, c.green, data.area.forestArea(), "Surface suivie", true) { surface = true }
            VerticalDivider(Modifier.height(46.dp), color = c.line)
            Figure(Icons.Outlined.Layers, c.gold, data.parcels.size.toString(), if (data.parcels.size > 1) "Parcelles" else "Parcelle", action = parcels)
            VerticalDivider(Modifier.height(46.dp), color = c.line)
            Figure(Icons.Outlined.MyLocation, c.blue, data.plots.toString(), if (data.plots == 1) "Placette" else "Placettes", action = parcels)
        }
    }
    ForestCard {
        if (parcel == null) NoParcel()
        else {
            Box(Modifier.fillMaxWidth().height(170.dp)) { ForestMap(parcel, true, false) { map(parcel) } }
            ForestRow(parcel.parcel.forestLabel, parcel.detail, Icons.Outlined.Layers, c.gold) { details(parcel) }
        }
    }
    data.openSurveys.firstOrNull()?.let { survey ->
        ForestCard { SurveyRow(survey, survey.session.placetteId != null) { resume(survey) } }
    }
    ForestCard {
        val missing = when {
            forest.proprietaireNom.isBlank() && forest.gestionnaireNom.isNullOrBlank() -> "Propriétaire et gestionnaire à préciser"
            forest.proprietaireNom.isBlank() -> "Propriétaire à préciser"
            forest.gestionnaireNom.isNullOrBlank() -> "Gestionnaire à préciser"
            else -> "Propriétaire et gestionnaire renseignés"
        }
        ForestRow("Gestion de la forêt", missing, Icons.Outlined.People, c.blue, action = contacts)
    }
}

@Composable
private fun NoParcel() {
    ForestRow("Aucune parcelle", "Ajoutez une parcelle pour commencer le suivi.", Icons.Outlined.Layers, inkSet.gold)
}

@Composable
private fun SurveyRow(survey: ForestSurvey, resume: Boolean, action: () -> Unit) {
    val paused = survey.session.martelageState == MartelageStates.PAUSED
    val stems = survey.stemCount?.takeUnless { resume }?.let { " · " + it.forestCount("tige") }.orEmpty()
    ForestRow("${survey.title} ${survey.status}", survey.location + stems,
        if (paused) Icons.Outlined.Pause else if (survey.active) Icons.Outlined.PlayArrow else Icons.Outlined.TaskAlt,
        if (survey.active) inkSet.gold else inkSet.green, resume = resume,
        action = action.takeIf { survey.session.martelageState != null })
}

@Composable
internal fun ForestParcelList(data: ForestDossier, current: ForestParcel?,
    select: (ForestParcel) -> Unit, map: (ForestParcel) -> Unit, plots: (ForestParcel) -> Unit,
    info: (ForestParcel) -> Unit, showPlot: (Placette) -> Unit) {
    val c = inkSet
    ForestTitle(data.parcels.size.forestCount("parcelle"), data.area?.let { it.forestArea() + " ha suivis" })
    if (current == null) {
        ForestCard { NoParcel() }
        return
    }
    ParcelChooser(data, current, select)
    ForestCard {
        Row(Modifier.fillMaxWidth().clickable { info(current) }.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ParcelThumbnail(current.parcel, false, true)
            Column(Modifier.weight(1f)) {
                Text(current.parcel.forestLabel, color = c.ink, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(current.detail, color = c.muted, fontSize = 14.sp, lineHeight = 19.sp)
            }
            Icon(Icons.Outlined.ChevronRight, null, tint = c.ink)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            ForestButton("Carte", Modifier.weight(1f), Icons.Outlined.Map, secondary = true) { map(current) }
            ForestButton("Placettes", Modifier.weight(1f), Icons.Outlined.MyLocation) { plots(current) }
        }
    }
    ForestTitle("Placettes de la " + current.parcel.forestLabel.replaceFirstChar { it.lowercase() })
    ForestCard {
        if (current.plots.isEmpty()) ForestRow("Aucune placette", "Ouvrir les placettes", Icons.Outlined.MyLocation) { plots(current) }
        current.plots.forEachIndexed { index, plot ->
            if (index > 0) ForestLine()
            val active = current.surveys.firstOrNull { it.active && it.session.placetteId == plot.id }
            val shape = if (plot.wholeForestParcel) "En plein" else when (plot.type?.uppercase()) {
                "CIRCLE", "CIRCULAR", "CIRCULAIRE" -> "Circulaire"
                "RECTANGLE", "RECTANGULAR" -> "Rectangulaire"
                "SQUARE" -> "Carrée"
                else -> if ((plot.rayonM ?: 0.0) > 0.0) "Circulaire" else "Voir le détail"
            }
            val size = if (plot.wholeForestParcel) current.parcel.surfaceHa?.let { it.forestArea() + " ha" }
                else plot.surfaceM2?.let { String.format(Locale.FRANCE, "%.0f m²", it) }
            val subtitle = listOfNotNull(size, active?.let { "${it.title} ${it.status}" } ?: shape).joinToString(" · ")
            ForestRow(plot.forestLabel, subtitle, if (plot.wholeForestParcel) Icons.Outlined.Layers else Icons.Outlined.MyLocation,
                if (active == null) c.green else c.gold) { showPlot(plot) }
        }
    }
    ForestTitle("Informations")
    ForestCard { ForestRow("Infos parcelle", "Contour, cadastre et données de terrain", Icons.Outlined.Info, c.blue) { info(current) } }
}

@Composable
private fun ParcelChooser(data: ForestDossier, current: ForestParcel, select: (ForestParcel) -> Unit) {
    if (data.parcels.size <= 1) return
    Box {
        var open by remember { mutableStateOf(false) }
        ForestButton(current.parcel.forestLabel + " · Changer", Modifier.fillMaxWidth(), Icons.Outlined.ExpandMore, plain = true) { open = true }
        DropdownMenu(open, { open = false }, containerColor = inkSet.card) {
            data.parcels.forEach { p ->
                DropdownMenuItem(text = { Text(p.parcel.forestLabel + " · " + p.detail) },
                    onClick = { open = false; select(p) })
            }
        }
    }
}

@Composable
internal fun ForestMapTab(data: ForestDossier, current: ForestParcel?, full: Boolean, expand: () -> Unit,
    select: (ForestParcel) -> Unit, info: (ForestParcel) -> Unit) {
    if (current == null) { ForestCard { NoParcel() }; return }
    Column(Modifier.fillMaxSize().background(inkSet.card)) {
        if (!full) ParcelChooser(data, current, select)
        Box(Modifier.weight(1f).fillMaxWidth()) { ForestMap(current, false, full, expand) }
        if (!full) ForestRow(current.parcel.forestLabel, current.detail, Icons.Outlined.Layers, inkSet.gold) { info(current) }
    }
}

@Composable
private fun ForestMap(item: ForestParcel, mini: Boolean, full: Boolean, expand: () -> Unit) {
    val p = item.parcel
    key(p.id, p.shape, p.geometrieIgnWkt, p.srid, mini) {
        val geometry by produceState<Result<ParcelFootprint?>?>(null) {
            value = withContext(Dispatchers.Default) { runCatching { ParcelFootprint.read(p) } }
        }
        val shape = geometry?.getOrNull()
        Box(Modifier.fillMaxSize().background(inkSet.quiet), contentAlignment = Alignment.Center) {
            if (geometry == null) CircularProgressIndicator()
            else if (shape == null) {
                Text("Contour indisponible pour cette parcelle.", Modifier.padding(24.dp), color = inkSet.muted)
            } else {
                val badge = p.name.trim().substringAfterLast(" ").takeIf { it.isNotBlank() && it.length <= 5 }
                GeographicSelectionMap(
                    featureCollectionJson = """{"type":"FeatureCollection","features":[]}""",
                    selectedFeatureId = null, initialBounds = shape.bounds,
                    onMapClick = { if (mini) expand() }, onViewportChanged = { _, _ -> },
                    modifier = Modifier.fillMaxSize(), parcelGeometry = shape.source,
                    plotPoints = if (badge == null) emptyList() else listOf(ParcelCoordinate(shape.inside.first, shape.inside.second)),
                    plotPointIds = if (badge == null) emptyList() else listOf(p.id),
                    pointBadges = if (badge == null) emptyMap() else mapOf(p.id to (badge to "#17583D")),
                    onPlotSelected = { if (mini) expand() },
                    showControls = !mini, scaleBarVisible = false, forestPreview = mini, forestParcelBadge = true,
                    statusBarDarkIcons = false, controlsTopPadding = if (full) 48.dp else 12.dp,
                    mapBottomPadding = if (full) 36.dp else 8.dp,
                )
            }
            if (shape != null || full) {
                IconButton(expand, Modifier.align(Alignment.TopEnd).padding(end = 11.dp,
                    top = when { mini -> 6.dp; full -> 205.dp; else -> 170.dp }).size(48.dp)
                    .padding(if (mini) 4.dp else 0.dp).background(inkSet.card, CircleShape)) {
                    Icon(if (full) Icons.Outlined.FullscreenExit else Icons.Outlined.OpenInFull,
                        if (full) "Réduire la carte" else "Agrandir la carte", Modifier.size(19.dp), tint = inkSet.green.text)
                }
            }
        }
    }
}

@Composable
internal fun ForestManagementLink(reference: ForestManagementReference, editor: Boolean = false, manage: (() -> Unit)? = null) {
    var details by remember { mutableStateOf(false) }
    if (details) ForestReferenceSheet(null, reference, { details = false }, {}, manage)
    ForestCard {
        ForestRow(if (editor) "Aménagement ${reference.period}" else "Aménagement forestier",
            if (editor) "Source ONF · ${reference.label}" else "ONF · ${reference.period} · ${reference.area}",
            Icons.AutoMirrored.Outlined.MenuBook) {
            details = true
        }
    }
}

@Composable
internal fun ForestDocumentsTab(forest: Foret, data: ForestDossier, files: ForestFiles,
    session: (ForestSurvey) -> Unit, manage: () -> Unit) {
    val c = inkSet
    ForestTitle("Document de gestion")
    data.management?.let { ForestManagementLink(it, manage = manage) }
    if (data.management == null || forest.psgNumero != null || forest.psgDateExpiration != null) {
        ForestCard {
            ForestRow(forest.psgNumero ?: "Référence interne",
                forest.psgDateExpiration?.let { "Échéance le " + it.forestDate() } ?: "Gestion forestière",
                Icons.AutoMirrored.Outlined.MenuBook, action = manage)
        }
    }
    ForestTitle("À préparer")
    ForestCard {
        ForestRow("Fiche de la forêt", "Informations et parcelles · PDF", Icons.Outlined.Description, c.blue) { files.pdf(data, null) }
        data.parcels.forEach { item ->
            if (!item.parcel.shape.isNullOrBlank() || !item.parcel.geometrieIgnWkt.isNullOrBlank()) {
                ForestLine()
                ForestRow("Plan de la " + item.parcel.forestLabel.replaceFirstChar { it.lowercase() },
                    "Contour et surface · PDF", Icons.Outlined.Map) { files.pdf(data, item.parcel) }
            }
        }
        data.openSurveys.forEach { survey ->
            ForestLine()
            val label = when (survey.purpose) {
                SurveyPurpose.INVENTORY -> "Synthèse d’inventaire"
                SurveyPurpose.MARKING -> "Synthèse de martelage"
                else -> "Synthèse du relevé"
            }
            val location = if (data.parcels.size == 1) survey.location.substringAfter(" · ") else survey.location
            ForestRow(label, "Relevé ${survey.status} · $location",
                if (survey.active) Icons.Outlined.Pause else Icons.Outlined.Assessment, if (survey.active) c.gold else c.blue) {
                session(survey)
            }
        }
    }
    ForestTitle("Pièces jointes")
    ForestCard {
        if (files.entries == null) ForestRow("Pièces jointes", files.status, Icons.Outlined.FolderOpen, c.blue)
        else if (files.entries.isEmpty()) ForestRow("Aucun fichier joint", "Ajoutez un plan ou un document du dossier.",
            Icons.Outlined.FolderOpen, c.blue, action = files.add)
        else files.entries.forEachIndexed { i, file ->
            if (i > 0) ForestLine()
            ForestRow(file.caption, "Enregistrer une copie · ${(file.bytes + 1023) / 1024} Ko", Icons.Outlined.Download, c.blue) {
                files.export(file)
            }
        }
    }
    ForestPastSurveys(data, true, session)
}

@Composable
internal fun ForestHistory(forest: Foret, data: ForestDossier, files: ForestFiles,
    session: (ForestSurvey) -> Unit, journal: () -> Unit, record: () -> Unit) {
    if (data.openSurveys.isNotEmpty()) {
        ForestTitle("En cours")
        data.openSurveys.forEach { survey -> ForestCard { SurveyRow(survey, false) { session(survey) } } }
    }
    val events = listOfNotNull(forest.createdAt,
        forest.updatedAt.takeIf { it > forest.createdAt && forest.version > 1 })
    events.sortedDescending().groupBy { it.forestDate() }.forEach { (date, group) ->
        ForestTitle(date)
        ForestCard {
            group.forEachIndexed { index, time ->
                if (index > 0) ForestLine()
                if (time == forest.createdAt) ForestRow("Création du dossier",
                    time.forestDate("HH 'h' mm") + " · " + forest.originTitle(), Icons.Outlined.Forest, tall = true)
                else ForestRow("Dernière modification", time.forestDate("HH 'h' mm") + " · Version ${forest.version}", Icons.Outlined.Edit, action = record)
            }
        }
    }
    ForestTitle("Traçabilité")
    ForestCard {
        ForestRow("Origine et version", "Dossier local · Version ${forest.version}", Icons.Outlined.Info, inkSet.blue, action = record)
        ForestLine()
        ForestRow("Carnet terrain", when (val count = files.notes) {
            null -> "Accéder aux observations"
            0 -> "Aucune observation enregistrée"
            else -> count.forestCount("observation")
        }, Icons.AutoMirrored.Outlined.MenuBook, action = journal)
    }
    ForestPastSurveys(data, false, session)
}

/** Une longue série de campagnes terminées ne doit pas repousser les commandes du dossier. */
@Composable
private fun ForestPastSurveys(data: ForestDossier, documents: Boolean, open: (ForestSurvey) -> Unit) {
    val past = remember(data, documents) {
        data.surveys.filter { !it.active && (!documents || it.session.martelageState == MartelageStates.CLOSED) }
    }
    if (past.isEmpty()) return
    var limit by remember(data, documents) { mutableIntStateOf(0) }
    val title = if (documents) "Synthèses précédentes" else "Relevés précédents"
    ForestCard {
        ForestRow(title, past.size.forestCount(if (documents) "synthèse" else "relevé"),
            if (limit == 0) Icons.Outlined.ExpandMore else Icons.Outlined.ExpandLess, inkSet.blue) {
            limit = if (limit == 0) 10 else 0
        }
        past.take(limit).forEach { survey ->
            ForestLine()
            val whenDone = (survey.session.dateFin ?: survey.session.dateDebut).forestDate("dd/MM/uuuu 'à' HH'h'mm")
            ForestRow("${survey.title} · $whenDone", survey.location + " · v${survey.session.revisionNumber}",
                Icons.Outlined.Assessment, action = if (survey.session.martelageState == MartelageStates.CLOSED)
                    ({ open(survey) }) else null)
        }
        if (limit in 1 until past.size) {
            ForestLine()
            TextButton({ limit += 10 }, Modifier.fillMaxWidth()) { Text("Voir les relevés suivants") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ForestReferenceSheet(
    data: ForestDossier?, reference: ForestManagementReference?, dismiss: () -> Unit,
    parcels: () -> Unit, manage: (() -> Unit)?,
) {
    var showDocument by remember { mutableStateOf(data == null) }
    val doc = reference?.takeIf { showDocument }
    val c = inkSet
    val uris = LocalUriHandler.current
    val context = LocalContext.current
    fun openLink(url: String) {
        try { uris.openUri(url) }
        catch (_: Exception) { Toast.makeText(context, "Aucun navigateur disponible.", Toast.LENGTH_SHORT).show() }
    }
    fun close() { if (data != null && showDocument) showDocument = false else dismiss() }
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.page, contentColor = c.ink, scrimColor = Color(0x9d031913),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), dragHandle = null) {
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.padding(top = 10.dp).size(42.dp, 4.dp).align(Alignment.CenterHorizontally)
                .background(c.muted.copy(alpha = .37f), CircleShape))
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                ForestGlyph(if (doc == null) Icons.Outlined.SquareFoot else Icons.AutoMirrored.Outlined.MenuBook, c.green)
                Column(Modifier.weight(1f)) {
                    Text(if (doc == null) "Surface suivie" else "Aménagement forestier", color = c.ink,
                        fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 24.sp)
                    Text(if (doc != null) "Forêt domaniale de ${doc.label}" else
                        "${data?.area.forestArea()} ha · ${data?.parcels?.size?.forestCount("parcelle")}",
                        color = c.muted, fontSize = 14.sp, lineHeight = 19.sp)
                }
                IconButton(dismiss, Modifier.background(c.quiet, CircleShape)) { Icon(Icons.Outlined.Close, "Fermer") }
            }
            key(showDocument) {
                Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val fields = if (doc != null) listOf(
                        "Période" to doc.dates, "Surface aménagée" to doc.area, "Approbation" to doc.approved,
                    ) else {
                        val points = data?.parcels.orEmpty().flatMap { it.plots }.filterNot { it.wholeForestParcel }
                        val size = points.map { it.surfaceM2 }.distinct().singleOrNull()
                        val summary = points.size.forestCount("placette") + if (size != null &&
                            points.all { (it.rayonM ?: 0.0) > 0.0 || it.type == "CIRCLE" }) {
                            " circulaire" + (if (points.size > 1) "s" else "") + " de " + String.format(Locale.FRANCE, "%.0f m²", size)
                        } else ""
                        data?.parcels.orEmpty().map { it.parcel.forestLabel to (it.parcel.surfaceHa.forestArea() + " ha") } +
                            ("Placettes rattachées" to summary)
                    }
                    ForestCard {
                        fields.forEachIndexed { index, (label, value) ->
                            if (index > 0) ForestLine()
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 13.dp)) {
                                Text(label, fontSize = 14.sp, color = c.muted, lineHeight = 19.sp)
                                Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.ink, lineHeight = 21.sp)
                            }
                        }
                    }
                    if (doc != null) {
                        ForestCard {
                            listOf("Fiche de l’ONF" to doc.url, "Arrêté d’approbation" to doc.approval).forEachIndexed { i, (title, link) ->
                                if (i > 0) ForestLine()
                                Text(title + " ↗", Modifier.fillMaxWidth().clickable { openLink(link) }.padding(16.dp),
                                    fontSize = 15.sp, color = c.green.text, fontWeight = FontWeight.Bold)
                            }
                        }
                        ForestHint("Référence publique proposée pour ${doc.label}. Les liens officiels nécessitent une connexion.")
                    } else {
                        ForestHint(when {
                            data?.parcels.isNullOrEmpty() -> "Ajoutez une première parcelle pour calculer la surface suivie."
                            data?.area == null -> "Au moins une surface de parcelle reste à préciser."
                            else -> "Seules les surfaces des parcelles enregistrées sont additionnées. Les placettes ne s’ajoutent pas à ce total."
                        })
                        if (reference != null) ForestCard {
                            ForestRow("${reference.area} aménagés", "Aménagement ONF · ${reference.period}", Icons.AutoMirrored.Outlined.MenuBook) {
                                showDocument = true
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = c.line)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (doc == null) ForestButton("Voir les parcelles", Modifier.weight(1f), Icons.Outlined.Layers) { dismiss(); parcels() }
                else {
                    ForestButton(if (data == null) "Fermer" else "Retour", Modifier.weight(1f), plain = true, action = ::close)
                    if (manage != null) ForestButton("Gérer la fiche", Modifier.weight(1f)) { dismiss(); manage() }
                }
            }
        }
    }
}
