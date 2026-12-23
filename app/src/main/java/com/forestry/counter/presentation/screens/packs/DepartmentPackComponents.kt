package com.forestry.counter.presentation.screens.packs

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.forestry.counter.R
import com.forestry.counter.domain.model.pack.GeoPackDescriptor
import com.forestry.counter.domain.model.pack.PackStatus
import com.forestry.counter.domain.usecase.pack.*
import com.forestry.counter.presentation.viewmodel.PackManagerViewModel
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

@Immutable
internal data class DepartmentPalette(val night: Boolean) {
    val paper = if (night) Color(0xff1d2521) else Color(0xfffbfbf6)
    val card = if (night) Color(0xff26332c) else Color.White
    val line = if (night) Color(0xff3c4b42) else Color(0xffdde4da)
    val ink = if (night) Color(0xfff3f6f0) else Color(0xff16281f)
    val muted = if (night) Color(0xffbecbc1) else Color(0xff526159)
    val green = if (night) Color(0xffb1e6bf) else Color(0xff10563a)
    val pale = if (night) Color(0xff324d3b) else Color(0xffe3f0e3)
    val strong = if (night) Color(0xffb4e6c1) else Color(0xff13563a)
    val onStrong = if (night) Color(0xff10341f) else Color.White
    val gold = if (night) Color(0xfff2d594) else Color(0xff865008)
    val honey = if (night) Color(0xff474231) else Color(0xfffaedce)
    val sea = if (night) Color(0xffa8cebc) else Color(0xff23617c)
    val sky = if (night) Color(0xff2e433d) else Color(0xffe1f0f3)
}

internal val LocalDept = staticCompositionLocalOf { DepartmentPalette(false) }
internal val deptColors: DepartmentPalette @Composable get() = LocalDept.current

@Composable
internal fun DeptTitle(text: String, modifier: Modifier = Modifier, small: Boolean = false) {
    Text(text, modifier, fontSize = if (small) 17.sp else 19.sp, lineHeight = 23.sp,
        fontWeight = FontWeight.Bold, color = deptColors.ink, letterSpacing = (-0.4).sp)
}

@Composable
internal fun DeptNote(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        if (icon != null) Icon(icon, null, Modifier.size(17.dp), tint = deptColors.green)
        Text(text, color = deptColors.muted, fontSize = 13.sp, lineHeight = 17.sp)
    }
}

@Composable
internal fun DeptHeader(first: Boolean, busy: Boolean, back: () -> Unit, refresh: () -> Unit) {
    Box(Modifier.fillMaxWidth()) {
        Image(painterResource(R.drawable.packs_perigord), null, Modifier.matchParentSize(),
            contentScale = ContentScale.Crop)
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(Color(0xaa021a0f), Color(0x3020321b)))))
        Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars)
            .background(Brush.verticalGradient(listOf(Color(0x80041910), Color.Transparent))))
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 18.dp, end = 18.dp, top = 7.dp, bottom = 38.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (first) {
                    Icon(Icons.Default.Forest, null, tint = Color.White, modifier = Modifier.size(25.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("GeoSylva", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                } else {
                    Row(Modifier.heightIn(min = 48.dp).clickable(onClick = back), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null, Modifier.size(21.dp), tint = Color.White)
                        Spacer(Modifier.width(7.dp))
                        Text(stringResource(R.string.dept_settings), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = if (first) back else refresh, enabled = first || !busy,
                    modifier = Modifier.testTag(if (first) "dept_skip" else "dept_check"), contentPadding = PaddingValues(0.dp)) {
                    Row(Modifier.background(Color(0xd006291c), RoundedCornerShape(24.dp))
                        .border(1.dp, Color.White.copy(alpha = .38f), RoundedCornerShape(24.dp))
                        .padding(horizontal = 13.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!first) {
                            Icon(Icons.Default.Sync, null, Modifier.size(18.dp), tint = Color.White)
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(stringResource(if (first) R.string.dept_later else R.string.dept_check), color = Color.White,
                            fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Text(stringResource(if (first) R.string.dept_title else R.string.dept_manage),
                Modifier.padding(top = 7.dp), color = Color.White, fontSize = 27.sp, lineHeight = 31.sp,
                fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp)
        }
    }
}

@Composable
internal fun DeptButton(label: String, onClick: () -> Unit, tag: String, enabled: Boolean = true,
    icon: ImageVector? = null, outlined: Boolean = false) {
    val c = deptColors
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("dept_" + tag), enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = if (outlined) Color.Transparent else c.strong,
            contentColor = if (outlined) c.green else c.onStrong),
        border = if (outlined) BorderStroke(1.dp, c.green) else null) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(label, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 19.sp)
    }
}

@Composable
internal fun DeptBadge(label: String, pending: Boolean = false) {
    val c = deptColors
    Row(Modifier.background(if (pending) c.honey else c.pale, RoundedCornerShape(18.dp))
        .padding(horizontal = 9.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        val tone = if (pending) c.gold else c.green
        Icon(if (pending) Icons.Default.Circle else Icons.Default.Check, null,
            Modifier.size(if (pending) 6.dp else 15.dp), tint = tone)
        Spacer(Modifier.width(5.dp))
        Text(label, color = tone, fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 16.sp)
    }
}

@Composable
internal fun DeptIdentity(outline: DepartmentOutline?, code: String, modifier: Modifier,
    pending: Boolean = false, hint: String? = null) {
    val c = deptColors
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(if (hint == null) 43.dp else 47.dp).background(if (pending) c.honey else c.pale,
            RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
            CompositionLocalProvider(LocalContentColor provides if (pending) c.gold else c.green) {
                if (outline != null) DepartmentSilhouette(outline) else Text(code, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(androidx.compose.ui.text.buildAnnotatedString {
                pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold))
                append(outline?.name ?: code)
                pop()
                if (outline != null) {
                    pushStyle(androidx.compose.ui.text.SpanStyle(color = c.muted, fontSize = 14.sp))
                    append("  ($code)")
                    pop()
                }
            }, color = c.ink, fontSize = if (hint == null) 15.sp else 17.sp, lineHeight = 21.sp)
            if (hint != null) DeptNote(hint, Modifier.padding(top = 3.dp))
        }
    }
}

@Composable
internal fun DeptSwitch(label: String, icon: ImageVector, checked: Boolean, tag: String,
    note: String? = null, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 62.dp).clickable(role = Role.Switch) { change(!checked) },
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(23.dp), tint = deptColors.green)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(label, fontSize = 15.sp, lineHeight = 20.sp, color = deptColors.ink)
            if (note != null) DeptNote(note)
        }
        Switch(checked = checked, onCheckedChange = change, modifier = Modifier.testTag("dept_" + tag),
            colors = SwitchDefaults.colors(checkedTrackColor = deptColors.strong, checkedThumbColor = deptColors.onStrong,
                uncheckedTrackColor = deptColors.line, uncheckedBorderColor = deptColors.muted, uncheckedThumbColor = deptColors.muted))
    }
}

@Composable
internal fun GeoPackDescriptor.editionLabel(): String {
    val loc = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val month = runCatching { OffsetDateTime.parse(buildDate).format(DateTimeFormatter.ofPattern("MMM yyyy", loc)) }
        .getOrElse { buildDate.take(10) }
    return month + " · v" + version
}

@Composable
internal fun GeoPackDescriptor.sizeLabel() = humanBytes(archiveBytes ?: sizeKb * 1024)

@Composable
internal fun GeoPackDescriptor.layersLabel(): String {
    if (contentKind == "administrative_boundaries") return stringResource(R.string.dept_admin)
    val parts = mutableListOf<String>()
    for ((key, title) in listOf("cadastre" to R.string.dept_cadastre, "public_forests" to R.string.dept_forest,
        "onf_parcels" to R.string.dept_onf, "relief" to R.string.dept_context)) {
        if ((forestryLayerCounts[key] ?: 0) > 0) parts += stringResource(title)
    }
    return parts.joinToString(" · ").ifBlank { stringResource(R.string.dept_na) }
}
