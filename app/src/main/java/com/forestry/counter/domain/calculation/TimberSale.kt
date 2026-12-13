package com.forestry.counter.domain.calculation

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

/** Présentation des bois et détermination du prix sont deux choix indépendants (CNPF NA). */
enum class WoodDelivery { STANDING, ROADSIDE }
enum class WoodSettlement { BLOCK, UNIT }
enum class WoodUnit { M3, TONNE, STERE }
enum class WoodPriceSource { SIMULATION, QUOTATION }

data class WoodSaleMode(val delivery: WoodDelivery, val settlement: WoodSettlement) {
    companion object {
        val modes = WoodDelivery.entries.flatMap { delivery -> WoodSettlement.entries.map { WoodSaleMode(delivery, it) } }
    }
}

/** Une hypothèse de produit n'écrase ni une note sanitaire, ni une tige, ni un relevé clôturé. */
data class ProductAllocation(
    val species: String,
    val product: String,
    val grade: String,
    val cubicMetres: String,
) {
    val key get() = Triple(species, product.trim(), grade.trim())
}

data class SaleQuote(
    val mode: WoodSaleMode,
    val origin: WoodPriceSource,
    val date: LocalDate,
    val reference: String,
    val totalEur: String = "",
    val prices: Map<Triple<String, String, String>, String> = emptyMap(),
    val feesEur: String = "",
    val operationEur: String = "",
    val otherCostsEur: String = "",
)

data class SaleAmounts(
    val gross: BigDecimal,
    val operation: BigDecimal,
    val fees: BigDecimal,
    val other: BigDecimal,
) {
    val net get() = gross - operation - fees - other
}

object TimberSale {
    private val syntax = Regex("[0-9]{1,9}([.,][0-9]{1,3})?")
    fun decimal(raw: String): BigDecimal? = raw.trim().takeIf(syntax::matches)?.replace(',', '.')?.toBigDecimalOrNull()
    fun money(raw: String): BigDecimal? = decimal(raw)?.takeIf { it.scale() <= 2 }?.setScale(2)
    fun volume(value: Double): BigDecimal = BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP)

    /** Arrondi par ligne de facture. Une quantité sans unité compatible n'est jamais convertie. */
    fun line(quantity: String, unit: WoodUnit, price: String, priceUnit: WoodUnit): BigDecimal? {
        val q = decimal(quantity)?.takeIf { it.signum() > 0 } ?: return null
        val p = money(price) ?: return null
        return if (unit == priceUnit) (q * p).setScale(2, RoundingMode.HALF_UP) else null
    }

    /** Conserve les pertes de découpe possibles. Aucun dépassement ni report sur une autre essence. */
    fun allocationValid(cubage: Map<String, Double>, products: List<ProductAllocation>): Boolean {
        if (cubage.isEmpty() || products.isEmpty() || products.size > 2000 ||
            products.map { it.key }.distinct().size != products.size ||
            products.map { it.species }.toSet() != cubage.keys) return false
        val allocated = mutableMapOf<String, BigDecimal>()
        for (row in products) {
            if (listOf(row.species, row.product, row.grade).any { it.isBlank() || it.length > 100 }) return false
            val v = decimal(row.cubicMetres)?.takeIf { it.signum() > 0 } ?: return false
            allocated[row.species] = (allocated[row.species] ?: BigDecimal.ZERO) + v
        }
        return cubage.all { (species, v) ->
            v.isFinite() && v > 0 && allocated.getValue(species) <= volume(v)
        }
    }

    /** Un prix en bloc reste indépendant du volume. Les hypothèses unitaires exigent un accord explicite. */
    fun compare(
        cubage: Map<String, Double>,
        products: List<ProductAllocation>,
        confirmed: Boolean,
        quote: SaleQuote,
        asOf: LocalDate,
    ): SaleAmounts? {
        if (quote.date > asOf || quote.reference.isBlank() || cubage.isEmpty() ||
            cubage.values.any { !it.isFinite() || it <= 0.0 }) return null
        val charges = money(quote.feesEur) ?: return null
        val other = money(quote.otherCostsEur) ?: return null
        val operation = when (quote.mode.delivery) {
            WoodDelivery.STANDING -> if (quote.operationEur.isBlank()) BigDecimal.ZERO.setScale(2) else return null
            WoodDelivery.ROADSIDE -> money(quote.operationEur) ?: return null
        }
        val gross = when (quote.mode.settlement) {
            WoodSettlement.BLOCK -> {
                if (quote.prices.isNotEmpty()) return null
                money(quote.totalEur) ?: return null
            }
            WoodSettlement.UNIT -> {
                if (quote.totalEur.isNotBlank() || !confirmed || !allocationValid(cubage, products) ||
                    quote.prices.keys != products.map { it.key }.toSet()) return null
                var sum = BigDecimal.ZERO
                for (p in products) {
                    sum += line(p.cubicMetres, WoodUnit.M3, quote.prices.getValue(p.key), WoodUnit.M3) ?: return null
                }
                sum
            }
        }
        return SaleAmounts(gross, operation, charges, other)
    }
}
