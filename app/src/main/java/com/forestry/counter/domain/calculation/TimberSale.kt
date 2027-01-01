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
    fun amount(netBasis: Boolean) = if (netBasis) net else gross
}

/** Un devis a sa propre date et ses propres montants. L’essai du technicien reste récupérable. */
internal class OfferDrafts private constructor(
    private val source: WoodPriceSource,
    private val offers: Map<WoodPriceSource, SaleQuote>,
    private val dates: Map<WoodPriceSource, String>,
) {
    val quote get() = offers.getValue(source)
    val dateText get() = dates.getValue(source)

    fun select(origin: WoodPriceSource) = OfferDrafts(origin, offers, dates)
    fun edit(offer: SaleQuote, date: String = dateText): OfferDrafts {
        require(offer.mode == quote.mode && offer.origin == source)
        return OfferDrafts(source, offers + (source to offer), dates + (source to date))
    }

    fun candidate(): SaleQuote? {
        if (!dateText.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}"))) return null
        val date = try { LocalDate.parse(dateText) } catch (_: java.time.format.DateTimeParseException) { return null }
        return if (date.year > 0) quote.copy(date = date, reference = quote.reference.trim()) else null
    }

    companion object {
        const val HYPOTHESIS = "Hypothèses du technicien"
        // Les dossiers déjà saisis peuvent avoir conservé le libellé de l'autre langue.
        fun isPlaceholder(reference: String): Boolean {
            val label = reference.trim().replace(Regex("\\s+"), " ")
            return label.equals(HYPOTHESIS, true) || label.equals("Technician assumptions", true)
        }
        fun open(mode: WoodSaleMode, day: LocalDate, existing: SaleQuote?, hypothesis: String = HYPOTHESIS): OfferDrafts {
            require(existing == null || existing.mode == mode)
            val selected = existing?.origin ?: WoodPriceSource.SIMULATION
            val quotes = WoodPriceSource.entries.associateWith { origin ->
                existing?.takeIf { it.origin == origin } ?: SaleQuote(mode, origin, day,
                    if (origin == WoodPriceSource.SIMULATION) hypothesis else "")
            }
            val dates = quotes.mapValues { (origin, offer) ->
                if (origin == WoodPriceSource.QUOTATION && existing?.origin != origin) "" else offer.date.toString()
            }
            return OfferDrafts(selected, quotes, dates)
        }
    }
}

/** Un ancien prix est une aide à la saisie, jamais une offre reconduite sans validation. */
internal fun SaleQuote.forReview(products: List<ProductAllocation>): SaleQuote {
    if (mode.settlement == WoodSettlement.BLOCK) return this
    val keys = products.map { it.key }.toSet()
    return copy(prices = prices.filterKeys { it in keys })
}

/** Une comparaison complète porte sur les quatre offres du même lot. Les montants isolés restent lisibles. */
internal class SaleComparison(
    cubage: Map<String, Double>,
    products: List<ProductAllocation>,
    quotes: Map<WoodSaleMode, SaleQuote>,
    val amounts: Map<WoodSaleMode, SaleAmounts>,
) {
    private val assigned = products.groupBy { it.species }.mapValues { (_, rows) ->
        rows.sumOf { TimberSale.decimal(it.cubicMetres) ?: BigDecimal.ZERO }
    }
    val ready = TimberSale.allocationValid(cubage, products)
    val complete = ready && cubage.all { (code, v) -> TimberSale.volume(v).compareTo(assigned.getValue(code)) == 0 }
    val sources = quotes.values.map { it.origin }.toSet()
    val comparable = complete && sources.size == 1 && WoodSaleMode.modes.all { mode ->
        quotes[mode]?.mode == mode && amounts.containsKey(mode)
    }
    val best: WoodSaleMode? = if (!comparable) null else {
        val max = amounts.values.maxOf { it.net }
        amounts.entries.singleOrNull { it.value.net.compareTo(max) == 0 }?.key
    }

    fun delta(mode: WoodSaleMode, reference: WoodSaleMode, net: Boolean): BigDecimal? {
        if (!comparable) return null
        return amounts.getValue(mode).amount(net) - amounts.getValue(reference).amount(net)
    }

    /** Coût total d’exploitation du lot pour obtenir le même net, à prix et autres frais inchangés. */
    fun threshold(mode: WoodSaleMode, reference: WoodSaleMode): BigDecimal? {
        if (!comparable || mode.delivery != WoodDelivery.ROADSIDE || reference.delivery != WoodDelivery.STANDING) return null
        val sale = amounts.getValue(mode)
        return sale.gross - sale.other - sale.fees - amounts.getValue(reference).net
    }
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
        if (quote.date.year <= 0 || quote.date > asOf || quote.reference.isBlank() || cubage.isEmpty() ||
            (quote.origin == WoodPriceSource.QUOTATION && OfferDrafts.isPlaceholder(quote.reference)) ||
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
