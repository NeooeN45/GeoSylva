package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.domain.model.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.forestry.counter.R
import java.text.SimpleDateFormat
import java.util.Locale

internal val titresIbp = listOf("Essences autochtones", "Structure verticale", "Bois mort sur pied",
    "Bois mort au sol", "Très gros bois vivants", "Dendromicrohabitats", "Milieux ouverts florifères",
    "Continuité de l’état boisé", "Milieux aquatiques", "Milieux rocheux")
internal val lettresIbp = IbpCriterionId.ALL.map { it.displayCode }
internal val filtresIbp = listOf("Tous les facteurs", "À renseigner", "Saisie rapide", "Bois mort et gros bois")
internal val casIbp = listOf("À confirmer", "1 · Faibles contraintes", "2 · Très faible fertilité",
    "3 · Températures basses", "4 · Températures élevées")

internal fun dateIbp(ms: Long, format: String = "d MMM yyyy") = SimpleDateFormat(format, Locale.FRANCE).format(ms)
internal fun Double?.saisieIbp() = this?.let { java.math.BigDecimal.valueOf(it).stripTrailingZeros().toPlainString().replace('.', ',') }.orEmpty()
internal fun String.nombreIbp() = trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }

@Composable
internal fun IbpPhoto(index: Int, grand: Boolean = false) {
    val planche = ImageBitmap.imageResource(R.drawable.ibp_vignettes)
    Canvas(Modifier.size(if (grand) 46.dp else 42.dp).clip(RoundedCornerShape(12.dp))) {
        val l = planche.width / 4
        val h = planche.height / 3
        drawImage(planche, srcOffset = IntOffset(index % 4 * l + 2, index / 4 * h + 2),
            srcSize = IntSize(l - 4, h - 4), dstSize = IntSize(size.width.toInt(),size.height.toInt()),
            filterQuality = FilterQuality.Medium)
    }
}

@Composable
internal fun IbpTexte(texte: String, gras: Boolean = false, couleur: Color = if (gras) inkSet.ink else inkSet.muted,
    taille: Int = if (gras) 15 else 14, modifier: Modifier = Modifier) {
    Text(texte, modifier, color = couleur, fontSize = taille.sp, lineHeight = (taille + 5).sp,
        fontWeight = if (gras) FontWeight.Bold else FontWeight.Normal)
}

@Composable
internal fun IbpInfo(texte: String, alerte: Boolean = false) {
    IbpTexte(texte, couleur = if (alerte) inkSet.gold.text else inkSet.muted,
        modifier = Modifier.fillMaxWidth().background(if (alerte) inkSet.gold.fill else inkSet.quiet,
            RoundedCornerShape(15.dp)).padding(13.dp))
}

@Composable
internal fun IbpRond(icone: ImageVector, libelle: String, photo: Boolean = false, actif: Boolean = false, action: () -> Unit) {
    val c = inkSet
    IconButton(onClick = action, modifier = Modifier.size(48.dp)
        .background(when { photo -> Color(0x75112119); actif -> c.button; else -> c.quiet }, CircleShape)
        .border(1.dp, if (photo) Color.White.copy(alpha = .45f) else c.line, CircleShape)) {
        Icon(icone, libelle, tint = when { photo -> Color.White; actif -> c.onButton; else -> c.green.text })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IbpVolet(
    titre: String, sousTitre: String, fermer: () -> Unit, icone: ImageVector = Icons.Outlined.Tune,
    index: Int? = null, validation: String? = null, actif: Boolean = true,
    valider: () -> Unit = {}, effacer: (() -> Unit)? = null, contenu: @Composable ColumnScope.() -> Unit
) {
    val c = inkSet
    val hauteur = LocalConfiguration.current.screenHeightDp
    ModalBottomSheet(onDismissRequest = fermer, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.card, contentColor = c.ink, tonalElevation = 0.dp, dragHandle = null,
        shape = RoundedCornerShape(topStart = 27.dp, topEnd = 27.dp)) {
        Column(Modifier.fillMaxWidth().heightIn(max = (hauteur * .94f).dp)
            .imePadding().navigationBarsPadding().padding(horizontal = 18.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp, bottom = 10.dp)
                .size(40.dp,4.dp).background(c.muted.copy(alpha = .34f),CircleShape))
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                if (index != null) IbpPhoto(index,true) else ForestGlyph(icone, if (icone == Icons.Outlined.Tune) c.gold else c.green)
                Column(Modifier.weight(1f)) {
                    if (sousTitre.isNotBlank()) IbpTexte(sousTitre,true,c.green.text,13)
                    IbpTexte(titre,true,c.ink,20)
                }
                IbpRond(Icons.Outlined.Close, "Fermer", action = fermer)
            }
            Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = contenu)
            if (validation != null) Row(Modifier.fillMaxWidth().padding(top = 10.dp,bottom = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (effacer != null) ForestButton("Effacer", secondary = true, action = effacer)
                ForestButton(validation,Modifier.weight(1f), enabled = actif, action = valider)
            } else Spacer(Modifier.height(15.dp))
        }
    }
}

@Composable
internal fun IbpChamp(valeur: String, exemple: String, nombre: Boolean = false, recherche: Boolean = false,
    lignes: Int = 1, changer: (String) -> Unit) {
    val c = inkSet
    BasicTextField(valeur, { if (it.length <= (if (nombre) 13 else if (lignes > 1) 2000 else 128) &&
            (!nombre || it.matches(Regex("[0-9]*[.,]?[0-9]*")))) changer(it) },
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.page)
            .border(1.dp,c.line,RoundedCornerShape(14.dp)).heightIn(min = 50.dp).padding(horizontal = 13.dp,vertical = 10.dp),
        textStyle = TextStyle(color = c.ink,fontSize = 16.sp,lineHeight = 21.sp),
        cursorBrush = SolidColor(c.button), singleLine = lignes == 1, maxLines = lignes,
        keyboardOptions = KeyboardOptions(keyboardType = if (nombre) KeyboardType.Decimal else KeyboardType.Text),
        decorationBox = { champ ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (recherche) Icon(Icons.Outlined.Search,null,Modifier.padding(end = 9.dp).size(20.dp),tint = c.muted)
                Box(Modifier.weight(1f)) {
                    if (valeur.isEmpty()) IbpTexte(exemple,taille = 16)
                    champ()
                }
            }
        })
}

@Composable
internal fun IbpChoix(titre: String, actif: Boolean, detail: String? = null, action: () -> Unit) {
    val c = inkSet
    Row(Modifier.fillMaxWidth().background(if (actif) c.green.fill else c.card)
        .toggleable(value = actif, role = Role.Checkbox, onValueChange = { action() })
        .heightIn(min = if (detail == null) 48.dp else 54.dp).padding(horizontal = 10.dp,vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        Box(Modifier.size(22.dp).background(if (actif) c.button else c.card,RoundedCornerShape(6.dp))
            .border(1.dp, if (actif) c.button else c.muted, RoundedCornerShape(6.dp)),contentAlignment = Alignment.Center) {
            if (actif) Icon(Icons.Outlined.Check,null,Modifier.size(18.dp),tint = c.onButton)
        }
        Column(Modifier.weight(1f)) {
            IbpTexte(titre,true,if (actif) c.green.text else c.ink)
            if (detail != null) Text(detail, color = c.muted, fontSize = 13.sp,lineHeight = 16.sp,
                fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
        }
    }
}

@Composable
internal fun IbpGroupe(hauteur: Int = 280, contenu: @Composable ColumnScope.() -> Unit) {
    val forme = RoundedCornerShape(15.dp)
    Column(Modifier.fillMaxWidth().clip(forme).border(1.dp,inkSet.line,forme).heightIn(max = hauteur.dp)
        .verticalScroll(rememberScrollState()), content = contenu)
}
