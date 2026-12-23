package com.forestry.counter.domain.field

import com.forestry.counter.domain.calculation.TimberSale
import java.math.BigDecimal
import kotlinx.serialization.Serializable

/** Seules les données techniques entrent dans la fiche de tri locale. */
@Serializable
data class SortProduct(val species: String, val product: String, val grade: String, val volume: String) {
    val key get() = Triple(species, product, grade)
    val quantity get() = requireNotNull(TimberSale.decimal(volume))
}

@Serializable
data class LineAssignment(
    val receiptId: String, val revision: Int, val lineId: String,
    val species: String, val product: String, val grade: String,
) {
    val key get() = Triple(species, product, grade)
    val source get() = Triple(receiptId, revision, lineId)
}

@Serializable
data class DispatchOrigin(
    val sessionId: String, val plotId: String, val fingerprint: String, val tariffs: List<String>,
    val location: String, val plot: String,
)

data class TimberBalance(
    val planned: BigDecimal, val received: BigDecimal, val byProduct: Map<SortProduct, BigDecimal>,
    val pending: Int, val incompatible: Int,
) {
    val difference get() = received - planned
}

private val financialText = Regex("""\p{Sc}|\b(eur|euros?|prix|tarif|coût|devis|ht|ttc|vente|marge|honoraires?)\b""",
    RegexOption.IGNORE_CASE)

internal fun checkDispatchLabel(value: String, max: Int = 100) {
    require(value.isNotBlank() && value.length <= max && value == value.trim())
    require(value.none { it.isISOControl() } && !financialText.containsMatchIn(value))
}

@Serializable
data class TimberDispatch(
    val siteId: String, val parcelId: String, val lot: String, val convention: String, val version: String,
    val products: List<SortProduct>, val assignments: List<LineAssignment> = emptyList(),
    val origin: DispatchOrigin? = null,
    val destination: com.forestry.counter.domain.model.WoodDepotKind? = null,
) {
    fun checked(): TimberDispatch {
        FieldTarget(FieldTargetKind.WORKSITE, siteId)
        FieldTarget(FieldTargetKind.PARCEL, parcelId)
        checkDispatchLabel(lot)
        checkDispatchLabel(convention, 350)
        if (version.isNotEmpty()) checkDispatchLabel(version)
        require(" [v:" !in convention && ']' !in version)
        origin?.let {
            require(it.sessionId.isNotBlank() && it.plotId.isNotBlank() && it.fingerprint.isNotBlank())
            checkDispatchLabel(it.location, 500)
            checkDispatchLabel(it.plot, 300)
            require(it.tariffs.isNotEmpty())
            it.tariffs.forEach { label -> checkDispatchLabel(label) }
        }
        val keys = products.map { it.key }.toSet()
        require(products.size in 1..2000 && keys.size == products.size)
        products.forEach {
            checkDispatchLabel(it.species)
            checkDispatchLabel(it.product)
            checkDispatchLabel(it.grade)
            require(it.quantity.signum() > 0)
        }
        require(assignments.distinctBy { it.source }.size == assignments.size)
        assignments.forEach {
            require(it.receiptId.isNotBlank() && it.lineId.isNotBlank() && it.revision > 0 && it.key in keys)
        }
        return this
    }

    /** Un changement de quantité ne détache jamais une ligne déjà classée. */
    fun revise(products: List<SortProduct>) = copy(products = products).checked()

    /** Une annulation invalide le lien de tri. La pièce reste dans le registre des réceptions. */
    fun currentOnly(receipts: List<SavedReceipt>): TimberDispatch {
        val active = receipts.filter { it.siteId == siteId && it.status == ReceiptStatus.VALIDATED }
            .flatMap { receipt -> receipt.form.lines.filter(::compatible).map { Triple(receipt.id, receipt.revision, it.id) } }
            .toSet()
        return copy(assignments = assignments.filter { it.source in active })
    }

    fun compatible(line: ReceiptLine) = line.unit == FieldQuantityUnit.SOLID_M3 &&
        line.convention == convention && line.conventionVersion == version

    fun assign(receipt: SavedReceipt, line: ReceiptLine, product: SortProduct?): TimberDispatch {
        require(receipt.siteId == siteId && receipt.status == ReceiptStatus.VALIDATED)
        require(line in receipt.form.lines && compatible(line))
        val keep = assignments.filterNot { it.source == Triple(receipt.id, receipt.revision, line.id) }
        val item = product?.let {
            require(it in products)
            LineAssignment(receipt.id, receipt.revision, line.id, it.species, it.product, it.grade)
        }
        return copy(assignments = keep + listOfNotNull(item)).checked()
    }

    /** Les versions annulées ou remplacées ne constituent jamais une quantité reçue. */
    fun balance(receipts: List<SavedReceipt>): TimberBalance {
        checked()
        val byKey = products.associateBy { it.key }
        val byLine = assignments.associateBy { it.source }
        val totals = products.associateWith { BigDecimal.ZERO }.toMutableMap()
        var pending = 0
        var incompatible = 0
        val seen = mutableSetOf<String>()
        for (receipt in receipts) {
            if (receipt.siteId != siteId) continue
            require(seen.add(receipt.id))
            if (receipt.status != ReceiptStatus.VALIDATED) continue
            val lines = receipt.form.lines
            require(lines.distinctBy { it.id }.size == lines.size)
            for (line in lines) {
                if (!compatible(line)) {
                    incompatible++
                    continue
                }
                val quantity = FieldEntryForm.decimal(line.quantity)
                require(quantity.signum() > 0)
                val assigned = byLine[Triple(receipt.id, receipt.revision, line.id)]
                if (assigned == null) {
                    pending++
                    continue
                }
                val product = byKey.getValue(assigned.key)
                totals[product] = totals.getValue(product) + quantity
            }
        }
        return TimberBalance(products.sumOf { it.quantity }, totals.values.sumOf { it }, totals, pending, incompatible)
    }
}

data class DispatchSheet(val plan: TimberDispatch, val revision: Long, val receipts: List<SavedReceipt>) {
    val balance = plan.balance(receipts)
    val validated = receipts.filter { it.siteId == plan.siteId && it.status == ReceiptStatus.VALIDATED }
}
