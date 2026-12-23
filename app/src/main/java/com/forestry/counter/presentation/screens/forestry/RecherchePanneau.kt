package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.forestry.counter.domain.model.Placette
import com.forestry.counter.domain.model.PlotNumbering
import com.forestry.counter.domain.usecase.maps.MapDataScope
import com.forestry.counter.presentation.screens.forestry.cartes.Palette
import com.quintessences.geosylva.cartography.ui.MapTask
import java.util.Locale

internal fun Placette.searchTitle(): String = when {
    type == "ENTIRE_PARCEL" -> "Toute la parcelle"
    PlotNumbering.isStandard(name) -> "Placette " + PlotNumbering.number(name)
    else -> name?.takeIf { it.isNotBlank() } ?: "Placette sans nom"
}

internal fun SearchParcel.hectaresText(): String? = (parcel.surfaceHa ?: shape?.hectares)
    ?.takeIf { it.isFinite() && it > 0.0 }?.let { String.format(Locale.FRANCE,"%.2f ha",it) }

@Composable
internal fun RechercheBar(s: SearchSession, back: () -> Unit) {
    val c = Palette.current
    val focus = LocalFocusManager.current
    LaunchedEffect(s) {
        snapshotFlow { s.query }.collect { s.apresSaisie() }
    }
    Surface(color=c.paper,shape=CircleShape,shadowElevation=5.dp) {
        Row(Modifier.fillMaxWidth().padding(4.dp),verticalAlignment=Alignment.CenterVertically) {
            IconButton(back) { Icon(Icons.AutoMirrored.Filled.ArrowBack,"Retour",tint=c.ink) }
            Box(Modifier.width(1.dp).height(22.dp).background(c.line))
            Icon(Icons.Default.Search,null,Modifier.padding(horizontal=9.dp).size(20.dp),tint=c.green)
            BasicTextField(state=s.saisie,lineLimits=TextFieldLineLimits.SingleLine,
                modifier=Modifier.weight(1f).testTag("recherche_zone")
                    .onPreviewKeyEvent { event ->
                        // Consommer les deux phases avant de rendre le focus au bouton Retour.
                        if (event.key != Key.Enter && event.key != Key.NumPadEnter) false else {
                            if (event.type == KeyEventType.KeyUp) focus.clearFocus()
                            true
                        }
                    }
                    .semantics { contentDescription="Nom de forêt, parcelle ou placette" },
                textStyle=TextStyle(color=c.ink,fontSize=17.sp,fontWeight=FontWeight.SemiBold),
                cursorBrush=SolidColor(c.green),keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),
                onKeyboardAction = { focus.clearFocus() },decorator = { field ->
                Box(Modifier.fillMaxWidth().heightIn(min=46.dp),contentAlignment=Alignment.CenterStart) {
                    if(s.query.isEmpty()) Text("Nom ou numéro…",color=c.low,fontSize=15.sp)
                    field()
                }
            })
            if(s.query.isNotEmpty()) IconButton({s.edit("")}) {
                Icon(Icons.Default.Close,"Effacer la recherche",Modifier.size(26.dp).background(c.tray,CircleShape).padding(4.dp),tint=c.ink)
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val tight=maxWidth<357.dp
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement=Arrangement.spacedBy(if(tight)4.dp else 7.dp)) {
            ZoneFilter.entries.forEach { filter ->
                val active=s.filter==filter
                val ink=if(active)c.onGreen else c.ink
                Surface(onClick={focus.clearFocus();s.filter=filter;s.manualView=false;s.panel=null},
                    modifier=Modifier.semantics { selected=active },color=if(active)c.green else c.paper,
                    shadowElevation=4.dp,shape=CircleShape) {
                    Row(Modifier.heightIn(min=44.dp).padding(horizontal=if(tight)9.dp else 13.dp),
                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                        if(active) Icon(Icons.Default.Check,null,Modifier.size(16.dp),tint=ink)
                        Text(filter.title,color=ink,fontWeight=FontWeight.SemiBold,fontSize=if(tight)13.sp else 14.sp)
                    }
                }
            }
        }
    }
}

@Composable
internal fun SearchSheet(s: SearchSession, work: SearchWork?, modifier: Modifier, side: Boolean) {
    val c=Palette.current
    val focus=LocalFocusManager.current
    val content=s.current
    val list=rememberLazyListState()
    LaunchedEffect(s.query,s.filter,s.panel,s.route) { list.scrollToItem(0) }
    Surface(modifier.then(if(side) Modifier.fillMaxHeight() else Modifier).testTag("recherche_fiche"),
        color=c.paper,contentColor=c.ink,shadowElevation=9.dp,
        shape=if(side) RoundedCornerShape(topStart=24.dp,bottomStart=24.dp) else RoundedCornerShape(topStart=29.dp,topEnd=29.dp)) {
        LazyColumn(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal=16.dp),
            state=list,contentPadding=PaddingValues(top=10.dp,bottom=11.dp),verticalArrangement=Arrangement.spacedBy(11.dp)) {
            item { Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {
                Box(Modifier.size(38.dp,4.dp).background(c.line,CircleShape))
            } }
            if(s.pending) item { LinearProgressIndicator(Modifier.fillMaxWidth(),color=c.green) }
            if(s.failed) item { Text("Cette zone a changé. Sélectionne-la à nouveau.",color=MaterialTheme.colorScheme.error) }
            if(s.unavailable && s.panel==null) item { MissingBasemap(s) }
            when(s.panel) {
                SearchPanel.RECORDS -> if(work!=null) records(s,work)
                SearchPanel.ZONES -> {
                    item { Heading("Choisir la zone",null) { s.panel=null } }
                    val group=content.singleOrNull()
                    if(group!=null) zones(s,s.groups.filter { it.forest==group.forest },false)
                    else zones(s,content,false)
                }
                null -> when {
                    work!=null -> item { WorkDock(s,work) }
                    s.query.isBlank() && s.filter==ZoneFilter.ALL || s.filter==ZoneFilter.FOREST -> {
                        item { Row(verticalAlignment=Alignment.CenterVertically) {
                            Text("Mes forêts",Modifier.weight(1f),fontSize=20.sp,fontWeight=FontWeight.Bold)
                            TextButton({s.choose(MapDataScope.AllForests)}) {
                                Icon(Icons.Default.Map,null,Modifier.size(19.dp),tint=c.green)
                                Text(" Tout voir",color=c.green)
                            }
                        } }
                        items(content,key={it.forest.id}) { group ->
                            ForestRow(group) {
                                focus.clearFocus()
                                if(group.parcels.isEmpty() || s.filter==ZoneFilter.FOREST) {
                                    s.choose(MapDataScope.Forest(group.forest.id))
                                } else {
                                    s.manualView=false
                                    s.chosenForest=group.forest.id
                                    s.query=group.forest.name
                                    s.filter=ZoneFilter.ALL
                                }
                            }
                        }
                    }
                    else -> zones(s,content,true)
                }
            }
            if(content.isEmpty() && work==null && s.panel==null) item {
                Text(if(s.groups.isEmpty()) "Aucune forêt enregistrée." else "Aucun résultat. Essaie un nom ou un numéro.",color=c.low)
                if(s.query.isNotBlank() || s.filter!=ZoneFilter.ALL) Primary("Voir tous les dossiers") {
                    focus.clearFocus(); s.edit(""); s.filter=ZoneFilter.ALL
                }
            }
        }
    }
}

@Composable
private fun Heading(label:String,sub:String?,close:()->Unit) {
    val c=Palette.current
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Caption(label,sub,Modifier.weight(1f),20)
        IconButton(close,Modifier.background(c.tray,CircleShape)) { Icon(Icons.Default.Close,"Fermer",tint=c.low) }
    }
}

@Composable
private fun Caption(label:String,sub:String?,modifier:Modifier=Modifier,size:Int=16) {
    val c=Palette.current
    Column(modifier,verticalArrangement=Arrangement.spacedBy(3.dp)) {
        Text(label,fontSize=size.sp,lineHeight=(size+3).sp,color=c.ink,fontWeight=FontWeight.Bold,
            letterSpacing=(-.25).sp,maxLines=2,overflow=TextOverflow.Ellipsis)
        if (!sub.isNullOrBlank()) Text(sub,fontSize=14.sp,lineHeight=18.sp,color=c.low,maxLines=2,overflow=TextOverflow.Ellipsis)
    }
}

@Composable
private fun Primary(title: String, onClick:()->Unit) {
    val c=Palette.current
    Button(onClick,Modifier.fillMaxWidth().heightIn(min=52.dp),shape=CircleShape,
        colors=ButtonDefaults.buttonColors(containerColor=c.green,contentColor=c.onGreen)) {
        Text(title,fontSize=16.sp,fontWeight=FontWeight.SemiBold)
        Spacer(Modifier.width(10.dp))
        Icon(Icons.AutoMirrored.Filled.ArrowForward,null,Modifier.size(20.dp))
    }
}

@Composable
private fun ForestRow(group: SearchForest,open:()->Unit) {
    val c=Palette.current
    Row(Modifier.fillMaxWidth().clickable(onClick=open).padding(vertical=4.dp),
        horizontalArrangement=Arrangement.spacedBy(10.dp),verticalAlignment=Alignment.CenterVertically) {
        Icon(Icons.Default.Forest,null,Modifier.size(46.dp).background(c.tint,RoundedCornerShape(16.dp)).padding(10.dp),tint=c.green)
        Caption(group.forest.name,listOfNotNull(group.department,
            if(group.parcels.isEmpty())"Aucune parcelle enregistrée" else group.parcels.size.forestCount("parcelle"))
            .joinToString(" · "),Modifier.weight(1f),17)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight,null,Modifier.size(19.dp),tint=c.low)
    }
}

private fun LazyListScope.zones(s:SearchSession,groups:List<SearchForest>,primary:Boolean) {
    for(group in groups) {
        item("f:"+group.forest.id) {
            val full=s.groups.first { it.forest==group.forest }
            ForestRow(full) { s.choose(MapDataScope.Forest(group.forest.id)) }
        }
        for(entry in group.parcels) {
            val parcel=entry.parcel
            val show=s.panel!=null || s.filter!=ZoneFilter.PARCEL
            item("p:"+parcel.id) {
                ParcelCard(s,entry,if(show)entry.plots.take(2) else emptyList())
            }
            if(show && entry.plots.size>2) items(entry.plots.drop(2).chunked(2)) { PlotButtons(s,it) }
            if(show && entry.whole.isNotEmpty()) items(entry.whole) { PlotButtons(s,listOf(it)) }
        }
    }
    if(primary && groups.size==1) {
        val single=groups.first().parcels.singleOrNull()
        if(single!=null && s.filter!=ZoneFilter.PLOT) item {
            Primary("Ouvrir la parcelle "+single.parcel.name) { s.choose(MapDataScope.Parcel(single.parcel.id)) }
        }
        if(groups.first().parcels.isEmpty()) item {
            Primary("Ouvrir la forêt") { s.choose(MapDataScope.Forest(groups.first().forest.id)) }
        }
    }
}

@Composable
private fun ParcelCard(s:SearchSession,item:SearchParcel,first:List<Placette>) {
    val c=Palette.current
    val parcel=item.parcel
    val total=s.groups.firstNotNullOfOrNull { f -> f.parcels.find { it.parcel.id==parcel.id } }?.plots?.size
    Surface(shape=RoundedCornerShape(21.dp),color=c.tray,border=BorderStroke(1.dp,c.line)) {
        Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth().clickable { s.choose(MapDataScope.Parcel(parcel.id)) },
                horizontalArrangement=Arrangement.spacedBy(11.dp),verticalAlignment=Alignment.CenterVertically) {
                ParcelIcon(item)
                Caption("Parcelle "+parcel.name,listOfNotNull(item.hectaresText(),total?.forestCount("placette")).joinToString(" · "),
                    Modifier.weight(1f),17)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight,null,Modifier.size(19.dp),tint=c.low)
            }
            if(first.isNotEmpty()) PlotButtons(s,first)
        }
    }
}

@Composable
private fun ParcelIcon(item:SearchParcel) {
    val c=Palette.current
    val box=Modifier.size(54.dp,49.dp).background(c.tint,RoundedCornerShape(14.dp)).padding(5.dp)
    val rings=item.outline
    if(rings==null) Icon(Icons.Default.Map,null,box,tint=c.green)
    else Canvas(box) {
        val shape=Path().apply {
            fillType=PathFillType.EvenOdd
            rings.forEach { ring ->
                ring.forEachIndexed { i,p ->
                    val x=size.width*p.x.toFloat()
                    val y=size.height*p.y.toFloat()
                    if(i==0) moveTo(x,y) else lineTo(x,y)
                }
                close()
            }
        }
        drawPath(shape,c.green.copy(alpha=.14f))
        drawPath(shape,c.green,style=Stroke(1.3.dp.toPx(),join=StrokeJoin.Round))
    }
}

@Composable
private fun PlotButtons(s:SearchSession, buttons:List<Placette>) {
    val c=Palette.current
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp)) {
        for(plot in buttons) Surface(onClick={s.choose(MapDataScope.Plot(plot.id))},
            modifier=Modifier.weight(1f),color=c.paper,shadowElevation=1.dp,shape=RoundedCornerShape(15.dp),
            border=BorderStroke(1.dp,c.line)) {
            Row(Modifier.heightIn(min=48.dp).padding(horizontal=6.dp),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(7.dp,Alignment.CenterHorizontally)) {
                Icon(if(plot.type=="ENTIRE_PARCEL")Icons.Default.Map else Icons.Default.MyLocation,null,Modifier.size(19.dp),tint=c.green)
                Text(plot.searchTitle(),color=c.green,fontWeight=FontWeight.SemiBold,fontSize=15.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
            }
        }
    }
}
@Composable
private fun MissingBasemap(s:SearchSession) {
    val c=Palette.current
    val isLight=c.paper.luminance()>.5f
    Surface(color=if(isLight) Color(0xFFFFF1D9) else c.tint,shape=RoundedCornerShape(18.dp)) {
        Row(Modifier.fillMaxWidth().padding(10.dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.CloudOff,null,Modifier.size(21.dp),tint=if(isLight)Color(0xFF874A00) else c.green)
            Caption(s.fonds.choix.fond.titre + " indisponible",if(s.bounds!=null)"Contour conservé" else "Aucun contour enregistré",Modifier.weight(1f),14)
            TextButton({ s.fonds.choisir(s.fonds.choix.fond) }) { Text("Réessayer",color=c.green) }
        }
    }
}

@Composable
private fun WorkDock(s:SearchSession,w:SearchWork) {
    val c=Palette.current
    val n=w.counts
    val subtitle=when {
        n==null -> null
        !w.showTrees -> "Couche des arbres masquée"
        n.withoutCoordinates>0 -> "${n.withoutCoordinates} sans position · ${n.shown} sur la carte"
        else -> "${n.shown} sur la carte"
    }
    Column(verticalArrangement=Arrangement.spacedBy(13.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Caption(n?.let { it.total.forestCount("tige") + if(it.total>1)" relevées" else " relevée" }
                ?: "Relevés", subtitle,Modifier.weight(1f),20)
            Surface(onClick={s.panel=SearchPanel.ZONES},shape=CircleShape,color=c.tint) {
                Row(Modifier.heightIn(min=46.dp).padding(horizontal=13.dp),verticalAlignment=Alignment.CenterVertically) {
                    Icon(Icons.Default.ExpandMore,null,Modifier.size(19.dp),tint=c.green)
                    Text(" Zone",fontWeight=FontWeight.SemiBold,fontSize=14.sp,color=c.green)
                }
            }
        }
        Row(Modifier.fillMaxWidth().background(c.tray,RoundedCornerShape(20.dp)).padding(4.dp)) {
            Action(Icons.AutoMirrored.Filled.Assignment,"Relevés") { s.panel=SearchPanel.RECORDS }
            Action(Icons.Default.Straighten,"Mesurer") { w.task(MapTask.MEASURE) }
            Action(Icons.Default.Tune,"Outils") { w.task(MapTask.TOOLS) }
        }
    }
}

@Composable
private fun RowScope.Action(icon:ImageVector,text:String,click:()->Unit) {
    val c=Palette.current
    Column(Modifier.weight(1f).clickable(onClick=click).padding(vertical=9.dp),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(3.dp)) {
        Icon(icon,null,Modifier.size(23.dp),tint=c.green)
        Text(text,color=c.green,fontWeight=FontWeight.SemiBold,fontSize=14.sp)
    }
}

private fun LazyListScope.records(s:SearchSession,w:SearchWork) {
    val n=w.counts
    val choice=s.selected
    val title=choice?.plot?.searchTitle() ?: choice?.parcel?.let { "Parcelle "+it.name }
        ?: choice?.forest?.name ?: "Toutes les forêts"
    item {
        Heading("Relevés des arbres",title) {s.panel=null}
        if(n!=null) {
            val c=Palette.current
            Row(Modifier.fillMaxWidth().padding(top=13.dp).background(c.tray,RoundedCornerShape(18.dp)).padding(vertical=14.dp)) {
                Stat(n.total, if(n.total>1)"Tiges relevées" else "Tige relevée")
                Stat(if(w.showTrees)n.shown else 0,"Sur la carte")
                Stat(n.withoutCoordinates,"Sans position")
            }
        }
    }
    if(choice?.plot==null && n!=null) {
        val totals=w.trees.groupingBy { it.parcelleId }.eachCount()
        val byPlot=w.trees.groupingBy { it.parcelleId to it.placetteId }.eachCount()
        s.parcels.forEach { parcel ->
            val plots=parcel.whole+parcel.plots
            if(s.parcels.size>1) item {
                val owner=s.current.firstOrNull { parcel in it.parcels }?.forest?.name
                Caption("Parcelle "+parcel.parcel.name,owner)
            }
            val assigned=plots.sumOf { byPlot[it.parcelleId to it.id] ?: 0 }
            val unassigned=(totals[parcel.parcel.id] ?: 0)-assigned
            if(unassigned>0) item { Caption("Sans placette rattachée",unassigned.forestCount("tige")) }
            items(plots.chunked(2)) { chunk ->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    chunk.forEach { p ->
                        Surface(onClick={s.choose(MapDataScope.Plot(p.id))},modifier=Modifier.weight(1f),
                            shape=RoundedCornerShape(16.dp),color=Palette.current.paper,border=BorderStroke(1.dp,Palette.current.line)) {
                            Row(Modifier.padding(10.dp),verticalAlignment=Alignment.CenterVertically,
                                horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                                val num=PlotNumbering.number(p.name)
                                if(num!=null && p.type!="ENTIRE_PARCEL") Box(Modifier.size(28.dp).background(Palette.current.green,CircleShape),
                                    contentAlignment=Alignment.Center) {
                                    Text(num.toString(),color=Palette.current.onGreen,fontWeight=FontWeight.Bold,fontSize=13.sp)
                                }
                                Caption(p.searchTitle(),(byPlot[p.parcelleId to p.id] ?: 0).forestCount("tige"),Modifier.weight(1f),14)
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight,null,Modifier.size(16.dp),tint=Palette.current.low)
                            }
                        }
                    }
                }
            }
        }
    }
    if(n!=null && n.withoutCoordinates>0) item {
        Text("Les tiges sans position restent dans le relevé. Seuls les arbres localisés apparaissent sur la carte.",
            color=Palette.current.low,fontSize=14.sp,lineHeight=19.sp)
    }
    if(n!=null && n.located>0) item {
        TextButton({s.panel=null;w.task(MapTask.SURVEYS)}) { Text("Afficher les arbres et les filtres") }
    }
    item { Primary("Revenir à la carte") { s.panel=null } }
}

@Composable
private fun RowScope.Stat(number:Int,label:String) {
    val c=Palette.current
    Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally) {
        Text(number.toString(),color=c.green,fontSize=22.sp,fontWeight=FontWeight.Bold)
        Text(label,fontSize=13.sp,color=c.low)
    }
}
