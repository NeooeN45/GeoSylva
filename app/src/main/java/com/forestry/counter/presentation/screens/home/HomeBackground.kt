package com.forestry.counter.presentation.screens.home

import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.R
import com.forestry.counter.data.packs.HomeForestDossier
import com.forestry.counter.data.packs.HomeForestType
import com.forestry.counter.data.packs.OfflineForestryLayerStore
import com.forestry.counter.domain.journey.ProfessionJourneyResolver
import com.forestry.counter.domain.journey.ProfessionProfile
import com.forestry.counter.domain.usecase.pack.PackManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest

internal data class HomeBackground(val enabled: Boolean = true, val uri: String? = null, val type: HomeForestType? = null) {
    val drawable: Int get() = when (type) {
        HomeForestType.FEUILLUS -> R.drawable.diagnostics_foret_perigord
        HomeForestType.RESINEUX -> R.drawable.forets_vosges
        HomeForestType.MIXTE -> R.drawable.accueil_foret_mixte
        null -> R.drawable.forest_background
    }
}

private data class Choice(val enabled: Boolean, val uri: String?, val profile: ProfessionProfile)

internal fun automaticForestEnabled(enabled: Boolean, uri: String?, profile: ProfessionProfile) =
    enabled && uri == null && when (profile) {
        ProfessionProfile.PRIVATE_TECHNICIAN, ProfessionProfile.PUBLIC_TECHNICIAN,
        ProfessionProfile.TECHNICIAN, ProfessionProfile.LEGACY_PUBLIC_FORESTER,
        ProfessionProfile.ONF, ProfessionProfile.CNPF, ProfessionProfile.DDT -> true
        else -> false
    }

/** Les réglages personnels priment. Seules les installations actives peuvent influencer l'accueil. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun ForestryCounterApplication.homeBackground(dossiers: Flow<List<HomeForestDossier>>): Flow<HomeBackground> {
    val prefs = userPreferences
    val choices = combine(prefs.backgroundImageEnabled, prefs.backgroundImageUri, prefs.userProfession) { enabled, uri, code ->
        Choice(enabled, uri, ProfessionJourneyResolver.resolve(code))
    }
    return choices.distinctUntilChanged().flatMapLatest { choice ->
        if (!automaticForestEnabled(choice.enabled, choice.uri, choice.profile)) {
            return@flatMapLatest flowOf(HomeBackground(choice.enabled, choice.uri))
        }
        val packs = PackManager.getInstance(this).packState.map { state ->
            state.activePacks.filter {
                it.contentKind == OfflineForestryLayerStore.CONTENT_KIND && (it.forestryLayerCounts["vegetation"] ?: 0) > 0
            }
        }.distinctUntilChanged()
        val store = OfflineForestryLayerStore(this)
        val access = businessReadAccess
        combine(dossiers, packs) { records, active -> records to active }.transformLatest { (records, active) ->
            emit(HomeBackground())
            if (records.isEmpty() || active.isEmpty()) return@transformLatest
            val type = try {
                val snapshot = access.capture()
                if (records.any { record ->
                    !access.canReadForest(record.id, snapshot) ||
                        record.parcels.keys.any { !access.canReadParcelle(it, snapshot) }
                }) return@transformLatest
                val result = store.homeForestCoverage(records, active)
                result.dominant.takeIf { access.revalidate(snapshot) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Une couche absente ou illisible ne doit jamais bloquer l'accès aux dossiers.
                null
            }
            if (type != null) emit(HomeBackground(type = type))
        }
    }.distinctUntilChanged().flowOn(Dispatchers.IO)
}
