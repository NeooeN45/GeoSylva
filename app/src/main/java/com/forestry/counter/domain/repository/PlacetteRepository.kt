package com.forestry.counter.domain.repository

import com.forestry.counter.domain.model.Placette
import kotlinx.coroutines.flow.Flow

interface PlacetteRepository {
    /** Recherche locale groupée dans les seules parcelles lisibles. */
    fun observeSearchPlots(): Flow<List<Placette>>
    fun getPlacettesByParcelle(parcelleId: String): Flow<List<Placette>>
    fun getPlacetteById(placetteId: String): Flow<Placette?>
    /** Prochain numéro disponible pour une nouvelle placette de cette parcelle. */
    suspend fun nextPlotNumber(parcelleId: String): Long
    suspend fun insertPlacette(placette: Placette)
    /** Creates one complete new plot batch for a single live parcel, or none. */
    suspend fun insertPlacettesForParcelle(placettes: List<Placette>)
    suspend fun updatePlacette(placette: Placette)
    suspend fun deletePlacette(placetteId: String)
    suspend fun deletePlacettesByParcelle(parcelleId: String)
}
