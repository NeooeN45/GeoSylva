package com.forestry.counter.presentation.screens.forestry

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.forestry.counter.R
import com.forestry.counter.data.repository.DeperisRepository
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Un nom interne aléatoire sous field_capture, jamais un chemin fourni par la caméra. */
internal fun crownFile(cache: File, id: String): File {
    require(UUID.fromString(id).toString() == id)
    return File(cache, "field_capture/deperis-$id.jpg")
}

internal suspend fun readCrown(file: File): ByteArray = withContext(Dispatchers.IO) {
    require(file.isFile && file.length() in 4L..DeperisRepository.MAX_CROWN_BYTES.toLong())
    val info = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, info)
    require(info.outMimeType == "image/jpeg" && info.outWidth in 1..16000 && info.outHeight in 1..16000)
    val bytes = ByteArray(file.length().toInt())
    java.io.DataInputStream(file.inputStream()).use {
        it.readFully(bytes)
        require(it.read() == -1)
    }
    bytes
}

@Composable
internal fun CrownImage(model: Any, modifier: Modifier, scale: ContentScale = ContentScale.Crop) {
    val context = LocalContext.current
    val request = remember(model, context) {
        ImageRequest.Builder(context).data(model).memoryCachePolicy(CachePolicy.DISABLED)
            .diskCachePolicy(CachePolicy.DISABLED).build()
    }
    AsyncImage(request, stringResource(R.string.dep_photo), modifier, contentScale = scale)
}

@Composable
internal fun DeperisPhoto(photo: String?, count: Int, enabled: Boolean, setPhoto: (String?) -> Unit) {
    val context = LocalContext.current
    val cache = context.cacheDir
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    var failure by remember { mutableStateOf(false) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val id = pending
        pending = null
        if (id != null) {
            val file = crownFile(cache, id)
            if (success && file.length() in 4L..DeperisRepository.MAX_CROWN_BYTES.toLong()) {
                photo?.let { crownFile(cache, it).delete() }
                setPhoto(id)
                failure = false
            } else {
                file.delete()
                failure = success
            }
        }
    }
    fun capture() {
        val id = UUID.randomUUID().toString()
        val file = crownFile(cache, id)
        try {
            file.parentFile?.mkdirs()
            check(file.createNewFile())
            pending = id
            camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file))
        } catch (_: Exception) {
            file.delete()
            pending = null
            failure = true
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) capture() else failure = true
    }
    val take = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
            capture() else permission.launch(Manifest.permission.CAMERA)
    }
    val shape = RoundedCornerShape(22.dp)
    val active = enabled && pending == null
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape = shape, color = colors.primaryContainer) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val height = if (photo == null) 158.dp else (maxWidth * 0.61f).coerceIn(175.dp, 265.dp)
            Box(Modifier.fillMaxWidth().height(height)) {
                if (photo != null) CrownImage(crownFile(cache, photo), Modifier.fillMaxSize())
                else TextButton(onClick = take, enabled = active, modifier = Modifier.fillMaxSize()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Outlined.AddAPhoto, null, Modifier.size(32.dp))
                        Text(stringResource(R.string.dep_take), fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.dep_optional), style = MaterialTheme.typography.bodySmall)
                    }
                }
                Surface(Modifier.padding(12.dp).align(Alignment.TopStart), color = colors.surface,
                    shape = RoundedCornerShape(14.dp)) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Check, null, Modifier.size(19.dp), tint = colors.primary)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(if (count == 1) R.string.dep_one else R.string.dep_count, count),
                            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                }
                if (photo != null) {
                    FilledTonalIconButton(onClick = { crownFile(cache, photo).delete(); setPhoto(null) }, enabled = active,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = colors.surface),
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(48.dp)) {
                        Icon(Icons.Outlined.Close, stringResource(R.string.field_photo_remove))
                    }
                    FilledTonalIconButton(onClick = take, enabled = active,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = colors.surface),
                        modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp).size(48.dp), shape = CircleShape) {
                        Icon(Icons.Outlined.PhotoCamera, stringResource(R.string.dep_take))
                    }
                }
            }
        }
    }
    if (failure) Text(stringResource(R.string.dep_no_photo), color = colors.error)
}
