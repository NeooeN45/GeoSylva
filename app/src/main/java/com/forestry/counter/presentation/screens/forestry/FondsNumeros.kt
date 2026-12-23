package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import com.forestry.counter.presentation.screens.forestry.cartes.ZoomClearance
import com.forestry.counter.presentation.screens.forestry.cartes.positionsEcartees
import com.mapbox.geojson.Point
import com.quintessences.geosylva.cartography.mapbox.*
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest

internal class EmpriseCarte {
    var vue by mutableStateOf(Rect.Zero)
    var zoom by mutableStateOf(Rect.Zero)
}

internal fun Modifier.empriseCarte(carte: DonneesFonds?) = if (carte == null) this else
    onGloballyPositioned { carte.emprise.vue = it.boundsInRoot() }

@Composable
internal fun Modifier.empriseZoom(carte: DonneesFonds): Modifier {
    val emprise = carte.emprise
    DisposableEffect(emprise) { onDispose { emprise.zoom = Rect.Zero } }
    return onGloballyPositioned { emprise.zoom = it.boundsInRoot() }
}

/**
 * La caméra fournit le quadrilatère géographique de la partie visible après marges.
 * Un déplacement ne recalcule ni le contour ni le pack. Un numéro qui ne tient pas
 * dans sa propre parcelle est masqué jusqu'au prochain cadrage.
 */
@Composable
internal fun protegerNumeros(
    carte: DonneesFonds, dessin: DessinFonds, origine: MapOverlayScene, vue: MapViewport?,
    marges: PaddingValues, compteur: AtomicLong,
): MapOverlayScene {
    val direction = LocalLayoutDirection.current
    val zone = with(LocalDensity.current) {
        val surface = carte.emprise.vue
        val visible = Rect(surface.left + marges.calculateLeftPadding(direction).toPx(),
            surface.top + marges.calculateTopPadding().toPx(),
            surface.right - marges.calculateRightPadding(direction).toPx(),
            surface.bottom - marges.calculateBottomPadding().toPx())
        ZoomClearance(visible,carte.emprise.zoom,density,fontScale)
    }
    val contexte by rememberUpdatedState(vue to zone)
    return key(origine) {
        var resultat by remember { mutableStateOf(origine) }
        LaunchedEffect(origine) {
            val parcelles = origine.features.filter { it.key.layerId == SEARCH_AREA }
                .associate { it.key.featureId to it.geometry }
            val lieux = origine.features.any { it.key.layerId == "pack-noms-lieux" }
            if (!lieux && parcelles.isEmpty() && dessin.parcelles.isEmpty()) return@LaunchedEffect
            var precedents: Map<MapFeatureKey,Point?> = emptyMap()
            snapshotFlow { contexte }.collectLatest { (fenetre,position) ->
                delay(48)
                val changements = withContext(Dispatchers.Default) {
                    positionsEcartees(origine,fenetre,position,masquerLieuxAuxBords = lieux) { cle ->
                        if (cle.layerId == SEARCH_LABEL) parcelles[cle.featureId] else dessin.parcelles[cle]
                    }
                }
                if (changements != precedents) {
                    resultat = withContext(Dispatchers.Default) {
                        val formes = origine.features.mapNotNull { forme ->
                            if (forme.key !in changements) forme
                            else changements[forme.key]?.let { forme.copy(geometry = it) }
                        }
                        val selection = origine.selectedKey?.takeUnless { it in changements && changements[it] == null }
                        MapOverlayScene(origine.scopeId,compteur.incrementAndGet(),formes,selection)
                    }
                    precedents = changements
                }
            }
        }
        resultat
    }
}
