package com.forestry.counter.presentation.screens.forestry

import com.forestry.counter.domain.location.ParcelGeometry
import com.forestry.counter.domain.location.PlotSamplingGeometry
import com.forestry.counter.domain.location.SamplingFootprint
import com.forestry.counter.domain.location.SamplingGridPreview
import java.util.UUID

/** Identité du centre indépendante de son numéro provisoire et des filtres du plan. */
data class GridSite(
    val id: String, val footprint: SamplingFootprint, val cell: ParcelGeometry,
    val removedNumber: Long? = null,
) {
    val removed: Boolean get() = removedNumber != null
}

internal fun CreatePlacetteFormState.previewGrid(previous: List<GridSite> = emptyList()): CreatePlacetteFormState {
    val result = PlotSamplingGeometry.grid(
        requireNotNull(geometry), requireNotNull(cellAreaHa), footprintShape,
        requireNotNull(footprintAreaM2), requireNotNull(rotationDeg),
    )
    return installPreview(result, previous)
}

internal fun CreatePlacetteFormState.installPreview(
    preview: SamplingGridPreview,
    previous: List<GridSite> = emptyList(),
): CreatePlacetteFormState {
    // Une nouvelle maille remplace le projet. Un changement de surface conserve les retraits.
    val same = previous.size == preview.footprints.size && previous.indices.all {
        previous[it].footprint.center == preview.footprints[it].center
    }
    val sites = preview.footprints.mapIndexed { i, footprint ->
        val old = if (same) previous[i] else null
        GridSite(old?.id ?: UUID.randomUUID().toString(), footprint, preview.cells[i], old?.removedNumber)
    }
    return copy(neighborDistanceM = preview.neighborDistanceM, isGenerating = false, gridPreviewReady = true)
        .projectGrid(sites, excludeBoundary)
}

internal fun CreatePlacetteFormState.projectGrid(
    sites: List<GridSite> = gridSites,
    exclude: Boolean = excludeBoundary,
    reviewed: Boolean = false,
): CreatePlacetteFormState {
    val remaining = sites.filterNot { it.removed }
    val included = if (exclude) remaining.filterNot { it.footprint.crossesBoundary } else remaining
    return copy(
        gridSites = sites, pointIds = included.map { it.id }, points = included.map { it.footprint.center },
        gridCells = included.map { it.cell }, excludeBoundary = exclude,
        excludedBoundaryCount = remaining.size - included.size,
        selectedPointId = null, boundaryReviewConfirmed = reviewed,
        error = if (included.isEmpty()) PlotCreationError.EMPTY_GRID else null,
    )
}
