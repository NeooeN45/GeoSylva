package com.forestry.counter.domain.calculation

import com.forestry.counter.data.packs.AdministrativeTerritoryCoverage
import com.forestry.counter.data.packs.DepartmentTimberPack
import java.io.File
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class TimberSaleTest {
    private val src = mixedCubageFixture()
    private val choices = mapOf(CubageFamily.FEUILLUS to FamilySelection(FamilyTariff(SchaefferSeries.RAPID, 8), true),
        CubageFamily.RESINEUX to FamilySelection(FamilyTariff(SchaefferSeries.SLOW, 10), true))
    private val result = checkNotNull(FamilyCubage.confirm(src, FamilyCubage.open(src), choices))
    private val day = LocalDate.of(2026, 12, 13)

    @Test fun controleDuSoldePublieParNiederbronnLesBains() {
        // PV municipal du 15 décembre 2025, § 3 B, tableau arrêté au 18 novembre. Solde comptable
        // sur le périmètre « bois » du budget. Aucune hypothèse de tarif pour un lot.
        fun euros(s: String) = requireNotNull(TimberSale.money(s))
        val gross = euros("133589,15") + euros("1906,10") + euros("15908,33")
        val costs = euros("99754,26") + euros("6752,14") + euros("57781,72")
        val fees = euros("10432,78") + euros("714,11")
        val balance = SaleAmounts(gross, costs, fees, euros("5813,94"))
        assertEquals("151403.58", balance.gross.toPlainString())
        assertEquals("181248.95", (balance.operation + balance.fees + balance.other).toPlainString())
        assertEquals("-29845.37", balance.net.toPlainString())
        // Les deux montants HT du § 3 A divergent d’un centime du bilan. Garder les deux périmètres.
        assertEquals("0.01", (euros("816,67") + euros("15091,67") - euros("15908,33")).toPlainString())
    }

    @Test fun unDevisNeRecuperePasLesChiffresDeLaSimulation() {
        val simulation = OfferDrafts.open(standing.mode, day, standing)
        val empty = simulation.select(WoodPriceSource.QUOTATION)
        assertTrue(empty.quote.reference.isEmpty() && empty.dateText.isEmpty())
        assertTrue(empty.quote.prices.isEmpty() && empty.quote.otherCostsEur.isEmpty() && empty.quote.feesEur.isEmpty())
        assertNull(empty.candidate())
        val entered = empty.edit(empty.quote.copy(reference = "Offre témoin"), "2026-10-12")
        assertEquals(LocalDate.of(2026, 10, 12), entered.candidate()?.date)
        assertNull(entered.edit(entered.quote, "2026-02-31").candidate())
        assertEquals(standing, entered.select(WoodPriceSource.SIMULATION).quote)
        assertEquals(entered.quote, entered.select(WoodPriceSource.SIMULATION).select(WoodPriceSource.QUOTATION).quote)
    }

    @Test fun isolementDuDevisSurLesQuatreModesEtRetourAuBrouillon() {
        val source = WoodPriceSource.QUOTATION
        val examples = listOf(standing, roadside, block, block.copy(
            mode = WoodSaleMode(WoodDelivery.ROADSIDE, WoodSettlement.BLOCK), operationEur = "220"))
        for (example in examples) {
            val base = OfferDrafts.open(example.mode, day, example)
            val blank = base.select(source)
            assertEquals(SaleQuote(example.mode, source, day, ""), blank.quote)
            val refOnly = blank.edit(blank.quote.copy(reference = "Offre témoin"), "2026-10-12")
            assertNull(quote(requireNotNull(refOnly.candidate())))
            val supplied = refOnly.edit(example.copy(origin = source, reference = "Offre témoin"))
            assertNotNull(quote(requireNotNull(supplied.candidate())))
            val reopened = OfferDrafts.open(example.mode, day, supplied.candidate())
            val other = reopened.select(WoodPriceSource.SIMULATION)
            assertNull(quote(requireNotNull(other.candidate())))
            assertEquals(supplied.candidate(), other.select(source).candidate())
            assertEquals(example, supplied.select(WoodPriceSource.SIMULATION).candidate())
        }
    }

    @Test fun lesLibellesDeSimulationNeSontPasDesReferencesDeDevis() {
        for (reference in listOf("  HYPOTHÈSES du   technicien ", " Technician ASSUMPTIONS ", " ")) {
            assertNull(quote(block.copy(origin = WoodPriceSource.QUOTATION, reference = reference)))
        }
        val draft = OfferDrafts.open(block.mode, day, block)
        for (date in listOf("", "2026-02-29", "0000-01-01", "2026-1-2")) {
            assertNull(draft.edit(block, date).candidate())
        }
        assertNull(quote(requireNotNull(draft.edit(block, day.plusDays(1).toString()).candidate())))
    }
    private val volumes = result.byEssence
    private val products = listOf(ProductAllocation("CH_SESSILE", "Sciage", "B", "8,400"),
        ProductAllocation("CH_SESSILE", "Sciage", "C", "3,600"), ProductAllocation("PIN_MARITIME", "Sciage", "B", "7.5"))
    private val standing = SaleQuote(WoodSaleMode(WoodDelivery.STANDING, WoodSettlement.UNIT),
        WoodPriceSource.SIMULATION, day, "Cas fictif", prices = products.map { it.key }.zip(listOf("120","70","32")).toMap(),
        feesEur = "90", otherCostsEur = "0")
    private val roadside = standing.copy(mode = WoodSaleMode(WoodDelivery.ROADSIDE, WoodSettlement.UNIT),
        prices = products.map { it.key }.zip(listOf("160","110","60")).toMap(), operationEur = "546")
    private val block = standing.copy(mode = WoodSaleMode(WoodDelivery.STANDING, WoodSettlement.BLOCK),
        prices = emptyMap(), totalEur = "1480")
    private val plan = FamilyTariffPlan(result.confirmations, result.families, result.sourceFingerprint)
    private val params = SynthesisParameters(selectedPlotId = src.plot.id, familyPlan = plan, sourcePolicy = FamilyTariffPlan.POLICY)

    private fun quote(q: SaleQuote) = TimberSale.compare(volumes, products, true, q, day)

    @Test fun cinqTigesQuatreOffresEtSeuilAvantReception() {
        val lot = mapOf("CH_SESSILE" to 2.4, "PIN_MARITIME" to 2.25)
        val tri = products.zip(listOf("1,600", "0,800", "2,250")) { p, v -> p.copy(cubicMetres = v) }
        fun prices(vararg values: String) = tri.map { it.key }.zip(values.toList()).toMap()
        val modes = WoodSaleMode.modes
        val bids = listOf(block.copy(totalEur = "350"), standing.copy(prices = prices("145", "85", "36")),
            block.copy(mode = modes[2], totalEur = "475", operationEur = "112"),
            roadside.copy(prices = prices("180", "115", "60"), operationEur = "112"))
            .associate { it.mode to it.copy(feesEur = "18", otherCostsEur = "2") }
        fun compare(rows: List<ProductAllocation> = tri, quotes: Map<WoodSaleMode, SaleQuote> = bids): SaleComparison {
            val totals = quotes.mapNotNull { (m, q) ->
                TimberSale.compare(lot, rows, true, q, day)?.let { m to it }
            }.toMap()
            return SaleComparison(lot, rows, quotes, totals)
        }
        val result = compare()
        assertEquals(modes[3], result.best)
        assertEquals(listOf("330.00","361.00","343.00","383.00"), modes.map { result.amounts.getValue(it).net.toPlainString() })
        assertEquals("22.00", result.delta(modes[3], modes[1], true)?.toPlainString())
        assertEquals("134.00", result.delta(modes[3], modes[1], false)?.toPlainString())
        assertEquals("134.00", result.threshold(modes[3], modes[1])?.toPlainString())
        assertNull(result.threshold(modes[1], modes[3]))
        val road = bids.getValue(modes[3])
        val tie = compare(quotes = bids + (modes[3] to road.copy(operationEur = "134")))
        assertNull(tie.best)
        assertEquals(0, tie.delta(modes[3], modes[1], true)?.signum())
        for (incomplete in listOf(
            compare(tri.dropLast(1) + tri.last().copy(cubicMetres = "2,249")),
            compare(quotes = bids - modes[0]),
            compare(quotes = bids + (modes[3] to road.copy(origin = WoodPriceSource.QUOTATION)))
        )) {
            assertNull(incomplete.best)
            assertNull(incomplete.delta(modes[3], modes[1], true))
            assertNull(incomplete.threshold(modes[3], modes[1]))
        }
    }

    @Test fun unTriChangeConserveLesPrixCommunsSansValiderLaNouvelleGrille() {
        val rows = products.drop(1) + products.first().copy(grade = "D")
        val next = standing.forReview(rows)
        assertEquals("70", next.prices.getValue(rows.first().key))
        assertFalse(next.prices.containsKey(products.first().key))
        assertNull(TimberSale.compare(volumes, rows, true, next, day))
        assertEquals(block, block.forReview(rows))
    }

    @Test fun comparaisonDesQuatreModes() {
        assertEquals(19.5, result.totalM3, 0.0)
        assertEquals("1390.00", quote(block)!!.net.toPlainString())
        assertEquals("1410.00", quote(standing)!!.net.toPlainString())
        assertEquals("1554.00", quote(roadside)!!.net.toPlainString())
        assertEquals("2190.00", quote(roadside)!!.gross.toPlainString())
        assertEquals("-110.00", quote(block.copy(mode = WoodSaleMode(WoodDelivery.ROADSIDE, WoodSettlement.BLOCK),
            operationEur = "1500"))!!.net.toPlainString())
    }

    @Test fun coutsIncompletsEtAmbiguites() {
        listOf(standing.copy(feesEur = ""), standing.copy(otherCostsEur = ""),
            standing.copy(operationEur = "10"), roadside.copy(operationEur = ""),
            standing.copy(prices = standing.prices - products[0].key), standing.copy(date = day.plusDays(1)),
            standing.copy(totalEur = "2200"), standing.copy(reference = " ")).forEach { assertNull(quote(it)) }
        assertNull(TimberSale.compare(volumes, products, false, standing, day))
        assertEquals("0.00", TimberSale.money("0")!!.toPlainString())
    }

    @Test fun unitesEtArrondis() {
        assertNull(TimberSale.compare(volumes, products.map { it.copy(grade = "A") }, true, standing, day))
        assertEquals("1008.00", TimberSale.line("8,4", WoodUnit.M3, "120", WoodUnit.M3)!!.toPlainString())
        assertEquals("0.01", TimberSale.line("0,005", WoodUnit.M3, "1", WoodUnit.M3)!!.toPlainString())
        assertNull(TimberSale.line("1", WoodUnit.STERE, "1", WoodUnit.M3))
        assertNull(TimberSale.line("1", WoodUnit.M3, "1", WoodUnit.TONNE))
        listOf("1.234", "-2", "NaN", "1e9", "1 000", "1,4.0", "∞", "").forEach { assertNull(TimberSale.money(it)) }
    }

    @Test fun repartitionParEssence() {
        val first = products.first()
        assertTrue(TimberSale.allocationValid(volumes, products))
        assertTrue(TimberSale.allocationValid(volumes, products.drop(1)))
        assertFalse(TimberSale.allocationValid(volumes, products + first))
        assertFalse(TimberSale.allocationValid(volumes, products.dropLast(1)))
        assertFalse(TimberSale.allocationValid(volumes, products.drop(1) + first.copy(cubicMetres = "8.401")))
    }

    @Test fun repartitionMixteSansPartielNiPerime() {
        fun run(s: FamilyCubageSource, p: SynthesisParameters = params) =
            SynthesisReportCalculator.calculate(s.parcel, listOf(s.plot), s.trees, emptyMap(), p, s.session.sessionId, "C", 1, 200)
        val report = run(src)
        assertEquals(FamilyTariffPlan.ENGINE, report.engineVersion)
        assertEquals(19.5, requireNotNull(report.volumeM3), 0.0)
        assertNull(report.volumePerHa)
        assertEquals(20, report.volumeComputedCount)
        assertNull(run(src.copy(trees = src.trees.drop(1))).volumeM3)
        assertNull(run(src, params.copy(familyPlan = plan.copy(families = result.families - "CH_SESSILE"))).volumeM3)
        assertNull(run(src, params.copy(classTariff = result.confirmations.values.first())).volumeM3)
    }

    @Test fun tarifsHistoriquesEtTerritoiresNonCotes() {
        val root = File("src/main/assets/packs")
        val regions = File(root, "departments-labels.geojson").inputStream().use(AdministrativeTerritoryCoverage::read)
        val bytes = File(root, "departments.geojson").readBytes()
        val economics = File(root, "wood-market-v1.json").readText()
        fun load(c: String?, d: String? = null) = DepartmentTimberPack.select(bytes, regions, economics, c, d)
        val pack = requireNotNull(load("24001", "Dordogne"))
        assertEquals("Dordogne", pack.name)
        assertEquals(12, pack.bulletin!!.ranges.size)
        assertEquals("department:24", load(null, "Dordogne")!!.territoryId)
        assertEquals(pack.bulletin, load(null, "24")!!.bulletin)
        assertEquals(pack.bulletin, load("24011", "Dordogne (24)")!!.bulletin)
        assertNull(load("24999", "24")!!.bulletin)
        assertNull(load("24000", "24")!!.bulletin)
        assertNull(load("33001", "33")!!.bulletin)
        for (code in listOf("24001", "24000", "24999")) {
            val map = requireNotNull(load(code))
            assertEquals("department:24", map.territoryId)
            assertNull(map.bulletin)
        }
        assertNull(load("33001")!!.bulletin)
        assertNull(load("24001", "33"))
        assertNull(load("24001", "Gironde"))
        assertNull(load("XXXXX", "24")?.bulletin)
        assertNull(load("24001", "département inconnu")?.bulletin)
        val changed = economics.replace("\"low\": 70", "\"low\": 71")
        assertNotEquals(economics, changed)
        for (raw in listOf(changed, "", "{", economics.replace("\"low\": 70", "\"low\": -1"),
            economics.replace("1388", "1389"), economics.replace("ROADSIDE", "STANDING"),
            economics.replace("STERE", "M3"), economics.replace("saint-aulaye.com", "example.com"))) {
            assertNotEquals(economics, raw)
            val mapOnly = requireNotNull(DepartmentTimberPack.select(bytes, regions, raw, "24001", "24"))
            assertEquals(pack.copy(bulletin = null), mapOnly)
        }
        assertEquals(WoodUnit.TONNE, pack.bulletin!!.ranges.single { it.product == "Trituration" }.unit)
        assertEquals("department:2A", load("2A004")!!.territoryId)
        assertEquals("department:974", load("97405")!!.territoryId)
        assertNull(load("00000"))
        assertThrows(IllegalArgumentException::class.java) {
            DepartmentTimberPack.select(bytes.copyOfRange(2, 300), regions, economics, "24001", null)
        }
    }

    private fun market24(): com.forestry.counter.data.packs.DepartmentBulletin {
        val root = File("src/main/assets/packs")
        val regions = File(root, "departments-labels.geojson").inputStream().use(AdministrativeTerritoryCoverage::read)
        return requireNotNull(DepartmentTimberPack.select(File(root, "departments.geojson").readBytes(),
            regions, File(root, "wood-market-v1.json").readText(), "24011", "24")?.bulletin)
    }

    @Test fun reperesParEssenceSansEquivalenceDeClassement() {
        val b = market24()
        val oak = b.benchmarks("CH_SESSILE", WoodDelivery.STANDING)
        assertEquals(setOf(70 to 100, 35 to 50, 100 to 130, 250 to 320), oak.map { it.low to it.high }.toSet())
        assertTrue(oak.all { it.species == "Chêne de pays" && it.unit == WoodUnit.M3 })
        assertEquals(oak, b.benchmarks("CH_PEDONCULE", WoodDelivery.STANDING))
        assertTrue(b.benchmarks("CH_ROUGE", WoodDelivery.STANDING).isEmpty())
        assertTrue(b.benchmarks("ESSENCE_LIBRE", WoodDelivery.STANDING).isEmpty())
        val pins = b.benchmarks("PIN_MARITIME", WoodDelivery.STANDING)
        assertEquals(setOf(35 to 43, 35 to 40, 25 to 33, 22 to 28), pins.map { it.low to it.high }.toSet())
        assertTrue(pins.all { it.unit == WoodUnit.M3 && it.condition.contains("Ø") })
        assertEquals(1, b.benchmarks("DOUGLAS_VERT", WoodDelivery.STANDING).size)
        assertEquals(1, b.benchmarks("CHATAIGNIER", WoodDelivery.STANDING).size)
        assertTrue(b.ranges.none { it.product in listOf("A", "B", "C", "D") })
    }

    @Test fun niConversionDeQuantiteNiReglementPresume() {
        val b = market24()
        val heating = b.benchmarks("CH_SESSILE", WoodDelivery.ROADSIDE).single()
        assertEquals(WoodUnit.STERE, heating.unit)
        assertEquals(30 to 37, heating.low to heating.high)
        assertTrue(b.benchmarks("PIN_MARITIME", WoodDelivery.ROADSIDE).isEmpty())
        val pulp = b.benchmarks(null, WoodDelivery.STANDING).single { it.unit == WoodUnit.TONNE }
        assertEquals("Résineux", pulp.species)
        assertEquals(7 to 12, pulp.low to pulp.high)
        for (mode in WoodSaleMode.modes) {
            assertTrue(b.ranges.none { it.delivery == mode.delivery && it.settlement == mode.settlement })
        }
    }

    @Test fun lesDeuxPiecesLocalesNeSontPasDesPrixUnitaires() {
        val b = market24()
        assertEquals(2, b.sales.size)
        val accepted = b.sales.single { it.date == "2025-03-04" }
        assertEquals(1388, accepted.totalEur)
        assertTrue(accepted.source.endsWith("#page=9"))
        val paid = b.sales.single { it.date == "2014-06-10" }
        assertEquals(1648, paid.totalEur)
        assertTrue(paid.detail.contains("36 stères"))
        assertNotEquals(accepted.status, paid.status)
        assertTrue(b.sales.none { it.source.contains("sylvie") || it.totalEur == 74200 })
    }
}
