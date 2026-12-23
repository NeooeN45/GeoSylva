package com.forestry.counter.presentation.screens.packs

import androidx.compose.ui.focus.focusRequester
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

@Composable
internal fun DepartmentSelection(outlines: List<DepartmentOutline>, selected: Set<String>, state: PackManager.PackState,
    focus: String?, toggle: (String) -> Unit, showList: (Boolean) -> Unit, contents: () -> Unit) {
    val c = deptColors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        DeptTitle(stringResource(R.string.dept_choose), Modifier.weight(1f))
        IconButton(onClick = contents, modifier = Modifier.testTag("dept_about")) {
            Icon(Icons.Default.Info, stringResource(R.string.dept_about), Modifier.size(20.dp), tint = c.green)
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 3.dp, bottom = 11.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(onClick = { showList(true) }, color = c.card, shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, c.line), modifier = Modifier.weight(1f).testTag("dept_find")) {
            Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Search, null, Modifier.size(21.dp), tint = c.green)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.dept_search), color = c.muted, fontSize = 15.sp)
            }
        }
        FilledTonalButton(onClick = { showList(false) }, shape = RoundedCornerShape(16.dp),
            modifier = Modifier.heightIn(min = 48.dp).testTag("dept_list"),
            colors = ButtonDefaults.filledTonalButtonColors(containerColor = c.pale, contentColor = c.green),
            contentPadding = PaddingValues(horizontal = 13.dp)) {
            Icon(Icons.AutoMirrored.Filled.List, null, Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.dept_list), fontWeight = FontWeight.Bold)
        }
    }
    DepartmentOutlineMap(outlines, selected, focus, toggle, Modifier.testTag("dept_map"))
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        DeptTitle(if (selected.isEmpty()) stringResource(R.string.dept_ready)
            else pluralStringResource(R.plurals.dept_selected, selected.size, selected.size), Modifier.weight(1f), small = true)
        TextButton(onClick = contents, contentPadding = PaddingValues(horizontal = 2.dp),
            modifier = Modifier.testTag("dept_contents")) {
            Icon(Icons.Default.Layers, null, Modifier.size(18.dp), tint = c.green)
            Spacer(Modifier.width(5.dp))
            Text(stringResource(R.string.dept_content), color = c.green, fontWeight = FontWeight.Bold)
        }
    }
    if (selected.isEmpty()) DeptNote(stringResource(R.string.dept_pick))
    val offered = state.offers().associateBy { it.codeINSEE }
    for (item in outlines.filter { it.code in selected }) {
        HorizontalDivider(color = c.line)
        val offer = offered[item.code]
        val active = state.activePacks.firstOrNull { it.territoryId == "department:" + item.code }
        Row(Modifier.fillMaxWidth().selectable(true, role = Role.Checkbox, onClick = { toggle(item.code) })
            .testTag("dept_selected_" + item.code).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            DeptIdentity(item, item.code, Modifier.weight(1f))
            DeptNote(when {
                active != null && (offer == null || offer.version == active.version) -> stringResource(R.string.dept_locally)
                offer != null -> offer.sizeLabel()
                else -> stringResource(R.string.dept_na)
            })
            Spacer(Modifier.width(13.dp))
            Box(Modifier.size(24.dp).background(c.strong, RoundedCornerShape(7.dp)), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Check, null, Modifier.size(18.dp), tint = c.onStrong)
            }
        }
    }
}

@Composable
internal fun DepartmentSearch(outlines: List<DepartmentOutline>, initial: Set<String>, state: PackManager.PackState,
    search: Boolean, done: (List<String>) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var choices by rememberSaveable { mutableStateOf(initial.toList()) }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    val visible = remember(outlines, query) { outlines.filter { matchesDepartment(it.code, it.name, query) } }
    val offered = state.offers().associateBy { it.codeINSEE }
    val c = deptColors
    Column(Modifier.fillMaxWidth().fillMaxHeight(.88f).imePadding().padding(horizontal = 18.dp)) {
        DeptTitle(stringResource(R.string.dept_choose))
        OutlinedTextField(query, { query = it }, singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).focusRequester(focus).testTag("dept_search"),
            placeholder = { Text(stringResource(R.string.dept_search)) },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                    Icon(Icons.Default.Close, stringResource(R.string.dept_clear))
                }
            }, shape = RoundedCornerShape(16.dp))
        LaunchedEffect(search) { if (search) focus.requestFocus() }
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            if (visible.isEmpty()) item { DeptNote(stringResource(R.string.dept_empty)) }
            items(visible, key = { it.code }) { item ->
                val selected = item.code in choices
                HorizontalDivider(color = c.line)
                Row(Modifier.selectable(selected, role = Role.Checkbox, onClick = {
                    choices = if (selected) choices - item.code else choices + item.code
                }).testTag("dept_pick_" + item.code).fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    DeptIdentity(item, item.code, Modifier.weight(1f))
                    DeptNote(offered[item.code]?.sizeLabel() ?: stringResource(R.string.dept_na))
                    Checkbox(selected, null, Modifier.padding(start = 11.dp))
                }
            }
        }
        HorizontalDivider(color = c.line)
        Spacer(Modifier.height(9.dp))
        DeptButton(stringResource(R.string.dept_apply) + " · " + choices.size, { done(choices) }, "apply")
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
internal fun DepartmentDownloadBar(pending: List<GeoPackDescriptor>, canContinue: Boolean, wifi: Boolean,
    free: Long?, busy: Boolean, toggleWifi: () -> Unit, submit: () -> Unit) {
    val c = deptColors
    HorizontalDivider(color = c.line)
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 18.dp, end = 18.dp, bottom = 10.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 51.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).heightIn(min = 48.dp).clickable(enabled = !busy, onClick = toggleWifi)
                .testTag("dept_network"), verticalAlignment = Alignment.CenterVertically) {
                DeptNote(stringResource(if (wifi) R.string.dept_wifi else R.string.dept_all),
                    icon = if (wifi) Icons.Default.Wifi else Icons.Default.NetworkCell)
            }
            if (free != null) DeptNote(stringResource(R.string.dept_free, humanBytes(free)), icon = Icons.Default.Storage)
        }
        val download = pending.isNotEmpty()
        DeptButton(if (download) stringResource(R.string.dept_download) + " · " + humanBytes(pending.sumOf { it.archiveBytes ?: 0L })
            else stringResource(if (canContinue) R.string.dept_continue else R.string.dept_download),
            submit, "prepare", !busy && (download || canContinue), if (download) Icons.Default.FileDownload else null)
    }
}
