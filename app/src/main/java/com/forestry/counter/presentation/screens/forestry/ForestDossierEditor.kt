package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.domain.model.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.platform.LocalFocusManager

internal enum class ForestEditPage(val title: String, val icon: ImageVector) {
    MENU("Modifier la forêt", Icons.Outlined.Edit),
    IDENTITY("Identité de la forêt", Icons.Outlined.Forest),
    CONTACTS("Propriétaire et gestionnaire", Icons.Outlined.People),
    MANAGEMENT("Gestion forestière", Icons.AutoMirrored.Outlined.MenuBook),
    NOTES("Remarques", Icons.Outlined.Edit),
    RECORD("Gestion du dossier", Icons.Outlined.FolderOpen),
    DELETE("Supprimer le dossier ?", Icons.Outlined.DeleteOutline)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ForestEditor(
    state: ForestDetailUiState.Success, data: ForestDossier?, initial: ForestEditPage, dismiss: () -> Unit,
    save: (Foret?, (ForestSaveResult) -> Unit) -> Unit,
) {
    val c = inkSet
    val original = state.foret
    var page by remember { mutableStateOf(initial) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val modal = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { !busy })
    val focus = LocalFocusManager.current
    fun open(target: ForestEditPage) { problem = null; page = target }
    fun close() { if (!busy) { focus.clearFocus(); dismiss() } }
    fun cancel() {
        when {
            page == ForestEditPage.DELETE -> open(ForestEditPage.RECORD)
            page == initial -> close()
            else -> open(initial)
        }
    }
    fun persist(value: Foret?) {
        if (busy) return
        focus.clearFocus()
        busy = true
        save(value) { result ->
            busy = false
            problem = when (result) {
                ForestSaveResult.ACTIVE -> "Un relevé est encore en cours ou en pause."
                ForestSaveResult.STALE -> "Le dossier a changé. Fermez puis rouvrez cette fiche."
                ForestSaveResult.INVALID -> "Vérifiez les champs saisis."
                ForestSaveResult.DENIED -> "L’accès au dossier a changé."
                else -> "Échec de l’opération. Vérifiez le dossier."
            }
        }
    }
    ModalBottomSheet(onDismissRequest = ::close, sheetState = modal, containerColor = c.page, contentColor = c.ink,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), dragHandle = null,
        scrimColor = Color(0x9d031913)) {
        key(page) {
            val departmentLabel = if (page == ForestEditPage.IDENTITY && !original.departement.isNullOrBlank())
                original.departmentTitle() else original.departement
            var draft by remember { mutableStateOf(original.copy(departement = departmentLabel)) }
            val initialDate = original.psgDateExpiration?.forestDate("dd/MM/uuuu").orEmpty()
            var date by remember { mutableStateOf(initialDate) }
            val deleting = page == ForestEditPage.DELETE
            val record = page == ForestEditPage.RECORD
            val menu = page == ForestEditPage.MENU
            val hint = when (page) {
                ForestEditPage.CONTACTS -> c.blue
                ForestEditPage.MANAGEMENT -> c.gold
                ForestEditPage.DELETE -> c.red
                else -> c.green
            }
            val blocked = data == null || data.openSurveys.isNotEmpty()
            Column(Modifier.fillMaxWidth().imePadding()) {
                Box(Modifier.padding(top = 10.dp).size(42.dp, 4.dp).align(Alignment.CenterHorizontally)
                    .background(c.muted.copy(alpha = .37f), CircleShape))
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    ForestGlyph(page.icon, hint)
                    Column(Modifier.weight(1f)) {
                        Text(page.title, color = c.ink, fontWeight = FontWeight.Bold, fontSize = 20.sp,
                            letterSpacing = (-.4).sp, lineHeight = 24.sp)
                        if (menu || record || deleting) Text(original.nom, color = c.muted, fontSize = 14.sp,
                            lineHeight = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(::close, Modifier.background(c.quiet, CircleShape), enabled = !busy) {
                        Icon(Icons.Outlined.Close, "Fermer le menu")
                    }
                }
                Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (page) {
                        ForestEditPage.MENU -> ForestEditMenu(original, data?.management, ::open)
                        ForestEditPage.IDENTITY -> {
                            ForestField("Nom de la forêt", draft.nom, "Nom de la forêt") { draft = draft.copy(nom = it) }
                            ForestField("Département", draft.departement.orEmpty(), "Numéro ou nom du département") {
                                draft = draft.copy(departement = it)
                            }
                            var options by remember { mutableStateOf(false) }
                            val fallbackType = if (data?.management != null) "Domaniale · ONF" else "Non renseigné"
                            Column {
                                ForestLabel("Type de forêt")
                                OutlinedButton({ options = true }, Modifier.fillMaxWidth().heightIn(min = 54.dp),
                                    border = BorderStroke(1.dp, c.muted.copy(alpha = .65f)),
                                    shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.outlinedButtonColors(containerColor = c.card)) {
                                    Text(draft.typeForet ?: fallbackType, Modifier.weight(1f), color = c.ink, fontSize = 16.sp)
                                    Icon(Icons.Outlined.ExpandMore, null, tint = c.ink)
                                }
                                DropdownMenu(options, { options = false }, containerColor = c.card) {
                                    listOf(null, "Domaniale", "Communale", "Autre forêt publique", "Privée", "Mixte").forEach { type ->
                                        DropdownMenuItem(text = { Text(type ?: fallbackType) },
                                            onClick = { draft = draft.copy(typeForet = type); options = false })
                                    }
                                }
                            }
                            ForestHint("La surface suivie est calculée à partir des parcelles du dossier.")
                        }
                        ForestEditPage.CONTACTS -> {
                            ForestField("Propriétaire", draft.proprietaireNom, "Nom ou raison sociale") { draft = draft.copy(proprietaireNom = it) }
                            ForestField("E-mail du propriétaire", draft.proprietaireEmail.orEmpty(), "Adresse e-mail", KeyboardType.Email) {
                                draft = draft.copy(proprietaireEmail = it)
                            }
                            ForestField("Gestionnaire", draft.gestionnaireNom.orEmpty(), "Nom du gestionnaire") {
                                draft = draft.copy(gestionnaireNom = it)
                            }
                            ForestHint("Ces champs sont facultatifs. Renseignez uniquement les coordonnées utiles au suivi.")
                        }
                        ForestEditPage.MANAGEMENT -> {
                            data?.management?.let { ForestManagementLink(it, true) }
                            ForestField("Objectif de gestion", draft.objectifGestion.orEmpty(), "Objectif principal") {
                                draft = draft.copy(objectifGestion = it)
                            }
                            ForestField("Référence interne, si disponible", draft.psgNumero.orEmpty(), "Référence du document") {
                                draft = draft.copy(psgNumero = it)
                            }
                            ForestField("Échéance du document", date, "jj/mm/aaaa") { date = it }
                            ForestHint(if (data?.management != null) "Ces informations restent distinctes de la référence ONF."
                                else "Saisissez, si vous le souhaitez, les références du document de gestion.")
                        }
                        ForestEditPage.NOTES -> {
                            ForestField("Notes du dossier", draft.remarques.orEmpty(), "Accès, contraintes et points à retenir…",
                                multiline = true) { draft = draft.copy(remarques = it) }
                            ForestHint("Ces remarques concernent la forêt entière.")
                        }
                        ForestEditPage.RECORD -> {
                            ForestMetadata(original)
                            Surface(onClick = { open(ForestEditPage.DELETE) }, color = c.red.fill, shape = RoundedCornerShape(18.dp)) {
                                ForestRow("Supprimer le dossier", "Une confirmation sera demandée.", Icons.Outlined.DeleteOutline, c.red)
                            }
                        }
                        ForestEditPage.DELETE -> {
                            val summary = data?.let {
                                listOf(it.parcels.size.forestCount("parcelle"), it.plots.forestCount("placette"),
                                    it.surveys.size.forestCount("relevé")).joinToString(" · ")
                            }.orEmpty()
                            ForestHint(when {
                                data == null -> "Vérification du dossier en cours."
                                blocked -> "$summary\nTerminez les relevés en cours ou en pause avant de supprimer la forêt."
                                else -> "$summary\nCe dossier disparaîtra de vos forêts. Les parcelles et les relevés seront conservés. Confirmer la suppression ?"
                            }, alert = true)
                        }
                    }
                }
                problem?.let { Text(it, Modifier.padding(horizontal = 16.dp, vertical = 6.dp), color = c.red.text, fontSize = 14.sp) }
                HorizontalDivider(color = c.line)
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ForestButton(when { menu -> "Fermer"; record -> "Retour"; else -> "Annuler" },
                        Modifier.weight(1f), plain = true, enabled = !busy, action = ::cancel)
                    if (deleting) ForestButton("Supprimer", Modifier.weight(1f), danger = true, enabled = !busy && !blocked) { persist(null) }
                    else if (!menu && !record) ForestButton(if (busy) "En cours…" else "Enregistrer", Modifier.weight(1f),
                        Icons.Outlined.Check, enabled = !busy) {
                        val deadline = if (date == initialDate) original.psgDateExpiration else parseDeadline(date)
                        val email = draft.proprietaireEmail?.trim().orEmpty()
                        val department = forestDepartment(draft.departement)
                        when {
                            draft.nom.isBlank() -> problem = "Le nom de la forêt est obligatoire."
                            page == ForestEditPage.CONTACTS && email.isNotEmpty() &&
                                !android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches() -> problem = "Vérifiez l’adresse e-mail."
                            page == ForestEditPage.MANAGEMENT && date.isNotBlank() && deadline == null ->
                                problem = "Date invalide. Utilisez le format jj/mm/aaaa."
                            else -> persist(draft.copy(psgDateExpiration = deadline,
                                departement = if (draft.departement == departmentLabel) original.departement
                                    else department?.numDept ?: draft.departement))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ForestEditMenu(forest: Foret, reference: ForestManagementReference?, open: (ForestEditPage) -> Unit) {
    val c = inkSet
    ForestCard {
        val type = forest.typeForet ?: reference?.let { "Domaniale" }
        ForestRow("Identité de la forêt", listOfNotNull(forest.departmentTitle(), type).joinToString(" · "),
            Icons.Outlined.Forest, tall = true) { open(ForestEditPage.IDENTITY) }
        ForestLine()
        ForestRow("Propriétaire et gestionnaire",
            if (forest.proprietaireNom.isBlank() && forest.gestionnaireNom.isNullOrBlank() && forest.proprietaireEmail.isNullOrBlank())
                "Ajouter les coordonnées" else "Consulter les coordonnées",
            Icons.Outlined.People, c.blue, tall = true) { open(ForestEditPage.CONTACTS) }
        ForestLine()
        ForestRow("Gestion forestière", "Objectif et document de gestion", Icons.AutoMirrored.Outlined.MenuBook, c.gold, tall = true) {
            open(ForestEditPage.MANAGEMENT)
        }
        ForestLine()
        ForestRow("Remarques", if (forest.remarques.isNullOrBlank()) "Ajouter une note au dossier" else "Consulter les notes du dossier",
            Icons.Outlined.Edit, tall = true) { open(ForestEditPage.NOTES) }
    }
    Text("La surface suivie et les compteurs se mettent à jour à partir des parcelles.",
        Modifier.padding(horizontal = 3.dp), color = c.muted, fontSize = 14.sp, lineHeight = 19.sp)
    ForestCard { ForestRow("Gestion du dossier", "Origine, version et suppression", Icons.Outlined.FolderOpen) { open(ForestEditPage.RECORD) } }
}

@Composable
private fun ForestMetadata(forest: Foret) {
    ForestCard {
        listOf(
            "Créé le" to forest.createdAt.forestDate("d MMMM uuuu 'à' HH 'h' mm"),
            "Dernière modification du dossier" to forest.updatedAt.forestDate("d MMMM uuuu 'à' HH 'h' mm"),
            "Origine" to forest.originTitle(),
            "Auteur" to (forest.auteur?.takeUnless { it.isBlank() || it == "anonymous" } ?: "Non renseigné"),
            "Version locale" to forest.version.toString()
        ).forEachIndexed { index, (title, value) ->
            if (index > 0) ForestLine()
            Column(Modifier.padding(horizontal = 16.dp, vertical = 13.dp)) {
                Text(title, fontSize = 14.sp, color = inkSet.muted, lineHeight = 19.sp)
                Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = inkSet.ink, lineHeight = 21.sp)
            }
        }
    }
}

@Composable
private fun ForestLabel(label: String) {
    Text(label, Modifier.padding(start = 3.dp, bottom = 5.dp), color = inkSet.ink, fontWeight = FontWeight.Bold,
        fontSize = 14.sp, lineHeight = 19.sp)
}

@Composable
private fun ForestField(label: String, value: String, placeholder: String, keyboard: KeyboardType = KeyboardType.Text,
    multiline: Boolean = false, change: (String) -> Unit) {
    val c = inkSet
    Column {
        ForestLabel(label)
        OutlinedTextField(value, change, Modifier.fillMaxWidth(), placeholder = { Text(placeholder) },
            singleLine = !multiline, minLines = if (multiline) 4 else 1, maxLines = if (multiline) 8 else 1,
            shape = RoundedCornerShape(14.dp), keyboardOptions = KeyboardOptions(keyboardType = keyboard),
            colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = c.card, unfocusedContainerColor = c.card,
                focusedBorderColor = c.green.text, unfocusedBorderColor = c.muted.copy(alpha = .65f),
                unfocusedTextColor = c.ink, focusedTextColor = c.ink, unfocusedPlaceholderColor = c.muted))
    }
}

@Composable
internal fun ForestHint(message: String, alert: Boolean = false) {
    val c = inkSet
    val color = if (alert) c.red.text else c.muted
    Row(Modifier.fillMaxWidth().background(if (alert) c.red.fill else c.quiet, RoundedCornerShape(17.dp)).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(if (alert) Icons.Outlined.DeleteOutline else Icons.Outlined.Info, null, Modifier.size(19.dp), tint = color)
        Text(message, color = color, fontSize = 14.sp, lineHeight = 19.sp)
    }
}
