package com.forestry.counter.presentation.screens.forestry

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.data.local.entity.FieldPhotoEntity
import com.forestry.counter.data.repository.ForestAttachments
import com.forestry.counter.domain.model.Foret
import com.forestry.counter.domain.model.Parcelle
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream

internal class ForestFiles(
    val entries: List<FieldPhotoEntity>?, val notes: Int?, val status: String, val busy: Boolean,
    val add: () -> Unit, val pdf: (ForestDossier, Parcelle?) -> Unit, val export: (FieldPhotoEntity) -> Unit,
)

@Composable
internal fun rememberForestFiles(app: ForestryCounterApplication, vm: ForestDetailViewModel,
    state: ForestDetailUiState.Success, tell: (String) -> Unit): ForestFiles {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val scope = rememberCoroutineScope()
    val gate by app.database.woodDataGate.state.collectAsStateWithLifecycle()
    val store = remember(state, gate) { ForestAttachments(app.database, app.businessReadAccess, requireNotNull(state.accessSnapshot), state.foret) }
    var entries by remember(store) { mutableStateOf<List<FieldPhotoEntity>?>(null) }
    var notes by remember(store) { mutableStateOf<Int?>(null) }
    var status by remember(store) { mutableStateOf("Chargement…") }
    var refresh by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var pending by remember(store) { mutableStateOf<ForestDetailUiState.Success?>(null) }
    var content by remember(store) { mutableStateOf<(suspend () -> ByteArray)?>(null) }
    LifecycleResumeEffect(store) { refresh++; onPauseOrDispose { } }
    LaunchedEffect(store, refresh) {
        try {
            val result = withContext(Dispatchers.IO) { store.contents() }
            entries = result.first
            notes = result.second
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { entries = null; notes = null; status = "Lecture indisponible" }
    }
    fun complete(uri: Uri?, importing: Boolean) {
        val original = pending
        val export = content
        pending = null
        content = null
        if (uri == null) { busy = false; return }
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    check(original != null && original == state && store.available() && vm.stillAvailable(original) && uri.scheme == "content")
                    if (importing) {
                        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                            if (it.moveToFirst()) it.getString(0) else null
                        }.orEmpty()
                        val bytes = checkNotNull(resolver.openInputStream(uri)).use { ForestAttachments.readStream(it) }
                        store.attach(name, bytes)
                    } else {
                        val bytes = checkNotNull(export).invoke()
                        check(vm.stillAvailable(original) && vm.uiState.value == original)
                        checkNotNull(resolver.openOutputStream(uri, "wt")).use { stream ->
                            val chunkSize = 64 * 1024
                            for (offset in bytes.indices step chunkSize) {
                                currentCoroutineContext().ensureActive()
                                check(store.available() && vm.isCurrentState(original))
                                stream.write(bytes, offset, minOf(chunkSize, bytes.size - offset))
                            }
                            check(store.available() && vm.isCurrentState(original))
                        }
                    }
                }
                refresh++
                tell(if (importing) "Document ajouté au dossier" else "Document enregistré")
            } catch (e: CancellationException) { throw e }
            catch (_: ForestAttachments.DuplicateDocument) { tell("Ce document est déjà joint.") }
            catch (_: IllegalArgumentException) { tell("Choisissez un PDF, un JPEG ou un PNG de 12 Mo maximum.") }
            catch (_: Exception) { tell("Opération interrompue. Vérifiez le fichier et l’accès au dossier.") }
            finally { busy = false }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { complete(it, true) }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { complete(it, false) }
    val jpeg = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")) { complete(it, false) }
    val png = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { complete(it, false) }
    fun start(generate: (suspend () -> ByteArray)? = null, launch: () -> Unit) {
        if (busy) return
        busy = true
        pending = state
        content = generate
        try { launch() } catch (_: Exception) {
            busy = false; pending = null; content = null
            tell("Aucun sélecteur de fichiers disponible.")
        }
    }
    return ForestFiles(entries, notes, status, busy,
        add = { start { picker.launch(arrayOf("application/pdf", "image/jpeg", "image/png")) } },
        pdf = { data, parcel ->
            start({ forestPdf(state.foret, data, parcel) }) {
                pdf.launch(if (parcel == null) "GeoSylva-foret.pdf" else "GeoSylva-parcelle.pdf")
            }
        },
        export = { file ->
            start({ store.read(file) }) {
                when (file.mime) { "image/jpeg" -> jpeg; "image/png" -> png; else -> pdf }.launch(file.caption)
            }
        })
}

/** Plan vectoriel issu du contour local. Aucun fond de tuiles n'est reproduit dans le PDF. */
internal fun forestPdf(forest: Foret, data: ForestDossier, parcel: Parcelle?): ByteArray {
    val outline = parcel?.let { checkNotNull(parcelOutline(it)) }
    val green = Color.rgb(21, 88, 58)
    val ink = Color.rgb(23, 42, 34)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val lines = mutableListOf<String>()
    fun add(text: String) {
        paint.textSize = 12f
        var line = text.replace(Regex("\\s+"), " ").trim()
        while (line.isNotEmpty()) {
            val stop = paint.breakText(line, true, 496f, null).coerceAtLeast(1)
            lines += line.take(stop)
            line = line.drop(stop).trimStart()
        }
    }
    add(forest.nom)
    add(forest.departmentTitle() + listOfNotNull(forest.typeForet).joinToString("") { "  •  $it" })
    if (parcel == null) {
        add("Surface suivie : ${data.area.forestArea()} ha     •     ${data.parcels.size.forestCount("parcelle")}     •     ${data.plots.forestCount("placette")}")
        data.management?.let { add("Aménagement ONF : ${it.period}  •  ${it.area} aménagés"); add(it.url) }
        forest.objectifGestion?.let { add("Objectif : $it") }
        forest.psgNumero?.let { add("Référence : $it") }
        forest.psgDateExpiration?.let { add("Échéance : ${it.forestDate()}") }
        add("Parcelles du dossier")
        data.parcels.forEach { add("${it.parcel.forestLabel}    •    ${it.detail}") }
    } else {
        add("${parcel.forestLabel}    •    ${parcel.surfaceHa.forestArea()} ha    •    Nord en haut")
    }
    val document = PdfDocument()
    return try {
        lines.chunked(if (outline != null) 5 else 29).forEachIndexed { index, rows ->
            val page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, index + 1).create())
            val canvas = page.canvas
            try {
                paint.style = Paint.Style.FILL
                paint.color = green
                paint.typeface = Typeface.DEFAULT_BOLD
                paint.textSize = 13f
                canvas.drawText("GeoSylva    /    Technicien forestier", 46f, 53f, paint)
                paint.textSize = 23f
                canvas.drawText(if (parcel == null) "Fiche de la forêt" else "Plan de parcelle", 46f, 94f, paint)
                canvas.drawRect(46f, 111f, 548f, 113f, paint)
                paint.color = ink
                paint.textSize = 12f
                paint.typeface = Typeface.DEFAULT
                rows.forEachIndexed { i, line -> canvas.drawText(line, 46f, 144f + i * 22, paint) }
                if (outline != null) {
                    val path = Path().apply {
                        fillType = Path.FillType.EVEN_ODD
                        outline.forEach { ring ->
                            ring.forEachIndexed { i, pt ->
                                val x = 56f + pt.x.toFloat() * 480f
                                val y = 257f + pt.y.toFloat() * 480f
                                if (i == 0) moveTo(x, y) else lineTo(x, y)
                            }
                            close()
                        }
                    }
                    paint.color = Color.rgb(220, 239, 223)
                    canvas.drawPath(path, paint)
                    paint.color = green
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 1.5f
                    canvas.drawPath(path, paint)
                    paint.style = Paint.Style.FILL
                    canvas.drawText("Contour du dossier  •  Plan indicatif sans valeur cadastrale", 46f, 765f, paint)
                }
                paint.textSize = 10f
                canvas.drawText("Version ${forest.version}    /    ${forest.updatedAt.forestDate()}     •     Page ${index + 1}", 46f, 800f, paint)
            } finally { document.finishPage(page) }
        }
        ByteArrayOutputStream().use { buffer -> document.writeTo(buffer); buffer.toByteArray() }
    } finally { document.close() }
}
