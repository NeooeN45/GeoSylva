package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.forestry.counter.R
import com.forestry.counter.domain.model.Essence
import java.text.Normalizer
import java.util.Locale

private enum class FamilleEssence { TOUTES, FEUILLUS, RESINEUX }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EssenceSelectionSheet(
    title: String,
    candidates: List<Essence>,
    selectedCode: String? = null,
    loading: Boolean = false,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var family by rememberSaveable { mutableStateOf(FamilleEssence.TOUTES) }
    val focusManager = LocalFocusManager.current
    val inFamily = remember(candidates, family) {
        if (family == FamilleEssence.TOUTES) candidates
        else candidates.filter { it.famille() == family }
    }
    val matches = remember(inFamily, query) { rechercherEssences(inFamily, query) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall,
                )
                FilledTonalIconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close))
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(stringResource(R.string.essence_selection_search)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cd_clear))
                        }
                    }
                } else null,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
            )
            if (selectedCode == null) {
                EssenceFamilyFilters(selected = family, onSelect = { family = it })
            }
            when {
                loading -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                matches.isEmpty() -> Text(
                    stringResource(if (query.isBlank()) R.string.essence_selection_empty else R.string.search_no_result),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
                else -> LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(matches, key = { it.code }) { essence ->
                        EssenceSelectionRow(essence, essence.code.equals(selectedCode, ignoreCase = true)) {
                            onSelect(essence.code)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EssenceFamilyFilters(selected: FamilleEssence, onSelect: (FamilleEssence) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FamilleEssence.entries.forEach { family ->
            val label = when (family) {
                FamilleEssence.TOUTES -> R.string.essence_selection_all
                FamilleEssence.FEUILLUS -> R.string.essence_selection_broadleaves
                FamilleEssence.RESINEUX -> R.string.essence_selection_conifers
            }
            FilterChip(selected = selected == family, onClick = { onSelect(family) }, label = { Text(stringResource(label)) })
        }
    }
}

@Composable
private fun EssenceSelectionRow(essence: Essence, selected: Boolean, onSelect: () -> Unit) {
    val conifer = essence.famille() == FamilleEssence.RESINEUX
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) colors.primaryContainer else colors.surfaceContainerLow,
    ) {
        Row(
            Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onSelect)
                .heightIn(min = 60.dp).padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(shape = RoundedCornerShape(12.dp), color = colors.secondaryContainer) {
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    Icon(if (conifer) Icons.Default.Park else Icons.Default.Eco, contentDescription = null,
                        tint = colors.onSecondaryContainer, modifier = Modifier.size(21.dp))
                }
            }
            Column(Modifier.weight(1f)) {
                Text(essence.name, style = MaterialTheme.typography.titleSmall)
                if (!essence.name.equals(essence.code, ignoreCase = true)) {
                    Text(essence.code, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                }
            }
            if (selected) Icon(Icons.Default.Check, contentDescription = null, tint = colors.onPrimaryContainer)
        }
    }
}

private val accents = Regex("\\p{M}+")
private val separateurs = Regex("[^\\p{L}\\p{N}]+")

private fun motsDeRecherche(text: String): List<String> =
    accents.replace(Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD), "")
        .replace("œ", "oe").split(separateurs).filter(String::isNotEmpty)

private fun Essence.famille(): FamilleEssence? = when (motsDeRecherche(categorie.orEmpty()).firstOrNull()) {
    "feuillu", "feuillus" -> FamilleEssence.FEUILLUS
    "resineux", "conifere", "coniferes" -> FamilleEssence.RESINEUX
    else -> null
}

internal fun rechercherEssences(essences: List<Essence>, query: String): List<Essence> {
    val terms = motsDeRecherche(query)
    if (terms.isEmpty()) return essences
    val indexed = essences.map { essence -> essence to motsDeRecherche("${essence.name} ${essence.code}") }
    val direct = indexed.filter { (_, words) -> terms.all { term -> words.any { term in it } } }
    if (direct.isNotEmpty()) return direct.map { it.first }
    return indexed.filter { (_, words) ->
        terms.all { term ->
            words.any { word ->
                term in word || (term.length >= 4 && distanceDeRecherche(term, word) <= if (term.length >= 8) 2 else 1)
            }
        }
    }.map { it.first }
}

private fun distanceDeRecherche(a: String, b: String): Int {
    val costs = IntArray(b.length + 1) { it }
    for (i in a.indices) {
        var diagonal = costs[0]
        costs[0] = i + 1
        for (j in b.indices) {
            val previous = costs[j + 1]
            costs[j + 1] = minOf(previous + 1, costs[j] + 1, diagonal + if (a[i] == b[j]) 0 else 1)
            diagonal = previous
        }
    }
    return costs.last()
}
