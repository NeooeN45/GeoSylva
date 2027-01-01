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
import androidx.compose.ui.unit.*
import com.forestry.counter.R
import com.forestry.counter.domain.usecase.ripisylve.*
import androidx.activity.compose.BackHandler
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.presentation.utils.DateTimeFormatter as DisplayDates
import com.forestry.counter.presentation.utils.NumberFormatter
import com.forestry.counter.presentation.utils.NumberFormatter.countFr
import com.forestry.counter.presentation.utils.NumberFormatter.riverCountFr
import java.util.Locale
import kotlin.math.roundToInt

private val pictures = staticCompositionLocalOf<ImageBitmap> { error("Illustration manquante") }
private val sections = listOf("Continuité et largeur", "Strates de végétation", "Essences et diamètres",
    "Microhabitats", "État des berges", "Photos et notes", "Rive et tronçon", "Guide de terrain", "Actions du relevé", "Mes relevés", "Accès rapide")
private val criteria = listOf("Continuité", "Largeur", "Strates", "Diversité ligneuse", "Classes de diamètre",
    "Microhabitats", "État sanitaire", "Espèces envahissantes", "Espèces inadaptées", "Stabilité")
private val groups = listOf(0..1, 2..2, 3..4, 5..5, 6..9, IntRange.EMPTY)
internal fun riverPoints(n: Int?) = when {
    n == null -> "—"
    n > 0 -> "+$n"
    n < 0 -> "−${-n}"
    else -> "0"
}
internal fun riverPercent(n: Double) = String.format(java.util.Locale.FRANCE, "%.3f", n).trimEnd('0').trimEnd(',') + " %"
private fun RipisylveSurvey.side() = listOfNotNull(rive.takeIf { it.isNotBlank() }?.let { "Rive $it" },
    longueur.takeIf { it.isNotBlank() }?.let { "$it m" }).joinToString(" · ").ifBlank { "Tronçon à définir" }

@Composable
fun RipisylveDiagnosticScreen(parcelleId: String, app: ForestryCounterApplication, onNavigateBack: () -> Unit) {
    val generation by app.identityRepository.sessionGeneration.collectAsState()
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.4f
    val resources = LocalContext.current.resources
    val bitmap = remember(resources) { ImageBitmap.imageResource(resources, R.drawable.ripisylve_riviere) }
    var parcel by rememberSaveable(parcelleId) { mutableStateOf(parcelleId) }
    CompositionLocalProvider(StationColors provides remember(dark) { StationInk(dark) }, pictures provides bitmap) {
        if (parcel.isBlank()) {
            val rows by remember(app, generation) { app.parcelleRepository.getAllParcelles() }.collectAsState(emptyList())
            Column(Modifier.fillMaxSize().background(stationInk.bg).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                StRound(Icons.AutoMirrored.Outlined.ArrowBack, "Retour", action = onNavigateBack)
                StText("Diagnostic de ripisylve", 23, true)
                StInfo("Choisir une parcelle", "Chaque fiche reste liée à la parcelle et à une seule rive.")
                if (rows.isEmpty()) StText("Aucune parcelle disponible.")
                rows.forEach { row ->
                    StEntry("Parcelle ${row.name}", icon = Icons.Outlined.Map) { parcel = row.id }
                }
            }
        } else {
            val vm = viewModel<RipisylveViewModel>(key = "rive:$parcel", factory = viewModelFactory {
                initializer { RipisylveViewModel(parcel, app) }
            })
            vm.Screen(generation,onNavigateBack)
        }
    }
}

@Composable private fun RipisylveViewModel.Screen(epoch: Long, exit: () -> Unit) {
    val p = stationInk
    val context = LocalContext.current
    LaunchedEffect(notice) {
        if (notice.isNotBlank()) {
            android.widget.Toast.makeText(context, notice, android.widget.Toast.LENGTH_SHORT).show()
            notice = ""
        }
    }
    fun back() {
        when {
            busy -> Unit
            confirm.isNotEmpty() -> confirm = ""
            panel >= 0 -> dismiss()
            dirty -> confirm = "exit"
            else -> exit()
        }
    }
    BackHandler { back() }
    if (!visible(epoch)) {
        Box(Modifier.fillMaxSize().background(p.bg).padding(24.dp),contentAlignment = Alignment.Center) {
            StButton("Revenir aux parcelles", Icons.AutoMirrored.Outlined.ArrowBack) { exit() }
        }
        return
    }
    val view = LocalView.current
    val window = (view.context as? android.app.Activity)?.window
    if (window != null && !view.isInEditMode) {
        val bars = remember(window, view) { androidx.core.view.WindowCompat.getInsetsController(window, view) }
        DisposableEffect(bars) {
            val previous = bars.isAppearanceLightStatusBars
            bars.isAppearanceLightStatusBars = false
            onDispose { bars.isAppearanceLightStatusBars = previous }
        }
    }
    val scroll = rememberScrollState()
    LaunchedEffect(summary, current.id, current.closed) { scroll.scrollTo(0) }
    Box(Modifier.fillMaxSize().background(p.bg)) {
        Column(Modifier.fillMaxSize().then(if (panel >= 0) Modifier.clearAndSetSemantics { } else Modifier)) {
            Column(Modifier.weight(1f).verticalScroll(scroll)) {
                Header(::back)
                Tabs()
                Column(Modifier.padding(horizontal = 15.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                    if (summary) Summary() else Groups()
                }
            }
            RiverBar {
                if (current.closed) StButton("Nouveau tronçon", Icons.Outlined.Add, Modifier.weight(1f)) { resume() }
                else StButton(if (busy) "Enregistrement…" else "Enregistrer le brouillon", Icons.Outlined.Save, Modifier.weight(1f), enabled = !busy) { save() }
                StRound(Icons.Outlined.Apps, "Accès rapide") { open(10) }
            }
        }
        val limit = with(LocalDensity.current) { 115.dp.roundToPx() }
        val belowHero by remember(scroll, limit) { derivedStateOf { scroll.value > limit } }
        Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars)
            .background(if (belowHero) Color(0xff143c2d) else Color.Black.copy(.24f)))
        if (panel >= 0) key(panel) { Panel() }
        if (confirm.isNotBlank()) Confirmation(exit)
    }
}

@Composable private fun RipisylveViewModel.Confirmation(exit: () -> Unit) {
    val (heading, body, action) = when (confirm) {
        "discard" -> Triple("Abandonner la saisie ?", "Les modifications de cette rubrique seront perdues.", "Abandonner")
        "remove" -> Triple("Retirer cette fiche ?", "Elle ne figurera plus dans l’historique de la parcelle.", "Retirer")
        "close" -> Triple("Terminer le relevé ?", "Les mesures seront conservées en lecture seule. La note reste indicative.", "Confirmer")
        else -> Triple("Quitter le relevé ?", "Les changements non enregistrés seront perdus.", "Quitter sans enregistrer")
    }
    AlertDialog(onDismissRequest = { confirm = "" }, containerColor = stationInk.card,
        title = { StText(heading, 20, true) }, text = { StText(body, 15) },
        confirmButton = { TextButton(onClick = {
            val reason = confirm
            confirm = ""
            when (reason) {
                "discard" -> panel = -1
                "remove" -> remove()
                "close" -> save(true)
                else -> exit()
            }
        }) { StText(action, 15, true, if (confirm == "close") stationInk.brand else stationInk.red) } },
        dismissButton = { TextButton(onClick = { confirm = "" }) { StText("Annuler", 15, true, stationInk.brand) } })
}

/** La bannière et les six vignettes partagent une seule image décodée. */
@Composable internal fun RiverArt(index: Int, modifier: Modifier) {
    val image = pictures.current
    Canvas(modifier.clip(if (index < 0) RectangleShape else stationShape)) {
        val w = image.width / 3
        val h = image.height / 3
        val boxW = (if (index < 0) image.width else w) - 12
        val boxH = h - 12
        val scale = maxOf(size.width / boxW, size.height / boxH)
        val width = (size.width / scale).roundToInt().coerceIn(1, boxW)
        val height = (size.height / scale).roundToInt().coerceIn(1, boxH)
        val x = (if (index < 0) 0 else index % 3 * w) + 6 + (boxW - width) / 2
        val y = (if (index < 0) 0 else (1 + index / 3) * h) + 6 + (boxH - height) / 2
        drawImage(image, IntOffset(x,y), IntSize(width,height), dstSize = IntSize(size.width.toInt(),size.height.toInt()), filterQuality = FilterQuality.Medium)
    }
}

@Composable private fun RipisylveViewModel.Header(back: () -> Unit) {
    val p = stationInk
    val compact = LocalConfiguration.current.screenHeightDp < 800
    val s = current.survey
    Box(Modifier.fillMaxWidth().background(Color(0xff143c2d))) {
        Box(Modifier.fillMaxWidth().height(if (compact) 177.dp else 217.dp)) {
            RiverArt(-1, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xa2061c0d),Color(0x04032009)))))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color(0x9a05180c)))))
        }
        Column(Modifier.fillMaxWidth().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(12.dp,5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                StRound(Icons.AutoMirrored.Outlined.ArrowBack,"Retour",true,back)
                StRound(Icons.Outlined.MoreVert,"Menu du diagnostic",true) { open(8) }
            }
            Spacer(Modifier.height(if (compact) 5.dp else 23.dp))
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 19.dp),verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StText("Diagnostic de ripisylve",24,true,Color.White)
                Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.LocationOn,null,Modifier.size(16.dp),tint = Color.White)
                    StText(title,14,true,Color.White,lines = 2)
                }
            }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp,topEnd = 24.dp))
                .background(p.card).clickable { open(if (current.closed) 9 else 6) }.padding(16.dp,14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(stationShape).background(p.sky),contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Waves,null,tint = p.blue)
                }
                Column(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    StText(s.lieu.ifBlank { "Tronçon à définir" },15,true,lines = 2)
                    StText(if (s.longueur.isBlank() && s.rive.isEmpty()) "Une rive sur 50 m" else s.side(),14,color = p.muted,lines = 2)
                }
                Row(Modifier.clip(CircleShape).background(p.sky).heightIn(min = 48.dp).padding(horizontal = 12.dp),verticalAlignment = Alignment.CenterVertically) {
                    StText(if (current.closed) "Historique" else if (result.siteReady) "Modifier" else "Choisir",14,true,p.blue)
                    Icon(Icons.Outlined.ChevronRight,null,Modifier.size(16.dp),tint = p.blue)
                }
            }
            HorizontalDivider(color = p.line)
        }
    }
}

@Composable private fun RipisylveViewModel.Tabs() {
    val p = stationInk
    Row(Modifier.fillMaxWidth().padding(15.dp,12.dp),horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.weight(1f).clip(CircleShape).background(p.dim).border(1.dp,p.line,CircleShape)) {
            listOf(if (current.closed) "Relevé" else "Saisie","Bilan").forEachIndexed { i,label ->
                val active = summary == (i == 1)
                val color = if (active) p.onBrand else p.muted
                Row(Modifier.weight(1f).clip(CircleShape).background(if (active) p.brand else p.dim)
                    .semantics { this.selected = active }.clickable { summary = i == 1 }.heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp,Alignment.CenterHorizontally),verticalAlignment = Alignment.CenterVertically) {
                    if (LocalConfiguration.current.screenWidthDp > 350)
                        Icon(if (i == 0) Icons.AutoMirrored.Outlined.Assignment else Icons.Outlined.BarChart,null,Modifier.size(18.dp),tint = color)
                    StText(label,14,true,color)
                    if (i == 0) StText("${result.completed} sur 10",12,true,color,
                        Modifier.clip(CircleShape).background(color.copy(.12f)).padding(6.dp,3.dp))
                }
            }
        }
        StRound(Icons.AutoMirrored.Outlined.MenuBook,"Guide de terrain") { open(7) }
    }
}

private fun RipisylveViewModel.details(): List<String> {
    val s = current.survey
    val absent = "À renseigner"
    return listOf(
        result.coverage?.let { riverPercent(it) } ?: absent,
        when (s.largeur) { "rang" -> "Une rangée"; "moy" -> "1,5 à moins de 5 m"; "large" -> "5 m ou plus"; else -> absent },
        result.layers?.let { "${countFr(it, "strate")} à 25 % ou plus" } ?: absent,
        riverCountFr(s.ess, "espèce") ?: absent,
        result.classes?.let { "$it sur 4 classes" } ?: absent,
        riverCountFr(s.micro, "observation") ?: absent,
        *listOf(s.san, s.inv, s.inad, s.stab).mapIndexed { i, x ->
            when {
                x.isBlank() -> absent
                i == 2 -> riverCountFr(x, "pied") ?: absent
                else -> "$x %"
            }
        }.toTypedArray()
    )
}

@Composable private fun RipisylveViewModel.Groups() {
    val p = stationInk
    val s = current.survey
    val empty = listOf("Linéaire couvert et cordon boisé", "Herbes, arbustes et arbres", "Diversité et classes de diamètre",
        "Cavités, bois mort et gros arbres", "Santé, espèces et stabilité", "Repères et observations")
    val info = details()
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.card)
        .border(1.dp,p.line,RoundedCornerShape(20.dp)).padding(horizontal = 12.dp)) {
        groups.forEachIndexed { index, group ->
            val scored = group.filter { result.points[it] != null }
            val media = index == 5 && (s.note.isNotBlank() || s.photos.isNotEmpty())
            val description = when {
                media -> if (s.photos.isNotEmpty()) countFr(s.photos.size, "photo") else "Note ajoutée"
                scored.isEmpty() -> empty[index]
                index == 4 -> "${scored.size} critères sur 4"
                else -> scored.joinToString(" · ") { info[it] }
            }
            if (index > 0) HorizontalDivider(Modifier.padding(start = 62.dp),color = p.line)
            Row(Modifier.fillMaxWidth().clickable { open(index) }.heightIn(min = 76.dp).padding(vertical = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(11.dp),verticalAlignment = Alignment.CenterVertically) {
                RiverArt(index,Modifier.size(49.dp))
                Column(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    StText(sections[index],15,true)
                    StText(description,13,color = p.muted)
                }
                when {
                    media || !group.isEmpty() && group.count() == scored.size -> Icon(Icons.Outlined.Check, "Renseigné",Modifier.size(19.dp), tint = p.brand)
                    scored.isNotEmpty() -> StBadge("${scored.size} / ${group.count()}",2)
                    index == 1 -> StBadge("≥ 25 %",1)
                    index == 4 -> StBadge("4 critères",2)
                }
                Icon(Icons.Outlined.ChevronRight,null,Modifier.size(17.dp),tint = p.muted)
            }
        }
    }
}

@Composable private fun RipisylveViewModel.Summary() {
    val p = stationInk
    val r = result
    val values = details()
    StCard {
        Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StText(when { current.closed -> "Relevé terminé"; r.total != null -> "Total indicatif"; r.completed == 10 -> "Relevé à vérifier"; else -> "Relevé incomplet" },
                17,true,modifier = Modifier.weight(1f))
            StBadge(r.total?.let { countFr(it, "point") } ?: "${r.completed} / 10",if (r.total == null) 1 else 0)
        }
        Row(Modifier.padding(vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            r.points.forEach { Row(Modifier.weight(1f).height(6.dp).clip(CircleShape).background(if (it == null) p.line else p.brand)) {} }
        }
        if (r.total != null) {
            val positive = r.points.take(6).filterNotNull().sum()
            StText("Structure et habitats +$positive · Pressions ${riverPoints(r.total - positive)}",14,true,p.brand)
            StText("Grille de 2018 à confirmer localement. Aucune prescription automatique.",13,color = p.muted)
        } else if (r.issues.isEmpty()) StText("Complétez les critères manquants pour obtenir le total.",color = p.muted)
        else {
            r.issues.forEach { StText(it,color = p.gold) }
            val s = current.survey
            val target = when {
                !r.siteReady || !s.longueur.isReferenceLength() -> 6
                r.layers == 0 -> 1
                r.stems == 0 || (s.ess.trim().toIntOrNull() ?: 0) !in 1..(r.stems ?: Int.MAX_VALUE) -> 2
                r.coverage == 0.0 -> 0
                else -> 7
            }
            StEntry(sections[target], icon = Icons.Outlined.Edit) { open(target) }
        }
    }
    StCard {
        criteria.forEachIndexed { i, name ->
            if (i > 0) HorizontalDivider(Modifier.padding(start = 31.dp),color = p.line)
            Row(Modifier.fillMaxWidth().clickable { open(groups.indexOfFirst { i in it }) }.heightIn(min = 55.dp),
                verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                StText((i+1).toString().padStart(2,'0'),13,true,p.muted)
                Column(Modifier.weight(1f)) {
                    StText(name,15,true)
                    StText(values[i],13,color = p.muted)
                }
                val points = r.points[i]
                if (current.survey.longueur.isReferenceLength())
                    StBadge(riverPoints(points), when { points == null -> 1; points < 0 -> 2; else -> 0 })
                Icon(Icons.Outlined.ChevronRight,null,Modifier.size(17.dp),tint = p.muted)
            }
        }
    }
    StHelp("Référence et limites", reference)
}

@Composable private fun RiverBar(body: @Composable RowScope.() -> Unit) {
    Column(Modifier.background(stationInk.card).navigationBarsPadding()) {
        HorizontalDivider(color = stationInk.line)
        Row(Modifier.fillMaxWidth().padding(16.dp,12.dp),verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),content = body)
    }
}

@Composable private fun RipisylveViewModel.Panel() {
    val p = stationInk
    val k = panel
    val editing = k in 0..6 && !current.closed
    val focus = LocalFocusManager.current
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize().background(Color.Black.copy(.44f)).clickable(
        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },indication = null
    ) { dismiss() })
    Box(Modifier.fillMaxSize().imePadding(),contentAlignment = Alignment.BottomCenter) {
        Column(Modifier.fillMaxWidth().heightIn(max = LocalConfiguration.current.screenHeightDp.dp * .92f)
            .clip(RoundedCornerShape(topStart = 26.dp,topEnd = 26.dp)).background(p.card)
            .pointerInput(Unit) { detectTapGestures { } }) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp).size(42.dp,4.dp).clip(CircleShape).background(p.line))
            Row(Modifier.fillMaxWidth().padding(17.dp,13.dp),horizontalArrangement = Arrangement.spacedBy(12.dp),verticalAlignment = Alignment.CenterVertically) {
                if (k < 6) RiverArt(k,Modifier.size(47.dp))
                else Box(Modifier.size(44.dp).clip(stationShape).background(p.sky),contentAlignment = Alignment.Center) {
                    Icon(if (k == 6) Icons.Outlined.Waves else Icons.AutoMirrored.Outlined.MenuBook,null,tint = p.blue)
                }
                Column(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    StText(sections[k],19,true,lines = 2)
                    StText(when (k) {
                        6 -> "Délimiter la section étudiée"
                        7 -> "Méthode et repères"
                        8, 9, 10 -> title
                        else -> current.survey.side()
                    },13,color = p.muted,lines = 2)
                }
                StRound(Icons.Outlined.Close,"Fermer le volet") { dismiss() }
            }
            HorizontalDivider(color = p.line)
            Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(scroll).padding(17.dp,15.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when {
                    k == 8 -> Menu()
                    k == 9 -> History()
                    k == 10 -> Shortcuts()
                    current.closed && k < 6 -> ReadOnly(k)
                    else -> Fields(k)
                }
            }
            RiverBar {
                if (editing) {
                    TextButton(onClick = { focus.clearFocus(); edit = edit.clear(k) }) { StText("Effacer",15,true,p.brand) }
                    StButton("Valider la saisie",Icons.Outlined.Check,Modifier.weight(1f),enabled = editIssue == null && !busy) {
                        focus.clearFocus()
                        accept()
                    }
                } else StButton("Fermer",modifier = Modifier.fillMaxWidth()) { dismiss() }
            }
        }
    }
}

@Composable private fun RipisylveViewModel.Shortcuts() {
    val p = stationInk
    if (!current.closed) StEntry(sections[6], current.survey.side(), Icons.Outlined.Waves) { open(6) }
    groups.indices.forEach { index ->
        Row(Modifier.fillMaxWidth().clip(stationShape).clickable { open(index) }.heightIn(min = 50.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),verticalAlignment = Alignment.CenterVertically) {
            RiverArt(index,Modifier.size(42.dp))
            StText(sections[index],15,true,modifier = Modifier.weight(1f))
            Icon(Icons.Outlined.ChevronRight,null,tint = p.muted)
        }
    }
    StEntry("Bilan","Revoir les dix critères",Icons.AutoMirrored.Outlined.Assignment) {
        summary = true
        panel = -1
    }
    StEntry("Actions du relevé", icon = Icons.Outlined.MoreVert) { open(8) }
}

@Composable private fun RipisylveViewModel.Menu() {
    StEntry("Nouveau tronçon","Commencer une fiche vierge",Icons.Outlined.Add) { resume() }
    StEntry("Mes relevés","Brouillons et visites terminées",Icons.Outlined.History) { open(9) }
    StEntry("Guide de terrain","Grille de référence et limites", Icons.AutoMirrored.Outlined.MenuBook) { open(7) }
    if (!current.closed) {
        StEntry("Rive et tronçon",current.survey.side(),Icons.Outlined.Waves) { open(6) }
        if (result.total != null) StButton("Terminer le relevé",Icons.Outlined.Check,Modifier.fillMaxWidth(),enabled = !busy) { confirm = "close" }
        else StInfo("Terminer le relevé","Confirmez une seule rive sur 50 m et complétez les dix critères. Une observation libre reste enregistrable.")
    }
}

@Composable private fun RipisylveViewModel.History() {
    val list by history.collectAsState()
    if (list.isEmpty()) StInfo("Aucune visite enregistrée","Les brouillons de cette parcelle apparaîtront ici.")
    list.forEach { row ->
        val date = DisplayDates.displayDateTime(Locale.FRANCE).format(java.util.Date(row.updatedAt))
        if (!row.readable) StInfo("Fiche indisponible",date,true)
        else Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).testTag("visite_${row.id}")) {
                StEntry(row.survey.lieu.ifBlank { "Sans repère" },
                    (if (row.closed) "Terminé" else "Brouillon") + " · ${row.survey.side()}\n$date") { resume(row) }
            }
            StRound(Icons.Outlined.Delete,"Retirer ${row.survey.lieu}") {
                selected = row
                confirm = "remove"
            }
        }
    }
}

internal const val reference = "Balligand et Havet, Forêt-entreprise 242, 2018, p. 49 à 53. Grille du CRPF Hauts-de-France. " +
    "La lecture des intervalles de décote reste à confirmer. Le tableau place 75 % de continuité à 20 points. " +
    "Le résultat ne constitue ni une validation locale ni une consigne de travaux."
