package com.forestry.counter.presentation.navigation

import com.forestry.counter.domain.journey.JourneyFeature
import com.forestry.counter.domain.journey.NavigationAccessDecision
import com.forestry.counter.domain.journey.NavigationFeaturePolicy
import com.forestry.counter.presentation.screens.explorer.ExplorerCategory

/** UI composition only. Repositories and the server remain responsible for data access. */
object JourneyNavigation {
    // Only connected modules. Enterprise Missions still require a trusted server adapter.
    private val implemented = setOf(
        JourneyFeature.HOME, JourneyFeature.EXPLORER, JourneyFeature.MAP, JourneyFeature.SETTINGS,
        JourneyFeature.FORESTS, JourneyFeature.PARCELS, JourneyFeature.PLOTS,
        JourneyFeature.FOREST_DIAGNOSTICS, JourneyFeature.FOREST_SUMMARIES, JourneyFeature.FOREST_CALCULATIONS,
        JourneyFeature.WOOD_DEPOTS, JourneyFeature.WORKSITES,
    )

    fun access(professionCode: String?): NavigationAccessDecision = NavigationFeaturePolicy.evaluate(
        professionCode = professionCode,
        implementedFeatures = implemented,
        // No trusted enterprise evidence adapter exists. Never infer it from a selected profession.
        serverAccess = null,
        nowEpochSeconds = 0,
    )

    fun tabs(access: NavigationAccessDecision): List<BottomNavDestination> =
        BottomNavDestination.entries.filter { allowsTab(access, it) }

    fun allowsTab(access: NavigationAccessDecision, tab: BottomNavDestination): Boolean = access.allows(
        when (tab) {
            BottomNavDestination.ACCUEIL -> JourneyFeature.HOME
            BottomNavDestination.EXPLORER -> JourneyFeature.EXPLORER
            BottomNavDestination.CARTE -> JourneyFeature.MAP
            BottomNavDestination.PARAMETRES -> JourneyFeature.SETTINGS
            BottomNavDestination.MISSIONS -> JourneyFeature.MISSIONS
        },
    )

    /** Every listed category has a real navigation callback; no decorative dead destinations. */
    fun categories(access: NavigationAccessDecision): List<ExplorerCategory> = buildList {
        if (access.allows(JourneyFeature.FORESTS)) add(ExplorerCategory.FORETS)
        if (access.allows(JourneyFeature.PARCELS)) add(ExplorerCategory.PARCELLES)
        if (access.allows(JourneyFeature.PLOTS)) add(ExplorerCategory.PLACETTES)
        if (access.allows(JourneyFeature.FOREST_DIAGNOSTICS)) add(ExplorerCategory.DIAGNOSTICS)
    }

    fun tools(access: NavigationAccessDecision): List<ExplorerCategory> = buildList {
        if (access.allows(JourneyFeature.PARCELS) && access.allows(JourneyFeature.PLOTS)) add(ExplorerCategory.ARBRES)
        if (access.allows(JourneyFeature.FOREST_SUMMARIES)) add(ExplorerCategory.SYNTHESE)
        if (access.allows(JourneyFeature.FOREST_CALCULATIONS)) add(ExplorerCategory.CALCULS)
    }

    /** Un identifiant reste un seul segment de navigation, jamais une route fournie par les données. */
    private fun String.validId(): Boolean = isNotBlank() && this != "none" &&
        none { it in "/?#%" || it.isISOControl() }

    fun explorerRoute(
        access: NavigationAccessDecision,
        category: ExplorerCategory,
        parcelId: String? = null,
        plotId: String? = null,
        groupId: String? = null,
        forestId: String? = null,
        sessionId: String? = null,
    ): String? {
        if (category !in categories(access) && category !in tools(access)) return null
        return when (category) {
            ExplorerCategory.FORETS -> Screen.Forets.route
            ExplorerCategory.PARCELLES -> forestId?.takeIf { it.validId() }?.let(Screen.ForestManagement::createRoute)
            ExplorerCategory.PLACETTES -> parcelId?.takeIf { it.validId() }?.let(Screen.Placettes::createRoute)
            ExplorerCategory.DIAGNOSTICS -> Screen.DiagnosticScopes.route
            ExplorerCategory.ARBRES -> if (parcelId != null && plotId != null && parcelId.validId() && plotId.validId())
                Screen.PlacetteDetail.createRoute(parcelId, plotId) else null
            ExplorerCategory.SYNTHESE -> parcelId?.takeIf { it.validId() && (sessionId == null || sessionId.validId()) }
                ?.let { Screen.Martelage.forParcelle(it, sessionId) }
            ExplorerCategory.CALCULS -> when {
                groupId == null -> Screen.QuickCalculator.route
                groupId.validId() -> Screen.Calculator.createRoute(groupId)
                else -> null
            }
            else -> null
        }
    }
}
