package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.forestry.counter.R
import com.forestry.counter.domain.usecase.ripisylve.*
import android.Manifest
import android.net.Uri
import android.content.Context
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import com.forestry.counter.domain.model.station.DiagnosticPhoto
import java.io.File
import java.util.UUID
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale

/** Copie locale bornée. Aucun accès durable à la photothèque de l’utilisateur. */
internal suspend fun copyRiverPhoto(context: Context, source: Uri): File = withContext(Dispatchers.IO) {
    require(source.scheme == "content")
    val folder = File(requireNotNull(context.getExternalFilesDir(null)), "photos/ripisylve")
    check(folder.isDirectory || folder.mkdirs() || folder.isDirectory)
    val temporary = File.createTempFile("import-", ".tmp", folder)
    try {
        requireNotNull(context.contentResolver.openInputStream(source)).use { input ->
            temporary.outputStream().buffered().use { output ->
                val buffer = ByteArray(32768)
                var total = 0L
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    require(total <= 25L * 1024 * 1024)
                    output.write(buffer,0,n)
                }
            }
        }
        val info = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(temporary.path,info)
        require(info.outWidth > 0 && info.outHeight > 0 && info.outWidth.toLong() * info.outHeight <= 200_000_000L)
        val suffix = when (info.outMimeType) {
            "image/jpeg" -> "jpg"
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/heif", "image/heic" -> "heic"
            "image/avif" -> "avif"
            else -> error("Format d’image non pris en charge")
        }
        val dest = File(folder, "${UUID.randomUUID()}.$suffix")
        check(temporary.renameTo(dest))
        dest
    } finally { if (temporary.exists()) temporary.delete() }
}

@Composable internal fun RipisylveViewModel.Media() {
    val context = LocalContext.current
    fun failed(message: String) {
        notice = message
        pendingImage = null
        imageVisit = null
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) imageVisit = null
        else importImage(uri)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pendingImage
        if (ok && uri != null) addImage(DiagnosticPhoto(uri,type = "Berge"))
        else { pendingImage = null; imageVisit = null }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (!allowed) failed("Accès à l’appareil photo refusé.")
        else if (imageVisit == current.id && accessible && panel == 5) try {
            val dir = File(requireNotNull(context.getExternalFilesDir(null)),"photos/ripisylve").apply { mkdirs() }
            val file = File(dir,"${UUID.randomUUID()}.jpg")
            val uri = FileProvider.getUriForFile(context,"${context.packageName}.fileprovider",file)
            pendingImage = uri.toString()
            camera.launch(uri)
        } catch (_: Exception) { failed("Appareil photo indisponible.") }
    }
    RiverField("note","Observations de terrain",edit.note,text = true,hint = "Repères, espèces à vérifier…") { edit = edit.copy(note = it) }
    StInfo("Photos facultatives","Documentez la rive et les points à vérifier. Les photos importées sont copiées sur cet appareil. Limite de 25 Mo par import.")
    val canAdd = !busy && edit.photos.size < 12
    StPair({
        StButton("Prendre",Icons.Outlined.PhotoCamera,Modifier.fillMaxWidth(),enabled = canAdd) {
            imageVisit = current.id
            try { permission.launch(Manifest.permission.CAMERA) }
            catch (_: Exception) { failed("Appareil photo indisponible.") }
        }
    },{
        StButton("Importer",Icons.Outlined.PhotoLibrary,Modifier.fillMaxWidth(),false,canAdd) {
            imageVisit = current.id
            try { gallery.launch("image/*") }
            catch (_: Exception) { failed("Sélecteur de photos indisponible.") }
        }
    })
    edit.photos.forEachIndexed { index, photo ->
        key(photo.uri) {
            StCard(inset = true) {
                var unreadable by remember { mutableStateOf(false) }
                AsyncImage(photo.uri,"Photo ${index+1}",Modifier.fillMaxWidth().height(160.dp).clip(stationShape),
                    contentScale = ContentScale.Fit,onError = { unreadable = true })
                if (unreadable) StText("Photo indisponible",color = stationInk.red)
                RiverField("legende$index","Légende",photo.legend,text = true) { x ->
                    edit = edit.copy(photos = edit.photos.map { if (it.uri == photo.uri) it.copy(legend = x) else it })
                }
                StButton("Retirer du relevé",Icons.Outlined.Delete,Modifier.fillMaxWidth(),false) {
                    edit = edit.copy(photos = edit.photos.filterNot { it.uri == photo.uri })
                }
            }
        }
    }
}
