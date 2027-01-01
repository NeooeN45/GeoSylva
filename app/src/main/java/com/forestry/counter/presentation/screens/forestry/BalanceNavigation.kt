package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.R
import com.forestry.counter.domain.calculation.*
import com.forestry.counter.domain.model.SurveyPurpose

internal enum class BalancePage { SUMMARY, RATES, SALE, RECORD, ECOLOGY }

@Stable
internal class BalanceNavigation(val purpose: SurveyPurpose) {
    var page by mutableStateOf(BalancePage.RATES)
    var hasBalance by mutableStateOf(false)
    var skip by mutableStateOf(false)
    var reset by mutableIntStateOf(0)
    var locked by mutableStateOf(false)

    fun open(target: BalancePage) {
        if (locked) return
        if (!hasBalance && target in listOf(BalancePage.SUMMARY, BalancePage.SALE)) return
        page = target
    }

    fun goBack(back: () -> Unit) {
        if (locked) return
        when {
            page == BalancePage.SUMMARY -> back()
            hasBalance -> page = BalancePage.SUMMARY
            page == BalancePage.RATES -> back()
            else -> page = BalancePage.RATES
        }
    }
}

@Composable
internal fun BalanceHeader(
    navigation: BalanceNavigation, back: () -> Unit, map: (() -> Unit)?, sources: () -> Unit,
    canExport: Boolean, reports: () -> Unit, exportMenu: @Composable () -> Unit,
) {
    val c = balanceColors
    var more by remember(navigation) { mutableStateOf(false) }
    val title = if (navigation.purpose == SurveyPurpose.MARKING) "Martelage" else "Inventaire"
    Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
        .padding(horizontal = 7.dp).heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { navigation.goBack(back) }, enabled = !navigation.locked, modifier = Modifier.size(48.dp).testTag("balance_back")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), tint = c.green)
        }
        Text(title, Modifier.weight(1f).padding(start = 4.dp).semantics { heading() }, color = c.ink,
            fontWeight = FontWeight.Bold, fontSize = 23.sp, lineHeight = 28.sp, letterSpacing = (-.55).sp)
        if (map != null) IconButton(onClick = map, enabled = !navigation.locked, modifier = Modifier.size(48.dp).testTag("balance_map")) {
            Icon(Icons.Outlined.Map, stringResource(R.string.map_view), tint = c.green)
        }
        Box {
            IconButton({ more = true }, Modifier.size(48.dp).testTag("balance_more"), enabled = !navigation.locked) {
                Icon(Icons.Default.MoreVert, "Options du relevé", tint = c.green)
            }
            DropdownMenu(expanded = more, onDismissRequest = { more = false }, modifier = Modifier.background(c.paper)) {
                MenuAction("Fiche du relevé", "balance_record", Icons.Default.Description) {
                    more = false
                    navigation.open(BalancePage.RECORD)
                }
                MenuAction("Écologie", "balance_ecology", Icons.Default.Eco) {
                    more = false
                    navigation.open(BalancePage.ECOLOGY)
                }
                MenuAction("Sources et limites", "balance_sources", Icons.Default.Info) {
                    more = false
                    sources()
                }
                HorizontalDivider(color = c.edge)
                if (navigation.hasBalance) {
                    MenuAction("Revoir le cubage", "reopen_rates", Icons.Default.Tune) {
                        more = false
                        navigation.reset++
                        navigation.open(BalancePage.RATES)
                    }
                } else MenuAction("Continuer sans volume", "wood_skip", Icons.AutoMirrored.Filled.List) {
                    more = false
                    navigation.skip = true
                    navigation.open(BalancePage.RECORD)
                }
                if (canExport) MenuAction("Autres exports", "balance_reports", Icons.Default.FileDownload) {
                    more = false
                    reports()
                }
            }
            exportMenu()
        }
    }
}

@Composable
private fun MenuAction(text: String, tag: String, icon: ImageVector, action: () -> Unit) {
    DropdownMenuItem(text = { Text(text, color = balanceColors.ink) },
        leadingIcon = { Icon(icon, null, tint = balanceColors.green) },
        modifier = Modifier.testTag(tag), onClick = action)
}

@Composable
internal fun BalanceTabs(navigation: BalanceNavigation) {
    val c = balanceColors
    val options = listOf(BalancePage.SUMMARY to "Bilan", BalancePage.RATES to "Cubage", BalancePage.SALE to "Vente")
    Box(Modifier.fillMaxWidth().background(c.paper)) {
        HorizontalDivider(Modifier.align(Alignment.BottomCenter), color = c.edge)
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            for ((target, title) in options) {
                val selected = target == navigation.page
                val enabled = !navigation.locked && (navigation.hasBalance || target == BalancePage.RATES)
                Box(Modifier.weight(1f).testTag("tab_${target.name}").heightIn(min = 51.dp)
                    .selectable(selected, enabled, Role.Tab) { navigation.open(target) }, contentAlignment = Alignment.Center) {
                    Text(title, Modifier.padding(vertical = 10.dp), fontSize = 16.sp, letterSpacing = 0.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) c.green else if (enabled) c.muted else c.muted.copy(alpha = .73f))
                    if (selected) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth(.86f).height(3.dp)
                        .background(c.green, CircleShape))
                }
            }
        }
    }
}
