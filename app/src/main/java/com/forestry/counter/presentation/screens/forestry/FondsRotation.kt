package com.forestry.counter.presentation.screens.forestry

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.forestry.counter.data.packs.LieuDuPack
import com.forestry.counter.domain.model.pack.GeoPackDescriptor

/** Repère public du pack. Ne jamais le rattacher à une autre édition lors d'une rotation. */
internal data class LieuSurCarte(
    val lieu: LieuDuPack, val id: String, val version: String, val empreinte: String?,
) {
    fun retrouver(pack: GeoPackDescriptor?): LieuDuPack? = lieu.takeIf {
        pack != null && id == pack.id && version == pack.version &&
            !empreinte.isNullOrEmpty() && empreinte == pack.checksum
    }
}

/** En mémoire vive uniquement. Aucun dossier, accès, écran ou fond de carte natif n'est conservé. */
internal data class RepriseFonds(
    val generation: Long, val fonds: SessionFonds, val droits: Long? = null,
    val requete: String = "", val filtre: ZoneFilter = ZoneFilter.ALL,
    val foret: String? = null, val cible: String? = null,
)

internal class RotationFonds : ViewModel() {
    private var attente: RepriseFonds? = null
    var mode by mutableStateOf<CarteMode?>(null)
        private set
    var ouverture by mutableStateOf<OuvertureParcelle?>(null)
        private set
    var choisirZone by mutableStateOf(false)
        private set

    fun changerMode(nouveau: CarteMode?) {
        if (mode != nouveau || nouveau == null) attente = null
        ouverture = null
        choisirZone = false
        mode = nouveau
    }

    fun ouvrirParcelle(demande: OuvertureParcelle) {
        changerMode(CarteMode.MAPS)
        ouverture = demande
    }

    fun suivreParcelle(cible: OuvertureParcelle) {
        if (mode == CarteMode.MAPS) ouverture = cible
    }

    fun localiser() {
        changerMode(CarteMode.RECHERCHE)
        choisirZone = true
    }

    fun quitter(rotation: Boolean, reprise: () -> RepriseFonds) {
        attente = if (rotation) reprise() else null
    }

    fun reprendre(generation: Long, libre: Boolean, droits: Long? = null): RepriseFonds? {
        val retour = attente
        attente = null
        return retour?.takeIf {
            it.generation == generation && it.fonds.libre == libre && it.droits == droits
        }
    }
}

private tailrec fun Context.hoteCarte(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> if (baseContext !== this) baseContext.hoteCarte() else null
    else -> null
}

@Composable
internal fun auChangementDeFenetre(memoire: RotationFonds, cle: Any, garder: () -> RepriseFonds) {
    val activite = LocalContext.current.hoteCarte()
    val reprendre by rememberUpdatedState(garder)
    DisposableEffect(activite,memoire,cle) {
        onDispose { memoire.quitter(activite?.isChangingConfigurations == true,reprendre) }
    }
}

@Composable
internal fun fondsLibres(generation: Long): SessionFonds {
    val memoire = viewModel<RotationFonds>()
    val session = remember(generation,memoire) {
        memoire.reprendre(generation,true)?.fonds ?: SessionFonds(libre = true)
    }
    auChangementDeFenetre(memoire,session) { RepriseFonds(generation,session) }
    return session
}
