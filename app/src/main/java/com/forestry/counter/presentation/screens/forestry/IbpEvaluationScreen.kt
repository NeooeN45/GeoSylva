package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.domain.model.*
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.data.sync.hierarchy.BusinessReadAccess
import com.forestry.counter.domain.usecase.export.IbpPdfExporter
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Brouillon limité à l’entrée de navigation et à la session qui l’a ouverte. */
internal class VisiteIbp : ViewModel() {
    var initial by mutableStateOf<IbpEvaluation?>(null)
    var saisie by mutableStateOf<IbpEvaluation?>(null)
    var lieu by mutableStateOf<LieuIbp?>(null)
    var droits by mutableStateOf<BusinessReadAccess.AccessSnapshot?>(null)
    var version by mutableStateOf<Long?>(null)
    var erreur by mutableStateOf(false)
    var export by mutableStateOf<IbpEvaluation?>(null)
}

private fun nouvelleVisite(app: ForestryCounterApplication, pid: String, plot: String): IbpEvaluation {
    val maintenant = System.currentTimeMillis()
    val gps = runCatching {
        val precis = ContextCompat.checkSelfPermission(app,Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val large = ContextCompat.checkSelfPermission(app,Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!precis && !large) return@runCatching null
        val lm = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        listOfNotNull(if (precis) lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) else null,
            lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)).maxByOrNull { it.time }
            ?.takeIf { maintenant - it.time in 0L..300000L }
    }.getOrNull()
    return IbpEvaluation(UUID.randomUUID().toString(),plot,pid,maintenant,maintenant,maintenant,
        answers = IbpZone().reponses(),latitude = gps?.latitude,longitude = gps?.longitude)
}

private fun libelleIbp(valeur: String?, prefixe: String): String {
    val texte = valeur.orEmpty().trim()
    return when {
        texte.isBlank() -> prefixe
        texte.all(Char::isDigit) -> "$prefixe $texte"
        else -> texte
    }
}

@Composable
fun IbpEvaluationScreen(
    app: ForestryCounterApplication, parcelleId: String, placetteId: String, evaluationId: String?,
    onNavigateBack: () -> Unit, historique: () -> Unit, nouveau: () -> Unit
) {
    val etat: VisiteIbp = viewModel()
    val acces = app.businessReadAccess
    val repo = app.ibpRepository
    LaunchedEffect(etat) {
        if (etat.saisie != null) return@LaunchedEffect
        try {
            val droits = acces.capture()
            check(acces.canReadParcelle(parcelleId,droits))
            val parcelle = requireNotNull(app.parcelleRepository.getParcelleById(parcelleId).first())
            val plots = app.placetteRepository.getPlacettesByParcelle(parcelleId).first()
            val plot = plots.first { it.id == placetteId && it.parcelleId == parcelleId }
            val foret = (parcelle.foretId ?: parcelle.forestId)?.let { app.foretRepository.getById(it)?.nom }
                ?.removePrefix("Forêt domaniale de ")?.removePrefix("Forêt de ")
            val noms = plots.associate { it.id to libelleIbp(it.name,"Placette") }
            val secteur = listOfNotNull(foret,libelleIbp(parcelle.name,"Parcelle")).joinToString("  ·  ")
            val saisie = if (evaluationId == null) nouvelleVisite(app,parcelleId,placetteId) else
                requireNotNull(repo.getById(evaluationId).first()).also {
                    check(it.placetteId == placetteId && it.parcelleId == parcelleId)
                    etat.version = it.updatedAt
                }
            check(acces.revalidate(droits))
            etat.lieu = LieuIbp(secteur,noms.getValue(plot.id),plot.surfaceM2,noms)
            etat.droits = droits
            etat.initial = saisie
            etat.saisie = saisie
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { etat.erreur = true }
    }
    val droits = etat.droits
    val visible = remember(droits) {
        if (droits == null) flowOf(false) else acces.observe(flowOf(true),false) { _,actuel ->
            acces.isCurrent(droits) && acces.canReadParcelle(parcelleId,actuel)
        }
    }
    val autorise = key(visible) { visible.collectAsStateWithLifecycle(initialValue = null).value }
    ForestStyles {
        when {
            etat.erreur || (droits != null && (!acces.isCurrent(droits) || autorise == false)) -> {
                Column(Modifier.fillMaxSize().background(inkSet.page).safeDrawingPadding().padding(20.dp),
                    verticalArrangement = Arrangement.Center) {
                    IbpInfo("Relevé inaccessible. Rouvrez la parcelle dans la session d’origine.",true)
                    ForestButton("Retour",action = onNavigateBack)
                }
            }
            droits == null || autorise != true -> Box(Modifier.fillMaxSize(),contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            else -> VisiteIbpContenu(app,etat,droits,onNavigateBack,historique,nouveau)
        }
    }
}

@Composable
private fun VisiteIbpContenu(
    app: ForestryCounterApplication, etat: VisiteIbp, droits: BusinessReadAccess.AccessSnapshot,
    retour: () -> Unit, historique: () -> Unit, nouveau: () -> Unit
) {
    val releve = requireNotNull(etat.saisie)
    val lieu = requireNotNull(etat.lieu)
    val zone = releve.answers.zone
    val acces = app.businessReadAccess
    val repo = app.ibpRepository
    val contexte = LocalContext.current
    val navigateur = LocalUriHandler.current
    val portee = rememberCoroutineScope()
    var menu by rememberSaveable { mutableStateOf("") }
    var filtre by rememberSaveable { mutableIntStateOf(0) }
    var onglet by rememberSaveable { mutableIntStateOf(0) }
    var occupe by remember { mutableStateOf(false) }
    val modifie = releve != etat.initial
    fun fermer() { menu = "" }
    fun ouvrir(s: String) { if (!occupe) menu = s }
    fun sortir() {
        if (!occupe) { if (modifie) ouvrir("quitter") else retour() }
    }
    fun message(s: String) { Toast.makeText(contexte,s,Toast.LENGTH_SHORT).show() }
    fun agir(erreur: String, bloc: suspend () -> Unit) {
        if (occupe) return
        occupe = true
        portee.launch {
            try {
                check(acces.revalidate(droits))
                bloc()
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { message(erreur) }
            finally { occupe = false }
        }
    }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val copie = etat.export
        etat.export = null
        if (uri != null && copie != null && copie.isComplete) agir("Export du relevé impossible.") {
            withContext(Dispatchers.IO) {
                val flux = java.io.ByteArrayOutputStream()
                IbpPdfExporter.export(contexte,copie,flux,lieu.placette)
                check(acces.revalidate(droits))
                requireNotNull(contexte.contentResolver.openOutputStream(uri,"wt")).use { flux.writeTo(it) }
            }
            message("PDF enregistré")
        }
    }
    fun enregistrer(quitter: Boolean = false) {
        if (zone == null) return
        fermer()
        agir("Échec de l’enregistrement. Vérifiez la session et la version du relevé.") {
            val copie = releve.copy(updatedAt = maxOf(System.currentTimeMillis(),releve.updatedAt + 1))
            repo.saveChecked(copie,etat.version) { acces.isCurrent(droits) }
            etat.version = copie.updatedAt
            etat.saisie = copie
            etat.initial = copie
            if (quitter) retour()
            else if (copie.isComplete || zone.pretPourGroupe) menu = "bilan"
            else message("Brouillon enregistré")
        }
    }
    BackHandler { if (menu.isNotEmpty()) fermer() else sortir() }
    IbpTerrain(releve,lieu,onglet,filtre,occupe,modifie || etat.version == null,
        choisir = { if (it < 0) filtre = 0 else onglet = it },ouvrir = ::ouvrir,retour = ::sortir,sauver = { enregistrer() })
    key(menu) {
        when (menu) {
            "reglages" -> ParametresIbp(releve,lieu,::fermer) { etat.saisie = it; fermer() }
            "filtre" -> FiltresIbp(filtre,::fermer) { filtre = it; fermer() }
            "bilan" -> {
                val source = remember { repo.getByParcelle(releve.parcelleId) }
                val autres by source.collectAsStateWithLifecycle(initialValue = emptyList())
                BilanIbp(releve,lieu,autres,::fermer,::ouvrir) {
                    etat.export = releve
                    pdf.launch("IBP-${dateIbp(releve.observationDate,"yyyyMMdd")}.pdf")
                }
            }
            "menu","options" -> IbpVolet("Relevé IBP",lieu.placette,::fermer,Icons.Outlined.Apps) {
                ForestRow("Bilan du relevé",if (releve.isComplete) "Résultats et export PDF" else "Consulter les observations",Icons.Outlined.Assessment) { ouvrir("bilan") }
                if (zone != null) ForestRow("Notes de terrain",releve.globalNote.ifBlank { "Ajouter une observation" },Icons.Outlined.Edit) { ouvrir("notes") }
                ForestRow("Historique",lieu.placette,Icons.Outlined.History,inkSet.blue) { fermer(); historique() }
                if (etat.version != null) {
                    ForestRow("Nouveau relevé","Conserver cette visite",Icons.Outlined.Add) { fermer(); nouveau() }
                    ForestRow("Supprimer le relevé",dateIbp(releve.observationDate),Icons.Outlined.Delete,inkSet.red) { ouvrir("supprimer") }
                }
            }
            "notes" -> {
                var texte by rememberSaveable { mutableStateOf(releve.globalNote) }
                IbpVolet("Notes de terrain",lieu.placette,::fermer,Icons.Outlined.Edit,validation = "Appliquer",
                    valider = { etat.saisie = releve.copy(globalNote = texte.trim()); fermer() }) {
                    IbpChamp(texte,"Observations, limites de prospection…",lignes = 7) { texte = it }
                }
            }
            "guide" -> IbpVolet("Guide v3.2","IBP France · CNPF",::fermer,Icons.Outlined.MenuBook) {
                IbpInfo("A à G décrivent le peuplement sur 35 points. H à J décrivent le contexte sur 15 points. Interprétez les deux résultats séparément.")
                IbpTexte("Le calcul tient compte des surfaces prospectées. En systématique, regroupez les placettes du même peuplement avant d’interpréter les résultats.")
                IbpTexte("Pour les essences à faible croissance, utilisez les diamètres du cas 2. Vérifiez les listes régionales et les définitions détaillées sur la fiche.")
                fun consulter(lien: String) {
                    runCatching { navigateur.openUri(lien) }.onFailure { message("Aucun lecteur disponible pour ce document.") }
                }
                ForestRow("Fiche officielle IBP France","CNPF · 2 février 2026 · PDF en ligne",Icons.Outlined.OpenInNew) { consulter(IbpCnpf.FICHE) }
                ForestRow("Méthodes de relevé","CNPF · 9 septembre 2025 · PDF en ligne",Icons.Outlined.OpenInNew) { consulter(IbpCnpf.METHODES) }
            }
            "supprimer" -> IbpVolet("Supprimer le relevé ?",lieu.placette,::fermer,Icons.Outlined.Delete) {
                IbpInfo("La visite du ${dateIbp(releve.observationDate)} sera définitivement supprimée.",true)
                ForestButton("Supprimer le relevé",Modifier.fillMaxWidth(),danger = true) {
                    fermer()
                    agir("La suppression a échoué.") { repo.deleteChecked(requireNotNull(etat.initial)) { acces.isCurrent(droits) }; retour() }
                }
                ForestButton("Annuler",Modifier.fillMaxWidth(),secondary = true,action = ::fermer)
            }
            "quitter" -> IbpVolet("Conserver les modifications ?",lieu.placette,::fermer,Icons.Outlined.Save) {
                ForestButton("Enregistrer et quitter",Modifier.fillMaxWidth()) { enregistrer(true) }
                ForestButton("Quitter sans enregistrer",Modifier.fillMaxWidth(),plain = true,action = retour)
            }
            in lettresIbp -> if (zone != null) IbpFacteur(lettresIbp.indexOf(menu),lieu.placette,zone,::fermer) { observation ->
                val valeurs = if (observation == null) zone.mesures - menu else zone.mesures + (menu to observation)
                etat.saisie = releve.copy(answers = zone.copy(mesures = valeurs).reponses())
                fermer()
            }
        }
    }
}
