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
import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.layout.ContentScale
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.forestry.counter.domain.usecase.florist.FloristDatabase
import java.io.File
import java.util.UUID

@Composable internal fun StationForm.PlantsForm() {
    var search by rememberSaveable { mutableStateOf("") }
    val all = remember { FloristDatabase.species.distinctBy { it.id }.sortedBy { it.taxonomie.nomFrancais.lowercase() } }
    val results = remember(search) {
        all.filter { it.taxonomie.nomFrancais.contains(search.trim(),true) || it.taxonomie.nomScientifique.contains(search.trim(),true) }
    }
    fun add(plant: StationPlant) {
        edit = edit.copy(plants = listOf(plant) + edit.plants)
        search = ""
    }
    StField("taxon","Rechercher une plante",search,numeric = false,hint = "Nom français ou latin") { search = it }
    Column {
        results.take(if (search.isBlank()) 3 else 8).forEach { item ->
            val t = item.taxonomie
            Row(Modifier.fillMaxWidth().clickable { add(StationPlant(item.id,t.nomFrancais,t.nomScientifique)) }
                .heightIn(min = 56.dp).padding(horizontal = 4.dp),verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    StText(t.nomFrancais,15,true)
                    StText(t.nomScientifique,color = stationInk.muted)
                }
                Icon(Icons.Outlined.Add,"Ajouter ${t.nomFrancais}",Modifier.size(20.dp),tint = stationInk.brand)
            }
            HorizontalDivider(color = stationInk.line)
        }
    }
    if (search.isNotBlank() && results.none { it.taxonomie.nomFrancais.equals(search.trim(),true) ||
            it.taxonomie.nomScientifique.equals(search.trim(),true) }) StButton("Saisir « ${search.trim()} » hors liste",Icons.Outlined.Add,Modifier.fillMaxWidth(),false) {
        add(StationPlant("manuel:"+search.trim().lowercase(),search.trim(),""))
    }
    edit.plants.forEachIndexed { index,plant ->
        fun update(next: StationPlant?) {
            val list = edit.plants.toMutableList()
            if (next == null) list.removeAt(index) else list[index] = next
            edit = edit.copy(plants = list)
        }
        StCard(plant.name,true) {
            if (plant.latin.isNotEmpty()) StText(plant.latin,color = stationInk.muted)
            StPair({
                StDrop("Strate",plant.layer,listOf("Muscinale","Herbacée","Arbustive","Arborée"),false) { update(plant.copy(layer = it)) }
            },{
                StDrop("Détermination",plant.certainty,listOf("À vérifier","Probable","Confirmée"),false) { update(plant.copy(certainty = it)) }
            })
            StPair({ StField("taux_$index","Recouvrement (%)",plant.cover) { update(plant.copy(cover = it)) } },
                { StButton("Retirer",Icons.Outlined.Delete,Modifier.fillMaxWidth().padding(top = 23.dp),false) { update(null) } })
        }
    }
    StHelp("Quand et comment relever ?","Privilégie la saison de végétation. Examine le port, les feuilles, les fleurs ou les fruits à plusieurs endroits de la zone. Confirme seulement les déterminations sûres. Les mentions incertaines restent séparées.")
    StText("Les strates peuvent se superposer. La somme des recouvrements ne définit pas la station.",color = stationInk.muted)
}

@Composable internal fun StationForm.MediaForm() {
    val context = LocalContext.current
    var pending by rememberSaveable { mutableStateOf("") }
    fun add(uri: Uri) {
        if (edit.photos.any { it.uri == uri.toString() }) {
            notice = "Cette photo est déjà dans le relevé."
            return
        }
        edit = edit.copy(photos = edit.photos + DiagnosticPhoto(uri.toString()))
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) try {
            context.contentResolver.takePersistableUriPermission(uri,android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            add(uri)
        } catch (_: Exception) { notice = "Accès durable impossible. Sélectionne une image locale." }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok && pending.isNotBlank()) add(Uri.parse(pending))
        pending = ""
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (!allowed) notice = "Accès à l’appareil photo refusé."
        else try {
            val dir = File(requireNotNull(context.getExternalFilesDir(null)),"photos/station").apply { mkdirs() }
            val file = File(dir,"${UUID.randomUUID()}.jpg")
            val uri = FileProvider.getUriForFile(context,"${context.packageName}.fileprovider",file)
            pending = uri.toString()
            camera.launch(uri)
        } catch (_: Exception) { notice = "Appareil photo indisponible." }
    }
    StInfo("Deux photos pour le dossier","Par exemple, une vue du peuplement et une coupe du sol avec une échelle. Cette exigence de dossier ne détermine pas le type de station.")
    StPair({ StButton("Prendre",Icons.Outlined.PhotoCamera,Modifier.fillMaxWidth()) { permission.launch(Manifest.permission.CAMERA) } },
        { StButton("Importer",Icons.Outlined.PhotoLibrary,Modifier.fillMaxWidth(),false) { gallery.launch(arrayOf("image/*")) } })
    edit.photos.forEachIndexed { i,photo ->
        fun update(next: DiagnosticPhoto?) {
            val photos = edit.photos.toMutableList()
            if (next == null) photos.removeAt(i) else photos[i] = next
            edit = edit.copy(photos = photos)
        }
        StCard(inset = true) {
            AsyncImage(photo.uri,"Photo ${i+1}",Modifier.fillMaxWidth().height(160.dp).clip(stationShape),contentScale = ContentScale.Crop)
            StDrop("Sujet",photo.type,listOf("Général","Paysage","Sol","Humus","Eau","Flore","Point dur"),false) { update(photo.copy(type = it)) }
            StField("legende$i","Légende",photo.legend,numeric = false) { update(photo.copy(legend = it)) }
            StButton("Retirer du relevé",Icons.Outlined.Delete,Modifier.fillMaxWidth(),false) { update(null) }
        }
    }
    StField("notes","Notes de terrain",edit.notes,numeric = false,hint = "État du peuplement, particularités…",multi = true) {
        edit = edit.copy(notes = it)
    }
}
