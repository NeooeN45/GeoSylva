package com.forestry.counter.presentation.screens.forestry

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forestry.counter.domain.calculation.*
import com.forestry.counter.domain.usecase.export.TimberAnalysis
import com.forestry.counter.domain.usecase.export.woodMoney
import com.forestry.counter.domain.usecase.export.woodVolume
import java.math.BigDecimal
import java.math.RoundingMode

private val products = mapOf(
    "Sciage" to listOf("A", "B", "C", "D"),
    "Trituration" to listOf("Standard", "Autre"),
    "Énergie" to listOf("Standard", "Autre"),
)

private fun ProductAllocation.quantity() = TimberSale.decimal(cubicMetres) ?: BigDecimal.ZERO
private fun BigDecimal.formatM3() = setScale(3).toPlainString().replace('.', ',')
private fun BigDecimal.shareOf(volume: BigDecimal) =
    if (volume.signum() <= 0) "—" else movePointRight(2).divide(volume, 1, RoundingMode.HALF_UP).toPlainString().replace('.', ',') + " %"

@Composable
internal fun SaleNumber(value: String, tag: String, label: String, unit: String, modifier: Modifier, update: (String) -> Unit) {
    val keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    val invalid = value.isNotEmpty() && (if (unit == "m³") TimberSale.decimal(value) else TimberSale.money(value)) == null
    OutlinedTextField(value, update, modifier.testTag(tag).semantics { contentDescription = label },
        singleLine = true, shape = RoundedCornerShape(12.dp), isError = invalid,
        suffix = { Text(unit, fontSize = 13.sp, color = balanceColors.muted) },
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
        keyboardOptions = keyboard)
}

@Composable
internal fun WoodGradeSheet(
    row: SpeciesBalance, initial: List<ProductAllocation>, dismiss: () -> Unit, save: (List<ProductAllocation>) -> Unit,
) {
    var rows by remember { mutableStateOf(initial) }
    var product by remember { mutableStateOf(initial.firstOrNull()?.product?.takeIf { it in products } ?: "Sciage") }
    var help by remember { mutableStateOf(false) }
    val total = TimberSale.volume(row.part.volume)
    val spent = rows.sumOf { it.quantity() }
    val valid = TimberSale.allocationValid(mapOf(row.code to row.part.volume), rows)
    if (help) {
        GradeHelp(row.name) { help = false }
        return
    }
    BalanceSheet(row.name, dismiss, footer = {
        BalanceAction("Valider la répartition", "save_grade", Icons.Default.Check, valid) { save(rows) }
    }, leading = { WoodTile(row) }) {
        GradeProgress(row, rows, total, spent)
        GradeChoices(row, product, rows, { product = it }, { help = true }) { rows = it }
        Row(verticalAlignment = Alignment.CenterVertically) {
            BalanceLabel("Répartition par qualité", Modifier.weight(1f))
            BalanceNote("m³ estimés")
        }
        rows.forEachIndexed { index, item ->
            key(item.key) {
                val rest = total - spent + item.quantity()
                GradeQuantity(item, index, total, rest, { rows = rows - item }) { raw ->
                    rows = rows.toMutableList().apply { set(index, item.copy(cubicMetres = raw)) }
                }
            }
        }
        when {
            spent > total -> BalanceNote("Dépassement de ${(spent - total).formatM3()} m³. Corrigez la répartition.", warning = true)
            rows.isEmpty() -> BalanceNote("Choisissez un produit et une ou plusieurs qualités.")
            !valid -> BalanceNote("Indiquez un volume positif par ligne, avec trois décimales au maximum.", warning = true)
            spent < total -> BalanceNote("Le solde non valorisé suspend la comparaison du lot entier.", warning = true)
        }
        BalanceNote("Codes à vérifier avec l’acheteur. Un changement de tri demande de revoir les deux prix à l’unité.")
    }
}

@Composable
private fun GradeProgress(row: SpeciesBalance, rows: List<ProductAllocation>, total: BigDecimal, spent: BigDecimal) {
    val c = balanceColors
    val diff = total - spent
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        BalanceLabel(row.diameters(), Modifier.weight(1.05f), c.green)
        BalanceNote("Qualité estimée sur pied", Modifier.weight(1f, fill = false))
    }
    Column(Modifier.fillMaxWidth().background(c.pale, RoundedCornerShape(14.dp)).padding(13.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BalanceNote("Réparti sur ${total.formatM3()} m³", Modifier.weight(1f))
            BalanceLabel("${spent.formatM3()} m³", color = c.green)
        }
        Row(Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(6.dp)).background(c.edge),
            horizontalArrangement = Arrangement.spacedBy(1.dp)) {
            rows.forEachIndexed { i, p ->
                val n = p.quantity()
                if (n.signum() > 0) Spacer(Modifier.weight(n.toFloat()).fillMaxHeight()
                    .background(if (diff.signum() < 0) c.amber else listOf(c.green, c.oak, c.pine)[i % 3]))
            }
            if (diff.signum() > 0) Spacer(Modifier.weight(diff.toFloat()).fillMaxHeight())
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            BalanceNote("Solde · ${diff.formatM3()} m³", Modifier.weight(1f).testTag("grade_remaining"), diff.signum() < 0)
            BalanceLabel(spent.shareOf(total))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GradeChoices(
    row: SpeciesBalance, product: String, rows: List<ProductAllocation>, choose: (String) -> Unit, help: () -> Unit,
    change: (List<ProductAllocation>) -> Unit,
) {
    val c = balanceColors
    BalanceLabel("Produit prévu")
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        maxItemsInEachRow = if (saleStacked) 1 else products.size,
    ) {
        products.keys.forEach { name ->
            val selected = product == name
            Box(Modifier.weight(if (name == "Trituration") 1.22f else 1f).clip(RoundedCornerShape(11.dp))
                .testTag("product_$name").selectable(selected, role = Role.RadioButton) { choose(name) }
                .background(if (selected) c.green else c.faint).heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                Text(name, fontSize = 14.sp, lineHeight = 17.sp, textAlign = TextAlign.Center,
                    color = if (selected) c.onGreen else c.ink, fontWeight = FontWeight.SemiBold)
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        BalanceLabel("Qualités du produit", Modifier.weight(1f))
        TextButton(onClick = help, modifier = Modifier.testTag("grade_help")) {
            Icon(Icons.Default.Info, null, Modifier.size(16.dp))
            Text(" Critères")
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        products.getValue(product).forEach { grade ->
            val item = rows.firstOrNull { it.product == product && it.grade == grade }
            val color = if (row.family == CubageFamily.FEUILLUS) c.oak else c.pine
            val bg = if (row.family == CubageFamily.FEUILLUS) c.pale else c.water
            val shape = RoundedCornerShape(11.dp)
            Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(shape).background(if (item != null) bg else c.faint)
                .border(1.dp, if (item != null) color else c.edge, shape).testTag("grade_${product}_$grade")
                .toggleable(item != null, role = Role.Checkbox) {
                    change(if (item == null) rows + ProductAllocation(row.code, product, grade, "") else rows - item)
                }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                if (item != null) Icon(Icons.Default.Check, null, Modifier.size(18.dp), tint = color)
                BalanceLabel(grade, color = if (item != null) color else c.muted)
            }
        }
    }
}

@Composable
private fun GradeQuantity(
    p: ProductAllocation, index: Int, total: BigDecimal, rest: BigDecimal,
    remove: () -> Unit, update: (String) -> Unit,
) {
    val name = "${p.product} ${p.grade}"
    val custom = products[p.product]?.contains(p.grade) != true
    val below = balanceCompact || custom || total >= BigDecimal("1000")
    val title: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (p.grade.length == 1) BalanceLabel(p.grade, Modifier.background(balanceColors.pale, RoundedCornerShape(9.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp), balanceColors.green)
            Column(Modifier.weight(1f)) {
                BalanceLabel(if (p.grade.length == 1) p.product else name)
                BalanceNote(p.quantity().shareOf(total))
            }
            if (custom) IconButton(remove) { Icon(Icons.Default.Close, "Retirer $name") }
        }
    }
    if (below) title()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        if (!below) Box(Modifier.weight(1f)) { title() }
        SaleNumber(p.cubicMetres, "grade_value_$index", "$name en mètres cubes", "m³",
            if (below) Modifier.weight(1f) else Modifier.width(136.dp), update)
        TextButton({ update(rest.formatM3()) }, Modifier.testTag("fill_$index")
            .semantics { contentDescription = "Affecter le solde à $name" }, enabled = rest.signum() > 0) { Text("Solde") }
    }
}

@Composable
private fun GradeHelp(name: String, back: () -> Unit) {
    BalanceSheet("Aide au classement", back, footer = {
        BalanceAction("Revenir à la répartition", "grade_return", Icons.Default.Check, onClick = back)
    }) {
        BalanceLabel(name)
        BalanceNote("Consultez le cahier des charges de l’acheteur. Une tige peut fournir plusieurs billons de produits et qualités différents.")
        BalanceLabel("Avant le tri")
        BalanceNote("Vérifiez la longueur utile, le diamètre fin bout, la courbure, les nœuds, les fentes et les défauts visibles. Respectez les découpes et la convention d’écorce du marché.")
        BalanceLabel("Exemple de grille de sciage")
        BalanceNote("A · Sélection supérieure\nB · Belle qualité courante\nC · Qualité courante\nD · Choix inférieur admis au contrat")
        BalanceNote("Ces codes sont indicatifs. Pour les autres produits, « Standard » et « Autre » sont à définir au contrat. Pour saisir des libellés libres, ouvrez « Détail des offres et tri ».")
        BalanceNote("Le diamètre et l’état sanitaire seuls ne déterminent ni la classe ni le prix. Confirmez le tri à la réception.", warning = true)
    }
}
