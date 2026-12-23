package com.forestry.counter.presentation.screens.explorer

import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.ui.platform.testTag
import com.forestry.counter.domain.journey.JourneyFeature
import com.forestry.counter.domain.journey.ProfessionJourney
import com.forestry.counter.domain.journey.NavigationAccessDecision
import com.forestry.counter.presentation.navigation.JourneyNavigation
import com.forestry.counter.presentation.screens.home.JourneyActionCard
import com.forestry.counter.presentation.screens.home.JourneyChoiceScreen

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Biotech
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Forest
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.forestry.counter.R
import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.presentation.theme.GsShape
import com.forestry.counter.presentation.theme.Space

/** Le métier détermine les actions visibles. Les dépôts contrôlent les données accessibles. */
@Composable
fun ExplorerScreen(
    app: ForestryCounterApplication,
    onNavigateToForets: () -> Unit,
    onNavigateToProjects: () -> Unit,
    onOpenRoute: (String) -> Unit,
    onNavigateToWoodDepots: () -> Unit,
    onChooseProfession: () -> Unit,
    professionCode: String?,
    modifier: Modifier = Modifier,
    onNavigateToWorksites: (() -> Unit)? = null,
) {
    val preferences = app.userPreferences
    val backgroundEnabled by preferences.backgroundImageEnabled.collectAsStateWithLifecycle(initialValue = true)
    val backgroundUri by preferences.backgroundImageUri.collectAsStateWithLifecycle(initialValue = null)
    val access = remember(professionCode) { JourneyNavigation.access(professionCode) }
    if (access.profile.journey == null) {
        JourneyChoiceScreen(onChooseProfession, modifier)
        return
    }
    Box(modifier = modifier.fillMaxSize()) {
        if (backgroundEnabled) {
            if (backgroundUri != null) AsyncImage(model = backgroundUri, contentDescription = null,
                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Image(painterResource(R.drawable.forest_background), contentDescription = null,
                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        key(access.profile) {
            var menu by remember { mutableStateOf<ExplorerCategory?>(null) }
            ExplorerContent(access, onNavigateToForets, onNavigateToProjects, { category ->
                when (category) {
                    ExplorerCategory.PARCELLES, ExplorerCategory.PLACETTES, ExplorerCategory.ARBRES,
                    ExplorerCategory.SYNTHESE, ExplorerCategory.CALCULS -> menu = category
                    else -> JourneyNavigation.explorerRoute(access, category)?.let(onOpenRoute)
                }
            }, onNavigateToWoodDepots, onChooseProfession, onNavigateToWorksites = onNavigateToWorksites)
            menu?.let { category ->
                ExplorerContextMenu(app, access, category, onDismiss = { menu = null }) { route ->
                    menu = null
                    onOpenRoute(route)
                }
            }
        }
    }
}

@Composable
internal fun ExplorerContent(
    access: NavigationAccessDecision,
    onNavigateToForets: () -> Unit,
    onNavigateToProjects: () -> Unit,
    onCategoryClick: (ExplorerCategory) -> Unit,
    onNavigateToWoodDepots: () -> Unit,
    onChooseProfession: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToWorksites: (() -> Unit)? = null,
) {
    if (access.profile.journey == ProfessionJourney.MANAGEMENT) {
        ExplorerManagement(access, onChooseProfession, modifier) { category ->
            when (category) {
                ExplorerCategory.FORETS -> onNavigateToForets()
                ExplorerCategory.PROJECTS -> onNavigateToProjects()
                else -> onCategoryClick(category)
            }
        }
        return
    }
    // Le parcours d’exploitation conserve ses cartes Chantiers et Dépôts.
    LazyVerticalGrid(
        columns = GridCells.Adaptive(156.dp),
        modifier = modifier.fillMaxSize().testTag("journey_explorer"),
        contentPadding = PaddingValues(Space.screenH),
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Surface(color = MaterialTheme.colorScheme.surface, shape = GsShape.lg) {
                Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Text(stringResource(R.string.explorer_title), style = MaterialTheme.typography.headlineMedium)
                    Text(stringResource(R.string.journey_explorer_description), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        if (access.allows(JourneyFeature.WORKSITES) && onNavigateToWorksites != null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                JourneyActionCard(Icons.Default.Inventory2, R.string.site_title, R.string.site_empty,
                    onNavigateToWorksites, Modifier.testTag("journey_worksites"), prominent = true)
            }
        }
        if (access.allows(JourneyFeature.WOOD_DEPOTS)) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                JourneyActionCard(Icons.Default.Inventory2, R.string.journey_depots_title,
                    R.string.journey_depots_description, onNavigateToWoodDepots,
                    Modifier.testTag("journey_depots"), prominent = true)
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            androidx.compose.material3.TextButton(onClick = onChooseProfession) {
                Text(stringResource(R.string.journey_change_action))
            }
        }
    }
}

enum class ExplorerCategory(
    val label: String,
    val icon: ImageVector,
    val isImplemented: Boolean = false,
) {
    FORETS("Forêts", Icons.Filled.Forest, isImplemented = true),
    PARCELLES("Parcelles", Icons.Filled.Park, isImplemented = true),
    PLACETTES("Placettes", Icons.Filled.Map, isImplemented = true),
    ARBRES("Relevés d’arbres", Icons.Filled.Category, isImplemented = true),
    OBSERVATIONS("Observations", Icons.Filled.Biotech),
    MESURES("Mesures", Icons.Filled.Straighten),
    CALCULS("Calculatrice", Icons.Filled.Calculate, isImplemented = true),
    PREUVES("Preuves", Icons.Filled.PhotoLibrary),
    ESSENCES("Essences", Icons.Filled.Hub, isImplemented = true),
    STATIONS("Stations", Icons.Filled.Science),
    DIAGNOSTICS("Diagnostics", Icons.Filled.BarChart, isImplemented = true),
    PROJECTS("Projets", Icons.Filled.AccountTree, isImplemented = true),
    EVENEMENTS("Événements", Icons.Filled.Event),
    SYNTHESE("Synthèse de martelage", Icons.Outlined.Description, isImplemented = true),
}
