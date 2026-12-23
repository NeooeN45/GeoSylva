package com.forestry.counter.presentation.screens.forestry

import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.data.packs.*
import com.forestry.counter.domain.location.MapSourcePolicy
import com.forestry.counter.domain.location.OfflineTileManager
import com.forestry.counter.domain.location.ParcelBounds
import com.forestry.counter.domain.location.ParcelGeometry
import com.forestry.counter.domain.model.pack.GeoPackDescriptor
import com.forestry.counter.domain.usecase.pack.PackManager
import com.forestry.counter.presentation.screens.forestry.cartes.window
import com.quintessences.geosylva.cartography.mapbox.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.map

internal enum class PanneauFonds { FONDS, COUCHES, DETAIL, LEGENDE, LIEUX }
internal enum class FiltreFonds(val nom: String) {
    TOUT("Tout"), ACTIVES("Actives"), FONCIER("Foncier"), FORET("Forêt"), TERRAIN("Terrain")
}

/** Les anciens fonds téléchargés ne font pas partie du pack départemental. */
@Composable
internal fun DonneesFonds.styleAffiche(nuit: Boolean, gestion: OfflineTileManager, reprise: Int,
                                      disponible: Boolean? = null, echec: () -> Unit): MapboxStyleSpec {
    if (!session.historique) return style(nuit)
    val avertir by rememberUpdatedState(echec)
    val tuiles by key(session,gestion,reprise,disponible) {
        produceState<String?>(null) {
            val resultat = try {
                withContext(Dispatchers.IO) {
                    if (disponible != false && gestion.hasOfflineTiles()) gestion.buildOfflineStyle() else null
                }
            } catch (annulation: CancellationException) { throw annulation }
            catch (_: Exception) { null }
            ensureActive()
            if (resultat == null && session.historique) {
                session.echecLocal()
                avertir()
            } else value = resultat
        }
    }
    return style(nuit,tuiles)
}

/** Durée de vie du parcours. Le signet ne contient ni coordonnée, ni dossier, ni objet métier. */
@Stable
internal class SessionFonds(val libre: Boolean) {
    var choix by mutableStateOf(ChoixFonds.initial(libre))
    var signet by mutableStateOf<ChoixFonds?>(null)
    var incident by mutableStateOf(false)
    var panneau by mutableStateOf<PanneauFonds?>(null)
    var precedent by mutableStateOf(PanneauFonds.FONDS)
    var origineLegende by mutableStateOf<PanneauFonds?>(null)
    var cle by mutableStateOf("")
    var filtre by mutableStateOf(FiltreFonds.TOUT)
    var requete by mutableStateOf("")
    var lieuRecherche by mutableStateOf("")
    var repereDeRotation: LieuSurCarte? = null
    var historique: Boolean
        get() = choix.tuilesLocales
        set(valeur) { choix = choix.copy(tuilesLocales = valeur) }
    var relance by mutableIntStateOf(0)
    val etat get() = EtatFond(choix.fond, incident)

    fun choisir(fond: FondCarte) {
        choix = choix.copy(fond = fond, tuilesLocales = false)
        incident = false
    }

    fun afficher(page: PanneauFonds?, couche: String = "") {
        if (page == PanneauFonds.DETAIL) {
            precedent = panneau ?: PanneauFonds.FONDS
            cle = couche
        }
        if (page == PanneauFonds.LEGENDE) origineLegende = panneau
        if (page == PanneauFonds.FONDS || page == null) {
            filtre = FiltreFonds.TOUT
            requete = ""
        }
        panneau = page
    }

    fun retour() {
        panneau = when (panneau) {
            PanneauFonds.DETAIL -> precedent
            PanneauFonds.LEGENDE -> origineLegende
            PanneauFonds.COUCHES -> PanneauFonds.FONDS
            else -> null
        }
    }

    fun rappeler(autorisees: Set<String>) {
        val sauvegarde = signet ?: return
        choix = sauvegarde.filtrer(autorisees).pourSignet()
        incident = false
    }

    /** Un profil en cours de lecture ne donne aucun droit et ne vaut pas révocation. */
    fun verifierProfil(habilitation: Boolean?) {
        if (habilitation != false) return
        val publiques = atlasKeys - "onf_parcels"
        choix = choix.filtrer(publiques)
        signet = signet?.filtrer(publiques)
    }

    fun echecLocal() {
        if (historique) choisir(FondCarte.NEUTRE)
    }
}

@Stable
internal class DonneesFonds(
    val session: SessionFonds,
    val pack: GeoPackDescriptor?,
    val onf: Boolean,
    val enLigne: Boolean,
    val donnees: CacheFonds,
) {
    val emprise = EmpriseCarte()
    val departement = pack?.name?.removePrefix("Cartographie forestière — ")
    val autorisees = pack?.forestryLayerCounts?.filter { (k,n) -> n > 0 && canReadAtlasLayer(k,onf) }
        ?.keys.orEmpty()
    val choix get() = session.choix.filtrer(autorisees)
    val couches get() = donnees.couches
    val terrainPossible get() = autorisees.containsAll(sourcesTerrain) && !donnees.tropLoin &&
        !donnees.erreur && donnees.couverture != CouvertureDuPack.HORS_ZONE &&
        donnees.couches["vegetation"]?.failed != true && donnees.couches["routes"]?.failed != true &&
        donnees.couches[COURBES_TERRAIN]?.failed != true
    val fond get() = if (session.historique) FondCarte.NEUTRE else session.etat.affiche(enLigne, terrainPossible)
    val titreFond get() = if (session.historique) "Fond local" else fond.titre(session.libre)
    val repli get() = !session.historique && fond != session.choix.fond
    val contrasteFort get() = fond.distant || session.historique
    val disponibles get() = autorisees.filterTo(linkedSetOf()) { k ->
        !donnees.tropLoin && !donnees.erreur && donnees.couverture != CouvertureDuPack.HORS_ZONE &&
            couches[k]?.let { !it.failed && it.items.isNotEmpty() } == true
    }
    val actives get() = choix.couches.active.intersect(disponibles)
    val visibles get() = choix.couches.visible.intersect(disponibles)
    val afficherOeil get() = actives.isNotEmpty() || (choix.couches.preview && choix.couches.active.isNotEmpty())

    fun statut(source: FondCarte, statut: MapRenderStatus, erreurCouches: Boolean) {
        if (session.historique || !enLigne || source != fond || !statut.panneDeFond(erreurCouches)) return
        session.incident = session.etat.echouer(source).echec
    }

    // Un signet local reste local pendant la lecture du cache ou si celui-ci disparaît.
    fun style(nuit: Boolean, tuiles: String? = null): MapboxStyleSpec = when {
        !session.historique -> styleDuFond(nuit)
        tuiles == null -> searchMapStyle(true,nuit)
        else -> MapboxStyleSpec(MapSourcePolicy.LOCAL_LAYER_KEY,tuiles,demSourceUrl = null,backgroundIsDark = false)
    }

    private fun styleDuFond(nuit: Boolean): MapboxStyleSpec = when (fond) {
        FondCarte.SATELLITE -> MapboxStyles.Satellite
        FondCarte.ORTHO -> MAP_LAYERS.firstOrNull { it.key == "ORTHO_IGN" }?.let {
            MapboxStyleSpec(it.key, it.styleJson, demSourceUrl = null, isPhotographic = true)
        } ?: searchMapStyle(true, nuit)
        FondCarte.NEUTRE -> searchMapStyle(true, nuit)
        FondCarte.TERRAIN -> {
            val couleur = if (nuit) "#1E3229" else "#F3EED9"
            val fondLocal = """{"version":8,"sources":{},"layers":[{"id":"terrain","type":"background","paint":{"background-color":"$couleur"}}]}"""
            MapboxStyleSpec("terrain-du-pack", fondLocal, demSourceUrl = null, backgroundIsDark = nuit)
        }
    }
}

@Stable
internal class CacheFonds {
    var couches by mutableStateOf<Map<String, AtlasLayer>>(emptyMap())
    var couverture by mutableStateOf<CouvertureDuPack?>(null)
    var tropLoin by mutableStateOf(true)
    var lecture by mutableStateOf(false)
    var dessinPartiel by mutableStateOf(false)
    var erreur by mutableStateOf(false)
    var fenetre: ParcelBounds? = null
    var index by mutableStateOf<IndexDesLieux?>(null)
    var lieux by mutableStateOf<List<LieuDuPack>>(emptyList())
    // Un repère appartient à cette version du pack et à la session qui l’a lue.
    var repere by mutableStateOf<LieuDuPack?>(null)
    var indexation by mutableStateOf(false)
    var rechercheEnCours by mutableStateOf(false)
    var rechercheEnErreur by mutableStateOf(false)

    /** À la limite départementale, la couverture dépend du centre exact de la vue. */
    fun reutilisable(zone: ParcelBounds, visible: ParcelBounds): ParcelBounds? = fenetre?.takeIf {
        zone == it || (couverture == CouvertureDuPack.COMPLETE &&
            visible.west >= it.west && visible.east <= it.east && visible.south >= it.south &&
            visible.north <= it.north && it.east - it.west < 1.65 * (visible.east - visible.west))
    }

    fun vider() {
        couches = emptyMap()
        couverture = null
        fenetre = null
        erreur = false
    }
}

@Composable
internal fun utiliserFonds(
    app: ForestryCounterApplication, session: SessionFonds, enLigne: Boolean, vue: MapViewport?,
): DonneesFonds {
    val gestion = remember(app) { PackManager.getInstance(app) }
    val packs by gestion.packState.collectAsStateWithLifecycle()
    val generation by app.identityRepository.sessionGeneration.collectAsStateWithLifecycle()
    val habilitation by key(generation) {
        remember(app) { app.userPreferences.userProfession.map { it == "forestier_onf" } }
            .collectAsStateWithLifecycle<Boolean?>(initialValue = null)
    }
    val pack = packs.activePacks.singleOrNull { it.contentKind == OfflineForestryLayerStore.CONTENT_KIND &&
        it.forestryLayerCounts.keys.containsAll(atlasKeys) }
    val magasin = remember(app) { OfflineForestryLayerStore(app) }
    val onf = habilitation == true
    val cache = remember(session, pack, generation, onf) { CacheFonds() }
    if (session.libre && pack != null && habilitation != null) {
        DisposableEffect(cache) {
            cache.repere = session.repereDeRotation?.retrouver(pack)
            session.repereDeRotation = null
            onDispose {
                session.repereDeRotation = cache.repere?.let { LieuSurCarte(it,pack.id,pack.version,pack.checksum) }
            }
        }
    }
    val carte = remember(cache, enLigne) { DonneesFonds(session, pack, onf, enLigne, cache) }
    LaunchedEffect(session, habilitation) { session.verifierProfil(habilitation) }
    if (pack != null) {
        LireExtrait(carte, magasin, pack, vue)
        if (session.libre && session.panneau == PanneauFonds.LIEUX) RechercherLieux(carte, magasin, pack)
    }
    return carte
}

@Composable
private fun LireExtrait(carte: DonneesFonds, magasin: OfflineForestryLayerStore, pack: GeoPackDescriptor, vue: MapViewport?) {
    val session = carte.session
    val cache = carte.donnees
    // Le catalogue doit pouvoir distinguer les couches vides. Hors du catalogue, ne charger que le nécessaire.
    val demande = buildSet {
        addAll(carte.choix.couches.visible)
        when (session.panneau) {
            PanneauFonds.COUCHES -> addAll(carte.autorisees)
            PanneauFonds.FONDS -> addAll(carte.choix.raccourcis)
            PanneauFonds.DETAIL -> if (session.cle in carte.autorisees) add(session.cle)
            else -> Unit
        }
        if (session.etat.affiche(carte.enLigne, true) == FondCarte.TERRAIN && !session.historique) {
            addAll(listOf("vegetation", "routes", "plans_eau", COURBES_TERRAIN))
        }
    }
    val relance = session.relance
    LaunchedEffect(cache, relance) { if (relance > 0) cache.vider() }
    LaunchedEffect(cache, vue?.bounds, demande, relance) {
        val zone = vue?.window()
        cache.tropLoin = zone == null
        if (zone == null) {
            cache.vider()
            return@LaunchedEffect
        }
        val b = vue.bounds
        val precedente = cache.reutilisable(zone, ParcelBounds(b.west,b.south,b.east,b.north))
        val manquantes = if (precedente != null) demande - cache.couches.keys else demande
        if (precedente != null && (manquantes.isEmpty() || cache.couverture == CouvertureDuPack.HORS_ZONE)) return@LaunchedEffect
        if (precedente == null) cache.vider()
        if (demande.isEmpty()) return@LaunchedEffect
        cache.lecture = true
        try {
            delay(180)
            val extrait = magasin.lireFond(pack, precedente ?: zone, manquantes, carte.onf)
            ensureActive()
            if (extrait == null) {
                cache.vider()
                cache.erreur = true
            } else {
                cache.erreur = false
                cache.couverture = extrait.couverture
                cache.couches = cache.couches + extrait.couches
                cache.fenetre = precedente ?: zone
            }
        } catch (annulation: CancellationException) { throw annulation }
        catch (_: Exception) { cache.vider(); cache.erreur = true }
        finally { cache.lecture = false }
    }
}

@Composable
private fun RechercherLieux(carte: DonneesFonds, magasin: OfflineForestryLayerStore, pack: GeoPackDescriptor) {
    val cache = carte.donnees
    val requete = carte.session.lieuRecherche.trim()
    val rechercher = termesCarte(requete).length >= 2
    val relance = carte.session.relance
    LaunchedEffect(cache, rechercher, relance) {
        if (!rechercher || cache.index != null) return@LaunchedEffect
        cache.indexation = true
        cache.rechercheEnErreur = false
        try {
            cache.index = magasin.listerLieux(pack)
            cache.rechercheEnErreur = cache.index == null
        } catch (annulation: CancellationException) { throw annulation }
        catch (_: Exception) { cache.rechercheEnErreur = true }
        finally { cache.indexation = false }
    }
    LaunchedEffect(cache, cache.index, requete, relance) {
        cache.lieux = emptyList()
        if (!rechercher) return@LaunchedEffect
        cache.rechercheEnCours = true
        try {
            delay(260)
            val forets = magasin.searchForests(requete, 12).features.filter { it.packId == pack.id && it.packVersion == pack.version }
            val publics = withContext(Dispatchers.Default) {
                forets.mapNotNull { foret ->
                    val forme = try { ParcelGeometry.fromGeoJson(foret.geometryGeoJson) }
                        catch (_: IllegalArgumentException) { return@mapNotNull null }
                    val point = atlasParcel(forme,foret.name.orEmpty(),foret.sourceFeatureId).anchor ?: return@mapNotNull null
                    LieuDuPack(foret.sourceFeatureId, foret.name.orEmpty(), point, foret = true)
                }
            }
            ensureActive()
            cache.lieux = publics
            cache.index?.let { index ->
                val lieux = magasin.chercherLieux(pack, index, requete)
                ensureActive()
                if (lieux == null) cache.rechercheEnErreur = true
                else {
                    cache.rechercheEnErreur = false
                    // Une forêt reconnue reste accessible dès le premier écran, avant les homonymes.
                    cache.lieux = publics + lieux
                }
            }
        } catch (annulation: CancellationException) { throw annulation }
        catch (_: Exception) { cache.rechercheEnErreur = true }
        finally { cache.rechercheEnCours = false }
    }
}
