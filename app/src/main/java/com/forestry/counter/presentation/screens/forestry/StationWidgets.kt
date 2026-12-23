package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.semantics.*

internal class StationInk(private val dark: Boolean) {
    private fun tone(a: Long,b: Long) = Color(if (dark) b else a)
    val bg = tone(0xfff4f6f2,0xff101c16)
    val card = tone(0xffffffff,0xff1d2b24)
    val text = tone(0xff11261e,0xfff2f7f3)
    val muted = tone(0xff475d53,0xffc5d6cd)
    val line = tone(0xffd9e3da,0xff36493f)
    val dim = tone(0xffeaf0e9,0xff26392f)
    val brand = tone(0xff145b40,0xff9adfc4)
    val onBrand = tone(0xffffffff,0xff07291d)
    val green = tone(0xffdff2e7,0xff264137)
    val blue = tone(0xff195f94,0xffb3defc)
    val sky = tone(0xffe4f0fb,0xff2b3a40)
    val gold = tone(0xff904d03,0xffffd894)
    val sun = tone(0xfffff0d4,0xff3d362c)
    val red = tone(0xff9e281d,0xffffb3a3)
}
internal val StationColors = staticCompositionLocalOf { StationInk(false) }
internal val StationBitmap = staticCompositionLocalOf<ImageBitmap> { error("Vignettes absentes") }
internal val stationInk: StationInk @Composable get() = StationColors.current
internal val stationShape = RoundedCornerShape(14.dp)

@Composable internal fun StationTheme(body: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.4f
    val bitmap = remember(context) { ImageBitmap.imageResource(context.resources,R.drawable.station_v2_vignettes) }
    CompositionLocalProvider(StationColors provides remember(dark) { StationInk(dark) }, StationBitmap provides bitmap) {
        body()
    }
}

@Composable internal fun StText(value: String, size: Int = 14, bold: Boolean = false, color: Color = stationInk.text,
    modifier: Modifier = Modifier, lines: Int = Int.MAX_VALUE, align: TextAlign = TextAlign.Start) {
    Text(value,modifier,color = color,fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        fontSize = size.sp,lineHeight = (size + if (size < 16) 4 else 5).sp, letterSpacing = 0.sp,
        maxLines = lines,overflow = TextOverflow.Ellipsis,textAlign = align)
}

@Composable internal fun StPicture(index: Int, size: Int = 48) {
    val bmp = StationBitmap.current
    val tile = intArrayOf(0,4,1,2,3,5)[index]
    Canvas(Modifier.size(size.dp).clip(stationShape)) {
        val w = bmp.width/3
        val h = bmp.height/2
        drawImage(bmp,IntOffset(tile%3*w+8,tile/3*h+8),IntSize(w-16,h-16),
            dstSize = IntSize(this.size.width.toInt(),this.size.height.toInt()),filterQuality = FilterQuality.Medium)
    }
}

@Composable internal fun StButton(title: String, icon: ImageVector? = null, modifier: Modifier = Modifier,
    primary: Boolean = true, enabled: Boolean = true, action: () -> Unit) {
    val p = stationInk
    val c = if (primary && enabled) p.onBrand else if (enabled) p.brand else p.muted
    Row(modifier.clip(CircleShape).background(if (primary && enabled) p.brand else p.dim)
        .clickable(enabled = enabled,role = Role.Button,onClick = action).heightIn(min = 50.dp).padding(10.dp,6.dp),
        horizontalArrangement = Arrangement.Center,verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Icon(icon,null,tint = c,modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        StText(title,15,true,c,align = TextAlign.Center)
    }
}

@Composable internal fun StRound(icon: ImageVector, label: String, hero: Boolean = false, action: () -> Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape)
        .background(if (hero) Color(0x9915251c) else stationInk.dim)
        .border(1.dp,if (hero) Color.White.copy(.4f) else stationInk.line,CircleShape)
        .clickable(role = Role.Button,onClick = action),contentAlignment = Alignment.Center) {
        Icon(icon,label,tint = if (hero) Color.White else stationInk.brand,modifier = Modifier.size(21.dp))
    }
}

@Composable internal fun StBadge(value: String, tone: Int = 0) {
    val p = stationInk
    val bg = when (tone) { 1 -> p.sky; 2 -> p.sun; else -> p.green }
    val fg = when (tone) { 1 -> p.blue; 2 -> p.gold; else -> p.brand }
    StText(value,12,true,fg,Modifier.clip(CircleShape).background(bg).padding(8.dp,5.dp))
}

@Composable internal fun StCard(title: String = "", inset: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(if (inset) 15.dp else 20.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(if (inset) stationInk.bg else stationInk.card)
        .border(1.dp,stationInk.line,shape).padding(if (inset) 13.dp else 15.dp,if (inset) 12.dp else 10.dp),
        verticalArrangement = Arrangement.spacedBy(if (inset) 8.dp else 3.dp)) {
        if (title.isNotEmpty()) StText(title,16,true)
        content()
    }
}

@Composable internal fun StLine(left: String,right: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp),verticalAlignment = Alignment.CenterVertically) {
        StText(left,14,modifier = Modifier.weight(1f))
        StText(right,14,true,stationInk.brand,Modifier.weight(1.15f),align = TextAlign.End)
    }
}

@Composable internal fun StInfo(title: String, body: String = "", warning: Boolean = false, icon: ImageVector = Icons.Outlined.Info) {
    val fg = if (warning) stationInk.gold else stationInk.blue
    Row(Modifier.fillMaxWidth().clip(stationShape).background(if (warning) stationInk.sun else stationInk.sky).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon,null,Modifier.size(20.dp),tint = fg)
        Column(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(3.dp)) {
            StText(title,14,true,fg)
            if (body.isNotEmpty()) StText(body,14,false,fg)
        }
    }
}

@Composable internal fun StHelp(title: String, text: String) {
    var show by remember(title) { mutableStateOf(false) }
    HorizontalDivider(color = stationInk.line)
    Row(Modifier.fillMaxWidth().clickable { show = !show }.heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.AutoMirrored.Outlined.MenuBook,null,Modifier.size(18.dp),tint = stationInk.brand)
        StText(title,14,true,stationInk.brand,Modifier.weight(1f))
        Icon(if (show) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,null,Modifier.size(18.dp),tint = stationInk.brand)
    }
    if (show) StText(text,14,color = stationInk.muted)
}

@Composable internal fun StEntry(title: String, subtitle: String = "", icon: ImageVector? = null, warning: Boolean = false,
    action: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(stationShape).clickable(onClick = action).heightIn(min = 48.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (icon != null) Box(Modifier.size(42.dp).clip(stationShape).background(if (warning) stationInk.sun else stationInk.sky),contentAlignment = Alignment.Center) {
            Icon(icon,null,Modifier.size(21.dp),tint = if (warning) stationInk.gold else stationInk.blue)
        }
        Column(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(2.dp)) {
            StText(title,15,true)
            if (subtitle.isNotBlank()) StText(subtitle,14,color = stationInk.muted)
        }
        Icon(Icons.Outlined.ChevronRight,null,Modifier.size(19.dp),tint = stationInk.muted)
    }
}

@Composable internal fun StPair(first: @Composable () -> Unit, second: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.weight(1f)) { first() }
        Box(Modifier.weight(1f)) { second() }
    }
}

@Composable internal fun StField(key: String,title: String,value: String,unit: String = "",numeric: Boolean = true,
    hint: String = "À saisir", multi: Boolean = false, action: (String) -> Unit) {
    val p = stationInk
    Column(Modifier.fillMaxWidth(),verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (title.isNotBlank()) StText(title,14,true)
        Row(Modifier.fillMaxWidth().clip(stationShape).background(p.card).border(1.dp,p.muted,stationShape)
            .heightIn(min = if (multi) 96.dp else 50.dp).padding(horizontal = 12.dp),verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(value,action,Modifier.weight(1f).testTag("station_$key").semantics { contentDescription = title }
                .heightIn(min = 48.dp),singleLine = !multi,textStyle = TextStyle(color = p.text,fontSize = 16.sp),
                keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Decimal else KeyboardType.Text),
                cursorBrush = SolidColor(p.brand),decorationBox = { field ->
                    Box(Modifier.padding(vertical = 6.dp),contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) StText(hint,15,color = p.muted)
                        field()
                    }
                })
            if (unit.isNotEmpty()) StText(unit,14,color = p.muted)
        }
    }
}

@Composable internal fun StDrop(title: String,value: String?,options: List<String>,clear: Boolean = true,action: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(),verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (title.isNotEmpty()) StText(title,14,true)
        Box {
            Row(Modifier.fillMaxWidth().clip(stationShape).background(stationInk.card).border(1.dp,stationInk.muted,stationShape)
                .clickable(role = Role.Button) { expanded = true }.heightIn(min = 50.dp).padding(11.dp,5.dp),
                verticalAlignment = Alignment.CenterVertically) {
                StText(value?.ifEmpty { null } ?: "À préciser",15,modifier = Modifier.weight(1f))
                Icon(Icons.Outlined.KeyboardArrowDown,title,Modifier.size(18.dp),tint = stationInk.text)
            }
            if (expanded) DropdownMenu(expanded,{ expanded = false },Modifier.heightIn(max = 350.dp).background(stationInk.card)) {
                if (clear) DropdownMenuItem(text = { StText("Effacer le choix",15,color = stationInk.brand) },onClick = { action(""); expanded = false })
                options.forEach { option ->
                    DropdownMenuItem(text = { StText(option,15,value == option) },onClick = { action(option); expanded = false })
                }
            }
        }
    }
}

@Composable internal fun StPills(values: List<String>,selected: String?,tabs: Boolean = false, action: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().then(if (tabs) Modifier.clip(stationShape).background(stationInk.dim).padding(3.dp) else Modifier)
        .height(IntrinsicSize.Min),horizontalArrangement = Arrangement.spacedBy(if (tabs) 0.dp else 6.dp)) {
        values.forEach { item ->
            val active = item == selected
            Box(Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp).clip(stationShape)
                .background(if (active) stationInk.brand else stationInk.dim)
                .semantics { this.selected = active }.clickable { action(if (active && !tabs) "" else item) }.padding(3.dp,5.dp),
                contentAlignment = Alignment.Center) {
                StText(item,if (values.size > 3) 13 else 14,true,if (active) stationInk.onBrand else stationInk.text,align = TextAlign.Center)
            }
        }
    }
}
