package com.forestry.counter.presentation.screens.forestry

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.R
import com.forestry.counter.domain.diagnostic.*
import com.forestry.counter.domain.usecase.export.DeperisPdf
import com.forestry.counter.presentation.components.SurveyTone
import com.forestry.counter.presentation.components.colors
import com.quintessences.geosylva.cartography.ui.dialog.GeoContextDialog
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogConfirmButton
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogDismissButton
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogKind
import com.quintessences.geosylva.cartography.ui.dialog.GeoDialogNotice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun DeperisSummaryPage(
    rows: List<DeperisRecord>, closed: DeperisSeal?, label: String, valid: Boolean, snackbar: SnackbarHostState,
    verify: suspend (DeperisSeal, Boolean) -> Unit, readable: () -> Boolean,
    photo: suspend (DeperisRecord) -> ByteArray, selected: DeperisRecord?, select: (DeperisRecord?) -> Unit,
    map: () -> Unit, resume: () -> Unit, start: () -> Unit,
) {
    val context = LocalContext.current
    val job = rememberCoroutineScope()
    val stats = remember(rows) { Deperis.summary(rows.map { it.tree.grade }) }
    val located = rows.count { it.position != null }
    var busy by remember { mutableStateOf(false) }
    var confirmation by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Pair<DeperisSeal, ByteArray>?>(null) }
    val shape = RoundedCornerShape(20.dp)
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val request = pending
        pending = null
        if (uri != null && request != null) job.launch {
            busy = true
            val result = try {
                verify(request.first, false)
                withContext(Dispatchers.IO) {
                    check(readable())
                    checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { stream ->
                        check(readable())
                        stream.write(request.second)
                    }
                }
                R.string.dep_saved
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { R.string.dep_pdf_error }
            finally { busy = false }
            snackbar.showSnackbar(context.getString(result))
        }
    }
    fun generate() {
        if (busy || rows.isEmpty() || !valid) return
        busy = true
        job.launch {
            try {
                val seal = closed ?: DeperisSeal(rows.first().tree.visitId, label, System.currentTimeMillis(),
                    deperisDigest(label, rows))
                val bytes = withContext(Dispatchers.Default) { DeperisPdf.render(seal, rows) }
                verify(seal, closed == null)
                check(readable())
                pending = seal to bytes
                export.launch("GeoSylva-DEPERIS-${seal.visitId.take(8)}.pdf")
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                pending = null
                snackbar.showSnackbar(context.getString(R.string.dep_pdf_error))
            } finally { busy = false }
        }
    }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 8.dp)) {
        item {
            Surface(shape = shape, shadowElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(if (rows.size == 1) R.string.dep_one else R.string.dep_count, rows.size),
                        fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.deperis_summary, stats.living, stats.dead))
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        DeperisGrade.entries.take(6).forEach { grade ->
                            Surface(Modifier.weight(1f), color = Color(android.graphics.Color.parseColor(grade.hex())),
                                contentColor = Color.White, shape = RoundedCornerShape(5.dp)) {
                                Box(Modifier.heightIn(min = 46.dp), contentAlignment = Alignment.Center) {
                                    Text("${grade.name} ${rows.count { it.tree.grade == grade }}", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    val colors = SurveyTone.AMBER.colors()
                    Surface(color = colors.first, contentColor = colors.second, shape = RoundedCornerShape(16.dp)) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.dep_degraded_total, stats.degraded, stats.living), fontWeight = FontWeight.Bold)
                                Text(stringResource(R.string.deperis_severe, stats.severelyDegraded), style = MaterialTheme.typography.bodyMedium)
                            }
                            Text(stats.degradedPercent?.let { formatSynthesisNumber(it, 1) + " %" } ?: "—",
                                fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Text(stringResource(R.string.deperis_scope_limit), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            Surface(onClick = map, enabled = !busy, shape = shape, shadowElevation = 3.dp) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Place, null, tint = forestGreen)
                    Text(stringResource(R.string.dep_located, located, rows.size),
                        Modifier.weight(1f).padding(horizontal = 10.dp), fontWeight = FontWeight.Bold)
                    Icon(Icons.Outlined.ChevronRight, null)
                }
            }
        }
        item { Text(stringResource(R.string.dep_recent), fontWeight = FontWeight.Bold, fontSize = 19.sp) }
        items(rows.take(3), key = { it.observationId }) { row -> CrownRow(row) { select(row) } }
        item {
            Button(onClick = { if (closed != null) generate() else confirmation = true }, modifier = Modifier.fillMaxWidth()
                .heightIn(min = 55.dp), colors = ButtonDefaults.buttonColors(containerColor = forestGreen),
                enabled = valid && !busy && rows.isNotEmpty(), shape = shape) {
                Icon(Icons.Outlined.PictureAsPdf, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(if (closed == null) R.string.dep_finish else R.string.dep_export), fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
        item {
            OutlinedButton(onClick = if (closed == null) resume else start, enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = shape) {
                Text(stringResource(if (closed == null) R.string.dep_resume else R.string.deperis_visit))
            }
        }
        if (rows.size > 3) {
            item { Text(stringResource(R.string.deperis_count), fontWeight = FontWeight.Bold) }
            items(rows.drop(3), key = { it.observationId }) { row -> CrownRow(row) { select(row) } }
        }
    }
    if (confirmation) GeoContextDialog(
        kind = GeoDialogKind.SENSITIVE,
        onDismissRequest = { confirmation = false },
        title = { Text(stringResource(R.string.dep_finish)) },
        text = { GeoDialogNotice(sensitive = true) { Text(stringResource(R.string.dep_lock, rows.size - located)) } },
        confirmButton = { GeoDialogConfirmButton({ confirmation = false; generate() }) { Text(stringResource(R.string.dep_finish)) } },
        dismissButton = { GeoDialogDismissButton({ confirmation = false }) { Text(stringResource(R.string.class_volume_cancel)) } })
    if (selected != null && selected in rows) GeoContextDialog(
        kind = GeoDialogKind.INFO,
        onDismissRequest = { select(null) },
        title = { Text("${selected.tree.tag} · ${selected.tree.species}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CrownPreview(selected, photo, Modifier.fillMaxWidth().height(180.dp))
                Text(gradeLabel(selected.tree.grade), fontWeight = FontWeight.Bold)
                Text("MB ${selected.branches}  ·  ${selected.criterion} ${selected.loss}")
                Text(formatSynthesisDate(selected.observedAt))
                selected.position?.let { Text(stringResource(R.string.dep_accuracy, it.accuracyM)) }
            }
        },
        confirmButton = { GeoDialogConfirmButton({ select(null) }) { Text(stringResource(R.string.close)) } })
}

@Composable
private fun CrownRow(row: DeperisRecord, choose: () -> Unit) {
    Surface(onClick = choose, shape = RoundedCornerShape(14.dp), shadowElevation = 1.dp) {
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(color = Color(android.graphics.Color.parseColor(row.tree.grade.hex())), contentColor = Color.White, shape = CircleShape) {
                Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                    Text(row.tree.grade.name.take(1), fontWeight = FontWeight.Bold)
                }
            }
            Text("${row.tree.tag}   ${row.tree.species}", Modifier.weight(1f), fontWeight = FontWeight.Medium)
            Text("MB ${row.branches} · ${row.criterion} ${row.loss}", style = MaterialTheme.typography.labelLarge)
        }
    }
}
