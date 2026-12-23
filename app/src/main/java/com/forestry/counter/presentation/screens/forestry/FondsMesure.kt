package com.forestry.counter.presentation.screens.forestry

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.forestry.counter.data.packs.*
import com.forestry.counter.presentation.screens.forestry.cartes.definitions
import com.quintessences.geosylva.cartography.mapbox.*
import java.util.Locale
import kotlin.math.roundToInt
import com.quintessences.geosylva.cartography.ui.measurement.MeasureHelp
import com.quintessences.geosylva.cartography.ui.measurement.MeasureMenuAction
import com.quintessences.geosylva.cartography.ui.measurement.MeasureMode as ModeCarte
import com.quintessences.geosylva.cartography.ui.measurement.MeasurePanel
import com.quintessences.geosylva.cartography.ui.measurement.MeasureWorkspaceActions
import com.quintessences.geosylva.cartography.ui.measurement.MeasureWorkspaceState

/** Adaptateur visuel du contrôleur autorisé. Il n’existe pas de second brouillon de mesure. */
@Composable
internal fun BoxWithConstraintsScope.MesureDeCarte(
    vue: MeasureWorkspaceState, actions: MeasureWorkspaceActions, hauteur: (Dp) -> Unit,
) {
    val n = couleursCarte
    val densite = LocalDensity.current
    var options by remember { mutableStateOf(false) }
    BackHandler { actions.onBack() }
    Surface(Modifier.fillMaxWidth().align(Alignment.BottomCenter).heightIn(max = maxHeight * .52f)
        .onSizeChanged { hauteur(with(densite) { it.height.toDp() }) }.testTag("mesure_carte"),
        color = n.papier,contentColor = n.encre,shadowElevation = 8.dp,
        shape = RoundedCornerShape(topStart = 25.dp,topEnd = 25.dp)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp).padding(bottom = 10.dp)) {
            PoigneeCarte()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Mesurer",Modifier.weight(1f),fontSize = 20.sp,fontWeight = FontWeight.Bold)
                RondCarte(Icons.Default.Info,"Aide à la mesure") { actions.onExplain(MeasureHelp.METHOD) }
                Box {
                    RondCarte(Icons.Default.MoreVert,"Options de la mesure") { options = true }
                    DropdownMenu(expanded = options,onDismissRequest = { options = false },
                        modifier = Modifier.background(n.papier)) {
                        DropdownMenuItem(text = { Text("Réduire",color = n.encre) },onClick = {
                            options = false
                            actions.onPanelChange(MeasurePanel.COLLAPSED)
                        })
                        for (action in vue.availableMenuActions) {
                            if (action == MeasureMenuAction.CLEAR) continue
                            val libelle = when (action) {
                                MeasureMenuAction.UNITS -> "Unités"
                                MeasureMenuAction.SEGMENTS -> "Détail des segments"
                                MeasureMenuAction.COLOR -> "Couleur du tracé"
                                MeasureMenuAction.SHARE -> "Partager la mesure"
                                MeasureMenuAction.SAVED_MEASURES -> "Mesures enregistrées"
                                MeasureMenuAction.CLEAR -> "Effacer"
                            }
                            DropdownMenuItem(text = { Text(libelle,color = n.encre) },onClick = {
                                options = false
                                actions.onMenuAction(action)
                            })
                        }
                    }
                }
                RondCarte(Icons.Default.Close,"Fermer la mesure",n.fond,n.encre,clic = actions::onBack)
            }
            vue.contextLabel?.takeIf { it.isNotBlank() }?.let {
                Text(it,color = n.secondaire,fontSize = 13.sp,lineHeight = 17.sp)
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).border(1.dp,n.trait,CircleShape).padding(3.dp)) {
                for (mode in ModeCarte.entries) {
                    val actif = vue.mode == mode
                    val distance = mode == ModeCarte.DISTANCE
                    Row(Modifier.weight(1f).clip(CircleShape).background(if (actif) n.doux else Color.Transparent)
                        .clickable(enabled = vue.geometryEditable) { actions.onModeChange(mode) }
                        .semantics { selected = actif }.heightIn(min = 45.dp),
                        horizontalArrangement = Arrangement.Center,verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (distance) Icons.Default.Straighten else Icons.Default.Polyline,
                            null,Modifier.size(18.dp),tint = if (actif) n.vert else n.secondaire)
                        Text(if (distance) "Distance" else "Surface",Modifier.padding(start = 6.dp),
                            color = if (actif) n.vert else n.secondaire,fontSize = 14.sp,fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp),verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(vue.valueText?.let { "≈ $it " + vue.unitText } ?: "—",fontWeight = FontWeight.Bold,
                        fontSize = 19.sp,lineHeight = 23.sp,color = n.encre)
                    Text(vue.pointCount.toString()+if (vue.pointCount == 1) " point" else " points",
                        color = n.secondaire,fontSize = 13.sp,lineHeight = 17.sp)
                }
                RondCarte(Icons.AutoMirrored.Filled.Undo,"Annuler le dernier point",n.fond,n.encre,vue.canUndo,actions::onUndo)
                RondCarte(Icons.Default.DeleteOutline,"Effacer le tracé",n.fond,n.encre,
                    vue.canUndo && MeasureMenuAction.CLEAR in vue.availableMenuActions) { actions.onMenuAction(MeasureMenuAction.CLEAR) }
                if (vue.canSave) RondCarte(Icons.Default.Save,"Enregistrer la mesure",n.action,n.surAction,clic = actions::onSaveRequested)
            }
            val aide = vue.validationMessage?.takeUnless { vue.geometryEditable && vue.pointCount <
                if (vue.mode == ModeCarte.DISTANCE) 2 else 3 } ?: "Touchez la carte pour ajouter un point."
            Text(aide,color = n.secondaire,fontSize = 13.sp,lineHeight = 18.sp)
        }
    }
}
