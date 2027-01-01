package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.forestry.counter.R
import com.forestry.counter.domain.model.station.*
import com.forestry.counter.domain.usecase.station.*
import androidx.activity.compose.BackHandler
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.presentation.utils.NumberFormatter.countFr
import kotlin.math.roundToInt

internal val stationSections = linkedMapOf(
    "site" to "Zone de relevé","relief" to "Relief et exposition","sol" to "Profil de sol",
    "eau" to "Eau et drainage","flore" to "Flore indicatrice","photos" to "Photos et notes"
)

@Composable
fun StationDiagnosticScreen(parcelleId: String, app: ForestryCounterApplication, onBack: () -> Unit) {
    val generation by app.identityRepository.sessionGeneration.collectAsState()
    val vm = viewModel<StationDiagnosticViewModel>(key = "station:$parcelleId:$generation",factory = viewModelFactory {
        initializer { StationDiagnosticViewModel(parcelleId,app) }
    })
    StationTheme { vm.StationScreen(onBack) }
}

@Composable private fun StationForm.StationScreen(exit: () -> Unit) {
    val p = stationInk
    val context = LocalContext.current
    LaunchedEffect(notice) {
        if (notice.isNotBlank()) {
            android.widget.Toast.makeText(context,notice,android.widget.Toast.LENGTH_SHORT).show()
            notice = ""
        }
    }
    fun back() {
        when {
            busy -> Unit
            confirm.isNotBlank() -> confirm = ""
            panel.isNotEmpty() -> dismiss()
            hasChanges -> confirm = "exit"
            else -> exit()
        }
    }
    BackHandler { back() }
    if (!accessible) {
        Box(Modifier.fillMaxSize().background(p.bg).padding(24.dp),contentAlignment = Alignment.Center) {
            StButton("Revenir aux parcelles",Icons.AutoMirrored.Outlined.ArrowBack) { exit() }
        }
        return
    }
    val view = androidx.compose.ui.platform.LocalView.current
    val window = (view.context as? android.app.Activity)?.window
    if (window != null && !view.isInEditMode) {
        val bars = remember(window,view) { androidx.core.view.WindowCompat.getInsetsController(window,view) }
        val light = p.bg.luminance() > .4f
        DisposableEffect(bars,light) { onDispose { bars.isAppearanceLightStatusBars = light } }
        SideEffect { bars.isAppearanceLightStatusBars = false }
    }
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize().background(p.bg)) {
        Column(Modifier.fillMaxSize().then(if (panel.isNotEmpty()) Modifier.clearAndSetSemantics { } else Modifier)) {
            Column(Modifier.weight(1f).verticalScroll(scroll)) {
                StationHero(::back)
                StationTabs()
                Column(Modifier.padding(horizontal = 15.dp).padding(bottom = 16.dp),verticalArrangement = Arrangement.spacedBy(11.dp)) {
                    if (summary) StationSummary() else StationRows()
                }
            }
            StationBar {
                StButton(if (busy) "Enregistrement…" else "Enregistrer le brouillon",Icons.Outlined.Save,Modifier.weight(1f),enabled = !busy) { save() }
                StRound(Icons.Outlined.Apps,"Actions du relevé") { open("menu") }
            }
        }
        val limit = with(androidx.compose.ui.platform.LocalDensity.current) { 115.dp.roundToPx() }
        val belowHero by remember(scroll,limit) { derivedStateOf { scroll.value > limit } }
        Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars)
            .background(if (belowHero) Color(0xff143c2d) else Color.Black.copy(.24f)))
        if (panel.isNotBlank()) key(panel) { StationPanel() }
        if (confirm.isNotEmpty()) {
            val deleting = confirm == "delete"
            val discard = confirm == "discard"
            AlertDialog(onDismissRequest = { confirm = "" },containerColor = p.card,
                title = { StText(if (deleting) "Supprimer cette fiche ?" else if (discard) "Abandonner ces modifications ?" else "Quitter la saisie ?",20,true) },
                text = { StText(if (deleting) "La fiche disparaîtra de l’historique de la parcelle."
                    else if (discard) "Les modifications de ce volet seront perdues. Les autres rubriques resteront intactes."
                    else "Les modifications non enregistrées de tous les points seront perdues.",15) },
                confirmButton = { TextButton(onClick = {
                    confirm = ""
                    if (deleting) selected?.let { remove(it) } else if (discard) panel = "" else exit()
                }) { StText(if (deleting) "Supprimer" else if (discard) "Abandonner" else "Quitter sans enregistrer",15,true,p.red) } },
                dismissButton = { TextButton(onClick = { confirm = "" }) { StText(if (discard) "Revenir à la saisie" else "Annuler",15,true,p.brand) } })
        }
    }
}

@Composable private fun StationForm.StationHero(back: () -> Unit) {
    val p = stationInk
    val point = survey.point
    val compact = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 800
    Box(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(if (compact) 177.dp else 217.dp)) {
            Image(painterResource(R.drawable.station_v2_sous_bois),null,Modifier.fillMaxSize(),contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xe2061c0d),Color(0x14032009)))))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color(0x7705180c)))))
        }
        Column(Modifier.fillMaxWidth().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(12.dp,5.dp),horizontalArrangement = Arrangement.SpaceBetween) {
                StRound(Icons.AutoMirrored.Outlined.ArrowBack,"Retour",true,back)
                StRound(Icons.Outlined.MoreVert,"Menu du diagnostic",true) { open("menu") }
            }
            Spacer(Modifier.height(if (compact) 5.dp else 23.dp))
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 19.dp),verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StText("Diagnostic stationnel",24,true,Color.White)
                Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.LocationOn,null,Modifier.size(16.dp),tint = Color.White)
                    StText(contextTitle,14,true,Color.White,lines = 2)
                }
            }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp,topEnd = 24.dp))
                .background(p.card).clickable(enabled = accessible) { open("points") }.padding(16.dp,14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(stationShape).background(p.sky),contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Map,null,tint = p.blue)
                }
                Column(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    StText(point?.commune ?: when {
                        loading -> "Lecture du pack…"
                        point == null -> "Choisir un point"
                        point.gpsAccuracy != null -> "Position GPS"
                        else -> "Commune à vérifier"
                    },15,true,lines = 2)
                    StText(if (point == null) "Saisie manuelle disponible"
                        else listOfNotNull("Point ${point.name}",point.ser).joinToString(" · "),14,color = p.muted,lines = 2)
                }
                Row(Modifier.clip(CircleShape).background(p.sky).heightIn(min = 48.dp).padding(horizontal = 12.dp),verticalAlignment = Alignment.CenterVertically) {
                    StText(grid?.let { "Pack ${it.department}" } ?: "Carte",14,true,p.blue)
                    Icon(Icons.Outlined.ChevronRight,null,Modifier.size(16.dp),tint = p.blue)
                }
            }
            HorizontalDivider(color = p.line)
        }
    }
}

@Composable private fun StationForm.StationTabs() {
    val p = stationInk
    Row(Modifier.fillMaxWidth().padding(15.dp,12.dp),horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.weight(1f).clip(CircleShape).background(p.dim).border(1.dp,p.line,CircleShape)) {
            listOf("Relevé","Bilan").forEachIndexed { i,title ->
                val active = summary == (i == 1)
                val color = if (active) p.onBrand else p.muted
                Row(Modifier.weight(1f).clip(CircleShape).background(if (active) p.brand else p.dim)
                    .semantics { this.selected = active }.clickable { summary = i == 1 }.heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp,Alignment.CenterHorizontally),verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (i == 0) Icons.AutoMirrored.Outlined.Assignment else Icons.Outlined.BarChart,null,Modifier.size(18.dp),tint = color)
                    StText(title,14,true,color)
                    if (i == 1 && survey.alerts.isNotEmpty()) StBadge(survey.alerts.size.toString(),2)
                }
            }
        }
        StRound(Icons.AutoMirrored.Outlined.MenuBook,"Aide à la détermination") { open("help") }
    }
}

@Composable private fun StationForm.StationRows() {
    val s = survey
    val pt = s.point
    val f = s.fields
    val relief = listOfNotNull(
        f["alt"]?.let { "$it m" } ?: pt?.altitude?.let { "≈ $it m" },
        f["pente"]?.let { "$it %" } ?: pt?.slope?.let { "≈ ${it.stationText()} %" },
        StationRules.azimut(f)?.let { "${it.stationText()}° mag." } ?: pt?.direction?.takeUnless { f.has("pente") }?.let { "≈ ${it.roundToInt()%360}°" }
    ).joinToString(" · ")
    val notes = listOf(
        f["surface"]?.let { "$it m² · milieu ${when (f["homogene"]) { "Oui" -> "homogène"; "Non" -> "variable"; else -> "à vérifier" }}" } ?: "Surface, homogénéité, lisières",
        relief.ifEmpty { "Altitude, pente, exposition" },
        s.depth?.let { "$it cm · ${f["tex"] ?: "texture à préciser"}" } ?: "Sondage, horizons, humus",
        f["drainage"]?.let { "Drainage · $it" } ?: "Traces, gley, eau libre",
        if (s.plants.isEmpty()) "Détermination par strate" else "${s.confirmed.size} sur ${s.plants.size} confirmées",
        if (s.photoCount < 2) "Deux photos pour le dossier" else "Photos et observations"
    )
    val p = stationInk
    Surface(Modifier.fillMaxWidth(),color = p.card,shape = RoundedCornerShape(20.dp),border = BorderStroke(1.dp,p.line),shadowElevation = 1.dp) {
        Column {
            stationSections.entries.forEachIndexed { index,(key,name) ->
                if (index != 0) HorizontalDivider(Modifier.padding(start = 76.dp,end = 14.dp),color = p.line)
                Row(Modifier.fillMaxWidth().clickable { open(key) }.heightIn(min = 76.dp).padding(13.dp,9.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),verticalAlignment = Alignment.CenterVertically) {
                    StPicture(index,50)
                    Column(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        StText(name,16,true)
                        StText(notes[index],14,color = p.muted)
                    }
                    when {
                        index == 1 && pt?.altitude != null && !f.has("pente") && !f.has("alt") && !f.has("az") -> StBadge("Carte",1)
                        index == 2 -> StBadge(if (s.described) "Décrit" else "Guide")
                        index == 5 -> StBadge("${s.photoCount} / 2",if (s.photoCount < 2) 2 else 0)
                    }
                    Icon(Icons.Outlined.ChevronRight,null,Modifier.size(17.dp),tint = p.muted)
                }
            }
        }
    }
}

@Composable private fun StationBar(body: @Composable RowScope.() -> Unit) {
    Column(Modifier.background(stationInk.card).navigationBarsPadding()) {
        HorizontalDivider(color = stationInk.line)
        Row(Modifier.fillMaxWidth().padding(16.dp,12.dp),verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),content = body)
    }
}

@Composable private fun StationForm.StationPanel() {
    val p = stationInk
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val form = panel in stationSections
    val point = panel == "points"
    val editable = form || point
    val index = stationSections.keys.indexOf(panel)
    val title = stationSections[panel] ?: when (panel) {
        "points" -> "Points de ${forest.ifEmpty { "la parcelle" }}"
        "read" -> "Lecture de la station"
        "history" -> "Historique"
        "detail" -> "Fiche de terrain"
        "help" -> "Aide à la détermination"
        "final" -> "Finaliser le relevé"
        else -> "Actions du relevé"
    }
    val scroll = key(soilTab) { rememberScrollState() }
    val error = if (form) edit.error(panel) else null
    Box(Modifier.fillMaxSize().background(Color.Black.copy(.44f)).clickable(
        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },indication = null
    ) { dismiss() })
    Box(Modifier.fillMaxSize().imePadding(),contentAlignment = Alignment.BottomCenter) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(if (panel == "read") .88f else .91f)
            .clip(RoundedCornerShape(topStart = 26.dp,topEnd = 26.dp)).background(p.card)
            .pointerInput(Unit) { detectTapGestures { } }) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp).size(42.dp,4.dp).clip(CircleShape).background(p.line))
            Row(Modifier.fillMaxWidth().padding(17.dp,13.dp),horizontalArrangement = Arrangement.spacedBy(12.dp),verticalAlignment = Alignment.CenterVertically) {
                if (index >= 0) StPicture(index)
                else Box(Modifier.size(44.dp).clip(stationShape).background(p.sky),contentAlignment = Alignment.Center) {
                    Icon(if (point) Icons.Outlined.Map else Icons.AutoMirrored.Outlined.MenuBook,null,tint = p.blue)
                }
                Column(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    StText(title,19,true,lines = 2)
                    val gridSize = if (point) grid?.points?.size else null
                    StText(if (gridSize != null) "Touchez la carte · ${countFr(gridSize, "point de grille", "points de grille")}"
                        else contextTitle + (if (panel in listOf("detail","history")) "" else survey.point?.let { " · Point ${it.name}" }.orEmpty()),
                        13,color = p.muted,lines = 2)
                }
                StRound(Icons.Outlined.Close,"Fermer le volet") { dismiss() }
            }
            HorizontalDivider(color = p.line)
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll).padding(17.dp,12.dp),
                verticalArrangement = Arrangement.spacedBy(if (panel == "sol") 8.dp else 11.dp)) {
                when (panel) {
                    "points" -> PointForm()
                    "site" -> SiteForm()
                    "relief" -> ReliefForm()
                    "sol" -> SoilForm()
                    "eau" -> WaterForm()
                    "flore" -> PlantsForm()
                    "photos" -> MediaForm()
                    else -> ExtraPanel()
                }
            }
            if (error != null) StText(error,14,true,p.red,Modifier.fillMaxWidth().background(p.red.copy(.1f))
                .semantics { liveRegion = LiveRegionMode.Polite }.padding(16.dp,10.dp))
            StationBar {
                if (editable || panel == "final") {
                    TextButton(onClick = { dismiss() },enabled = !busy) { StText("Annuler",14,true,p.brand) }
                    val label = when {
                        point && edit.point == null -> "Continuer sans point"
                        point -> "Choisir ce point"
                        panel == "final" -> "Finaliser la fiche"
                        else -> "Valider la saisie"
                    }
                    StButton(label,if (point) Icons.Outlined.MyLocation else Icons.Outlined.Check,Modifier.weight(1f),
                        enabled = !busy && (panel != "final" || survey.ready)) {
                        when {
                            point -> choose(edit.point)
                            panel == "final" -> save(true)
                            error != null -> focus.clearFocus()
                            else -> applyEdit()
                        }
                    }
                } else StButton("Fermer",modifier = Modifier.weight(1f)) { panel = "" }
            }
        }
    }
}
