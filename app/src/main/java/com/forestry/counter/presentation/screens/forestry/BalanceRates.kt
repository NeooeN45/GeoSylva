package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.domain.calculation.*
import com.forestry.counter.domain.usecase.export.woodVolume
import kotlin.math.abs

/** Choix de la page actuelle, distinct du consentement précédent et du tarif par défaut. */
internal class RateSelection(val opening: FamilyCubageOpening, result: FamilyCubageResult?) {
    var choices by mutableStateOf(opening.groups.mapValues { (family, group) ->
        val current = result?.confirmations?.get(family)
        CubageDraft(current?.let { FamilyTariff(it.series, it.number) } ?: group.memory.suggested)
    })
        private set
    var consent by mutableStateOf(false)
    val rates get() = choices.mapValues { it.value.tariff }
    val total get() = opening.preview(rates)
    val ready get() = consent && total != null

    fun replace(family: CubageFamily, selection: CubageDraft) {
        if (selection != choices.getValue(family)) consent = false
        choices = choices + (family to selection)
    }

    fun tryBoth(trial: Map<CubageFamily, FamilyTariff>) {
        if (opening.preview(trial) == null) return
        trial.forEach { (family, tariff) ->
            val old = choices.getValue(family)
            if (tariff != old.tariff) {
                val keep = if (old.action == DefaultAction.CLEAR) DefaultAction.CLEAR else DefaultAction.KEEP
                replace(family, CubageDraft(tariff, keep))
            }
        }
        consent = false
    }

    fun confirmed(): Map<CubageFamily, FamilySelection>? {
        if (!ready) return null
        return choices.mapValues { (_, pick) -> FamilySelection(requireNotNull(pick.tariff), consent, pick.action) }
    }
}

@Composable
internal fun TariffPage(
    selection: RateSelection, sector: String, enabled: Boolean, confirmed: FamilyCubageResult?,
    warnAboutSale: Boolean,
) {
    var edit by remember(selection) { mutableStateOf<CubageFamily?>(null) }
    var compare by remember(selection) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BalanceHeading("Tarifs de cubage", Modifier.weight(1f))
            BalanceLabel(selection.total?.let(::woodVolume) ?: "—", Modifier.testTag("family_total")
                .semantics { liveRegion = LiveRegionMode.Polite })
        }
        selection.opening.groups.forEach { (family, group) ->
            TariffCard(family, group, selection.choices.getValue(family), enabled) { edit = family }
        }
        val controls: @Composable () -> Unit = {
            OutlinedButton({ compare = true }, Modifier.heightIn(min = 49.dp).testTag("family_compare"),
                enabled = enabled && selection.total != null, shape = RoundedCornerShape(15.dp),
                border = BorderStroke(1.dp, if (enabled && selection.total != null) balanceColors.green else balanceColors.edge),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp)) {
                Icon(Icons.Default.SwapHoriz, null, Modifier.size(21.dp))
                Spacer(Modifier.width(7.dp))
                Text("Comparer", fontWeight = FontWeight.Bold, fontSize = 16.sp, letterSpacing = 0.sp)
            }
            selection.opening.survey?.let { AdditionalCubageEntry(it, sector, enabled) }
        }
        if (balanceCompact) Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) { controls() }
        else Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { controls() }
        CubageCheck("Je confirme les classes de diamètre à 1,30 m, par pas de 5 cm.", "family_d130",
            selection.consent, enabled && selection.total != null) { selection.consent = it }
        when {
            selection.total == null -> BalanceNote("Choisissez une série et un numéro pour chaque famille présente.")
            confirmed == null -> BalanceNote("Chaque ouverture demande confirmation, même avec un tarif par défaut.")
            else -> BalanceNote("Le bilan conserve ses valeurs jusqu’à confirmation.")
        }
        if (warnAboutSale) BalanceNote("Changer de tarifs effacera les hypothèses de vente et la liaison en cours.", warning = true)
    }
    edit?.let { family -> TariffPicker(family, selection, enabled) { edit = null } }
    if (compare) CompareTariffs(selection, enabled) { compare = false }
}

@Composable
private fun TariffCard(
    family: CubageFamily, group: FamilyPrompt, draft: CubageDraft, enabled: Boolean, edit: () -> Unit,
) {
    val c = balanceColors
    val isConifer = family == CubageFamily.RESINEUX
    val accent = if (isConifer) c.pine else c.green
    val tariff = draft.tariff
    val note = when {
        tariff == null -> "Série et numéro"
        draft.marked(group.memory) -> "Par défaut"
        group.memory.last == tariff -> "Dernier choix"
        else -> "Essai"
    }
    Column(Modifier.fillMaxWidth().border(1.dp, c.edge, RoundedCornerShape(16.dp)).padding(13.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val value = group.preview(tariff)?.let(::woodVolume) ?: "—"
            val stack = balanceCompact || value.length > 10
            val figure: @Composable () -> Unit = {
                BalanceLabel(value, Modifier.testTag("family_amount_${family.name}"))
            }
            CubagePhoto(family, group, if (stack) 38 else 42)
            Column(Modifier.weight(1f)) {
                BalanceLabel(familyTitle(family))
                BalanceNote(speciesTitle(group) + " · " + stemCount(group.count))
                if (stack) figure()
            }
            if (!stack) figure()
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(12.dp))
            .background(if (isConifer) c.water else c.pale).testTag("family_edit_${family.name}")
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = "Changer le tarif", onClick = edit)
            .padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                BalanceLabel(tariff?.fullTitle() ?: "Choisir un tarif", color = accent)
                BalanceNote(note)
            }
            Icon(Icons.Default.ExpandMore, null, tint = accent)
        }
    }
}

@Composable
private fun TariffPicker(family: CubageFamily, page: RateSelection, enabled: Boolean, dismiss: () -> Unit) {
    val group = page.opening.groups.getValue(family)
    val saved = group.memory
    val draft = page.choices.getValue(family)
    var series by remember { mutableStateOf(draft.tariff?.series) }
    var number by remember { mutableStateOf(draft.tariff?.number) }
    var action by remember { mutableStateOf(draft.action) }
    val rate = series?.let { s -> number?.let { FamilyTariff(s, it) } }
    val current = CubageDraft(rate, action)
    fun choose(s: SchaefferSeries?, n: Int?) {
        series = s
        number = n
        if (action == DefaultAction.SET) action = DefaultAction.KEEP
    }
    BalanceSheet(familyTitle(family), dismiss, footer = {
        BalanceAction("Retenir ce tarif", "family_save", Icons.Default.Check, enabled && rate != null) {
            page.replace(family, current)
            dismiss()
        }
    }) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BalanceNote(speciesTitle(group) + " · " + diameterLabel(group), Modifier.weight(1f))
            BalanceLabel(group.preview(rate)?.let(::woodVolume) ?: "—", Modifier.testTag("family_preview"), balanceColors.green)
        }
        RateFields(series, number, "family", ::choose)
        CubageCheck("Utiliser ce tarif par défaut pour les " + familyTitle(family).lowercase(),
            "family_default", current.marked(saved), rate != null) { checked ->
            action = when {
                checked -> DefaultAction.SET
                rate == saved.default -> DefaultAction.CLEAR
                else -> DefaultAction.KEEP
            }
        }
        saved.default?.takeIf { it != rate }?.let { prior ->
            CubageCheck("Supprimer le défaut actuel · " + prior.fullTitle(), "family_clear",
                action == DefaultAction.CLEAR, action != DefaultAction.SET) {
                action = if (it) DefaultAction.CLEAR else DefaultAction.KEEP
            }
        }
        saved.last?.let { last ->
            BalanceRow("Dernier tarif confirmé", Icons.Default.History, "family_last", last.fullTitle()) {
                choose(last.series, last.number)
            }
        }
        saved.default?.takeIf { it != saved.last }?.let { pref ->
            BalanceRow("Par défaut", Icons.Default.StarOutline, "family_restore", pref.fullTitle()) {
                choose(pref.series, pref.number)
                action = DefaultAction.KEEP
            }
        }
        BalanceNote("Dernier choix et défaut sont distincts. La confirmation du cubage enregistre vos préférences pour cette famille sur cet appareil.")
    }
}

@Composable
private fun RateFields(
    series: SchaefferSeries?, number: Int?, prefix: String, choose: (SchaefferSeries?, Int?) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Bottom) {
        RateDropdown("Série Schaeffer", "${prefix}_series", series, SchaefferSeries.entries,
            { it.name }, { if (it == SchaefferSeries.RAPID) "Rapide" else "Lente" },
            Modifier.weight(1f)) { choose(it, number) }
        RateDropdown("Numéro", "${prefix}_number", number, (1..20).toList(),
            { it.toString() }, { "n° $it" }, Modifier.weight(1f)) { choose(series, it) }
    }
}

@Composable
private fun <T> RateDropdown(
    label: String, tag: String, selected: T?, values: List<T>, id: (T) -> String, name: (T) -> String,
    modifier: Modifier, pick: (T) -> Unit,
) {
    val c = balanceColors
    var open by remember { mutableStateOf(false) }
    val position = rememberScrollState()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, color = c.muted, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
        Box {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp))
                .border(1.dp, c.edge, RoundedCornerShape(10.dp)).testTag(tag)
                .clickable(role = Role.Button, onClickLabel = label) { open = true }
                .padding(start = 11.dp, end = 7.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(selected?.let(name) ?: "Choisir", Modifier.weight(1f), color = c.ink, fontSize = 16.sp)
                Icon(Icons.Default.ExpandMore, null, tint = c.green)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }, scrollState = position,
                modifier = Modifier.heightIn(max = 344.dp).widthIn(min = 148.dp).background(c.paper)) {
                // Toutes les lignes de ce menu ont la même hauteur. Montrer le numéro coché dès l’ouverture.
                val last = values.lastIndex
                val index = values.indexOfFirst { it == selected }.coerceAtLeast(0)
                val limit = position.maxValue
                LaunchedEffect(open, index, last, limit) {
                    if (open && last > 0 && limit in 1 until Int.MAX_VALUE) {
                        position.scrollTo((limit.toLong() * index / last).toInt())
                    }
                }
                values.forEach { value ->
                    DropdownMenuItem(text = { Text(name(value), color = c.ink, fontSize = 16.sp) },
                        modifier = Modifier.testTag("${tag}_${id(value)}").background(if (value == selected) c.pale else c.paper),
                        trailingIcon = { if (value == selected) Icon(Icons.Default.Check, null, tint = c.green) },
                        onClick = { pick(value); open = false })
                }
            }
        }
    }
}

@Composable
private fun CompareTariffs(selection: RateSelection, enabled: Boolean, dismiss: () -> Unit) {
    val reference = selection.rates
    var state by remember(selection, reference) { mutableStateOf(FamilyTariffTrial.start(reference)) }
    val trial = state ?: return
    val comparison = compareClassTariffs(selection.opening, trial.initial, trial.effective)
    val multi = trial.initial.size > 1
    BalanceSheet("Comparer les tarifs", dismiss, footer = {
        BalanceAction("Retenir cet essai", "family_apply", Icons.Default.SwapHoriz,
            enabled && comparison != null && trial.changed) {
            selection.tryBoth(trial.effective)
            dismiss()
        }
    }) {
        if (multi) BalanceNote("Figez une famille pour isoler l’effet de l’autre tarif.")
        else BalanceNote("Modifiez la série ou le numéro pour comparer les volumes du même lot.")
        trial.initial.keys.forEach { family ->
            key(family) { TrialFamily(family, trial) { state = it } }
        }
        if (comparison != null) ComparisonTable(comparison)
        else BalanceNote("Les classes de ce lot ne permettent pas cette comparaison.", warning = true)
        BalanceNote("Essai sur les mêmes tiges. Le bilan reste intact jusqu’à confirmation.")
    }
}

@Composable
private fun TrialFamily(
    family: CubageFamily, trial: FamilyTariffTrial, update: (FamilyTariffTrial) -> Unit,
) {
    val frozen = family in trial.frozen
    val rate = trial.effective.getValue(family)
    val tag = "trial_${family.name}"
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BalanceLabel(familyTitle(family), Modifier.weight(1f))
            if (trial.initial.size > 1) FreezeTariff(family, frozen) { update(trial.toggle(family)) }
        }
        if (frozen) {
            BalanceLabel(rate.fullTitle() + " · tarif de départ", Modifier.fillMaxWidth()
                .testTag("${tag}_initial").background(balanceColors.pale, RoundedCornerShape(12.dp))
                .padding(12.dp), color = balanceColors.green)
        } else RateFields(rate.series, rate.number, tag) { series, number ->
            if (series != null && number != null) update(trial.edit(family, FamilyTariff(series, number)))
        }
    }
}

@Composable
private fun FreezeTariff(family: CubageFamily, frozen: Boolean, toggle: () -> Unit) {
    val c = balanceColors
    val ink = if (frozen) c.onGreen else c.green
    val shape = RoundedCornerShape(24.dp)
    val group = familyTitle(family)
    Row(Modifier.heightIn(min = 48.dp).clip(shape).background(if (frozen) c.green else c.faint)
        .border(1.dp, if (frozen) c.green else c.edge, shape).testTag("freeze_${family.name}")
        .toggleable(value = frozen, role = Role.Switch) { toggle() }
        .semantics { contentDescription = "Figer le tarif de départ · $group" }
        .padding(horizontal = 14.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (frozen) Icons.Default.Lock else Icons.Default.LockOpen, null, Modifier.size(18.dp), tint = ink)
        Text(if (frozen) "Figé" else "Figer", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = ink)
    }
}

@Composable
private fun ComparisonTable(data: ClassTariffComparison) {
    val compact = balanceCompact || data.current >= 1000.0 || data.trial >= 1000.0
    Column(Modifier.fillMaxWidth().testTag("tariff_comparison").semantics { liveRegion = LiveRegionMode.Polite }) {
        if (!compact) MeasureRow(listOf("m³", "Départ", "Essai", "Écart"), header = true)
        for ((family, diff) in data.byFamily) DifferenceRow(familyTitle(family), diff, compact)
        DifferenceRow("Total", TariffDifference(data.current, data.trial), compact)
    }
}

@Composable
private fun DifferenceRow(title: String, diff: TariffDifference, compact: Boolean) {
    val delta = when {
        diff.delta == 0.0 -> "0,000"
        abs(diff.delta) < .0005 -> if (diff.delta < 0) "> −0,001" else "< +0,001"
        else -> (if (diff.delta > 0) "+" else "−") + balanceNumber(abs(diff.delta))
    }
    val a = balanceNumber(diff.current)
    val b = balanceNumber(diff.trial)
    if (compact) {
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            BalanceLabel(title)
            BalanceNote("Départ  $a m³\nEssai  $b m³")
            BalanceLabel("Écart  $delta m³", color = balanceColors.green)
        }
        HorizontalDivider(color = balanceColors.edge)
    } else MeasureRow(listOf(title, a, b, delta), accent = true)
}

@Composable
internal fun MeasureRow(values: List<String>, header: Boolean = false, accent: Boolean = false) {
    val c = balanceColors
    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        values.forEachIndexed { index, text ->
            val strong = !header && accent && index == values.lastIndex
            Text(text, Modifier.weight(if (index == 0) 1.14f else 1f),
                fontSize = if (header) 13.sp else 14.sp, lineHeight = 18.sp,
                letterSpacing = 0.sp, fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal,
                color = if (header) c.muted else if (strong) c.green else c.ink,
                textAlign = if (index == 0) TextAlign.Start else TextAlign.End)
        }
    }
    HorizontalDivider(color = c.edge)
}
