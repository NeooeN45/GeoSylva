package com.forestry.counter.presentation.screens.forestry.cartes

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.forestry.counter.data.packs.*
import com.quintessences.geosylva.cartography.mapbox.*
import java.util.Locale
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.domain.location.ParcelRelief
import kotlin.math.roundToInt
import kotlinx.coroutines.*

private fun icon(key: String) = when (key) {
    "onf_parcels" -> Icons.Default.Polyline
    "cadastre" -> Icons.Default.Map
    "routes" -> Icons.Default.AddRoad
    "vegetation" -> Icons.Default.Eco
    "relief" -> Icons.Default.Landscape
    "anciennete" -> Icons.Default.History
    "zonages" -> Icons.Default.Shield
    "public_forests","ser" -> Icons.Default.Forest
    "lieux" -> Icons.Default.LocationOn
    "eau" -> Icons.Default.Water
    "plans_eau" -> Icons.Default.WaterDrop
    else -> Icons.Default.LocalShipping
}

@Composable
private fun Tile(key: String, night: Boolean) {
    val c = Palette.current
    val hue = when (key) {
        "cadastre","eau","plans_eau" -> Color(0xFF176D96)
        "routes","porteur","skidder","lieux","anciennete" -> Color(0xFFAB640E)
        "relief","zonages" -> Color(0xFF705797)
        "vegetation" -> Color(0xFF507631)
        else -> Color(0xFF167652)
    }
    Box(Modifier.size(38.dp).background(if (night) c.tint else hue.copy(alpha=.13f),RoundedCornerShape(13.dp)),
        contentAlignment=Alignment.Center) { Icon(icon(key),null,Modifier.size(22.dp),tint=if (night) c.green else hue) }
}

private fun AtlasState.heading() = when (sheet) {
    Sheet.LAYERS -> "Couches"
    Sheet.LEGEND -> "Légende et opacité"
    Sheet.SOURCES -> "Sources de la carte"
    Sheet.BASE -> "Fond de carte"
    Sheet.SEARCH -> "Rechercher"
    Sheet.OPTIONS -> "Options de la carte"
    else -> selected?.title.orEmpty()
}
private fun AtlasState.count() = when (val n = choices.active.size) {
    0 -> "Aucune"
    1 -> "1 active"
    else -> "$n actives"
}

@Composable
internal fun AtlasPanel(s: AtlasState, app: ForestryCounterApplication, back: () -> Unit, side: Boolean, modifier: Modifier) {
    val c = Palette.current
    val shape = if (side) RoundedCornerShape(topStart=26.dp,bottomStart=26.dp)
        else RoundedCornerShape(topStart=29.dp,topEnd=29.dp)
    Surface(modifier.fillMaxWidth().testTag("atlas_panel"),shape=shape,color=c.paper,contentColor=c.ink,shadowElevation=12.dp) {
        Column(Modifier.navigationBarsPadding().imePadding().padding(horizontal=16.dp).padding(bottom=9.dp)) {
            SheetHeader(s)
            if (s.sheet == Sheet.LAYERS) Tabs(s)
            if (s.sheet == Sheet.SEARCH) SearchField(s)
            val scroll = key(s.sheet,s.tab) { rememberScrollState() }
            Column(Modifier.fillMaxWidth().weight(1f,fill=false).verticalScroll(scroll)) {
                when (s.sheet) {
                    Sheet.LAYERS -> LayerList(s)
                    Sheet.LEGEND -> Legend(s)
                    Sheet.DETAIL -> ParcelDetails(s,app)
                    Sheet.SEARCH -> Results(s,app)
                    Sheet.BASE -> BaseList(s)
                    Sheet.OPTIONS -> Options(s,back)
                    Sheet.SOURCES -> Credits(s)
                    else -> Unit
                }
            }
            if (s.sheet != Sheet.SEARCH) PanelFooter(s)
        }
    }
}

@Composable
private fun SheetHeader(s: AtlasState) {
    val c = Palette.current
    Box(Modifier.fillMaxWidth().height(20.dp).pointerInput(s) {
        var offset = 0f
        detectVerticalDragGestures(onDragStart={ offset = 0f }, onDragEnd={ if (offset > 36.dp.toPx()) s.open(null) }) {
            change,dy -> offset += dy; change.consume()
        }
    },contentAlignment=Alignment.Center) { Box(Modifier.size(43.dp,4.dp).background(c.low.copy(alpha=.35f),CircleShape)) }
    Row(Modifier.fillMaxWidth().heightIn(min=54.dp),verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(s.heading(),fontSize=22.sp,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
            if (s.sheet in setOf(Sheet.LAYERS,Sheet.LEGEND,Sheet.SOURCES)) PackSubtitle(s)
        }
        if (s.sheet == Sheet.LAYERS && s.choices.active.isNotEmpty()) {
            val hidden = s.choices.preview
            IconButton({ s.choices = s.choices.copy(preview = !hidden) },Modifier.testTag("atlas_peek")) {
                Icon(if (hidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    if (hidden) "Réafficher les couches" else "Comparer sans les couches",tint=c.green)
            }
        }
        IconButton({ s.open(null) },Modifier.background(c.tray,CircleShape)) {
            Icon(Icons.Default.Close,"Fermer",Modifier.size(21.dp))
        }
    }
}

@Composable
private fun PackSubtitle(s: AtlasState) {
    val c = Palette.current
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
        if (s.pack != null && !s.loadError) Icon(Icons.Default.CheckCircleOutline,null,Modifier.size(15.dp),tint=c.green)
        val message = when {
            s.sheet == Sheet.LEGEND -> s.count()
            s.choices.preview -> "Aperçu sans couches"
            s.loadError -> "Lecture du pack impossible"
            s.pack == null -> "Aucun pack complet installé"
            s.zoomCloser -> "Zoomez sur le département"
            else -> s.pack.name.removePrefix("Département de ")+" · Pack "+s.pack.version
        }
        Text(message,fontSize=13.sp,lineHeight=17.sp,color=c.low,maxLines=2,overflow=TextOverflow.Ellipsis)
    }
}

@Composable
private fun Tabs(s: AtlasState) {
    val c = Palette.current
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top=10.dp,bottom=3.dp)) {
        val compact = maxWidth < 340.dp
        Row(Modifier.background(c.tray,CircleShape).padding(3.dp)) {
            themes.forEachIndexed { index, theme ->
                val selected = index == s.tab
                Surface(onClick = { s.tab=index }, shape=CircleShape,
                    modifier=Modifier.weight(if (index==0) 1.33f else 1f).semantics { this.selected = selected },
                    shadowElevation=if (selected) 2.dp else 0.dp,color=if (selected) c.paper else c.tray) {
                    Box(Modifier.heightIn(min=43.dp),contentAlignment=Alignment.Center) {
                        Text(theme.name,color=if (selected) c.green else c.low,fontWeight=FontWeight.SemiBold,
                            fontSize=if (compact) 12.sp else 13.sp,lineHeight=17.sp,maxLines=2)
                    }
                }
            }
        }
    }
}

private fun AtlasState.note(key: String): String? {
    val layer = layers[key]
    val local = key == "onf_parcels" && people.isNotEmpty()
    return when {
        key !in packKeys && !local -> if (key == "onf_parcels") "Aucun contour enregistré" else "Pack complet requis"
        layer?.failed == true -> "Lecture indisponible"
        layer?.limited == true -> "Extrait partiel · zoomez"
        zoomCloser && !local -> "Zoomez pour afficher cette couche"
        layer?.items?.isEmpty() == true && !local ->
            if (key == "eau") "Aucun tronçon dans cette zone" else "Aucun objet dans cette zone"
        tab == 1 -> when (key) {
            "onf_parcels" -> "Limites et numéros forestiers"
            "cadastre" -> "Limites et références cadastrales"
            "public_forests" -> "Périmètres des forêts publiques"
            else -> "Noms et contours du cadastre"
        }
        tab == 2 -> when (key) {
            "vegetation" -> "Feuillus, résineux et mélanges"
            "anciennete" -> "Forêt ancienne, récente ou disparue"
            else -> layer?.items?.firstOrNull()?.name?.substringBefore(" · FORÊT")?.let { "Ici, $it" }
        }
        else -> null
    }
}

@Composable
private fun LayerList(s: AtlasState) {
    val keys = themes[s.tab].keys
    val height = (300 / keys.size).dp
    val c = Palette.current
    keys.forEachIndexed { i,k ->
        if (i>0) HorizontalDivider(Modifier.padding(start=49.dp),color=c.line)
        val local = k=="onf_parcels" && s.people.isNotEmpty()
        val checked = k in s.choices.active
        val layer = s.layers[k]
        val enabled = checked || local || (k in s.packKeys && !s.zoomCloser && layer?.failed != true &&
            layer?.items?.isEmpty() != true && !s.loadError)
        Row(Modifier.fillMaxWidth().heightIn(min=height).testTag("atlas_"+k)
            .toggleable(checked, enabled=enabled,role=Role.Switch) { s.choices=s.choices.toggle(k) },
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Tile(k,s.night)
            Column(Modifier.weight(1f)) {
                Text(s.name(k),fontSize=15.sp,lineHeight=19.sp,fontWeight=FontWeight.SemiBold,color=if(enabled)c.ink else c.low)
                s.note(k)?.let { Text(it,color=c.low,fontSize=12.sp,lineHeight=15.sp,maxLines=2,overflow=TextOverflow.Ellipsis) }
            }
            Track(checked,enabled)
        }
    }
}

@Composable
private fun Track(checked: Boolean, enabled: Boolean) {
    val c = Palette.current
    val track = if (checked) c.green else c.low.copy(alpha=if(enabled).26f else .14f)
    Box(Modifier.size(46.dp,28.dp).background(track,CircleShape).padding(4.dp),
        contentAlignment=if(checked) Alignment.CenterEnd else Alignment.CenterStart) {
        Surface(Modifier.size(20.dp),shape=CircleShape,shadowElevation=1.dp,color=if(checked)c.onGreen else Color.White) {}
    }
}

@Composable
private fun PanelFooter(s: AtlasState) {
    val c = Palette.current
    HorizontalDivider(Modifier.padding(top=6.dp,bottom=10.dp),color=c.line)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp),
        verticalAlignment=Alignment.CenterVertically) {
        when (s.sheet) {
            Sheet.LAYERS -> TextButton({ s.open(Sheet.LEGEND) },enabled=s.choices.active.isNotEmpty(),
                contentPadding=PaddingValues(horizontal=5.dp),modifier=Modifier.testTag("atlas_opacity")) {
                Icon(Icons.Default.Tune,null,Modifier.size(21.dp),tint=c.green)
                Spacer(Modifier.width(6.dp))
                Text(s.count(),color=c.green,fontWeight=FontWeight.SemiBold,fontSize=15.sp)
            }
            Sheet.LEGEND,Sheet.DETAIL -> TextButton({ s.open(Sheet.LAYERS) }) { Text("Couches",color=c.green) }
            else -> Unit
        }
        val center = s.sheet == Sheet.DETAIL
        Button({ s.open(null); if (center) s.recenter() },Modifier.weight(1f).heightIn(min=50.dp).testTag("atlas_done"),
            colors=ButtonDefaults.buttonColors(containerColor=c.green,contentColor=c.onGreen)) {
            Icon(if(center) Icons.Default.CenterFocusStrong else Icons.Default.Check,null,Modifier.size(20.dp))
            Spacer(Modifier.width(7.dp))
            Text(if(center) "Recentrer" else "Voir la carte",fontSize=15.sp,fontWeight=FontWeight.SemiBold)
        }
    }
}

@Composable
private fun Legend(s: AtlasState) {
    val c = Palette.current
    if (s.choices.active.isEmpty()) Note("Activez une couche pour voir sa légende.")
    for (key in s.choices.active) key(key) {
        val def = definitions.getValue(key)
        val alpha = s.choices.alpha(key)
        Row(Modifier.fillMaxWidth().padding(top=14.dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Tile(key,s.night)
            Text(s.name(key),Modifier.weight(1f),fontSize=16.sp,fontWeight=FontWeight.Bold)
            Text("${(alpha*100).roundToInt()} %",Modifier.testTag("atlas_value_"+key),color=c.green,fontWeight=FontWeight.Bold)
        }
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Text("Opacité",fontSize=13.sp)
            val label = "Opacité · " + s.name(key)
            Slider(value=alpha,onValueChange={ s.choices = s.choices.opacity(key,it) },
                modifier=Modifier.weight(1f).testTag("atlas_alpha_"+key).semantics { contentDescription = label },
                valueRange=.05f..1f,colors=SliderDefaults.colors(thumbColor=c.green,activeTrackColor=c.green,
                    inactiveTrackColor=c.line))
        }
        def.legends.forEachIndexed { index,caption ->
            Row(Modifier.heightIn(min=27.dp),verticalAlignment=Alignment.CenterVertically) {
                val color = Color(android.graphics.Color.parseColor(def.colors[index]))
                Box(Modifier.size(24.dp,11.dp).background(color,RoundedCornerShape(3.dp)))
                Text(caption,Modifier.padding(start=10.dp),fontSize=13.sp,lineHeight=16.sp,color=c.low)
            }
        }
        val credit = s.layers[key]?.credit
        if (!credit.isNullOrBlank()) Note(credit.substringBefore(" · ").take(88))
        HorizontalDivider(color=c.line)
    }
}

@Composable
private fun Note(label: String) {
    Text(label,Modifier.fillMaxWidth().padding(vertical=7.dp),fontSize=13.sp,lineHeight=18.sp,color=Palette.current.low)
}

@Composable
private fun Line(icon: ImageVector, label: String, subtitle: String? = null, checked: Boolean? = null, click: () -> Unit) {
    val c = Palette.current
    Row(Modifier.fillMaxWidth().clickable(onClick=click).heightIn(min=57.dp).padding(vertical=6.dp),
        horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).background(c.tint,RoundedCornerShape(13.dp)),contentAlignment=Alignment.Center) {
            Icon(icon,null,tint=c.green,modifier=Modifier.size(21.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(label,fontSize=15.sp,lineHeight=18.sp,fontWeight=FontWeight.SemiBold)
            if (!subtitle.isNullOrBlank()) Text(subtitle,color=c.low,fontSize=13.sp,lineHeight=17.sp)
        }
        if (checked == null) Icon(Icons.Default.ChevronRight,null,tint=c.green)
        else Track(checked,true)
    }
}

@Composable
private fun Options(s: AtlasState, back: () -> Unit) {
    Line(Icons.Default.Map,"Fond de carte",if (s.satellite) "Satellite Mapbox" else "Plan Mapbox") { s.open(Sheet.BASE) }
    Line(Icons.Default.Tag,"Numéros de parcelles",checked=s.choices.labels) { s.choices=s.choices.copy(labels = !s.choices.labels) }
    Line(Icons.Default.DarkMode,"Mode sombre",checked=s.night) { s.night = !s.night }
    Line(Icons.Default.Info,"Sources de la carte") { s.open(Sheet.SOURCES) }
    Line(Icons.Default.ArrowBack,"Quitter la carte",click=back)
}

@Composable
private fun BaseList(s: AtlasState) {
    Line(Icons.Default.SatelliteAlt,"Satellite","Mapbox Satellite",s.satellite) { s.satellite=true; s.open(null) }
    Line(Icons.Default.Map,"Plan","Mapbox Standard",!s.satellite) { s.satellite=false; s.open(null) }
}

@Composable
private fun SearchField(s: AtlasState) {
    val c = Palette.current
    BasicTextField(s.query, { s.query=it.take(100) }, Modifier.fillMaxWidth().padding(vertical=8.dp)
        .background(c.tray,RoundedCornerShape(16.dp)).testTag("atlas_query").padding(14.dp),
        textStyle=TextStyle(color=c.ink,fontSize=16.sp),singleLine=true,cursorBrush=SolidColor(c.green)) {
        if (s.query.isEmpty()) Text("Forêt, parcelle ou lieu-dit",fontSize=15.sp,color=c.low)
        it()
    }
}

@Composable
private fun Results(s: AtlasState, app: ForestryCounterApplication) {
    val q = s.query.trim()
    val key = OfflineForestryLayerStore.searchKey(q)
    val forestMatches by produceState<List<AtlasTarget>>(emptyList(),key,s.pack) {
        value = emptyList()
        if (key.length >= 2 && s.pack != null) {
            delay(300)
            value = withContext(Dispatchers.IO) {
                try {
                    OfflineForestryLayerStore(app).searchForests(q,15).features.mapNotNull { f ->
                        if (f.packId != s.pack.id || f.packVersion != s.pack.version) return@mapNotNull null
                        val item = atlasParcel(com.forestry.counter.domain.location.ParcelGeometry.fromGeoJson(f.geometryGeoJson),
                            f.name ?: return@mapNotNull null, f.sourceFeatureId)
                        AtlasTarget("public_forests",item,item.name)
                    }
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { emptyList() }
            }
        }
    }
    val rows = remember(s.layers,key,forestMatches) {
        (s.results + forestMatches).filter {
            OfflineForestryLayerStore.searchKey(it.title + " " + it.owner.orEmpty() + " " + it.item.name).contains(key)
        }.distinctBy { it.key to it.item.id }.sortedByDescending { it.item.name == q }.take(30)
    }
    Note("Dossiers et forêts du pack · cadastre et lieux-dits de la zone affichée")
    if (rows.isEmpty()) Note(if (s.loading) "Recherche en cours…" else "Aucun résultat dans cette zone.")
    for (target in rows) Line(icon(target.key),target.title,
        if (target.key=="cadastre") target.item.name else target.owner ?: s.name(target.key)) { s.pick(target) }
}

@Composable
private fun Credits(s: AtlasState) {
    Note("Fond Mapbox. Les mentions et les liens du fournisseur sont accessibles depuis le symbole ⓘ sur la carte.")
    if (s.pack == null) Note("Les contours enregistrés restent disponibles. Installez un pack complet dans les paramètres pour afficher ses données.")
    for ((k,layer) in s.layers) {
        Text(s.name(k),fontWeight=FontWeight.Bold)
        Note(layer.credit)
    }
    Note("Les pentes et les distances de débardage sont indicatives. La carte échantillonne les grilles selon le zoom. Les chemins ne garantissent pas un droit de passage.")
}

@Composable
private fun ParcelDetails(s: AtlasState, app: ForestryCounterApplication) {
    val target = s.selected ?: return
    val parcel = s.catalog.parcels[target.item.id]
    val info by produceState<ParcelMapInfo?>(null,parcel) {
        if (parcel != null) value = ParcelInfoSource(app).load(parcel,s.onf)
    }
    Note(listOfNotNull(target.owner,target.item.hectares?.let { "%.2f ha".format(Locale.FRANCE,it) }).joinToString(" · "))
    info?.relief?.let { relief ->
        Row(Modifier.fillMaxWidth().background(Palette.current.tint,RoundedCornerShape(17.dp)).padding(vertical=13.dp)) {
            Metric("Altitude moy.","%.0f m".format(Locale.FRANCE,relief.mean))
            Metric("Pente moy.","%.1f %%".format(Locale.FRANCE,relief.slope))
            Metric("Exposition",relief.dominant?.let { listOf("Nord","Nord-est","Est","Sud-est","Sud","Sud-ouest","Ouest","Nord-ouest")[it] } ?: "Variable")
        }
    }
    info?.let { data ->
        data.locality?.municipality?.let { Note("Commune · $it") }
        if (data.cadastre.items.isNotEmpty()) Note("Cadastre · ${data.cadastre.items.size} références")
        data.context?.nearest?.values?.forEach { Note(it.label + " · %.0f m".format(Locale.FRANCE,it.metres)) }
    }
    if (parcel == null) Note(s.name(target.key)+" · "+target.item.name)
}

@Composable
private fun RowScope.Metric(name: String, value: String) {
    Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally) {
        Text(name,fontSize=12.sp,color=Palette.current.green)
        Text(value,fontWeight=FontWeight.Bold,fontSize=16.sp,color=Palette.current.green)
    }
}
