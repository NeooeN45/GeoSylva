package com.forestry.counter.presentation.screens.forestry

import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.Park
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.forestry.counter.R
import com.forestry.counter.domain.calculation.*
import com.forestry.counter.domain.usecase.export.woodVolume
import java.util.Locale
import kotlin.math.abs

internal data class CubageDraft(val tariff: FamilyTariff?, val action: DefaultAction = DefaultAction.KEEP) {
    fun marked(memory: FamilyTariffMemory) = when (action) {
        DefaultAction.KEEP -> tariff != null && tariff == memory.default
        DefaultAction.SET -> true
        DefaultAction.CLEAR -> false
    }
}

internal data class CubageEdit(val family: CubageFamily, val add: Boolean)

internal fun alternatives(base: FamilyTariff): List<FamilyTariff> {
    val other = if (base.series == SchaefferSeries.RAPID) SchaefferSeries.SLOW else SchaefferSeries.RAPID
    return listOf(base, base.copy(series = other), base.copy(number = if (base.number < 20) base.number + 1 else 19))
}

/** L'ouverture borne tous les essais. Aucun choix n'est écrit dans les préférences avant confirmation. */
internal class CubageDrafts(val opening: FamilyCubageOpening) {
    val groups = opening.groups
    var choices by mutableStateOf(groups.mapValues { CubageDraft(it.value.memory.suggested) })
        private set
    val tariffs get() = choices.mapValues { it.value.tariff }
    val total get() = opening.preview(tariffs)
    var comparing by mutableStateOf(false)
    var family by mutableStateOf(groups.keys.first())
    var trial by mutableStateOf(emptyMap<CubageFamily, FamilyTariff>())
    var options by mutableStateOf(emptyMap<CubageFamily, List<FamilyTariff>>())
    var editor by mutableStateOf<CubageEdit?>(null)
    var help by mutableStateOf(false)
    var review by mutableStateOf(false)

    fun edit(group: CubageFamily, draft: CubageDraft) {
        if (choices.getValue(group).tariff != draft.tariff) options = options - group
        choices = choices + (group to draft)
        family = group
        editor = null
    }

    fun compare() {
        if (total == null) return
        trial = choices.mapValues { requireNotNull(it.value.tariff) }
        options = trial.mapValues { (id, tariff) -> options[id] ?: alternatives(tariff) }
        comparing = true
    }

    fun applyTrial() {
        val previous = choices.getValue(family)
        val chosen = trial.getValue(family)
        if (previous.tariff != chosen) {
            // Le tarif d'essai ne prend pas implicitement la place du choix par défaut.
            val action = if (previous.action == DefaultAction.CLEAR) DefaultAction.CLEAR else DefaultAction.KEEP
            choices = choices + (family to CubageDraft(chosen, action))
            options = options + (family to (listOf(chosen) + (options.getValue(family) - chosen)))
        }
        comparing = false
    }

    fun add(tariff: FamilyTariff) {
        val current = options.getValue(family)
        if (!tariff.valid || tariff in current) return
        options = options + (family to (current + tariff))
        trial = trial + (family to tariff)
        editor = null
    }

    fun remove(tariff: FamilyTariff) {
        val reference = requireNotNull(choices.getValue(family).tariff)
        if (tariff == reference) return
        options = options + (family to (options.getValue(family) - tariff))
        if (trial[family] == tariff) trial = trial + (family to reference)
        editor = null
    }
}

internal val cubageLight: Boolean
    @Composable get() = MaterialTheme.colorScheme.surface.luminance() > .5f

internal val cubagePaper: Color
    @Composable get() = if (cubageLight) Color(0xFFFDFCF9) else MaterialTheme.colorScheme.surface

@Composable
internal fun cubageAccent(group: CubageFamily? = null): Color = when {
    !cubageLight -> MaterialTheme.colorScheme.primary
    group == CubageFamily.RESINEUX -> Color(0xFF075C70)
    else -> Color(0xFF00543F)
}

@Composable
internal fun cubageTint(group: CubageFamily) = when {
    !cubageLight -> MaterialTheme.colorScheme.surfaceContainerHigh
    group == CubageFamily.RESINEUX -> Color(0xFFE6F1F4)
    else -> Color(0xFFEBF3E7)
}

@Composable
internal fun familyTitle(group: CubageFamily) = stringResource(
    if (group == CubageFamily.FEUILLUS) R.string.family_cubage_broad else R.string.family_cubage_conifer
)

@Composable
internal fun seriesLabel(series: SchaefferSeries) = stringResource(
    if (series == SchaefferSeries.RAPID) R.string.class_volume_rapid else R.string.class_volume_slow
)

@Composable
internal fun tariffLabel(tariff: FamilyTariff) =
    stringResource(R.string.cub_v2_pair, seriesLabel(tariff.series), tariff.number)

@Composable
internal fun stemCount(count: Int) = pluralStringResource(R.plurals.family_cubage_stems, count, count)

@Composable
internal fun speciesTitle(group: FamilyPrompt) = group.speciesNames.singleOrNull()
    ?: pluralStringResource(R.plurals.species_count, group.speciesNames.size, group.speciesNames.size)

@Composable
internal fun diameterLabel(group: FamilyPrompt): String {
    val diameters = group.diameters.keys
    return if (diameters.size == 1) stringResource(R.string.cub_v2_diameter, diameters.single())
    else stringResource(R.string.cub_v2_span, diameters.min(), diameters.max())
}

@Composable
internal fun CubagePhoto(family: CubageFamily, group: FamilyPrompt, size: Int) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(cubageTint(family)), contentAlignment = Alignment.Center) {
        ForestIllustration(group.speciesCode.orEmpty(), Modifier.fillMaxSize()) {
            Icon(if (family == CubageFamily.FEUILLUS) Icons.Outlined.Eco else Icons.Outlined.Park, null,
                Modifier.fillMaxSize(.58f), tint = cubageAccent(family))
        }
    }
}

@Composable
internal fun CubageButton(label: String, tag: String, enabled: Boolean, group: CubageFamily? = null,
    arrow: Boolean = false, onClick: () -> Unit) {
    val color = cubageAccent(group)
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag(tag), enabled,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color,
            contentColor = if (color.luminance() > .5f) Color.Black else Color.White)) {
        Text(label, Modifier.weight(1f, fill = false), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        Spacer(Modifier.width(10.dp))
        Icon(if (arrow) Icons.AutoMirrored.Filled.ArrowForward else Icons.Default.Check, null)
    }
}

@Composable
internal fun CubageCheck(label: String, tag: String, checked: Boolean, enabled: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(tag)
        .toggleable(checked, enabled, Role.Checkbox, change), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, null, enabled = enabled, colors = CheckboxDefaults.colors(checkedColor = cubageAccent()))
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Le sélecteur occupe l'écran de synthèse. Le retour depuis la comparaison annule la simulation. */
@Composable
fun FamilyCubagePanel(
    opening: FamilyCubageOpening,
    onConfirm: (Map<CubageFamily, FamilySelection>) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    sector: String = "",
    subtitle: String = "",
    details: String = sector,
    onBack: () -> Unit = {},
    onSkip: (() -> Unit)? = null,
) {
    if (opening.issue != null) {
        Text(stringResource(issueMessage(opening.issue)), color = MaterialTheme.colorScheme.onSurfaceVariant)
        opening.survey?.let { AdditionalCubageEntry(it, details, enabled) }
        return
    }
    key(opening) {
        val state = remember { CubageDrafts(opening) }
        val back = { if (state.comparing) state.comparing = false else onBack() }
        val hostInsets = WindowInsets.safeDrawing
        Dialog(onDismissRequest = back, properties = DialogProperties(
            usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false
        )) {
            CubageWindow()
            Surface(modifier.fillMaxSize(), color = cubagePaper, contentColor = MaterialTheme.colorScheme.onSurface) {
                val safeArea = hostInsets.union(WindowInsets.safeDrawing).asPaddingValues()
                CubageContent(state, sector, subtitle, details, enabled, back, safeArea)
            }
            CubageOverlays(state, details, subtitle, enabled, onSkip, onConfirm)
        }
    }
}

/** La fenêtre flottante Android peut décaler le contenu sous les gestes de navigation.
 * Aligner son origine sur celle de l'activité et ne réserver les barres qu'une seule fois. */
@Composable
internal fun CubageWindow() {
    val view = LocalView.current
    val light = cubageLight
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && window.attributes.fitInsetsTypes != 0) {
            window.attributes = window.attributes.apply { fitInsetsTypes = 0 }
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
    }
}

@Composable
private fun CubageContent(state: CubageDrafts, sector: String, subtitle: String, details: String, enabled: Boolean,
    back: () -> Unit, safeArea: PaddingValues) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(safeArea),
        contentAlignment = Alignment.TopCenter) {
        val compact = maxHeight < 715.dp || maxWidth < 365.dp
        val available = maxHeight
        key(state.comparing) {
            val scroll = rememberScrollState()
            Column(Modifier.widthIn(max = 610.dp).fillMaxWidth().verticalScroll(scroll).heightIn(min = available),
                verticalArrangement = Arrangement.SpaceBetween) {
                Column {
                    CubageHeader(state.comparing, back) { state.help = true }
                    if (state.comparing) CompareRates(state, compact)
                    else {
                        if (sector.isNotBlank()) CubageBanner(sector, subtitle, compact) { state.help = true }
                        CubageGroups(state, compact, enabled, details)
                    }
                }
                CubageFooter(state, enabled, compact)
            }
        }
    }
}

@Composable
private fun CubageHeader(comparing: Boolean, back: () -> Unit, help: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 5.dp).heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = back, modifier = Modifier.testTag("family_return")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), tint = cubageAccent())
        }
        Text(stringResource(if (comparing) R.string.cub_v2_compare else R.string.cub_v2_title),
            Modifier.weight(1f).padding(horizontal = 6.dp).semantics { heading() },
            fontSize = 22.sp, fontWeight = FontWeight.SemiBold, lineHeight = 27.sp)
        IconButton(onClick = help, modifier = Modifier.testTag("family_help")) {
            Icon(Icons.AutoMirrored.Filled.HelpOutline, stringResource(R.string.cub_v2_help), tint = cubageAccent())
        }
    }
}

@Composable
private fun CubageBanner(sector: String, subtitle: String, compact: Boolean, showDetails: () -> Unit) {
    val paper = cubagePaper
    Box(Modifier.fillMaxWidth().heightIn(min = if (compact) 100.dp else 137.dp)
        .clickable(onClick = showDetails), contentAlignment = Alignment.CenterStart) {
        Image(painterResource(R.drawable.cubage_sous_bois), null, Modifier.matchParentSize(),
            contentScale = ContentScale.Crop, alignment = Alignment.CenterEnd, alpha = if (cubageLight) 1f else .61f)
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
            0f to paper, .39f to paper, .58f to paper.copy(alpha = .8f), .79f to paper.copy(alpha = 0f)
        )).background(Brush.verticalGradient(0f to paper.copy(alpha = 0f), .73f to paper.copy(alpha = 0f), 1f to paper)))
        Column(Modifier.fillMaxWidth(.61f).padding(start = 16.dp, top = 8.dp, bottom = 17.dp)) {
            Text(sector, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp)
            Text(subtitle, Modifier.padding(top = 3.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 15.sp, lineHeight = 20.sp)
        }
    }
}

@Composable
private fun CubageGroups(state: CubageDrafts, compact: Boolean, enabled: Boolean, details: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 17.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        state.groups.entries.forEachIndexed { index, (family, group) ->
            if (index > 0) HorizontalDivider(Modifier.padding(vertical = if (compact) 11.dp else 19.dp))
            val tariff = state.choices.getValue(family).tariff
            FamilyHeading(family, group, group.preview(tariff), compact)
            val label = tariff?.let { tariffLabel(it) } ?: stringResource(R.string.family_cubage_method)
            val description = stringResource(R.string.cub_v2_action, familyTitle(family), label)
            Spacer(Modifier.height(if (compact) 8.dp else 13.dp))
            Row(Modifier.testTag("family_edit_${family.name}").fillMaxWidth().clip(RoundedCornerShape(11.dp))
                .background(cubageTint(family)).clickable(enabled, role = Role.Button) { state.editor = CubageEdit(family, false) }
                .semantics { contentDescription = description }.heightIn(min = 48.dp)
                .padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
                Icon(Icons.Default.ExpandMore, null)
            }
        }
        TextButton(onClick = state::compare, enabled = enabled && state.total != null,
            modifier = Modifier.padding(top = if (compact) 2.dp else 10.dp).testTag("family_compare")) {
            Icon(Icons.Default.Balance, null)
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.cub_v2_compare), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
        state.opening.survey?.let { AdditionalCubageEntry(it, details, enabled) }
        if (state.total == null) Text(stringResource(R.string.cub_v2_pending), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun FamilyHeading(family: CubageFamily, group: FamilyPrompt, volume: Double?, compact: Boolean) {
    val figure: @Composable () -> Unit = {
        Text(volume?.let(::woodVolume) ?: "—", color = cubageAccent(family), fontSize = 19.sp,
            fontWeight = FontWeight.Bold, lineHeight = 24.sp, modifier = Modifier.testTag("family_amount_${family.name}"))
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        CubagePhoto(family, group, if (compact) 54 else 72)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            val stacked = LocalDensity.current.fontScale > 1.15f || (volume ?: 0.0) >= 10000.0
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(familyTitle(family), Modifier.weight(1f).semantics { heading() },
                    fontWeight = FontWeight.Bold, fontSize = 19.sp, lineHeight = 24.sp)
                if (!stacked) figure()
            }
            Text(stringResource(R.string.cub_v2_detail, speciesTitle(group), stemCount(group.count)),
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, lineHeight = 20.sp)
            if (stacked) figure()
        }
    }
}

@Composable
private fun CubageFooter(state: CubageDrafts, enabled: Boolean, compact: Boolean) {
    val comparison = state.comparing
    val current = state.family
    val changed = comparison && state.trial[current] != state.tariffs[current]
    val total = if (comparison) state.opening.preview(state.tariffs + (current to state.trial[current])) else state.total
    val title = when {
        !comparison -> R.string.class_volume
        changed -> R.string.cub_v2_simulation
        else -> R.string.cub_v2_current
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 17.dp).padding(bottom = if (compact) 9.dp else 18.dp)) {
        HorizontalDivider()
        Column(Modifier.heightIn(min = if (compact) 68.dp else 86.dp).padding(vertical = 9.dp),
            verticalArrangement = Arrangement.Center) {
            VolumeLine(stringResource(title), total, if (comparison) "family_simulated" else "family_total")
            if (comparison) UnchangedVolume(state)
        }
        if (comparison) {
            val label = if (changed) stringResource(R.string.cub_v2_apply, familyTitle(current).lowercase(Locale.FRANCE))
                else stringResource(R.string.cub_v2_keep)
            CubageButton(label, "family_apply", enabled && total != null, current, onClick = state::applyTrial)
        } else CubageButton(stringResource(R.string.family_cubage_confirm), "family_review",
            enabled && total != null, arrow = true) { state.review = true }
    }
}

@Composable
internal fun VolumeLine(label: String, total: Double?, tag: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
        Text(total?.let(::woodVolume) ?: stringResource(R.string.cub_v2_needed),
            Modifier.testTag(tag).semantics { liveRegion = LiveRegionMode.Polite }, color = cubageAccent(),
            fontWeight = FontWeight.Bold, fontSize = if (total == null) 16.sp else 22.sp, lineHeight = 26.sp)
    }
}

@Composable
private fun UnchangedVolume(state: CubageDrafts) {
    val other = state.groups.keys.firstOrNull { it != state.family }
    val value = other?.let { state.groups.getValue(it).preview(state.tariffs[it]) }
    val text = if (other != null && value != null)
        stringResource(R.string.cub_v2_unchanged, familyTitle(other), woodVolume(value))
    else stringResource(R.string.cub_v2_alone, familyTitle(state.family))
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun CompareRates(state: CubageDrafts, compact: Boolean) {
    val family = state.family
    val group = state.groups.getValue(family)
    val base = requireNotNull(state.choices.getValue(family).tariff)
    val options = state.options.getValue(family)
    val reference = requireNotNull(group.preview(base))
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (state.groups.size > 1) ComparisonTabs(state)
        Row(Modifier.fillMaxWidth().padding(horizontal = 5.dp, vertical = if (compact) 12.dp else 22.dp),
            verticalAlignment = Alignment.CenterVertically) {
            CubagePhoto(family, group, if (compact) 54 else 78)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(speciesTitle(group), fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.cub_v2_detail, stemCount(group.count), diameterLabel(group)),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Column(Modifier.selectableGroup()) {
            for (tariff in options) {
                val value = requireNotNull(group.preview(tariff))
                RateRow(family, tariff, value, if (base == tariff) null else value - reference,
                    state.trial[family] == tariff, compact) { state.trial = state.trial + (family to tariff) }
            }
        }
        TextButton(onClick = { state.editor = CubageEdit(family, true) },
            modifier = Modifier.padding(vertical = if (compact) 4.dp else 14.dp).testTag("family_add")) {
            Icon(if (options.size < 40) Icons.Default.Add else Icons.Default.Remove, null)
            Spacer(Modifier.width(9.dp))
            Text(stringResource(if (options.size < 40) R.string.cub_v2_add else R.string.cub_v2_remove), fontSize = 16.sp)
        }
    }
}

@Composable
private fun ComparisonTabs(state: CubageDrafts) {
    Row(Modifier.fillMaxWidth().selectableGroup()) {
        for (family in state.groups.keys) {
            val current = state.family == family
            Box(Modifier.weight(1f).heightIn(min = 50.dp).testTag("family_tab_${family.name}")
                .selectable(current, role = Role.Tab) { state.family = family }, contentAlignment = Alignment.Center) {
                Text(familyTitle(family), Modifier.padding(vertical = 9.dp),
                    fontWeight = if (current) FontWeight.Bold else FontWeight.Medium, fontSize = 18.sp,
                    color = if (current) cubageAccent(family) else MaterialTheme.colorScheme.onSurfaceVariant)
                if (current) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth(.8f)
                    .height(2.dp).background(cubageAccent(family)))
            }
        }
    }
}

@Composable
private fun RateRow(family: CubageFamily, tariff: FamilyTariff, volume: Double, delta: Double?,
    chosen: Boolean, compact: Boolean, choose: () -> Unit) {
    val note = when {
        delta == null -> stringResource(R.string.cub_v2_reference)
        delta == 0.0 -> stringResource(R.string.cub_v2_equal)
        abs(delta) < .0005 -> stringResource(if (delta < 0) R.string.cub_v2_less else R.string.cub_v2_more)
        else -> (if (delta < 0) "−" else "+") + woodVolume(abs(delta))
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(14.dp))
        .background(if (chosen) cubageTint(family) else Color.Transparent)
        .testTag("family_rate_${tariff.series.name}_${tariff.number}")
        .selectable(chosen, role = Role.RadioButton, onClick = choose)
        .heightIn(min = if (compact) 66.dp else 79.dp)
        .padding(horizontal = if (compact) 6.dp else 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(if (compact) 23.dp else 31.dp)) {
            if (chosen) Icon(Icons.Default.Check, null, tint = cubageAccent(family))
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tariffLabel(tariff), Modifier.weight(1f), fontSize = if (compact) 15.sp else 17.sp,
                    lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
                Text(woodVolume(volume), color = cubageAccent(family), fontSize = if (compact) 16.sp else 18.sp,
                    lineHeight = 22.sp, fontWeight = FontWeight.Bold)
            }
            Text(note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun issueMessage(issue: FamilyCubageIssue): Int = when (issue) {
    FamilyCubageIssue.INACTIVE_SESSION -> R.string.family_cubage_inactive
    FamilyCubageIssue.INVALID_SCOPE -> R.string.family_cubage_scope
    FamilyCubageIssue.NO_TREES -> R.string.family_cubage_empty
    FamilyCubageIssue.INVALID_TREE, FamilyCubageIssue.INVALID_SOURCE -> R.string.family_cubage_invalid
    FamilyCubageIssue.UNKNOWN_SPECIES_FAMILY -> R.string.family_cubage_species_missing
    FamilyCubageIssue.DIAMETER_OUTSIDE_CLASSES -> R.string.family_cubage_classes
    FamilyCubageIssue.INVALID_ARCHIVE -> R.string.family_cubage_archive
}
