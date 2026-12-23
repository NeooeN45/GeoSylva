package com.forestry.counter.presentation.screens.field

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.domain.field.*
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextAlign

internal val JournalColors.sky get() = if (dark) Color(0xFF233F50) else Color(0xFFE2F0F7)
internal val JournalColors.blue get() = if (dark) Color(0xFFB2DFFF) else Color(0xFF165E7D)
internal val JournalColors.edge get() = if (dark) Color(0xFF859C90) else Color(0xFF829B8A)

internal fun JournalColors.tone(model: JournalPreset?) = when (model) {
    JournalPreset.GAME, JournalPreset.WINDFALL -> peach to rust
    JournalPreset.BEFORE, JournalPreset.DECLINE -> sand to gold
    JournalPreset.ACCESS, JournalPreset.SURVEY -> sky to blue
    else -> mint to green
}

@Composable internal fun ObservationLabel(c: JournalColors, label: String, modifier: Modifier = Modifier) {
    Text(label, modifier, color = c.ink, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 19.sp)
}

@Composable internal fun ObservationInput(
    c: JournalColors, label: String, value: String, tag: String, modifier: Modifier = Modifier,
    hint: String = "", limit: Int = 500, enabled: Boolean = true, multiline: Boolean = false,
    keyboard: KeyboardType = KeyboardType.Text, invalid: Boolean = false, centered: Boolean = false,
    onValue: (String) -> Unit,
) {
    var focus by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(15.dp)
    val color = when { invalid -> MaterialTheme.colorScheme.error; focus -> c.green; else -> c.edge }
    BasicTextField(value, { if (it.length <= limit || it.length < value.length) onValue(it) },
        modifier.fillMaxWidth().onFocusChanged { focus = it.isFocused }.testTag(tag)
            .semantics { contentDescription = label }.background(c.card, shape)
            .border(if (focus) 2.dp else 1.dp, color, shape).heightIn(min = 50.dp)
            .padding(horizontal = if (centered) 50.dp else 15.dp, vertical = 13.dp),
        enabled = enabled, singleLine = !multiline, keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        textStyle = TextStyle(color = c.ink, fontSize = 16.sp, lineHeight = 22.sp,
            textAlign = if (centered) TextAlign.Center else TextAlign.Start),
        cursorBrush = SolidColor(c.green), decorationBox = { input ->
            Box(contentAlignment = when {
                centered -> Alignment.Center
                multiline -> Alignment.TopStart
                else -> Alignment.CenterStart
            }) {
                if (value.isEmpty()) Text(hint, color = c.sub, fontSize = 16.sp, lineHeight = 22.sp,
                    maxLines = if (multiline) 4 else 1, overflow = TextOverflow.Ellipsis)
                input()
            }
        })
}

@Composable internal fun ObservationAction(
    c: JournalColors, text: String, tag: String, icon: ImageVector? = null,
    enabled: Boolean = true, primary: Boolean = true, action: () -> Unit,
) {
    Button(action, Modifier.fillMaxWidth().heightIn(min = if (primary) 54.dp else 48.dp).testTag(tag),
        enabled = enabled, shape = CircleShape, colors = ButtonDefaults.buttonColors(
            containerColor = if (primary) c.green else c.mint,
            contentColor = if (primary) c.onGreen else c.green)) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(21.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable internal fun ObservationSelect(
    c: JournalColors, label: String, current: String, values: List<String>, tag: String,
    enabled: Boolean = true, choose: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Surface({ expanded = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag(tag)
            .semantics { contentDescription = label }, shape = RoundedCornerShape(15.dp),
            color = c.card, contentColor = c.ink, border = BorderStroke(1.dp, c.edge), enabled = enabled) {
            Row(Modifier.padding(start = 14.dp, end = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(current.ifBlank { "Choisir" }, Modifier.weight(1f), fontSize = 15.sp)
                Icon(Icons.Outlined.ExpandMore, null)
            }
        }
        DropdownMenu(expanded, { expanded = false }, modifier = Modifier.heightIn(max = 300.dp)) {
            values.forEach { option ->
                DropdownMenuItem(text = { Text(option) }, onClick = { expanded = false; choose(option) })
            }
        }
    }
}
