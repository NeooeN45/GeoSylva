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
        val pack = requireNotNull(load("24001"))
        assertEquals("Dordogne", pack.name)
        assertEquals(5, pack.bulletin!!.ranges.size)
        assertEquals("department:24", load(null, "Dordogne")!!.territoryId)
        assertNull(load("33001")!!.bulletin)
        assertNull(load("24001", "33"))
        assertEquals("department:2A", load("2A004")!!.territoryId)
        assertEquals("department:974", load("97405")!!.territoryId)
        assertNull(load("00000"))
        assertThrows(IllegalArgumentException::class.java) {
            DepartmentTimberPack.select(bytes.copyOfRange(2, 300), regions, economics, "24001", null)
        }
    }
}
