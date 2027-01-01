package com.forestry.counter.presentation.screens.forestry

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as columnItems
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import androidx.core.content.ContextCompat
import com.forestry.counter.R
import com.forestry.counter.presentation.components.AppMiniDialog
import com.forestry.counter.presentation.components.FieldHeightEntry
import com.forestry.counter.presentation.components.SurveyHeightReminderDialog
import com.forestry.counter.presentation.components.SurveyMissingHeightsDialog
import com.forestry.counter.presentation.components.TreeHeightMeasureDialog
import com.forestry.counter.domain.location.TreeHeightRules
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Layers
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import kotlin.math.roundToInt
import com.forestry.counter.presentation.components.WoodQualityDialog
import com.forestry.counter.presentation.components.TipCard
import com.forestry.counter.domain.calculation.ForestryCalculator
import com.forestry.counter.domain.calculation.HeightModeEntry
import com.forestry.counter.domain.calculation.tarifs.TarifMethod
import com.forestry.counter.domain.calculation.tarifs.TarifCalculator
import com.forestry.counter.domain.repository.TigeRepository
import com.forestry.counter.domain.repository.InventaireSessionRepository
import com.forestry.counter.domain.model.MartelageStates
import com.forestry.counter.domain.model.Essence
import com.forestry.counter.domain.model.InventaireSession
import com.forestry.counter.data.preferences.UserPreferencesManager
import com.forestry.counter.data.preferences.GpsCaptureMode
import com.forestry.counter.domain.repository.EssenceRepository
import com.forestry.counter.domain.calculation.quality.WoodQualityGrade
import com.forestry.counter.presentation.utils.parseHeightInputMean
import com.forestry.counter.presentation.utils.hasInvalidHeightInput
import com.forestry.counter.presentation.utils.rememberHapticFeedback
import com.forestry.counter.presentation.utils.rememberSoundFeedback
import com.forestry.counter.domain.location.GpsAverager
import com.forestry.counter.domain.location.GpsQuality
import androidx.compose.material.icons.filled.Star
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.Locale
import java.util.UUID
import kotlin.math.PI

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun EssenceDiamScreen(
    parcelleId: String,
    placetteId: String,
    essenceCode: String,
    tigeRepository: TigeRepository,
    parcelName: String? = null,
    plotName: String? = null,
    calculator: ForestryCalculator?,
    userPreferences: UserPreferencesManager,
    essenceRepository: EssenceRepository? = null,
    sessionRepository: InventaireSessionRepository? = null,
    identityRepository: com.forestry.counter.domain.repository.IdentityRepository? = null,
    observationQualificationRepository: com.forestry.counter.domain.repository.ObservationQualificationRepository? = null,
    businessReadAccess: com.forestry.counter.data.sync.hierarchy.BusinessReadAccess? = null,
    onSwitchEssence: (String) -> Unit,
    onNavigateBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val appContext = LocalContext.current
    var sessionReadError by remember(sessionRepository, parcelleId, placetteId) { mutableStateOf(false) }
    var reconciliationError by remember(sessionRepository, parcelleId, placetteId) { mutableStateOf(false) }
    var reconcilingSession by remember(sessionRepository, parcelleId, placetteId) { mutableStateOf(sessionRepository != null) }
    val sessionSource = remember(sessionRepository, parcelleId, placetteId) { sessionRepository?.getByPlacette(placetteId) }
    val sessionsFlow = remember(sessionSource) {
        val source: Flow<List<InventaireSession>?> = sessionSource
            ?.map { it } ?: flowOf(emptyList())
        source.catch { error ->
            if (error is CancellationException) throw error
            sessionReadError = true
            emit(null)
        }
    }
    val sessions by sessionsFlow.collectAsStateWithLifecycle(initialValue = null)
    val sessionsReady = sessionRepository == null || sessions != null
    val selectedSession = remember(sessions, parcelleId, placetteId) {
        selectEssenceSession(sessions.orEmpty(), parcelleId, if (sessionRepository != null) placetteId else null)
    }
    val sessionUnavailable = sessionReadError || reconciliationError
    // Une demande d'autorisation peut suspendre l'activité sans changer de campagne.
    val canKeepHeightDraft = sessionsReady && !sessionUnavailable && selectedSession.writable
    val canWrite = canKeepHeightDraft && !reconcilingSession
    val currentCanWrite by rememberUpdatedState(canWrite)
    val currentSelection by rememberUpdatedState(selectedSession)
    var pendingWrites by remember { mutableIntStateOf(0) }

    suspend fun writeObservation(block: suspend (String?) -> Unit): Boolean {
        // Keep the campaign displayed when this callback was created, even if a new one appears meanwhile.
        val expected = selectedSession
        pendingWrites++
        return try {
            check(currentCanWrite && currentSelection.managed == expected.managed &&
                currentSelection.session?.sessionId == expected.session?.sessionId) { "MARTELAGE_ENTRY_STATE_CHANGED" }
            sessionRepository?.let { repository ->
                repository.reconcileForPlacette(parcelleId, placetteId)
                val fresh = selectEssenceSession(checkNotNull(sessionSource).first(), parcelleId, placetteId)
                check(fresh.writable && fresh.managed == expected.managed &&
                    fresh.session?.sessionId == expected.session?.sessionId) { "MARTELAGE_ENTRY_STATE_CHANGED" }
            }
            block(expected.session?.sessionId)
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            val stateChanged = error is IllegalStateException ||
                error.message?.startsWith("MARTELAGE_") == true || error.message?.startsWith("TIGE_") == true
            snackbar.showSnackbar(appContext.getString(
                if (stateChanged) R.string.essence_session_changed else R.string.essence_session_write_failed
            ))
            false
        } finally {
            pendingWrites--
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, sessionRepository, parcelleId, placetteId) {
        var reconciliationJob: Job? = null
        fun reconcile() {
            val repository = sessionRepository ?: return
            if (reconciliationJob?.isActive == true) return
            reconciliationJob = scope.launch {
                reconcilingSession = true
                try {
                    repository.reconcileForPlacette(parcelleId, placetteId)
                    reconciliationError = false
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    reconciliationError = true
                    snackbar.showSnackbar(appContext.getString(R.string.essence_session_unavailable))
                } finally {
                    reconcilingSession = false
                }
            }
        }
        reconcile()
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) reconcile() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            reconciliationJob?.cancel()
        }
    }

    val hapticEnabled by userPreferences.hapticEnabled.collectAsStateWithLifecycle(initialValue = true)
    val soundEnabled by userPreferences.soundEnabled.collectAsStateWithLifecycle(initialValue = true)
    val hapticIntensity by userPreferences.hapticIntensity.collectAsStateWithLifecycle(initialValue = 2)
    val animationsEnabled by userPreferences.animationsEnabled.collectAsStateWithLifecycle(initialValue = true)
    val haptic = rememberHapticFeedback()
    val sound = rememberSoundFeedback()

    fun playClickFeedback() {
        if (hapticEnabled) {
            haptic.performWithIntensity(hapticIntensity)
        }
        if (soundEnabled) {
            sound.click()
        }
    }

    // Profil GPS unique : équilibre rapidité + précision (6 lectures, max 20m, timeout 15s)
    fun captureGpsForTige(tigeId: String) {
        val appCtx = appContext
        // Utiliser un scope approprié lié au cycle de vie pour éviter les memory leaks
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        scope.launch {
            val hasPermission = ContextCompat.checkSelfPermission(appCtx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(appCtx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (!hasPermission) return@launch
            try {
                val averaged = GpsAverager.collectAndAverage(
                    context = appCtx,
                    targetReadings = 6,
                    maxAccuracyM = 20f,
                    timeoutMs = 15_000L
                ) ?: return@launch
                val saved = tigeRepository.setTigeGps(
                    tigeId = tigeId,
                    wkt = averaged.wkt,
                    precisionM = averaged.precisionM,
                    altitudeM = averaged.altitude
                )
                if (!saved) snackbar.showSnackbar(appContext.getString(R.string.essence_session_changed))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                snackbar.showSnackbar(appContext.getString(R.string.gps_periodic_unavailable))
            }
        }
    }

    // ── Surveillance GPS périodique (toutes les 10 min) ──
    LaunchedEffect(Unit) {
        val hasPermission = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) return@LaunchedEffect

        while (true) {
            kotlinx.coroutines.delay(10 * 60 * 1000L) // 10 minutes
            try {
                val quick = GpsAverager.collectAndAverage(
                    context = appContext,
                    targetReadings = 2,
                    maxAccuracyM = 100f,
                    timeoutMs = 5_000L
                )
                if (quick == null) {
                    snackbar.showSnackbar(
                        appContext.getString(R.string.gps_periodic_unavailable),
                        duration = SnackbarDuration.Long
                    )
                } else if (quick.precisionM > 20.0) {
                    snackbar.showSnackbar(
                        appContext.getString(R.string.gps_periodic_poor, quick.precisionM, 20f),
                        duration = SnackbarDuration.Long
                    )
                }
            } catch (_: Throwable) { /* permission lost or other error — silently skip */ }
        }
    }

    val normalizedEssenceCode = remember(essenceCode) { essenceCode.trim().uppercase(Locale.getDefault()) }

    val specialCategories = remember {
        setOf("DEPERISSANT", "ARBRE_BIO", "MORT", "PARASITE")
    }

    // Charger les tiges de la placette
    val tigesFlow = remember(tigeRepository, placetteId) { tigeRepository.getTigesByPlacette(placetteId) }
    val tiges by tigesFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    // Tiges "normales" uniquement : les arbres spéciaux doivent rester dans l'onglet "feuille"
    val campaignTiges = remember(tiges, selectedSession, sessionsReady, sessionReadError) {
        if (!sessionsReady || sessionReadError) emptyList() else selectedSession.selectTiges(tiges)
    }
    val tigesEssence = remember(campaignTiges, essenceCode) {
        campaignTiges.filter { t ->
            t.essenceCode.equals(essenceCode, true) &&
                (t.categorie?.uppercase(Locale.getDefault()) !in specialCategories)
        }
    }

    val counts = remember(tigesEssence) {
        tigesEssence
            .groupBy { it.diamCm.toInt() }
            .mapValues { it.value.size }
    }

    val scopeKey = remember(placetteId, selectedSession.session?.sessionId) {
        if (selectedSession.managed) "PLACETTE_${placetteId}_SESSION_${selectedSession.session?.sessionId}"
        else "PLACETTE_${placetteId}"
    }
    val legacyHeightsFlow = remember(userPreferences, scopeKey) { userPreferences.martelageHeightsFlow(scopeKey) }
    val legacyHeights by legacyHeightsFlow.collectAsStateWithLifecycle(initialValue = emptyMap())
    val martelageHeights = if (selectedSession.managed) emptyMap() else legacyHeights
    val savedSurfaceFlow = remember(userPreferences, scopeKey) { userPreferences.martelageSurfaceFlow(scopeKey) }
    val savedSurface by savedSurfaceFlow.collectAsStateWithLifecycle(initialValue = null)

    val tigesByDiamClass = remember(tigesEssence) {
        tigesEssence.groupBy { it.diamCm.toInt() }
    }

    val specialTiges = remember(campaignTiges, essenceCode) {
        campaignTiges.filter { t ->
            t.essenceCode.equals(essenceCode, true) &&
                (t.categorie?.uppercase(Locale.getDefault()) in specialCategories)
        }
    }

    // Qualité bois — optionnel
    var showQualityDialog by remember { mutableStateOf(false) }
    var qualityTargetTigeId by remember { mutableStateOf<String?>(null) }
    var qualityTargetDiam by remember { mutableStateOf(30.0) }
    val essenceCategorie by produceState<String?>(initialValue = null, key1 = essenceRepository, key2 = essenceCode) {
        value = try {
            essenceRepository?.getEssenceByCode(essenceCode)?.first()?.categorie
        } catch (_: Throwable) { null }
    }

    var showSpecialList by remember { mutableStateOf(false) }

    var showSpecialDialog by remember { mutableStateOf(false) }
    var specialType by remember { mutableStateOf<SpecialTreeType?>(null) }
    var specialDiameterInput by remember { mutableStateOf("") }
    var specialHeightInput by remember { mutableStateOf("") }
    var specialParasiteInput by remember { mutableStateOf("") }
    var specialNoteInput by remember { mutableStateOf("") }

    fun openSpecialDialog(type: SpecialTreeType) {
        specialType = type
        specialDiameterInput = ""
        specialHeightInput = ""
        specialParasiteInput = ""
        specialNoteInput = ""
        showSpecialDialog = true
    }

    // Classes de base (paramètres) + extensions locales via un petit bouton +
    val baseClasses by produceState(initialValue = (5..120 step 5).toList(), key1 = calculator) {
        value = try {
            val list = calculator?.diameterClasses()
            if (!list.isNullOrEmpty()) list else (5..120 step 5).toList()
        } catch (_: Throwable) {
            (5..120 step 5).toList()
        }
    }
    var extraClasses by remember { mutableStateOf<List<Int>>(emptyList()) }
    val classes = remember(baseClasses, extraClasses, counts) {
        // Toujours inclure les classes réellement utilisées dans les tiges
        (baseClasses + extraClasses + counts.keys).distinct().sorted()
    }

    val orderedClasses = remember(classes) { classes }

    val heightModes by produceState<List<HeightModeEntry>>(
        initialValue = emptyList(),
        key1 = calculator,
        key2 = classes,
        key3 = tigesEssence.size
    ) {
        value = try {
            if (calculator == null) emptyList() else calculator.loadSynthesisParams().heightModes
        } catch (_: Throwable) {
            emptyList()
        }
    }

    val countByCircumference by userPreferences.countByCircumference.collectAsStateWithLifecycle(initialValue = false)
    val countingTipDismissed by userPreferences.countingTipDismissed.collectAsStateWithLifecycle(initialValue = true)
    val essenceOrder by remember(userPreferences, placetteId) { userPreferences.essenceOrderFlow(placetteId) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val catalog by remember(essenceRepository) {
        (essenceRepository?.getAllEssences() ?: flowOf(emptyList())).catch { error ->
            if (error is CancellationException) throw error
            emit(emptyList())
        }
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val essenceChoices = remember(essenceOrder, campaignTiges, catalog, essenceCode) {
        val byCode = catalog.associateBy { it.code.trim().uppercase() }
        (essenceOrder + campaignTiges.map { it.essenceCode } + essenceCode)
            .filter { it.isNotBlank() }
            .distinctBy { it.trim().uppercase() }
            .map { code -> byCode[code.trim().uppercase()] ?: Essence(code, code, null, null) }
    }
    val essenceName = essenceChoices.firstOrNull { it.code.equals(essenceCode, ignoreCase = true) }?.name ?: essenceCode

    // Tarif actif — déterminer si les hauteurs sont requises
    val activeTarifMethod by produceState<TarifMethod?>(initialValue = null, key1 = calculator) {
        value = try {
            val params = calculator?.loadSynthesisParams()
            params?.tarifSelection?.method?.let { TarifMethod.fromCode(it) }
        } catch (_: Throwable) { null }
    }
    val tarifRequiresHeight = remember(activeTarifMethod) {
        activeTarifMethod?.let { TarifCalculator.requiresHeight(it) } ?: true
    }

    val missingHeightClasses = remember(tigesEssence, orderedClasses, martelageHeights, tarifRequiresHeight) {
        if (!tarifRequiresHeight) emptyList()
        else {
            val manual = martelageHeights[normalizedEssenceCode].orEmpty()
            orderedClasses.filter { d ->
                val list = tigesByDiamClass[d].orEmpty()
                list.isNotEmpty() && list.any { it.hauteurM == null } && manual[d] == null
            }
        }
    }

    // Classes avec des tiges (pour le dialogue filtré)
    val populatedClasses = remember(orderedClasses, tigesByDiamClass) {
        orderedClasses.filter { (tigesByDiamClass[it]?.size ?: 0) > 0 }
    }

    var showMissingHeightsDialog by remember { mutableStateOf(false) }
    var showSnoozeHeightsDialog by remember { mutableStateOf(false) }
    var showHeightMeasureDialog by rememberSaveable { mutableStateOf(false) }
    val skipWaistWarning by userPreferences.skipWaistWarning.collectAsStateWithLifecycle(initialValue = false)
    val phoneHeightMPref by userPreferences.phoneHeightM.collectAsStateWithLifecycle(initialValue = 1.5f)
    var snoozeHours by rememberSaveable { mutableStateOf(1) }
    var skipMissingHeightsPrompt by rememberSaveable { mutableStateOf(false) }
    val heightPromptSnoozeUntilMs by userPreferences.heightPromptSnoozeUntilMs.collectAsStateWithLifecycle(initialValue = 0L)
    val isHeightPromptSnoozed = heightPromptSnoozeUntilMs > System.currentTimeMillis()

    val safeNavigateBack = {
        if (canWrite && !skipMissingHeightsPrompt && !isHeightPromptSnoozed && missingHeightClasses.isNotEmpty() && calculator != null) {
            showMissingHeightsDialog = true
        } else {
            onNavigateBack()
        }
    }

    BackHandler {
        safeNavigateBack()
    }


    // Les brouillons et le retour du viseur appartiennent à une seule campagne et à son essence.
    val account = identityRepository?.session?.collectAsStateWithLifecycle()?.value?.accountId
    val generation = identityRepository?.sessionGeneration?.collectAsStateWithLifecycle()?.value
    val heightScope = listOf(account, generation?.toString(), parcelleId, placetteId, essenceCode,
        selectedSession.session?.sessionId).joinToString("|")
    var draftScope by rememberSaveable { mutableStateOf<String?>(null) }
    var showHeightDialog by rememberSaveable { mutableStateOf(false) }
    val heightByClassInput = rememberSaveable(saver = androidx.compose.runtime.saveable.mapSaver(
        save = { values: androidx.compose.runtime.snapshots.SnapshotStateMap<Int,String> ->
            values.mapKeys { it.key.toString() }
        },
        restore = { saved -> mutableStateMapOf<Int,String>().apply {
            saved.forEach { (k,v) -> put(k.toInt(),v as String) }
        } }
    )) { mutableStateMapOf<Int,String>() }
    var editedHeights by rememberSaveable { mutableStateOf(intArrayOf()) }
    var selectedHeightClass by rememberSaveable { mutableStateOf<Int?>(null) }
    var cameraClass by rememberSaveable { mutableStateOf<Int?>(null) }
    var latestAddition by remember(scopeKey, essenceCode, canWrite) { mutableStateOf<String?>(null) }
    val grid = rememberLazyGridState()
    fun clearHeightDraft() {
        cameraClass = null
        selectedHeightClass = null
        heightByClassInput.clear()
        draftScope = null
        editedHeights = intArrayOf()
    }
    fun editHeight(diameter: Int, text: String) {
        heightByClassInput[diameter] = text
        if (diameter !in editedHeights) editedHeights = editedHeights + diameter
    }
    fun openHeights(measure: Boolean) {
        val fixed = heightModes.filter { it.essence.equals(essenceCode,true) &&
            it.mode.equals("FIXED",true) && (it.fixed ?: 0.0) > 0.0 }.associate { it.diamClass to it.fixed }
        val manual = martelageHeights[normalizedEssenceCode].orEmpty()
        clearHeightDraft()
        draftScope = heightScope
        populatedClasses.forEach { d ->
            val trees = tigesByDiamClass[d].orEmpty()
            val measured = trees.mapNotNull { it.hauteurM }
            val height = if (selectedSession.managed) measured.takeIf { it.isNotEmpty() && it.size == trees.size }?.average()
                else manual[d] ?: fixed[d]
            heightByClassInput[d] = height?.let { String.format(Locale.getDefault(),"%.2f",it)
                .trimEnd('0').trimEnd(',', '.') } ?: ""
        }
        selectedHeightClass = TreeHeightRules.singleDestination(populatedClasses, heightByClassInput)
            ?: populatedClasses.firstOrNull { heightByClassInput[it].isNullOrBlank() }
            ?: populatedClasses.firstOrNull()
        showHeightDialog = selectedHeightClass != null
        // Avec plusieurs classes, l'utilisateur choisit d'abord la destination.
        showHeightMeasureDialog = measure && populatedClasses.size == 1
    }


    LaunchedEffect(canWrite, selectedSession.session?.sessionId) {
        // A stale dialog or Undo must not survive a pause, closure or campaign switch.
        snackbar.currentSnackbarData?.dismiss()
        showQualityDialog = false
        showSpecialDialog = false
        showMissingHeightsDialog = false
        showSnoozeHeightsDialog = false
    }

    LaunchedEffect(sessionsReady, canKeepHeightDraft, heightScope) {
        // Au retour d'une rotation, attendre la campagne avant de décider si le brouillon est encore valide.
        if (sessionsReady && (!canKeepHeightDraft || draftScope != heightScope)) {
            showHeightDialog = false
            showHeightMeasureDialog = false
            clearHeightDraft()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    val title = if (essenceChoices.size > 1) stringResource(R.string.essence_counting_title) else essenceName
                    Column {
                        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold)
                        val location = listOfNotNull(parcelName,plotName).filter { it.isNotBlank() }.joinToString(" · ")
                        if (location.isNotEmpty()) Text(listOf(location, selectedSession.session?.revisionNumber?.let { "R$it" }).filterNotNull().joinToString(" · "),style = MaterialTheme.typography.bodySmall,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = safeNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = {
                        showSpecialList = !showSpecialList
                        playClickFeedback()
                    }) {
                        Icon(
                            imageVector = Icons.Default.Eco,
                            contentDescription = stringResource(if (showSpecialList) R.string.hide_special_trees else R.string.show_special_trees),
                            tint = if (showSpecialList) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(enabled = canWrite, onClick = {
                        playClickFeedback()
                        val lastTige = tigesEssence.maxByOrNull { it.timestamp }
                        if (lastTige != null) {
                            qualityTargetTigeId = lastTige.id
                            qualityTargetDiam = lastTige.diamCm
                            showQualityDialog = true
                        } else {
                            scope.launch {
                                snackbar.showSnackbar(appContext.getString(R.string.no_tige_to_remove_for_diameter_format, 0))
                            }
                        }
                    }) {
                        Icon(Icons.Default.Star, contentDescription = stringResource(R.string.quality_assess))
                    }
                    IconButton(enabled = canWrite, onClick = {
                        playClickFeedback()
                        val currentMax = classes.maxOrNull() ?: 0
                        val next = if (currentMax < 5) 5 else currentMax + 5
                        if (next !in classes) {
                            extraClasses = extraClasses + next
                        }
                    }) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = stringResource(
                                if (countByCircumference) R.string.counting_add_circumference_class else R.string.add_diameter_class
                            ),
                        )
                    }
                }
            )
        }
    ) { padding ->
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            val headerMax = (maxHeight - 225.dp).coerceAtLeast(92.dp)
            Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
            Column(Modifier.fillMaxWidth().heightIn(max = headerMax).verticalScroll(rememberScrollState())) {
            if (essenceChoices.size > 1) {
                EssenceShortcuts(essenceChoices, essenceCode, enabled = pendingWrites == 0) { code ->
                    if (pendingWrites == 0 && !code.equals(essenceCode, ignoreCase = true)) onSwitchEssence(code)
                }
                Spacer(Modifier.height(6.dp))
            }
            val campaignMessage = when {
                sessionUnavailable || selectedSession.inconsistent -> stringResource(R.string.essence_session_unavailable)
                !sessionsReady || reconcilingSession -> stringResource(R.string.essence_session_loading)
                !selectedSession.managed && sessionRepository != null -> stringResource(R.string.martelage_plot_start_required)
                !selectedSession.managed -> stringResource(R.string.essence_session_legacy)
                selectedSession.session?.recoveryRequired == true -> stringResource(R.string.essence_session_recovery)
                selectedSession.session?.martelageState == MartelageStates.PAUSED -> stringResource(R.string.essence_session_paused)
                selectedSession.session?.martelageState == MartelageStates.CLOSED -> stringResource(
                    R.string.essence_session_closed, selectedSession.session?.revisionNumber ?: 1
                )
                else -> stringResource(R.string.essence_session_running, selectedSession.session?.revisionNumber ?: 1)
            }
            if (!canWrite || !selectedSession.managed) {
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp)) {
                    Text(campaignMessage,style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth().padding(8.dp))
                }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),verticalAlignment = Alignment.CenterVertically) {
                SpecialTreeButton(label = stringResource(R.string.special_tree_dying), enabled = canWrite) {
                    playClickFeedback()
                    openSpecialDialog(SpecialTreeType.DEPERISSANT)
                }
                SpecialTreeButton(label = stringResource(R.string.special_tree_bio), enabled = canWrite) {
                    playClickFeedback()
                    openSpecialDialog(SpecialTreeType.ARBRE_BIO)
                }
                SpecialTreeButton(label = stringResource(R.string.special_tree_dead), enabled = canWrite) {
                    playClickFeedback()
                    openSpecialDialog(SpecialTreeType.MORT)
                }
                SpecialTreeButton(label = stringResource(R.string.special_tree_parasite), enabled = canWrite) {
                    playClickFeedback()
                    openSpecialDialog(SpecialTreeType.PARASITE)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Compteur G/ha live
            val gTotal = remember(tigesEssence) {
                tigesEssence.sumOf { t ->
                    val r = t.diamCm / 200.0
                    kotlin.math.PI * r * r
                }
            }
            val gHa = remember(gTotal, savedSurface) {
                val s = savedSurface
                if (s != null && s > 0.0) gTotal * 10_000.0 / s else null
            }

            val heightSetCount = populatedClasses.count { d ->
                martelageHeights[normalizedEssenceCode]?.get(d) != null ||
                    tigesByDiamClass[d].orEmpty().all { it.hauteurM != null }
            }
            val needsHeight = tarifRequiresHeight && heightSetCount < populatedClasses.size
            val colors = MaterialTheme.colorScheme
            val amber = needsHeight && colors.surface.luminance() > 0.5f
            Surface(shape = RoundedCornerShape(19.dp), color = colors.surface,
                border = BorderStroke(1.dp,colors.outlineVariant),shadowElevation = 1.dp) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp),verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.field_total),style = MaterialTheme.typography.labelMedium)
                            Text(if (tigesEssence.size==1) stringResource(R.string.field_tree)
                                else stringResource(R.string.field_trees,tigesEssence.size),
                                style = MaterialTheme.typography.titleMedium,fontWeight = FontWeight.Bold)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(if (gHa != null) "G · m²/ha" else "G · m²", style = MaterialTheme.typography.labelMedium)
                            Text(if (gHa != null) String.format("%.2f",gHa) else String.format("%.3f",gTotal),
                                style = MaterialTheme.typography.titleMedium,fontWeight = FontWeight.Bold)
                        }
                        Surface(onClick = { playClickFeedback(); openHeights(false) },
                            enabled = calculator != null && canWrite && populatedClasses.isNotEmpty(),
                            modifier = Modifier.heightIn(min=48.dp).testTag("compteur_hauteurs"),
                            shape = RoundedCornerShape(14.dp),
                            color = if (amber) Color(0xFFFFEED5) else colors.primaryContainer,
                            contentColor = if (amber) Color(0xFF804508) else colors.onPrimaryContainer) {
                            Row(Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Default.Height,null,Modifier.size(18.dp))
                                Text(stringResource(R.string.field_heights),style = MaterialTheme.typography.labelLarge)
                                Text("$heightSetCount/${populatedClasses.size}",style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        val tariff = activeTarifMethod?.label.orEmpty()
                        val info = stringResource(when {
                            needsHeight -> R.string.field_needed
                            tarifRequiresHeight -> R.string.field_plate
                            else -> R.string.field_optional
                        })
                        Text(listOf(info,tariff).filter { it.isNotBlank() }.joinToString(" · "), Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)

            if (identityRepository != null && observationQualificationRepository != null &&
                businessReadAccess != null && sessionRepository != null) {
                ObservationQualificationEntry(
                    compact = true,
                    parcelleId = parcelleId,
                    placetteId = placetteId,
                    essenceCode = essenceCode,
                    essenceName = essenceName,
                    session = selectedSession.session,
                    observations = campaignTiges.filter { it.essenceCode.equals(essenceCode, true) },
                    available = sessionsReady && !sessionUnavailable && !reconcilingSession &&
                        selectedSession.managed && !selectedSession.inconsistent,
                    identityRepository = identityRepository,
                    businessReadAccess = businessReadAccess,
                    tigeRepository = tigeRepository,
                    sessionRepository = sessionRepository,
                    qualificationRepository = observationQualificationRepository,
                    onSaved = { scope.launch {
                        snackbar.showSnackbar(appContext.getString(R.string.observation_qualification_saved))
                    } },
                )
            }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))

            if (!countingTipDismissed) {
                TipCard(
                    tipKey = "essences_tip",
                    title = stringResource(R.string.tip_essences_title),
                    message = stringResource(R.string.tip_essences_msg),
                    onDismiss = {
                        scope.launch(start = CoroutineStart.UNDISPATCHED) {
                            try {
                                withContext(NonCancellable) { userPreferences.dismissCountingTip() }
                            } catch (_: IOException) {
                                snackbar.showSnackbar(appContext.getString(R.string.tip_dismissal_save_failed))
                            }
                        }
                    },
                )
                Spacer(Modifier.height(8.dp))
            }
            }
            if (showSpecialList) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(4.dp)
                ) {
                    items(specialTiges, key = { it.id }) { t ->
                        SpecialTreeCard(
                            tige = t,
                            enabled = canWrite,
                            onLongPress = {
                                playClickFeedback()
                                scope.launch {
                                    if (writeObservation { tigeRepository.deleteTige(t.id) }) {
                                        snackbar.showSnackbar(appContext.getString(R.string.tree_deleted))
                                    }
                                }
                            }
                        )
                    }
                }
            } else {
                CountingMeasureSelector(
                    circumference = countByCircumference,
                    onSelect = { value -> scope.launch { userPreferences.setCountByCircumference(value) } },
                )

                val groups = remember(orderedClasses) { orderedClasses.chunked(6) }
                val highlighted by remember(grid,groups) { derivedStateOf {
                    if (!grid.canScrollForward && grid.canScrollBackward) groups.lastIndex
                    else grid.firstVisibleItemIndex / 6
                } }
                val rail = rememberLazyListState()
                LaunchedEffect(highlighted) {
                    if (highlighted in groups.indices && rail.layoutInfo.visibleItemsInfo.none { it.index == highlighted })
                        rail.scrollToItem(highlighted)
                }
                LazyRow(Modifier.fillMaxWidth().padding(vertical = 5.dp).selectableGroup(), state = rail,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    items(groups.size) { i ->
                        val group = groups[i]
                        fun ref(d: Int): Int = if (countByCircumference) (d * PI).roundToInt() else d
                        val label = "${ref(group.first())}–${ref(group.last())}"
                        val active = i == highlighted
                        val description = stringResource(R.string.field_show_range,label)
                        Surface(onClick = {
                            scope.launch { grid.scrollToItem(i * 6) }
                        }, modifier = Modifier.fillParentMaxWidth(0.237f).heightIn(min = 48.dp)
                            .testTag("plage_${group.first()}").semantics {
                                selected = active
                                contentDescription = description
                            }, shape = RoundedCornerShape(14.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(label,style = MaterialTheme.typography.labelLarge,
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                if (active) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp)
                                    .size(22.dp,3.dp).background(MaterialTheme.colorScheme.primary,RoundedCornerShape(3.dp)))
                            }
                        }
                    }
                }
                LazyVerticalGrid(
                    modifier = Modifier.weight(1f).fillMaxWidth().testTag("classes_diametre"),
                    state = grid, columns = GridCells.Fixed(if (LocalDensity.current.fontScale > 1.4f) 2 else 3),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 5.dp)
                ) {

                    items(orderedClasses, key = { it }) { d ->
                        val count = counts[d] ?: 0
                        val measureLabel = if (countByCircumference) {
                            stringResource(R.string.counting_circumference_value_format, PI * d)
                        } else {
                            stringResource(R.string.diameter_cm_value_format, d)
                        }
                        val hStatus = if (count > 0 && tarifRequiresHeight) {
                            val tiges = tigesByDiamClass[d].orEmpty()
                            val manual = martelageHeights[normalizedEssenceCode]?.get(d)
                            when {
                                tiges.all { it.hauteurM != null } -> HeightStatus.MEASURED
                                manual != null -> HeightStatus.SET
                                else -> HeightStatus.MISSING
                            }
                        } else HeightStatus.NONE
                        DiameterCard(
                            measureLabel = measureLabel,
                            diameterReference = if (countByCircumference) {
                                stringResource(R.string.counting_diameter_reference, d)
                            } else null,
                            count = count,
                            enabled = canWrite,
                            heightStatus = hStatus,
                            onTap = {
                                playClickFeedback()
                                scope.launch {
                                    val id = UUID.randomUUID().toString()
                                    // Récupérer un point GPS existant pour cette classe+essence
                                    val existingGps = tigesEssence
                                        .filter { it.diamCm.toInt() == d && it.gpsWkt != null }
                                        .maxByOrNull { it.timestamp }

                                    val ok = writeObservation { sessionId ->
                                        tigeRepository.insertTige(
                                            com.forestry.counter.domain.model.Tige(
                                                id = id,
                                                parcelleId = parcelleId,
                                                placetteId = placetteId,
                                                essenceCode = essenceCode,
                                                diamCm = d.toDouble(),
                                                hauteurM = null,
                                                gpsWkt = existingGps?.gpsWkt,
                                                precisionM = existingGps?.precisionM,
                                                altitudeM = existingGps?.altitudeM,
                                                note = null,
                                                produit = null,
                                                fCoef = null,
                                                valueEur = null,
                                                sessionId = sessionId
                                            )
                                        )
                                    }
                                    if (ok) {
                                        // Déclencher le GPS immédiatement — persiste même si l'utilisateur quitte
                                        // Seulement si pas de point GPS existant pour cette classe
                                        if (existingGps == null) {
                                            captureGpsForTige(id)
                                        }
                                        latestAddition = id
                                    }
                                }
                            },
                            onLongPress = {
                                playClickFeedback()
                                scope.launch {
                                    val target = tigesByDiamClass[d].orEmpty().maxByOrNull { it.timestamp }
                                    if (target == null) {
                                        snackbar.showSnackbar(appContext.getString(R.string.counting_empty_class, measureLabel))
                                    } else if (writeObservation { tigeRepository.deleteTige(target.id) }) {
                                        if (target.id == latestAddition) latestAddition = null
                                        snackbar.showSnackbar(appContext.getString(R.string.tree_deleted))
                                    }
                                }
                            }
                        )
                    }
                }

                Row(Modifier.fillMaxWidth().padding(top=3.dp),verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(if (canWrite) R.string.field_tip else R.string.essence_session_read_only),
                        Modifier.weight(1f),style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = {
                        val id = latestAddition ?: return@TextButton
                        latestAddition = null
                        scope.launch {
                            if (writeObservation { tigeRepository.deleteTige(id) })
                                snackbar.showSnackbar(appContext.getString(R.string.add_undone))
                        }
                    }, enabled = canWrite && latestAddition != null && pendingWrites == 0) {
                        Icon(Icons.AutoMirrored.Filled.Undo,null,Modifier.size(17.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(stringResource(R.string.undo))
                    }
                    IconButton(onClick = { showSpecialList = true }) {
                        Icon(Icons.Default.Layers, stringResource(R.string.show_special_trees))
                    }
                }

            }
        }
        }
    }

    val d = selectedHeightClass
    if (showHeightDialog && draftScope == heightScope && d != null && d in populatedClasses && calculator != null && canKeepHeightDraft) {
        if (showHeightMeasureDialog) {
            TreeHeightMeasureDialog(
                skipWaistWarning = skipWaistWarning, phoneHeightM = phoneHeightMPref,
                target = "$essenceName · Ø $d cm",
                onDismiss = { showHeightMeasureDialog = false },
                onResult = { measured ->
                    // La destination a été choisie avant de quitter la saisie.
                    editHeight(d, String.format(Locale.getDefault(),"%.1f",measured))
                    cameraClass = d
                    showHeightMeasureDialog = false
                },
                onPhoneHeightConfirmed = { height -> scope.launch { userPreferences.setPhoneHeightM(height) } },
                onSkipWarningForever = { scope.launch { userPreferences.setSkipWaistWarning(true) } }
            )
        } else {
            val value = heightByClassInput[d].orEmpty()
            val changes = editedHeights.filter { it in populatedClasses && !heightByClassInput[it].isNullOrBlank() }.toSet()
            val trees = tigesByDiamClass[d].orEmpty()
            val partial = trees.any { it.hauteurM == null }
            val recorded = if (selectedSession.managed) trees.count { it.hauteurM != null }
                else if (martelageHeights[normalizedEssenceCode]?.get(d) != null || !partial) trees.size else 0
            FieldHeightEntry(
                species = listOfNotNull(essenceName,plotName).joinToString(" · "), classes = populatedClasses,
                diameter = d, count = trees.size, measuredCount = recorded, tariff = activeTarifMethod?.label.orEmpty(),
                required = tarifRequiresHeight, value = value, measured = cameraClass == d, modified = changes,
                canSave = canWrite && pendingWrites == 0 &&
                    !hasInvalidHeightInput(changes.map { heightByClassInput[it].orEmpty() }),
                onEdit = { text -> editHeight(d,text); cameraClass = null },
                onChoose = { selectedHeightClass = it },
                onMeasure = { showHeightMeasureDialog = true },
                onFillBlanks = {
                    if (parseHeightInputMean(value).first != null) {
                        populatedClasses.filter { heightByClassInput[it].isNullOrBlank() &&
                            tigesByDiamClass[it].orEmpty().none { tree -> tree.hauteurM != null }
                        }.forEach { editHeight(it,value) }
                    }
                },
                onDismiss = { showHeightDialog = false },
                onSave = {

                scope.launch {
                    // Ne pas enregistrer les classes valides en ignorant une autre saisie invalide.
                    if (hasInvalidHeightInput(changes.map { heightByClassInput[it].orEmpty() })) {
                        snackbar.showSnackbar(appContext.getString(R.string.height_input_invalid))
                        return@launch
                    }
                    val cleaned: Map<Int, Double> = changes.mapNotNull { d ->
                        val (mean, _) = parseHeightInputMean(heightByClassInput[d] ?: "")
                        if (mean != null && mean > 0.0) d to mean else null
                    }.toMap()

                    if (cleaned.isEmpty()) {
                        snackbar.showSnackbar(appContext.getString(R.string.no_valid_height_entered))
                        return@launch
                    }

                    val saved = writeObservation { sessionId ->
                        if (sessionId != null) {
                            // Une moyenne présentée à l'ouverture ne doit jamais réécrire les autres classes.
                            val incomplete = tigesByDiamClass.filterValues { trees ->
                                trees.any { it.hauteurM == null }
                            }.keys
                            val changes = tigesEssence.mapNotNull { tree ->
                                val diameter = tree.diamCm.toInt()
                                val height = cleaned[diameter] ?: return@mapNotNull null
                                if (diameter in incomplete && tree.hauteurM != null) return@mapNotNull null
                                tree to height
                            }.toMap()
                            tigeRepository.setSessionHeights(sessionId, changes)
                        } else {
                            userPreferences.mergeMartelageHeights(
                                setOf(scopeKey, "PARCELLE_${parcelleId}"), normalizedEssenceCode, cleaned
                            )
                            cleaned.forEach { (d, height) ->
                                calculator.setHeightMode(HeightModeEntry(
                                    essence = essenceCode,
                                    diamClass = d,
                                    mode = "FIXED",
                                    fixed = height,
                                ))
                            }
                        }
                    }

                    if (saved) {
                        showHeightDialog = false
                        clearHeightDraft()
                        snackbar.showSnackbar(appContext.getString(R.string.heights_saved))
                    }
                }
            }
            )
        }
    }

    if (showMissingHeightsDialog && canWrite) {
        fun configureHeights(measure: Boolean) {
            showMissingHeightsDialog = false
            openHeights(measure)
        }
        SurveyMissingHeightsDialog(
            essenceName = essenceName,
            tarifLabel = activeTarifMethod?.label.orEmpty(),
            missingClasses = missingHeightClasses,
            onDismiss = { showMissingHeightsDialog = false },
            onConfigure = { configureHeights(measure = false) },
            onMeasure = { configureHeights(measure = true) },
            onSkip = {
                showMissingHeightsDialog = false
                skipMissingHeightsPrompt = true
                onNavigateBack()
            },
            onSnooze = {
                showMissingHeightsDialog = false
                snoozeHours = 1
                showSnoozeHeightsDialog = true
            },
        )
    }

    if (showSnoozeHeightsDialog && canWrite) {
        SurveyHeightReminderDialog(
            hours = snoozeHours,
            onSelect = { snoozeHours = it },
            onDismiss = { showSnoozeHeightsDialog = false },
            onConfirm = {
                val hours = snoozeHours.coerceAtLeast(1)
                showSnoozeHeightsDialog = false
                skipMissingHeightsPrompt = true
                scope.launch {
                    userPreferences.snoozeHeightPromptForHours(hours)
                    snackbar.showSnackbar(appContext.getString(R.string.mandatory_heights_snoozed_format, hours))
                }
                onNavigateBack()
            },
        )
    }

    if (showSpecialDialog && specialType != null && canWrite) {
        val type = specialType ?: return
        val titleRes = when (type) {
            SpecialTreeType.DEPERISSANT -> R.string.add_dying_tree_title
            SpecialTreeType.ARBRE_BIO -> R.string.add_bio_tree_title
            SpecialTreeType.MORT -> R.string.add_dead_tree_title
            SpecialTreeType.PARASITE -> R.string.add_parasitized_tree_title
        }
        AppMiniDialog(
            onDismissRequest = { showSpecialDialog = false },
            animationsEnabled = animationsEnabled,
            icon = Icons.Default.Eco,
            title = stringResource(titleRes),
            confirmText = stringResource(R.string.validate),
            confirmEnabled = canWrite,
            dismissText = stringResource(R.string.cancel),
            onConfirm = {
                val diam = specialDiameterInput.replace(',', '.').toDoubleOrNull()
                val h = specialHeightInput.replace(',', '.').toDoubleOrNull()
                if (diam == null || !diam.isFinite() || diam <= 0.0) {
                    scope.launch { snackbar.showSnackbar(appContext.getString(R.string.invalid_diameter)) }
                    return@AppMiniDialog
                }
                // Une hauteur inconnue reste vide ; une saisie incorrecte ne devient pas un faux inconnu.
                if (specialHeightInput.isNotBlank() && (h == null || !h.isFinite() || h <= 0.0)) {
                    scope.launch { snackbar.showSnackbar(appContext.getString(R.string.observation_qualification_single_height_invalid)) }
                    return@AppMiniDialog
                }
                val id = UUID.randomUUID().toString()
                val categorie = when (type) {
                    SpecialTreeType.DEPERISSANT -> "DEPERISSANT"
                    SpecialTreeType.ARBRE_BIO -> "ARBRE_BIO"
                    SpecialTreeType.MORT -> "MORT"
                    SpecialTreeType.PARASITE -> "PARASITE"
                }
                val defects = if (type == SpecialTreeType.PARASITE && specialParasiteInput.isNotBlank()) {
                    listOf(specialParasiteInput.trim())
                } else {
                    null
                }
                showSpecialDialog = false
                scope.launch {
                    val ok = writeObservation { sessionId ->
                        tigeRepository.insertTige(
                            com.forestry.counter.domain.model.Tige(
                                id = id,
                                parcelleId = parcelleId,
                                placetteId = placetteId,
                                essenceCode = essenceCode,
                                diamCm = diam,
                                hauteurM = h,
                                gpsWkt = null,
                                precisionM = null,
                                altitudeM = null,
                                note = specialNoteInput.ifBlank { null },
                                produit = null,
                                fCoef = null,
                                valueEur = null,
                                numero = null,
                                categorie = categorie,
                                qualite = null,
                                defauts = defects,
                                photoUri = null,
                                sessionId = sessionId
                            )
                        )
                    }
                    if (ok) {
                        playClickFeedback()
                        captureGpsForTige(id)
                        snackbar.showSnackbar(appContext.getString(R.string.tree_added))
                    }
                }
            }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = specialDiameterInput,
                    onValueChange = { specialDiameterInput = it },
                    label = { Text(stringResource(R.string.diameter_cm_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = specialHeightInput,
                    onValueChange = { specialHeightInput = it },
                    label = { Text(stringResource(R.string.height_m_optional_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                if (type == SpecialTreeType.PARASITE) {
                    OutlinedTextField(
                        value = specialParasiteInput,
                        onValueChange = { specialParasiteInput = it },
                        label = { Text(stringResource(R.string.special_tree_parasite)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
                OutlinedTextField(
                    value = specialNoteInput,
                    onValueChange = { specialNoteInput = it },
                    label = { Text(stringResource(R.string.note_optional_label)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    // Dialogue d'évaluation qualité bois (optionnel)
    if (showQualityDialog && qualityTargetTigeId != null && canWrite) {
        val targetTige = tigesEssence.firstOrNull { it.id == qualityTargetTigeId }
        WoodQualityDialog(
            essenceCode = essenceCode,
            categorie = essenceCategorie,
            diamCm = qualityTargetDiam,
            hauteurM = targetTige?.hauteurM,
            initialDetail = targetTige?.qualiteDetail,
            animationsEnabled = animationsEnabled,
            onDismiss = { showQualityDialog = false },
            onConfirm = { grade, classification, detailJson ->
                showQualityDialog = false
                val tigeId = qualityTargetTigeId ?: return@WoodQualityDialog
                scope.launch {
                    val saved = writeObservation {
                        check(tigeRepository.updateTigeQuality(
                            tigeId = tigeId,
                            qualite = grade.ordinal,
                            produit = classification.primary.code,
                            qualiteDetail = detailJson
                        )) { "MARTELAGE_QUALITY_STATE_CHANGED" }
                    }
                    if (saved) {
                        snackbar.showSnackbar(
                            appContext.getString(
                                R.string.quality_saved,
                                grade.shortLabel,
                                classification.primary.label
                            )
                        )
                    }
                }
            }
        )
    }
}


private enum class HeightStatus { NONE, SET, MEASURED, MISSING }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EssenceShortcuts(
    essences: List<Essence>,
    selectedCode: String,
    enabled: Boolean,
    onSelect: (String) -> Unit,
) {
    val listState = rememberLazyListState()
    val activeIndex = essences.indexOfFirst { it.code.equals(selectedCode, ignoreCase = true) }
    LaunchedEffect(activeIndex, essences.size) {
        if (activeIndex > 0) {
            val layout = snapshotFlow { listState.layoutInfo }
                .first { it.totalItemsCount == essences.size && it.visibleItemsInfo.isNotEmpty() }
            val active = layout.visibleItemsInfo.firstOrNull { it.index == activeIndex }
            if (active == null || active.offset < layout.viewportStartOffset ||
                active.offset + active.size > layout.viewportEndOffset
            ) {
                listState.scrollToItem(activeIndex)
            }
        }
    }

    LazyRow(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        state = listState,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        columnItems(essences, key = { it.code }) { essence ->
            val selected = essence.code.equals(selectedCode, ignoreCase = true)
            val colors = MaterialTheme.colorScheme
            Surface(onClick = { onSelect(essence.code) },enabled = enabled,shape = RoundedCornerShape(15.dp),
                modifier = Modifier.heightIn(min=48.dp).semantics { this.selected = selected },
                color = if (selected) colors.primary else colors.surface,
                border = BorderStroke(1.dp,if (selected) colors.primary else colors.outlineVariant)) {
                Row(Modifier.padding(start=6.dp,end=11.dp,top=6.dp,bottom=6.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),verticalAlignment = Alignment.CenterVertically) {
                    ForestIllustration(essence.code,Modifier.size(34.dp).clip(RoundedCornerShape(11.dp))) {
                        Icon(Icons.Default.Eco,null,Modifier.size(24.dp))
                    }
                    Text(essence.name, Modifier.widthIn(max = 180.dp), maxLines = 2,
                        overflow = TextOverflow.Ellipsis,style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CountingMeasureSelector(circumference: Boolean, onSelect: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().background(colors.surfaceContainerHigh,RoundedCornerShape(17.dp))
        .padding(3.dp).selectableGroup(),horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(false,true).forEach { value ->
            val active = circumference == value
            Surface(onClick = { if (!active) onSelect(value) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics { selected = active },
                shape = RoundedCornerShape(14.dp),color = if (active) colors.surface else Color.Transparent) {
                Row(Modifier.padding(horizontal = 4.dp),horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically) {
                    if (active) Icon(Icons.Default.Check,null,Modifier.size(18.dp),tint = colors.primary)
                    Text(stringResource(if (value) R.string.counting_circumference_mode else R.string.counting_diameter_mode),
                        style = MaterialTheme.typography.labelLarge, color = if (active) colors.primary else colors.onSurfaceVariant,
                        textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DiameterCard(
    measureLabel: String,
    diameterReference: String?,
    count: Int,
    heightStatus: HeightStatus = HeightStatus.NONE,
    enabled: Boolean = true,
    onTap: () -> Unit,
    onLongPress: () -> Unit
) {

    val colors = MaterialTheme.colorScheme
    val highlighted = count > 0
    val shape = RoundedCornerShape(17.dp)
    val missing = heightStatus == HeightStatus.MISSING
    val statusText = if (missing) stringResource(R.string.height_status_missing) else null
    val add = stringResource(R.string.height_field_add)
    val remove = stringResource(R.string.field_remove)
    Surface(
        modifier = Modifier.fillMaxWidth().heightIn(min = if (diameterReference != null) 96.dp else 82.dp)
            .clip(shape).combinedClickable(enabled = enabled, onClickLabel = add, onLongClickLabel = remove,
                onClick = onTap, onLongClick = onLongPress)
            .semantics(mergeDescendants = true) { if (statusText != null) stateDescription = statusText },
        color = if (highlighted) colors.primaryContainer.copy(alpha = 0.68f) else colors.surface,
        border = BorderStroke(1.dp,if (highlighted) colors.primary else colors.outlineVariant),
        shape = shape
    ) {
        Box(contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 7.dp)) {
                Text(measureLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (diameterReference != null) Text(diameterReference,style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Surface(color = if (highlighted) colors.primary else colors.surfaceContainerHigh,
                    shape = RoundedCornerShape(16.dp)) {
                    Text(count.toString(), Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
            }
            if (missing) Box(Modifier.align(Alignment.TopEnd).padding(7.dp).size(8.dp)
                .background(if (colors.surface.luminance() > .5f) Color(0xFFB96809)
                    else colors.tertiary, RoundedCornerShape(4.dp)))
        }
    }
}


private enum class SpecialTreeType {
    DEPERISSANT,
    ARBRE_BIO,
    MORT,
    PARASITE
}

@Composable
private fun SpecialTreeButton(
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    OutlinedButton(onClick = onClick,enabled = enabled, modifier = Modifier.heightIn(min=48.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        border = BorderStroke(1.dp,MaterialTheme.colorScheme.outlineVariant)) {
        Text(label,style = MaterialTheme.typography.labelMedium)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SpecialTreeCard(
    tige: com.forestry.counter.domain.model.Tige,
    enabled: Boolean = true,
    onLongPress: () -> Unit
) {
    val catLabel = when (tige.categorie?.uppercase(Locale.getDefault())) {
        "DEPERISSANT" -> stringResource(R.string.special_tree_dying)
        "ARBRE_BIO" -> stringResource(R.string.special_tree_bio)
        "MORT" -> stringResource(R.string.special_tree_dead)
        "PARASITE" -> stringResource(R.string.special_tree_parasite)
        else -> stringResource(R.string.special_tree_special)
    }
    val parasite = tige.defauts?.joinToString(", ") ?: ""
    val diameterLabel = stringResource(R.string.diameter_cm_value_format, tige.diamCm.toInt())
    val heightLabel = tige.hauteurM?.let { stringResource(R.string.height_m_value_format, it) }
    val subtitle = buildString {
        append(diameterLabel)
        heightLabel?.let { append(" · $it") }
        if (parasite.isNotBlank()) {
            append(" · $parasite")
        }
    }

    ElevatedCard(
        modifier = Modifier
            .combinedClickable(enabled = enabled, onClick = {}, onLongClick = onLongPress),
        colors = CardDefaults.elevatedCardColors()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(catLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
