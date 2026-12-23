package com.forestry.counter.presentation.components

import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.forestry.counter.R
import com.forestry.counter.presentation.utils.parseHeightInputMean

/** Android peut décaler la fenêtre entière sous la barre d'état, même en mode bord à bord.
 * Aligner la fenêtre sur l'activité puis réserver une seule fois les barres et le clavier. */
@Composable
internal fun heightWindowInsets(host: WindowInsets, lightNavigation: Boolean): WindowInsets {
    val view = LocalView.current
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && window.attributes.fitInsetsTypes != 0) {
            window.attributes = window.attributes.apply { fitInsetsTypes = 0 }
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = lightNavigation
        }
    }
    return host.union(WindowInsets.safeDrawing)
}

/** Le bouton de confirmation reste accessible même avec un grand texte ou le clavier système. */
@Composable
internal fun HeightPanel(
    title: String,
    context: String,
    onClose: () -> Unit,
    onBack: (() -> Unit)? = null,
    menu: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val hostInsets = WindowInsets.safeDrawing
    Dialog(onDismissRequest = onBack ?: onClose, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false
    )) {
        val safe = heightWindowInsets(hostInsets, MaterialTheme.colorScheme.surfaceContainerLow.luminance() > 0.5f)
        Box(Modifier.fillMaxSize().windowInsetsPadding(safe.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)),
            contentAlignment = Alignment.BottomCenter) {
            Surface(
                modifier = Modifier.widthIn(max = 540.dp).fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
            ) {
                Column(Modifier.fillMaxWidth().windowInsetsPadding(safe.only(WindowInsetsSides.Bottom)).padding(top = 10.dp)) {
                    Box(Modifier.align(Alignment.CenterHorizontally).size(42.dp, 4.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant, CircleShape))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        if (onBack != null) FieldIcon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.field_back), onBack)
                        Column(Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (context.isNotBlank()) Text(context, style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        menu()
                        FieldIcon(Icons.Default.Close, stringResource(R.string.field_close), onClose)
                    }
                    Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 3.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
                        content = content)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp),
                        content = actions)
                }
            }
        }
    }
}

@Composable
internal fun FieldIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    Surface(onClick = onClick, color = MaterialTheme.colorScheme.surface, shape = CircleShape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.size(48.dp)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, label, Modifier.size(21.dp)) }
    }
}

@Composable
internal fun RowScope.HeightPrimary(
    label: String, icon: ImageVector, enabled: Boolean, tag: String, onClick: () -> Unit,
) {
    Button(onClick = onClick, enabled = enabled, shape = RoundedCornerShape(18.dp),
        modifier = Modifier.weight(1f).heightIn(min = 56.dp).testTag(tag),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp)) {
        Icon(icon, null, Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun HeightAction(title: String, details: String, icon: ImageVector, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = onClick, shape = RoundedCornerShape(18.dp), color = colors.primaryContainer) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).background(colors.surface, CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = colors.primary)
            }
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
                Text(details, style = MaterialTheme.typography.bodySmall)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
        }
    }
}

@Composable
internal fun HeightBlock(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), shadowElevation = 1.dp) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
internal fun HeightPill(label: String, pending: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val amber = pending && colors.surface.luminance() > 0.5f
    Surface(shape = CircleShape, color = if (amber) Color(0xFFFFEED5) else colors.primaryContainer,
        contentColor = if (amber) Color(0xFF804508) else colors.onPrimaryContainer) {
        Text(label, modifier = Modifier.padding(vertical = 6.dp, horizontal = 10.dp),
            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun HeightPad(onKey: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        listOf("123","456","789",",0x").forEach { group ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                group.forEach { key ->
                    Surface(onClick = { onKey(key.toString()) }, modifier = Modifier.weight(1f)
                        .heightIn(min = 53.dp).testTag("hauteur_touche_$key"), shape = RoundedCornerShape(15.dp),
                        border = BorderStroke(1.dp, colors.outlineVariant),
                        color = if (key.isDigit()) colors.surface else colors.surfaceContainerHigh) {
                        Box(Modifier.padding(6.dp), contentAlignment = Alignment.Center) {
                            if (key == 'x') Icon(Icons.Default.Backspace, stringResource(R.string.field_erase), tint = colors.primary)
                            else Text(key.toString(), fontSize = 22.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FieldHeightEntry(
    species: String,
    classes: List<Int>,
    diameter: Int,
    count: Int,
    measuredCount: Int,
    tariff: String,
    required: Boolean,
    value: String,
    modified: Set<Int>,
    canSave: Boolean,
    measured: Boolean,
    onEdit: (String) -> Unit,
    onChoose: (Int) -> Unit,
    onMeasure: () -> Unit,
    onFillBlanks: () -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val label = stringResource(R.string.field_number, diameter)
    val trees = if (count == 1) stringResource(R.string.field_tree) else stringResource(R.string.field_trees,count)
    val (mean, samples) = parseHeightInputMean(value)
    var more by remember { mutableStateOf(false) }
    var multiple by remember(diameter) { mutableStateOf(samples > 1) }
    var replace by remember(diameter) { mutableStateOf(true) }
    val missing = count - measuredCount
    val title = stringResource(R.string.field_heights)
    HeightPanel(title, species, onClose = onDismiss, menu = {
        Box {
            IconButton(onClick = { more = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.field_more)) }
            DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                DropdownMenuItem(text = { Text(stringResource(if (multiple) R.string.field_one else R.string.field_multi)) },
                    onClick = { multiple = !multiple; more = false; replace = true })
                if (classes.size > 1) DropdownMenuItem(text = { Text(stringResource(R.string.field_fill)) },
                    enabled = mean != null, onClick = { onFillBlanks(); more = false })
            }
        }
    }, actions = {
        val action = if (modified.size > 1) stringResource(R.string.field_full, modified.size)
            else stringResource(R.string.field_apply, modified.firstOrNull() ?: diameter)
        HeightPrimary(action, Icons.Default.Check, canSave && modified.isNotEmpty(), "hauteur_valider", onSave)
    }) {
        if (classes.size > 1) {
            val scroll = androidx.compose.foundation.lazy.rememberLazyListState()
            LaunchedEffect(diameter) { scroll.scrollToItem(classes.indexOf(diameter).coerceAtLeast(0)) }
            androidx.compose.foundation.lazy.LazyRow(state = scroll, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(classes.size, key = { classes[it] }) { i ->
                    val d = classes[i]
                    FilterChip(selected = d == diameter, onClick = { onChoose(d) },
                        label = { Text(stringResource(R.string.field_number,d)) },
                        leadingIcon = if (d in modified) {{ Icon(Icons.Default.Edit, null, Modifier.size(16.dp)) }} else null)
                }
            }
        }
        HeightBlock {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("$label · $trees", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text(listOf(stringResource(if (required) R.string.field_plate else R.string.field_optional),tariff)
                        .filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant)
                }
                HeightPill(stringResource(when {
                    diameter in modified && mean != null -> R.string.field_confirm
                    mean == null || missing > 0 -> R.string.field_missing
                    else -> R.string.field_filled
                }), missing > 0 || diameter in modified)
            }
            if (multiple) {
                HeightClassInputField(value, onEdit, missing, measuredCount, required)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.field_edit), Modifier.weight(1f),style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { onEdit(value.trimEnd() + " ") },enabled = mean != null) {
                        Icon(Icons.Default.Add,null,Modifier.size(16.dp))
                        Text(stringResource(R.string.height))
                    }
                }
            } else {
                val reference = stringResource(R.string.field_reference)
                Column(Modifier.fillMaxWidth().border(2.dp, colors.primary, RoundedCornerShape(15.dp))
                    .clip(RoundedCornerShape(15.dp)).clickable { replace = true }.padding(12.dp)
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                    Text(reference, style = MaterialTheme.typography.labelMedium, color = colors.primary)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (samples > 1) String.format("%.2f",mean) else value.ifBlank { "—" },
                            modifier = Modifier.weight(1f).testTag("hauteur_valeur"), fontSize = 28.sp,
                            fontWeight = FontWeight.SemiBold, color = if (value.isBlank()) colors.outline else colors.onSurface)
                        Text("m", fontSize = 21.sp, color = colors.primary)
                    }
                }
            }
            val hint = when {
                value.isNotBlank() && mean == null -> stringResource(R.string.height_input_invalid)
                measuredCount > 0 && missing > 0 -> stringResource(R.string.height_field_partial, missing)
                measuredCount == count && count > 1 && diameter in modified -> stringResource(R.string.field_already,count)
                measured -> stringResource(R.string.field_fromcam)
                else -> stringResource(R.string.field_only,diameter)
            }
            Text(hint, style = MaterialTheme.typography.bodySmall,
                color = if (value.isNotBlank() && mean == null && !value.endsWith(',')) colors.error else colors.onSurfaceVariant)
        }
        HeightAction(stringResource(R.string.field_measure), stringResource(R.string.field_steps),
            Icons.Default.CameraAlt, onMeasure)
        if (!multiple) HeightPad { key ->
            val old = if (samples > 1 || (replace && key != "x")) "" else value.replace('.', ',')
            val next = when {
                key == "x" -> old.dropLast(1)
                key == "," && old.isEmpty() -> "0,"
                key == "," && ',' in old -> old
                old.length >= 7 -> old
                else -> old + key
            }
            replace = false
            onEdit(next)
        }
    }
}
