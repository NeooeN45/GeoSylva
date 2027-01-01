package com.forestry.counter.presentation.screens.forestry

import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.data.sync.hierarchy.BusinessReadAccess.AccessSnapshot
import com.forestry.counter.domain.model.pack.GeoPackDescriptor
import com.forestry.counter.domain.usecase.pack.PackManager
import com.forestry.counter.domain.usecase.pack.departmentFile
import com.forestry.counter.presentation.screens.forestry.cartes.AtlasCatalog
import com.forestry.counter.presentation.screens.forestry.cartes.AtlasTarget
import com.forestry.counter.presentation.screens.forestry.cartes.rememberAtlasCatalog
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.IOException

/** Ce raccourci ne donne aucun droit. La carte résout à nouveau la cible dans son propre catalogue. */
internal data class OuvertureParcelle(val id: String, val session: Long, val droits: Long) {
    fun resoudre(cibles: List<AtlasTarget>, generation: Long, epoch: Long): AtlasTarget? =
        if (generation != session || epoch != droits) null
        else cibles.singleOrNull { it.item.id == id }
}

internal data class ApercuMenu(val parcelle: AtlasTarget, val consultee: Boolean)
private data class DerniereLecture(val id: String?)

internal fun AtlasCatalog.apercuMenu(dernierId: String?): ApercuMenu? {
    val connue = targets.firstOrNull { it.item.id == dernierId }
    return ApercuMenu(connue ?: targets.firstOrNull() ?: return null, connue != null)
}

internal fun departementsMenu(actifs: List<GeoPackDescriptor>): List<String> =
    actifs.filter { it.departmentFile() }.distinctBy { it.territoryId }.map { it.name }.sorted()

internal suspend fun ForestryCounterApplication.noterParcelleCarte(droits: AccessSnapshot, id: String) {
    if (!businessReadAccess.canReadParcelle(id, droits)) return
    try {
        userPreferences.memoriserParcelleCarte(droits.accountId, id)
    } catch (_: IOException) {
        // La carte reste utilisable même si la préférence n’a pas pu être enregistrée.
    }
}

@Composable
internal fun CarteModeSelectorScreen(
    app: ForestryCounterApplication, onSelectMode: (CarteMode) -> Unit, onPacks: () -> Unit,
    onResume: (OuvertureParcelle) -> Unit, onLocate: () -> Unit, modifier: androidx.compose.ui.Modifier,
) {
    val packs by remember(app) { PackManager.getInstance(app).packState }.collectAsStateWithLifecycle()
    val departements = remember(packs.activePacks) { departementsMenu(packs.activePacks) }
    val catalogue = rememberAtlasCatalog(app)
    val droits = catalogue?.access
    val acces = app.businessReadAccess
    val coroutine = rememberCoroutineScope()
    var erreur by remember(droits) { mutableStateOf(false) }
    var enCours by remember(droits) { mutableStateOf(false) }
    val actuel by rememberUpdatedState(catalogue)
    val lecture = if (catalogue != null && droits != null && acces.isCurrent(droits)) {
        key(droits) {
            val preference = remember {
                app.userPreferences.derniereParcelleCarte(droits.accountId).catch {
                    if (it is IOException) emit(null) else throw it
                }.map(::DerniereLecture)
            }
            val resultat by preference.collectAsStateWithLifecycle(initialValue = null)
            resultat
        }
    } else null
    val apercu = remember(catalogue, lecture) { lecture?.let { catalogue?.apercuMenu(it.id) } }
    val cibleActuelle by rememberUpdatedState(apercu)

    MenuCartes(onSelectMode, onPacks, onLocate, onResume = {
        val id = apercu?.parcelle?.item?.id
        if (droits != null && id != null && !enCours) {
            enCours = true
            coroutine.launch {
                try {
                    if (acces.revalidateSources(droits, emptySet(), setOf(id)) &&
                        actuel === catalogue && apercu === cibleActuelle) {
                        onResume(OuvertureParcelle(id, droits.sessionGeneration, droits.ownershipEpoch))
                    } else erreur = true
                } finally { enCours = false }
            }
        }
    }, modifier, apercu, departements, chargement = lecture == null, erreur = erreur)
}
