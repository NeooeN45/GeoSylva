package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Park
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.R
import com.forestry.counter.domain.calculation.*
import java.text.Normalizer
import java.util.Locale

internal class SurveyCatalogState {
    var search by mutableStateOf("")
    var mine by mutableStateOf(false)
    var groups by mutableStateOf(emptySet<CubageSection>())
}

private fun String.searchKey() = Normalizer.normalize(lowercase(Locale.ROOT), Normalizer.Form.NFD)
    .filter { it.category != CharCategory.NON_SPACING_MARK }.trim()

/** Vérifie la présence d'au moins une série complète par famille. Les attestations restent obligatoires. */
private fun CubageSurvey.supports(method: ExtraMethod): Boolean {
    if (!method.onSurvey || confirmationLimit(method) != null) return false
    return when (method) {
        ExtraMethod.ALGAN -> stems.groupBy { it.family }.values.all { group ->
            val diameters = group.map { it.diameter }.distinct()
            (1..20).any { n -> diameters.all { AlganTable.COMMON.volumeM3(n, it) != null } }
        }
        ExtraMethod.LOBSANN -> stems.all { AlganTable.LOBSANN.volumeM3(12, it.diameter) != null }
        ExtraMethod.REICHSHOFFEN -> stems.all {
            AlganTable.REICHSHOFFEN.volumeM3(if (it.family == CubageFamily.FEUILLUS) 13 else 11, it.diameter) != null
        }
        else -> true
    }
}

@Composable
internal fun SurveyHeading(label: String) {
    Text(label, Modifier.padding(top = 16.dp, bottom = 10.dp).semantics { heading() },
        color = cubageAccent(), fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold)
}

@Composable
internal fun MethodCatalog(
    survey: CubageSurvey, scroll: ScrollState, state: SurveyCatalogState, saved: SurveyReport?,
    view: (SurveyReport) -> Unit, select: (ExtraMethod) -> Unit,
) {
    val focus = LocalFocusManager.current
    val accent = cubageAccent()
    val light = cubageLight
    val field = if (light) Color(0xFFF0F3F1) else MaterialTheme.colorScheme.surfaceContainerHigh
    val allowed = remember(survey) { ExtraMethod.entries.filter { survey.supports(it) } }
    val query = state.search.searchKey()
    val methods = remember(query, state.mine, allowed) {
        (if (state.mine) allowed else ExtraMethod.entries).filter {
            query in "${it.title} ${it.section.title} ${it.source} ${it.quantity.title}".searchKey()
        }
    }
    val suggestion = allowed.firstOrNull()
    val search = query.isNotBlank()
    fun choose(method: ExtraMethod) {
        focus.clearFocus()
        select(method)
    }
    LaunchedEffect(query, state.mine) { if (search || state.mine) scroll.scrollTo(0) }
    Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 22.dp)) {
        BasicTextField(state.search, { state.search = it.take(100) },
            Modifier.fillMaxWidth().testTag("extra_search"), singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(accent), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            decorationBox = { input ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(field).heightIn(min = 50.dp)
                    .padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Box(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        if (state.search.isEmpty()) Text("Rechercher une méthode", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        input()
                    }
                    if (state.search.isNotEmpty()) IconButton(onClick = { state.search = ""; focus.clearFocus() },
                        modifier = Modifier.testTag("extra_clear")) { Icon(Icons.Default.Close, "Effacer la recherche") }
                }
            })
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(field).padding(3.dp)) {
            listOf(false, true).forEach { mine ->
                val selected = mine == state.mine
                val label = if (mine) "Mon relevé" else "Toutes"
                Box(Modifier.weight(1f).testTag(if (mine) "extra_mine" else "extra_all").clip(RoundedCornerShape(12.dp))
                    .background(if (selected) accent else Color.Transparent)
                    .clickable(role = Role.Tab) { focus.clearFocus(); state.mine = mine }
                    .semantics { this.selected = selected }
                    .heightIn(min = 48.dp).padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
                    Text(label, fontWeight = FontWeight.SemiBold, color = when {
                        !selected -> MaterialTheme.colorScheme.onSurface
                        light -> Color.White
                        else -> MaterialTheme.colorScheme.onPrimary
                    })
                }
            }
        }
        if (saved != null && !search) {
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = { view(saved) }, modifier = Modifier.fillMaxWidth().testTag("extra_saved")) {
                Icon(Icons.Default.PictureAsPdf, null)
                Spacer(Modifier.width(10.dp))
                Text("Synthèse confirmée · ${saved.decision.method.title}\n${figure(saved.retained.volume, "m³")}")
            }
        }
        if (suggestion != null && !search) {
            SurveyHeading("Pour ce relevé")
            val title = suggestion.title.split(" · ", limit = 2)
            Row(Modifier.fillMaxWidth().testTag("extra_suggest_${suggestion.name}").clip(RoundedCornerShape(17.dp))
                .background(if (light) Color(0xFFE6F4E9) else field)
                .clickable(role = Role.Button) { choose(suggestion) }.padding(11.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.diagnostics_foret_perigord), null,
                    Modifier.size(74.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(title.first(), fontWeight = FontWeight.Bold, color = accent, fontSize = 20.sp)
                    Text((title.getOrNull(1) ?: suggestion.quantity.title).replaceFirstChar { it.uppercase() } + " · m³",
                        style = MaterialTheme.typography.bodyLarge)
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = accent)
            }
        }
        if (methods.isEmpty()) {
            Text(if (search) "Aucune méthode trouvée." else "Aucun tarif ne couvre tout ce relevé avec les données actuelles.",
                Modifier.padding(vertical = 18.dp).testTag("extra_empty"))
            TextButton(onClick = { state.mine = false; state.search = ""; focus.clearFocus() }) { Text("Voir toutes les méthodes") }
        } else if (state.mine && !search && methods.size == 1) {
            Text("Seule cette table couvre toutes les tiges de ce relevé. Vérifiez le numéro de chaque famille.",
                Modifier.padding(top = 15.dp), style = MaterialTheme.typography.bodyMedium)
        } else {
            SurveyHeading(when {
                search -> if (methods.size == 1) "1 résultat" else "${methods.size} résultats"
                state.mine -> "Méthodes du relevé"
                else -> "Toutes les méthodes"
            })
            for ((section, group) in methods.groupBy { it.section }) {
                val expanded = search || state.mine || section in state.groups
                if (!search && !state.mine) {
                    Row(Modifier.fillMaxWidth().testTag("extra_group_${section.name}")
                        .clickable(role = Role.Button) {
                            focus.clearFocus()
                            state.groups = if (expanded) state.groups - section else state.groups + section
                        }.semantics { stateDescription = if (expanded) "Déplié" else "Replié" }
                        .heightIn(min = 59.dp).padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        SectionSymbol(section)
                        Text(section.title, Modifier.weight(1f).padding(horizontal = 11.dp),
                            fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        Text(group.size.toString(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(11.dp))
                        Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, tint = accent)
                    }
                }
                if (expanded) group.forEach { method ->
                    val local = method in allowed
                    Row(Modifier.fillMaxWidth().testTag("extra_method_${method.name}")
                        .clickable(role = Role.Button) { choose(method) }.heightIn(min = 60.dp)
                        .padding(start = 10.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(method.title, fontWeight = FontWeight.Medium)
                            val label = when {
                                local -> "Relevé ou saisie"
                                section == CubageSection.CHECKS -> "Extrait publié"
                                method.onSurvey && survey.limitation(method) == null -> "Essai sous conditions"
                                else -> "Saisie manuelle"
                            }
                            Text("$label · ${method.quantity.unit}", style = MaterialTheme.typography.bodyMedium,
                                color = if (local) accent else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = accent)
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .55f))
            }
        }
    }
}

@Composable
private fun SectionSymbol(section: CubageSection) {
    val light = cubageLight
    val background = if (!light) MaterialTheme.colorScheme.surfaceContainerHigh else when (section) {
        CubageSection.HEIGHT, CubageSection.CHECKS -> Color(0xFFDEF2F2)
        CubageSection.HARVEST -> Color(0xFFFFEED7)
        CubageSection.STANDS -> Color(0xFFE1F1E8)
        else -> Color(0xFFE7F3E2)
    }
    val image = when (section) {
        CubageSection.STANDING -> Icons.Outlined.Park
        CubageSection.HEIGHT -> Icons.Default.Height
        CubageSection.CANOPY -> Icons.Default.Park
        CubageSection.STANDS -> Icons.Default.Forest
        CubageSection.HARVEST -> Icons.Default.Carpenter
        CubageSection.CHECKS -> Icons.Outlined.MenuBook
    }
    Box(Modifier.size(51.dp, 43.dp).clip(RoundedCornerShape(12.dp)).background(background),
        contentAlignment = Alignment.Center) {
        Icon(image, null, Modifier.size(28.dp),
            tint = if (light && section == CubageSection.HARVEST) Color(0xFF81541B) else cubageAccent())
    }
}
