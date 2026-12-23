package com.forestry.counter.presentation.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import androidx.compose.ui.res.stringResource
import com.forestry.counter.ForestryCounterApplication
import com.forestry.counter.presentation.screens.calculator.CalculatorScreen
import com.forestry.counter.presentation.screens.forestry.TarifDocumentationScreen
import com.forestry.counter.presentation.screens.formulas.FormulasScreen
import com.forestry.counter.presentation.screens.group.GroupScreen
import com.forestry.counter.presentation.screens.groups.GroupsScreen
import com.forestry.counter.presentation.screens.packs.DepartmentPacksScreen
import com.forestry.counter.presentation.screens.packs.offline.OfflinePackManagerScreen
import com.forestry.counter.presentation.screens.settings.PriceTablesEditorScreen
import com.forestry.counter.presentation.screens.settings.SettingsHomeScreen
import com.forestry.counter.presentation.screens.settings.SettingsScreen
import com.forestry.counter.presentation.screens.settings.PrivacyPolicyScreen
import com.forestry.counter.presentation.screens.account.AccountScreen
import com.forestry.counter.presentation.screens.account.DeveloperOptionsScreen
import com.forestry.counter.presentation.screens.account.LoginScreen
import com.forestry.counter.presentation.screens.account.PasswordRecoveryScreen
import com.forestry.counter.presentation.screens.account.ParcelSyncSelectionScreen

/**
 * Sous-graphe Settings, outils et groupes (comptage).
 *
 * Routes : [Screen.Groups], [Screen.GroupDetail], [Screen.Formulas],
 * [Screen.Calculator], [Screen.Settings], [Screen.PriceTablesEditor],
 * [Screen.TarifDocs], [Screen.PackManager]
 */
fun NavGraphBuilder.settingsNavGraph(
    navController: NavController,
    app: ForestryCounterApplication,
    transitions: NavTransitions,
) {
    composable(
        route = Screen.Groups.route,
        enterTransition = transitions.enter,
        exitTransition = transitions.exit,
        popEnterTransition = transitions.popEnter,
        popExitTransition = transitions.popExit,
    ) {
        GroupsScreen(
            groupRepository = app.groupRepository,
            onNavigateToGroup = { groupId ->
                navController.navigate(Screen.GroupDetail.createRoute(groupId))
            },
            onNavigateToSettings = {
                navController.navigate(Screen.SettingsHome.route)
            },
            preferencesManager = app.userPreferences,
            onNavigateToIbp = { navController.navigate(Screen.IbpProjects.route) }
        )
    }

    composable(
        route = Screen.GroupDetail.route,
        arguments = listOf(navArgument("groupId") { type = NavType.StringType }),
        enterTransition = transitions.enter,
        exitTransition = transitions.exit,
        popEnterTransition = transitions.popEnter,
        popExitTransition = transitions.popExit,
    ) { backStackEntry ->
        val groupId = backStackEntry.arguments?.getString("groupId") ?: return@composable
        GroupScreen(
            groupId = groupId,
            groupRepository = app.groupRepository,
            counterRepository = app.counterRepository,
            formulaRepository = app.formulaRepository,
            exportDataUseCase = app.exportDataUseCase,
            importDataUseCase = app.importDataUseCase,
            preferencesManager = app.userPreferences,
            onNavigateToFormulas = { navController.navigate(Screen.Formulas.createRoute(groupId)) },
            onNavigateToCalculator = { navController.navigate(Screen.Calculator.createRoute(groupId)) },
            onNavigateBack = { navController.popBackStack() }
        )
    }

    composable(
        route = Screen.Formulas.route,
        arguments = listOf(navArgument("groupId") { type = NavType.StringType }),
        enterTransition = transitions.enter,
        exitTransition = transitions.exit,
        popEnterTransition = transitions.popEnter,
        popExitTransition = transitions.popExit,
    ) { backStackEntry ->
        val groupId = backStackEntry.arguments?.getString("groupId") ?: return@composable
        FormulasScreen(
            groupId = groupId,
            formulaRepository = app.formulaRepository,
            preferencesManager = app.userPreferences,
            onNavigateToCalculator = { navController.navigate(Screen.Calculator.createRoute(groupId)) },
            onNavigateBack = { navController.popBackStack() }
        )
    }

    composable(Screen.QuickCalculator.route) {
        CalculatorScreen(
            groupId = null,
            validateGroup = { false },
            counterRepository = app.counterRepository,
            formulaRepository = app.formulaRepository,
            formulaParser = app.formulaParser,
            preferencesManager = app.userPreferences,
            onNavigateBack = { navController.popBackStack() },
        )
    }

    composable(
        route = Screen.Calculator.route,
        arguments = listOf(navArgument("groupId") { type = NavType.StringType }),
        enterTransition = transitions.enter,
        exitTransition = transitions.exit,
        popEnterTransition = transitions.popEnter,
        popExitTransition = transitions.popExit,
    ) { backStackEntry ->
        val groupId = backStackEntry.arguments?.getString("groupId") ?: return@composable
        val generation by app.identityRepository.sessionGeneration.collectAsStateWithLifecycle()
        key(groupId, generation) {
            val membership = remember(app) { app.groupRepository.getGroupById(groupId).map { it?.id == groupId } }
            val available by membership.collectAsStateWithLifecycle(initialValue = null)
            when (available) {
                null -> Unit
                false -> LaunchedEffect(Unit) { navController.popBackStack() }
                true -> CalculatorScreen(
                    groupId = groupId,
                    validateGroup = {
                        val snapshot = app.businessReadAccess.capture()
                        membership.first() && app.businessReadAccess.canReadForest(groupId, snapshot) &&
                            app.businessReadAccess.revalidate(snapshot)
                    },
                    counterRepository = app.counterRepository,
                    formulaRepository = app.formulaRepository,
                    formulaParser = app.formulaParser,
                    preferencesManager = app.userPreferences,
                    onNavigateBack = { navController.popBackStack() },
                )
            }
        }
    }

    composable(
        route = Screen.SettingsHome.route,
        enterTransition = transitions.enter,
        exitTransition = transitions.exit,
        popEnterTransition = transitions.popEnter,
        popExitTransition = transitions.popExit,
    ) {
        SettingsHomeScreen(
            onNavigateToSection = { section ->
                // « Compte » n'est pas une sous-page filtrée de Réglages : c'est
                // l'écran Compte lui-même, ré-utilisé tel quel (ID-F-013).
                when (section) {
                    "metier" -> navController.navigate(Screen.ProfessionSelection.route)
                    "compte" -> navController.navigate(Screen.Account.route)
                    "packs" -> navController.navigate(Screen.PackManager.route)
                    else -> navController.navigate(Screen.Settings.createRoute(section))
                }
            },
            onNavigateBack = { navController.popBackStack() },
        )
    }

    composable(
        route = Screen.Settings.route,
        arguments = listOf(
            navArgument("section") {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            }
        ),
        enterTransition = transitions.enter,
        exitTransition = transitions.exit,
        popEnterTransition = transitions.popEnter,
        popExitTransition = transitions.popExit,
    ) { backStackEntry ->
        val category = backStackEntry.arguments?.getString("section")
        val categoryFilter = when (category) {
            "apparence" -> setOf("apparence")
            "foret" -> setOf("tarifs", "produits_prix", "carte_hors_ligne", "exports")
            "interaction" -> setOf("interaction")
            "donnees" -> setOf("donnees", "confidentialite", "sauvegardes")
            "a_propos" -> setOf("a_propos")
            else -> null
        }
        val screenTitle = when (category) {
            "apparence" -> stringResource(com.forestry.counter.R.string.settings_category_appearance)
            "foret" -> stringResource(com.forestry.counter.R.string.settings_category_forestry)
            "interaction" -> stringResource(com.forestry.counter.R.string.settings_category_interaction)
            "donnees" -> stringResource(com.forestry.counter.R.string.settings_category_data)
            "a_propos" -> stringResource(com.forestry.counter.R.string.settings_category_about)
            else -> null
        }
        SettingsScreen(
            categoryFilter = categoryFilter,
            screenTitle = screenTitle,
            preferencesManager = app.userPreferences,
            exportDataUseCase = app.exportDataUseCase,
            parameterRepository = app.parameterRepository,
            tigeRepository = app.tigeRepository,
            essenceRepository = app.essenceRepository,
            forestryCalculator = app.forestryCalculator,
            parcelleRepository = app.parcelleRepository,
            placetteRepository = app.placetteRepository,
            offlineTileManager = app.offlineTileManager,
            identityRepository = app.identityRepository,
            deleteAllUserDataUseCase = app.deleteAllUserDataUseCase,
            onNavigateToPriceTablesEditor = { navController.navigate(Screen.PriceTablesEditor.route) },
            onNavigateToAccount = { navController.navigate(Screen.Account.route) },
            onNavigateToDeveloperOptions = {
                navController.navigate(Screen.DeveloperOptions.route)
            },
            onNavigateToPrivacyPolicy = {
                navController.navigate(Screen.PrivacyPolicy.route)
            },
            onNavigateBack = { navController.popBackStack() }
        )
    }

    composable(
        route = Screen.Account.route,
        enterTransition = transitions.enter,
        exitTransition = transitions.exit,
        popEnterTransition = transitions.popEnter,
        popExitTransition = transitions.popExit,
    ) {
        AccountScreen(
            repository = app.identityRepository,
            onNavigateToLogin = { navController.navigate(Screen.Login.route) },
            onNavigateBack = { navController.popBackStack() },
            onNavigateToParcelSync = { navController.navigate(Screen.ParcelSyncSelection.route) },
            onNavigateToForestSync = { navController.navigate(Screen.ForestSyncSelection.route) },
        )
    }

    composable(
        route = Screen.ParcelSyncSelection.route,
        enterTransition = transitions.enter,
        exitTransition = transitions.exit,
        popEnterTransition = transitions.popEnter,
        popExitTransition = transitions.popExit,
    ) {
        ParcelSyncSelectionScreen(
            identityRepository = app.identityRepository,
            parcelSyncRepository = app.parcelleSyncRepository,
            onNavigateBack = { navController.popBackStack() },
            onNavigateToLogin = { navController.navigate(Screen.Login.route) },
        )
    }

    composable(
        route = Screen.ForestSyncSelection.route,
        enterTransition = transitions.enter,
        exitTransition = transitions.exit,
        popEnterTransition = transitions.popEnter,
        popExitTransition = transitions.popExit,
    ) {
        com.forestry.counter.presentation.screens.account.ForestSyncSelectionScreen(
            identityRepository = app.identityRepository,
            hierarchySyncRepository = app.hierarchySyncRepository,
            onNavigateBack = { navController.popBackStack() },
            onNavigateToLogin = { navController.navigate(Screen.Login.route) },
        )
    }

    composable(
        route = Screen.Login.route,
        enterTransition = transitions.enter,
        exitTransition = transitions.exit,
        popEnterTransition = transitions.popEnter,
        popExitTransition = transitions.popExit,
    ) {
        LoginScreen(
            repository = app.identityRepository,
            onAuthenticated = { navController.popBackStack() },
            onContinueOffline = { navController.popBackStack() },
            onForgotPassword = { navController.navigate(Screen.PasswordRecovery.route) },
        )
    }

    composable(
        route = Screen.PasswordRecovery.route,
        enterTransition = transitions.enter,
        exitTransition = transitions.exit,
        popEnterTransition = transitions.popEnter,
        popExitTransition = transitions.popExit,
    ) {
        PasswordRecoveryScreen(
            repository = app.identityRepository,
            onCompleted = { navController.popBackStack() },
            onNavigateBack = { navController.popBackStack() },
        )
    }

    composable(
        route = Screen.DeveloperOptions.route,
        enterTransition = transitions.enter,
        exitTransition = transitions.exit,
        popEnterTransition = transitions.popEnter,
        popExitTransition = transitions.popExit,
    ) {
        DeveloperOptionsScreen(
            repository = app.identityRepository,
            parcelSyncRepository = app.parcelleSyncRepository,
            preferences = app.userPreferences,
            onNavigateBack = { navController.popBackStack() },
            onNavigateToParcelSync = { navController.navigate(Screen.ParcelSyncSelection.route) },
        )
    }

    composable(
        route = Screen.PriceTablesEditor.route,
        enterTransition = transitions.enter,
        exitTransition = transitions.exit,
        popEnterTransition = transitions.popEnter,
        popExitTransition = transitions.popExit,
    ) {
        PriceTablesEditorScreen(
            parameterRepository = app.parameterRepository,
            onNavigateBack = { navController.popBackStack() }
        )
    }

    composable(
        route = Screen.TarifDocs.route,
        enterTransition = transitions.enter,
        exitTransition = transitions.exit,
        popEnterTransition = transitions.popEnter,
        popExitTransition = transitions.popExit,
    ) {
        TarifDocumentationScreen(
            onNavigateBack = { navController.popBackStack() }
        )
    }

    composable(
        route = Screen.PrivacyPolicy.route,
        enterTransition = transitions.enter,
        exitTransition = transitions.exit,
        popEnterTransition = transitions.popEnter,
        popExitTransition = transitions.popExit,
    ) {
        PrivacyPolicyScreen(
            onNavigateBack = { navController.popBackStack() }
        )
    }

    composable(
        route = Screen.PackManager.route,
        enterTransition = transitions.enter,
        exitTransition = transitions.exit,
        popEnterTransition = transitions.popEnter,
        popExitTransition = transitions.popExit,
    ) {
        var showMapbox by rememberSaveable { mutableStateOf(false) }
        val packScreens = rememberSaveableStateHolder()
        BackHandler(enabled = showMapbox) { showMapbox = false }
        if (!showMapbox) {
            packScreens.SaveableStateProvider("departments") {
                DepartmentPacksScreen(
                    firstLaunch = false,
                    onBack = { navController.popBackStack() },
                    onMaps = { showMapbox = true },
                )
            }
        } else {
            packScreens.SaveableStateProvider("offline-mapbox") {
                OfflinePackManagerScreen(
                    controller = app.offlineMapPackController,
                    onBack = { showMapbox = false },
                    onLegacyFiles = { showMapbox = false },
                )
            }
        }
    }
}
