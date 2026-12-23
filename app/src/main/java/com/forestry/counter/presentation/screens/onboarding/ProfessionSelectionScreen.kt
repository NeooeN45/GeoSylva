package com.forestry.counter.presentation.screens.onboarding

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.R
import com.forestry.counter.domain.journey.ProfessionJourneyResolver
import com.forestry.counter.domain.journey.ProfessionProfile
import com.forestry.counter.presentation.theme.GsShape
import com.forestry.counter.presentation.theme.Motion
import com.forestry.counter.presentation.theme.Primary

/** La sélection locale reste prioritaire si les préférences arrivent après le premier toucher. */
@Composable
fun ProfessionSelectionScreen(
    onComplete: (code: String, customText: String?) -> Unit,
    isSaving: Boolean = false,
    saveFailed: Boolean = false,
    initialCode: String? = null,
    initialCustomText: String? = null,
) {
    var choice by rememberSaveable { mutableStateOf<String?>(null) }
    var edit by rememberSaveable { mutableStateOf<String?>(null) }
    val profile = ProfessionJourneyResolver.resolve(choice ?: initialCode)
    val selected = profile.asSelection()
    val other = selected?.profile == ProfessionProfile.OTHER
    val customText = edit ?: initialCustomText.orEmpty()
    val palette = professionPalette()
    Surface(Modifier.fillMaxSize(), color = palette.background, contentColor = palette.text) {
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).wrapContentWidth()
                .widthIn(max = 620.dp).padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ProfessionList(profile, selected, !isSaving, palette, Modifier.weight(1f)) { choice = it.code }
            if (other) CustomProfessionField(customText, !isSaving) { edit = it }
            ContinueButton(selected != null && (!other || customText.isNotBlank()), isSaving, saveFailed, palette) {
                selected?.let { onComplete(it.codeForSave(initialCode), if (other) customText.trim() else null) }
            }
        }
    }
}

private data class ProfessionPalette(
    val dark: Boolean, val background: Color, val surface: Color, val text: Color,
    val border: Color, val active: Color, val onActive: Color,
)

@Composable
private fun professionPalette(): ProfessionPalette {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    // Suivre le thème de GeoSylva même si le téléphone utilise le thème opposé.
    val active = if (!dark && colors.primary == Primary) Color(0xFF075632) else colors.primary
    return ProfessionPalette(
        dark = dark,
        background = if (dark) colors.background else Color(0xFFFCFBF8),
        surface = if (dark) colors.surface else Color(0xFFFFFEFB),
        text = if (dark) colors.onSurface else Color(0xFF0C271C),
        border = if (dark) Color(0xFF525D55) else Color(0xFFADB8AF),
        active = active,
        onActive = if (active.luminance() > .18f) Color.Black else Color.White,
    )
}

@Composable
private fun ProfessionList(
    profile: ProfessionProfile, selected: ProfessionOption?, enabled: Boolean,
    palette: ProfessionPalette, modifier: Modifier, onSelect: (ProfessionOption) -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 2.dp)) {
        val scale = LocalDensity.current.fontScale * (MaterialTheme.typography.titleSmall.fontSize.value / 16f)
        val columns = if (maxWidth >= 304.dp && scale < 1.3f) 2 else 1
        val viewportHeight = maxHeight
        val compact = viewportHeight < 710.dp || maxWidth < 345.dp
        // Une hauteur minimale par rangée, jamais de limite sur le nombre de lignes du métier.
        val height = ((viewportHeight - if (compact) 128.dp else 144.dp) / 5).coerceIn(100.dp, 126.dp)
        val grid = ProfessionGrid(columns, height, compact)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            Column(Modifier.fillMaxWidth().heightIn(min = viewportHeight)) {
                ProfessionHeading(profile, compact)
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    PROFESSION_OPTIONS.chunked(columns).forEach { row ->
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
                            row.forEach { option ->
                                ProfessionCard(option, selected == option, enabled, palette, grid,
                                    Modifier.weight(1f).fillMaxHeight()) { onSelect(option) }
                            }
                        }
                    }
                }
            }
            ProfessionNotes()
        }
    }
}

@Composable
private fun ProfessionHeading(profile: ProfessionProfile, compact: Boolean) {
    Text(
        stringResource(R.string.profession_title),
        modifier = Modifier.padding(top = if (compact) 6.dp else 12.dp).semantics { heading() },
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
    )
    val ambiguous = profile == ProfessionProfile.TECHNICIAN || profile == ProfessionProfile.LEGACY_PUBLIC_FORESTER
    Text(
        stringResource(if (ambiguous) R.string.profession_choice_sector else R.string.profession_choice_intro),
        style = MaterialTheme.typography.bodyMedium,
        lineHeight = MaterialTheme.typography.bodyMedium.fontSize * 1.23f,
        modifier = Modifier.padding(top = 3.dp, bottom = if (compact) 9.dp else 14.dp),
    )
}

private data class ProfessionGrid(val columns: Int, val height: Dp, val compact: Boolean)

@Composable
private fun ProfessionCard(
    option: ProfessionOption, selected: Boolean, enabled: Boolean, palette: ProfessionPalette,
    grid: ProfessionGrid, modifier: Modifier, onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed && enabled) Motion.PRESS_SCALE else 1f, Motion.springSnappy(), label = "carteMetier",
    )
    val shape = RoundedCornerShape(15.dp)
    Box(
        modifier.heightIn(min = grid.height).scale(scale).clip(shape).background(palette.surface)
            .border(if (selected) 2.dp else 0.8.dp, if (selected) palette.active else palette.border, shape)
            .selectable(selected, interaction, LocalIndication.current, enabled, Role.RadioButton, onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.padding(horizontal = 5.dp, vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val iconHeight = (grid.height - if (grid.compact) 48.dp else 53.dp).coerceIn(46.dp, 64.dp)
            ProfessionIllustration(option.profile, palette.dark, Modifier.size(iconHeight * 1.6875f, iconHeight))
            ProfessionLabel(option, grid)
        }
        if (selected) {
            Icon(Icons.Filled.Check, null, tint = palette.onActive, modifier = Modifier.align(Alignment.TopEnd)
                .padding(8.dp).size(20.dp).background(palette.active, CircleShape).padding(2.dp))
        }
    }
}

@Composable
private fun ProfessionLabel(option: ProfessionOption, grid: ProfessionGrid) {
    val wide = when (option.profile) {
        ProfessionProfile.EXPERT, ProfessionProfile.WORKSITE_SUPERVISOR, ProfessionProfile.TIMBER_TRADE -> true
        else -> false
    }
    val style = MaterialTheme.typography.titleSmall
    val size = style.fontSize * if (grid.compact) .93f else 1.04f
    // L'agrandissement Android est non linéaire. Mesurer un caractère avant de multiplier.
    // En colonne unique, tout le texte dispose de la largeur de la carte.
    val labelWidth = if (wide || grid.columns == 1) Dp.Unspecified
        else with(LocalDensity.current) { size.toDp() * 6.6f }
    Text(
        stringResource(option.labelRes),
        modifier = Modifier.widthIn(max = labelWidth).padding(top = 2.dp),
        style = style.copy(lineBreak = LineBreak.Heading),
        fontWeight = FontWeight.Bold,
        fontSize = size,
        lineHeight = size * 1.12f,
        letterSpacing = 0.sp,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun ProfessionNotes() {
    Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(R.string.profession_organisation_note, R.string.profession_privacy_note).forEach {
            Text(stringResource(it), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CustomProfessionField(value: String, enabled: Boolean, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = onChange, enabled = enabled,
        label = { Text(stringResource(R.string.profession_custom_label)) },
        placeholder = { Text(stringResource(R.string.profession_custom_placeholder)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        shape = GsShape.md,
    )
}

@Composable
private fun ContinueButton(
    valid: Boolean, saving: Boolean, failed: Boolean, palette: ProfessionPalette, onContinue: () -> Unit,
) {
    if (failed) {
        Text(stringResource(R.string.first_entry_profession_save_error),
            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
    Button(
        onClick = { if (valid && !saving) onContinue() },
        enabled = valid && !saving,
        colors = ButtonDefaults.buttonColors(containerColor = palette.active, contentColor = palette.onActive),
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).heightIn(min = 50.dp),
        shape = GsShape.pill,
    ) {
        if (saving) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
        }
        Text(stringResource(R.string.continue_label), style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold)
    }
}
