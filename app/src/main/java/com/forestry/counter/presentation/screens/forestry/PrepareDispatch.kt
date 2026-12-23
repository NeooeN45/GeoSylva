package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalFocusManager
import com.forestry.counter.presentation.screens.field.TimberOverlay
import com.forestry.counter.presentation.screens.field.timberInk
import com.forestry.counter.domain.model.WoodDepotKind
import com.forestry.counter.presentation.screens.field.dispatchPlace
import com.forestry.counter.presentation.screens.field.dispatchPlot
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.forestry.counter.R
import com.forestry.counter.domain.calculation.TimberSale
import com.forestry.counter.domain.field.*
import com.forestry.counter.domain.repository.*
import com.forestry.counter.domain.usecase.export.TimberAnalysis
import com.forestry.counter.presentation.screens.field.FieldErrorCard
import com.forestry.counter.presentation.screens.field.cubicLabel
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal class DispatchBridge(val repository: FieldRepository, val current: suspend () -> Boolean)

internal fun TimberAnalysis.planFor(
    siteId: String, location: String, lot: String, convention: String, version: String,
): TimberDispatch {
    require(confirmed && TimberSale.allocationValid(volume.byEssence, products))
    val origin = DispatchOrigin(source.session.sessionId, source.plot.id, volume.sourceFingerprint,
        volume.confirmations.toSortedMap().values.map { "${it.series.label} n° ${it.number}" },
        location.trim(), source.plot.name.orEmpty().trim().ifBlank { source.plot.id })
    return TimberDispatch(siteId, source.parcel.id, lot.trim(), convention.trim(), version.trim(),
        products.map { SortProduct(label(it.species).trim(), it.product.trim(), it.grade.trim(),
            requireNotNull(TimberSale.decimal(it.cubicMetres)).toPlainString()) }, origin = origin).checked()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PrepareDispatch(
    bridge: DispatchBridge, analysis: TimberAnalysis, location: String, initialLot: String,
    close: () -> Unit, done: (String, String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val repo = bridge.repository
    val currentBridge by rememberUpdatedState(bridge)
    val temporary = remember { UUID.randomUUID().toString() }
    var selected by remember { mutableStateOf<SavedWorksite?>(null) }
    var parcel by remember { mutableStateOf<WorksiteParcel?>(null) }
    var choices by remember { mutableStateOf(emptyList<SavedWorksite>()) }
    var access by remember { mutableStateOf<FieldAccess?>(null) }
    var previous by remember { mutableStateOf<DispatchSheet?>(null) }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<FieldError?>(null) }
    var menu by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("$location · $initialLot".take(200)) }
    var lot by remember(selected) { mutableStateOf(initialLot) }
    var convention by remember(selected) { mutableStateOf("") }
    var version by remember(selected) { mutableStateOf("") }
    var destination by remember(selected) { mutableStateOf<WoodDepotKind?>(null) }
    var confirmed by remember(selected, lot, name, convention, version, previous, destination, location, analysis.products) { mutableStateOf(false) }
    val parcelId = analysis.source.parcel.id
    suspend fun guarded(block: suspend () -> Unit) {
        try {
            if (!currentBridge.current()) throw FieldException(FieldError.ACCESS_CHANGED)
            block()
        } catch (e: CancellationException) { throw e }
        catch (e: FieldException) { error = e.code }
        catch (_: IllegalArgumentException) { error = FieldError.INVALID }
        catch (_: Exception) { error = FieldError.IO }
    }
    LaunchedEffect(repo, parcelId) {
        guarded {
            val key = repo.captureAccess()
            val local = repo.parcelChoices(key).singleOrNull { it.localParcelId == parcelId }
                ?: throw FieldException(FieldError.UNAVAILABLE)
            val matching = repo.sites(key).filter { site ->
                !site.archived && site.form.parcels.any { it.localParcelId == parcelId }
            }
            if (!currentBridge.current() || !repo.isCurrent(key)) throw FieldException(FieldError.ACCESS_CHANGED)
            parcel = local
            choices = matching
            access = key
        }
        loading = false
    }
    LaunchedEffect(selected) {
        val site = selected ?: return@LaunchedEffect
        val key = access ?: return@LaunchedEffect
        guarded {
            val saved = repo.dispatch(site, key)
            if (!repo.isCurrent(key) || !currentBridge.current()) throw FieldException(FieldError.ACCESS_CHANGED)
            previous = saved
            saved?.plan?.let {
                lot = it.lot
                destination = it.destination
                convention = it.convention
                version = it.version
            }
        }
        loading = false
    }
    val before = previous?.plan
    val conflict = before != null && (before.parcelId != parcelId ||
        before.origin?.sessionId != analysis.source.session.sessionId || before.origin.plotId != analysis.source.plot.id)
    val site = selected ?: parcel?.let { SavedWorksite(temporary, WorksiteForm(name.trim(), parcels = listOf(it)), 0, false) }
    val plan = remember(analysis, location, site, lot, convention, version, before, destination) {
        if (site == null || convention.isBlank() || lot.isBlank()) null else try {
            if (site.revision == 0) checkDispatchLabel(site.form.name, 200)
            analysis.planFor(site.id, location, lot, convention, version).copy(destination = destination).also { before?.revise(it.products) }
        } catch (_: IllegalArgumentException) { null }
    }
    val active = !loading && !saving && error == null
    val enabled = active && destination != null && !conflict && plan != null && site != null && site.form.name.isNotBlank() && confirmed
    DispatchPanel(onDismissRequest = { if (!saving) close() },
        title = { Text(stringResource(R.string.dispatch_prepare)) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp)) {
                if (loading || saving) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { FieldErrorCard(it) }
                Text(stringResource(R.string.dispatch_local))
                Text(stringResource(R.string.dispatch_scope, dispatchPlot(analysis.source.plot.name ?: analysis.source.plot.id)))
                Text(stringResource(R.string.dispatch_choose_quantity) + " · " + analysis.allocated.cubicLabel(),
                    style = MaterialTheme.typography.titleMedium)
                analysis.products.forEach { p ->
                    val vol = TimberSale.decimal(p.cubicMetres)?.cubicLabel()
                    Text("${analysis.label(p.species)} · ${p.product} ${p.grade} · $vol",
                        style = MaterialTheme.typography.bodySmall)
                }
                Text(stringResource(R.string.dispatch_site))
                Box {
                    OutlinedButton({ menu = true }, Modifier.fillMaxWidth().testTag("dispatch_sites"),
                        enabled = !saving && !loading && access != null) {
                        Text((selected?.form?.name ?: stringResource(R.string.site_new)) + "  ▾")
                    }
                    DropdownMenu(menu, { menu = false }) {
                        (listOf<SavedWorksite?>(null) + choices).forEach { option ->
                            DropdownMenuItem(text = { Text(option?.form?.name ?: stringResource(R.string.site_new)) },
                                onClick = {
                                    menu = false
                                    if (selected != option) {
                                        loading = option != null
                                        previous = null
                                        error = null
                                        selected = option
                                    }
                                })
                        }
                    }
                }
                if (conflict) Text(stringResource(R.string.dispatch_taken), color = MaterialTheme.colorScheme.error)
                else {
                    if (selected == null) DispatchInput(name, R.string.dispatch_site_name, "dispatch_name", active) {
                        name = it.take(200)
                    }
                    DispatchInput(lot, R.string.dispatch_lot_name, "dispatch_lot", active && before == null) { lot = it.take(100) }
                    Text(stringResource(R.string.dispatch_destination))
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WoodDepotKind.entries.forEach { place ->
                            FilterChip(destination == place, { destination = place },
                                label = { Text(dispatchPlace(place)) }, enabled = active && before == null,
                                modifier = Modifier.testTag("dispatch_place_${place.name}"))
                        }
                    }
                    DispatchInput(convention, R.string.dispatch_convention, "dispatch_convention", active && before == null) {
                        convention = it.take(350)
                    }
                    DispatchInput(version, R.string.dispatch_version, "dispatch_version", active && before == null) {
                        version = it.take(100)
                    }
                    if (before != null) Text(stringResource(R.string.dispatch_keep))
                    if (plan == null && !loading && convention.isNotBlank())
                        Text(stringResource(R.string.dispatch_invalid), color = MaterialTheme.colorScheme.error)
                    val focus = LocalFocusManager.current
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("dispatch_ack")
                        .toggleable(confirmed, enabled = active, role = Role.Checkbox) { focus.clearFocus(); confirmed = it },
                        verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(confirmed, null)
                        Text(stringResource(R.string.dispatch_ack), Modifier.padding(start = 9.dp))
                    }
                }
            }
        }, confirmButton = {
            Button(onClick = {
                val key = access ?: return@Button
                val ready = plan ?: return@Button
                val target = site ?: return@Button
                if (saving) return@Button
                saving = true
                scope.launch {
                    guarded {
                        if (!repo.isCurrent(key)) throw FieldException(FieldError.ACCESS_CHANGED)
                        repo.prepareDispatch(target, ready, previous?.revision, key)
                        if (!repo.isCurrent(key) || !currentBridge.current()) throw FieldException(FieldError.UNKNOWN_RESULT)
                        done(target.form.name, ready.lot)
                    }
                    saving = false
                }
            }, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("dispatch_save"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = timberInk())) {
                Text(stringResource(if (before == null) R.string.dispatch_preparation else R.string.dispatch_revise))
            }
        }, dismissButton = {
            IconButton(close, enabled = !saving) {
                Icon(Icons.Default.Close, stringResource(R.string.cancel), tint = timberInk())
            }
        })
}

/** Un titre et deux actions accessibles même lorsque le clavier réduit la hauteur disponible. */
@Composable
private fun DispatchPanel(
    onDismissRequest: () -> Unit, title: @Composable () -> Unit, text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit, dismissButton: @Composable () -> Unit,
) {
    TimberOverlay(onDismissRequest, panel = true) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()
            .padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
            Surface(Modifier.widthIn(max = 534.dp).fillMaxWidth(), shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface, shadowElevation = 6.dp) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            ProvideTextStyle(MaterialTheme.typography.titleLarge.copy(color = timberInk())) { title() }
                        }
                        dismissButton()
                    }
                    Spacer(Modifier.height(6.dp))
                    HorizontalDivider()
                    Box(Modifier.fillMaxWidth().weight(1f, fill = false).padding(vertical = 10.dp)) { text() }
                    HorizontalDivider()
                    Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp)) { confirmButton() }
                }
            }
        }
    }
}

@Composable
private fun DispatchInput(value: String, label: Int, tag: String, enabled: Boolean, change: (String) -> Unit) {
    OutlinedTextField(value, change, Modifier.fillMaxWidth().testTag(tag), enabled = enabled, singleLine = true,
        label = { Text(stringResource(label)) })
}
