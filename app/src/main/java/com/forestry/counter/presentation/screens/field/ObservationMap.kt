package com.forestry.counter.presentation.screens.field

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.domain.field.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Dp
import java.util.Locale

@Composable internal fun ObservationMap(
    vm: FieldJournalViewModel, draftId: String, form: FieldEntryForm, place: String, c: JournalColors, close: () -> Unit,
) {
    val context = LocalContext.current
    val original = remember { observationPoint(form.latitude, form.longitude) }
    var picked by remember { mutableStateOf(original) }
    var changed by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var advanced by remember { mutableStateOf(false) }
    var remove by remember { mutableStateOf(false) }
    var focus by remember { mutableIntStateOf(0) }
    val gps = remember { ObservationGps() }
    val begin = observationGps(gps, vm, draftId)
    val live = gps.running || gps.pending
    val current = if (live) gps.sample else picked
    fun choose(point: ObservationPoint) {
        gps.stop()
        picked = point
        changed = true
    }
    fun confirm() {
        val point = if (live) {
            if (!context.observationGpsAvailable()) {
                gps.stop("Localisation indisponible. Relancez le GPS ou touchez la carte.")
                return
            }
            gps.current() ?: return
        } else picked ?: return
        gps.stop()
        if ((!live && !changed) || vm.locateDraft(draftId, point)) close()
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(c.ground)) {
        val wide = maxWidth > maxHeight && maxWidth >= 620.dp
        val dockWidth = if (wide) 312.dp else maxWidth
        @Composable fun map(modifier: Modifier) {
            Box(modifier.background(c.ground).clip(RoundedCornerShape(0.dp))) {
                ObservationSatellite(vm, c, current, live, focus, ::choose)
                Box(Modifier.fillMaxWidth().height(116.dp).background(androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(Color(0x87031610), Color.Transparent))))
                Surface(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 13.dp, end = 13.dp, top = 13.dp),
                    shape = RoundedCornerShape(27.dp), color = c.card, contentColor = c.ink, shadowElevation = 6.dp) {
                    Row(Modifier.heightIn(min = 66.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton({ gps.stop(); close() }, Modifier.testTag("obs_map_back")) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Retour au constat") }
                        Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                            Text("Localiser le constat", fontSize = 18.sp, fontWeight = FontWeight.Bold, lineHeight = 22.sp)
                            Text(place, color = c.sub, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Box {
                            IconButton({ menu = true }, Modifier.testTag("obs_map_menu")) { Icon(Icons.Outlined.MoreVert, "Options de localisation") }
                            DropdownMenu(menu, { menu = false }) {
                                DropdownMenuItem(text = { Text("Saisir des coordonnées") },
                                    modifier = Modifier.testTag("obs_manual"), leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                                    onClick = { menu = false; gps.stop(); advanced = true })
                                if (form.latitude.isNotBlank() || form.longitude.isNotBlank() || current != null) {
                                    DropdownMenuItem(text = { Text("Retirer la position") },
                                        modifier = Modifier.testTag("obs_remove"), leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null) },
                                        onClick = { menu = false; gps.stop(); remove = true })
                                }
                            }
                        }
                    }
                }
            }
        }
        @Composable fun dock(modifier: Modifier) {
            Surface(modifier.width(dockWidth), color = c.card, contentColor = c.ink,
                shape = RoundedCornerShape(topStart = 25.dp, topEnd = if (wide) 0.dp else 25.dp), shadowElevation = 7.dp) {
                Column(Modifier.then(if (wide) Modifier.statusBarsPadding() else Modifier).navigationBarsPadding()
                    .verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 15.dp, bottom = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth().background(if (c.dark) Color(0xff273b32) else Color(0xffeaf1ec), CircleShape).padding(4.dp)) {
                        for (isGps in listOf(false, true)) {
                            val active = live == isGps
                            val tint = when { !active -> c.sub; isGps -> c.blue; else -> c.green }
                            Surface(onClick = { if (isGps) begin() else gps.stop() },
                                modifier = Modifier.weight(1f).testTag(if (isGps) "obs_gps" else "obs_map").semantics { selected = active },
                                shape = CircleShape, shadowElevation = if (active) 2.dp else 0.dp,
                                color = if (!active) Color.Transparent else if (isGps) c.sky else c.card, contentColor = tint) {
                                Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 5.dp), horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Icon(if (isGps) Icons.Outlined.MyLocation else Icons.Outlined.Place, null, Modifier.size(19.dp))
                                    Text(if (isGps) "GPS en direct" else "Sur la carte", Modifier.padding(start = 7.dp),
                                        fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                    val error = gps.error
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(42.dp).background(if (live) c.sky else c.mint, RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) {
                            if (live && current == null) CircularProgressIndicator(Modifier.size(22.dp), color = c.blue, strokeWidth = 2.dp)
                            else Icon(if (live) Icons.Outlined.MyLocation else Icons.Outlined.Place, null, Modifier.size(21.dp),
                                tint = if (live) c.blue else c.green)
                        }
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            val retained = !changed && original != null && form.locationSource == "GPS"
                            Text(when {
                                error != null -> "GPS indisponible"
                                live && current == null -> "Recherche de la position…"
                                live -> "Position en direct"
                                current == null -> "Touchez la carte"
                                retained -> "Position GPS enregistrée"
                                else -> "Point placé sur la carte"
                            }, Modifier.testTag(when {
                                error != null -> "obs_gps_error"
                                live && current == null -> "obs_searching"
                                live -> "obs_fix"
                                current == null -> "obs_no_point"
                                else -> "obs_placed"
                            }), fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 20.sp)
                            Text(error ?: when {
                                live && current?.accuracy != null -> "Précision estimée à ± " +
                                    String.format(Locale.FRANCE, "%.1f", current.accuracy).removeSuffix(",0") + " m"
                                live -> "Vous pouvez aussi toucher la carte."
                                current != null -> "Touchez ailleurs pour le déplacer."
                                else -> "Placez le point à l’endroit du constat."
                            }, Modifier.padding(top = 2.dp), color = c.sub, fontSize = 14.sp, lineHeight = 18.sp)
                        }
                    }
                    ObservationAction(c, if (live) "Utiliser cette position" else "Confirmer le point", "obs_confirm",
                        Icons.Outlined.Check, enabled = current != null && error == null, action = ::confirm)
                }
            }
        }
        if (wide) Row(Modifier.fillMaxSize()) {
            map(Modifier.weight(1f).fillMaxHeight())
            dock(Modifier.fillMaxHeight())
        } else Column(Modifier.fillMaxSize()) {
            map(Modifier.fillMaxWidth().weight(1f))
            dock(Modifier.heightIn(max = this@BoxWithConstraints.maxHeight * .52f))
        }
    }
    if (advanced) {
        var lat by remember { mutableStateOf(picked?.lat?.observationNumber() ?: form.latitude) }
        var lon by remember { mutableStateOf(picked?.lon?.observationNumber() ?: form.longitude) }
        val point = observationPoint(lat, lon)
        JournalSheet(c, "Saisir des coordonnées", "WGS84 · Degrés décimaux", { advanced = false }, footer = {
            ObservationAction(c, "Voir sur la carte", "obs_preview_point", enabled = point != null) {
                if (point != null) { choose(point); focus++; advanced = false }
            }
        }) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                ObservationLabel(c, "Latitude")
                ObservationInput(c, "Latitude", lat, "obs_lat", hint = "De −90 à 90", limit = 64) { lat = it }
                ObservationLabel(c, "Longitude")
                ObservationInput(c, "Longitude", lon, "obs_lon", hint = "De −180 à 180", limit = 64) { lon = it }
                if (point == null && (lat.isNotEmpty() || lon.isNotEmpty())) Text("Vérifiez les deux valeurs.", color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (remove) {
        JournalSheet(c, "Retirer la position ?", "Le reste de l’observation sera conservé.", { remove = false }, footer = {
            JournalButton(c, "Annuler", null, Modifier.weight(1f), primary = false) { remove = false }
            JournalButton(c, "Retirer", null, Modifier.weight(1f).testTag("obs_confirm_remove")) {
                if (vm.locateDraft(draftId, null)) close()
            }
        }) { Spacer(Modifier.height(6.dp)) }
    }
}
