package com.forestry.counter.presentation.screens.forestry

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.forestry.counter.data.preferences.SurveyTariffStore
import com.forestry.counter.data.preferences.SurveyTicket
import com.forestry.counter.data.sync.hierarchy.BusinessReadAccess
import com.forestry.counter.domain.calculation.*
import com.forestry.counter.domain.model.SurveyPurpose
import com.forestry.counter.domain.usecase.export.SurveySummaryPdf
import com.forestry.counter.domain.usecase.export.SynthesisReadGuard
import com.forestry.counter.domain.usecase.export.cubagePdfName
import com.forestry.counter.domain.usecase.export.guardedSynthesisOutput
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Un circuit séparé empêche une demande de cubage d'ouvrir la vente ou la clôture du relevé. */
internal class SurveyActions(
    val saved: SurveyReport?,
    val readOnly: Boolean,
    val label: String,
    val defaults: Map<CubageFamily, Int>,
    val busy: Boolean,
    val message: String?,
    val save: (SurveyChoice, Boolean, (SurveyReport) -> Unit) -> Unit,
    val print: (SurveyReport, String) -> Unit,
)

internal val LocalSurveyActions = compositionLocalOf<SurveyActions?> { null }

internal val LocalSurveyDialog = staticCompositionLocalOf<(Boolean) -> Unit> { {} }

private data class WorkspaceFrame(val source: FamilyCubageSource, val access: BusinessReadAccess.AccessSnapshot)

/** Un point de trace incrémente la version de session. Conserver la fiche dans ce seul cas,
 * sans jamais substituer un nouveau droit à celui qui a servi à son ouverture. */
@Composable
internal fun SurveyWorkspace(
    source: FamilyCubageSource, access: BusinessReadAccess.AccessSnapshot, policy: BusinessReadAccess,
    content: @Composable () -> Unit,
) {
    var opened by remember { mutableStateOf<WorkspaceFrame?>(null) }
    val live = remember(source, access) { WorkspaceFrame(source, access) }
    val frame = opened?.takeIf { old ->
        val session = old.source.session
        val now = source.session
        val unchanged = session == now || (session.traceJson != now.traceJson && now.version > session.version &&
            session.copy(traceJson = now.traceJson, version = now.version) == now)
        unchanged && old.source.copy(session = now) == source &&
            policy.isCurrent(old.access) && policy.isCurrent(access) &&
            policy.canReadParcelle(source.parcel.id, old.access) && policy.canReadParcelle(source.parcel.id, access)
    } ?: live
    key(frame) {
        val hold: (Boolean) -> Unit = remember(frame) {
            { show -> if (show) opened = frame else if (opened == frame) opened = null }
        }
        CompositionLocalProvider(LocalSurveyDialog provides hold, content = content)
    }
}

private class SurveyPrint(val report: SurveyReport, val sector: String, val purpose: String, val guard: SynthesisReadGuard)

/** Le propriétaire est indexé par instantané d'accès et relevé, y compris pendant le sélecteur de fichiers. */
@Composable
internal fun rememberSurveyActions(
    store: SurveyTariffStore,
    snapshot: BusinessReadAccess.AccessSnapshot,
    source: FamilyCubageSource,
    purpose: String,
    busy: Boolean,
    purposeKind: SurveyPurpose? = null,
    current: () -> Boolean,
): SurveyActions? {
    if (source.session.recoveryRequired) return null
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    val isCurrent by rememberUpdatedState(current)
    val activePurpose by rememberUpdatedState(purpose)
    var ticket by remember { mutableStateOf<SurveyTicket?>(null) }
    var working by remember { mutableStateOf(true) }
    var notice by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<SurveyPrint?>(null) }
    val conflict = "Le relevé, les droits ou les tarifs ont changé. Rouvrez la synthèse."
    val unavailable = "La synthèse locale est indisponible. Rouvrez le relevé pour réessayer."

    suspend fun reload(): SurveyTicket? {
        val fresh = if (isCurrent()) store.open(snapshot, source) else null
        ticket = fresh.takeIf { isCurrent() }
        return ticket
    }
    LaunchedEffect(store) {
        try {
            if (reload() == null) notice = unavailable
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { notice = unavailable }
        finally { working = false }
    }

    fun write(uri: Uri?) {
        val job = pending ?: return
        pending = null
        if (uri == null) {
            working = false
            return
        }
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    guardedSynthesisOutput(job.guard, produce = {
                        // Le contenu est recalculé après le retour du sélecteur de fichiers Android.
                        val checked = requireNotNull(SurveyCubage.replay(source, job.report.decision))
                        SurveySummaryPdf.render(checked, job.sector, job.purpose)
                    }, output = { bytes ->
                        job.guard.requireRevalidated()
                        val stream = requireNotNull(resolver.openOutputStream(uri, "wt"))
                        stream.use {
                            var start = 0
                            while (start < bytes.size) {
                                job.guard.requireCurrent()
                                val count = minOf(8192, bytes.size - start)
                                it.write(bytes, start, count)
                                start += count
                            }
                        }
                    })
                }
                notice = "PDF enregistré."
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { notice = "Export interrompu. Vérifiez le relevé, les droits et la destination." }
            finally { working = false }
        }
    }

    val contract = remember { ActivityResultContracts.CreateDocument("application/pdf") }
    val launcher = rememberLauncherForActivityResult(contract, ::write)
    fun print(report: SurveyReport, sector: String) {
        if (working || busy || pending != null) return
        working = true
        notice = null
        scope.launch {
            try {
                val guard = SynthesisReadGuard(
                    current = { isCurrent() && activePurpose == purpose && ticket?.saved?.decision == report.decision },
                    validated = { store.verify(snapshot, source, report) },
                )
                guard.requireRevalidated()
                pending = SurveyPrint(report, sector, purpose, guard)
                launcher.launch(cubagePdfName(
                    purposeKind, report.revision, report.decision.fingerprint, report.decision.method,
                ))
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                pending = null
                working = false
                notice = conflict
            }
        }
    }

    fun save(choice: SurveyChoice, remember: Boolean, done: (SurveyReport) -> Unit) {
        val request = ticket ?: return
        if (working || busy || pending != null) return
        working = true
        notice = null
        scope.launch {
            try {
                val result = if (isCurrent()) store.confirm(request, source, choice, remember) else null
                val persisted = if (result != null) reload()?.saved else null
                if (result != null && persisted != null && result.decision == persisted.decision && isCurrent()) {
                    done(persisted)
                } else {
                    // Ne pas renouveler implicitement le droit d'écraser la décision d'un autre écran.
                    ticket = null
                    notice = conflict
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                ticket = null
                notice = unavailable
            } finally { working = false }
        }
    }
    if (source.snapshot != null && ticket?.saved == null) return null
    fun place(name: String, kind: String) = if (name.isNotBlank() && name.all { it.isDigit() }) "$kind $name" else name
    val label = listOf(place(source.parcel.name, "Parcelle"), place(source.plot.name.orEmpty(), "Placette"))
        .filter { it.isNotBlank() }.joinToString(" · ")
    return SurveyActions(ticket?.saved, source.snapshot != null, label, ticket?.defaults.orEmpty(),
        working || busy || ticket == null, notice, ::save, ::print)
}
