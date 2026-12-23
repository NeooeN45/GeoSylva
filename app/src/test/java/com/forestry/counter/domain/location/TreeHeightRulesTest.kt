package com.forestry.counter.domain.location

import kotlin.math.atan
import kotlin.math.tan
import org.junit.Assert.*
import org.junit.Test

class TreeHeightRulesTest {
    private val method = TreeHeightMeasureTool
    private fun doubleSight(d: Double, top: Double, foot: Double, phone: Double = 1.5) =
        method.calculateHeight(d, top, foot, phone, SensorCapability.HIGH)?.heightM ?: Double.NaN

    // American Forests, Tree-Measuring Guidelines, p. 34. La hauteur publiée est arrondie au dixième de pied.
    @Test fun `exemple de reference converti des pieds en metres`() {
        assertEquals(115 * 0.3048, doubleSight(125 * 0.3048, 37.5, -8.7), 0.05 * 0.3048)
    }
    @Test fun `la double visee ne compte pas deux fois la hauteur du telephone`() {
        val foot = -Math.toDegrees(atan(1.5 / 20))
        assertEquals(21.5, doubleSight(20.0,45.0,foot),1e-8)
        assertEquals(21.5, doubleSight(20.0,45.0,foot,1.8),1e-8)
    }
    @Test fun `pied en amont et deux angles positifs`() {
        assertEquals(18.0, doubleSight(20.0,45.0, Math.toDegrees(atan(0.1))),1e-8)
    }
    @Test fun `pied vise a zero ou a un quart de degre`() {
        assertEquals(20.0, doubleSight(20.0,45.0,0.0),1e-8)
        assertEquals(20 * (1 + tan(Math.toRadians(.25))), doubleSight(20.0,45.0,-.25),1e-8)
    }
    @Test fun `visee unique en terrain plat`() {
        assertEquals(21.5, method.calculateHeight(20.0,45.0, phoneHeightM=1.5)?.heightM ?: Double.NaN,1e-8)
    }
    @Test fun `deux visees en contrebas`() {
        val top = Math.toDegrees(atan(-0.2))
        val foot = Math.toDegrees(atan(-0.8))
        assertEquals(12.0, doubleSight(20.0,top,foot),1e-8)
    }

    @Test fun `les visees incoherentes ou hors plage ne produisent pas de hauteur`() {
        val t = TreeHeightRules
        listOf(-1.0,0.0,Double.NaN,Double.POSITIVE_INFINITY).forEach {
            assertNull(t.height(it,45.0,null,1.5))
        }
        listOf(-90.0,90.0,91.0,Double.NaN,Double.NEGATIVE_INFINITY).forEach {
            assertNull(t.height(20.0,it,0.0,1.5))
            assertNull(t.height(20.0,45.0,it,1.5))
        }
        assertNull(t.height(20.0,1.0,3.0,1.5))
        assertNull(t.height(20.0,1.0,1.0,1.5))
        assertNull(t.height(20.0,-4.7,null,1.5))
        assertNull(t.height(20.0,45.0,null,Double.NaN))
        assertNull(t.height(20.0,45.0,null,2.51))
        assertNull(t.height(20.0,88.0,null,1.5))
        assertEquals(20.0,t.height(20.0,45.0,0.0,Double.NaN) ?: 0.0, 1e-8)
    }

    @Test fun `orientation de la camera invariante au roulis`() {
        val g = 9.81 / kotlin.math.sqrt(2.0)
        val t = TreeHeightRules
        assertEquals(45f,t.accelerometerAngle(0.0,g,-g) ?: Float.NaN,.001f)
        assertEquals(45f,t.accelerometerAngle(g,0.0,-g) ?: Float.NaN,.001f)
        assertEquals(-45f,t.accelerometerAngle(0.0,-g,g) ?: Float.NaN,.001f)
        assertNull(t.accelerometerAngle(0.0,0.0,0.0))
        assertNull(t.accelerometerAngle(0.0,15.0,0.0))
        assertNull(t.accelerometerAngle(Double.NaN,0.0,0.0))
    }

    @Test fun `angles recents et stables uniquement`() {
        val t = TreeHeightRules
        val now = 5_000_000_000L
        val signal = AngleMeasurement(30f,30f,.98f,now)
        assertTrue(t.canCapture(signal,now))
        assertFalse(t.canCapture(signal,now-1))
        assertFalse(t.canCapture(signal,now+500_000_001))
        assertFalse(t.canCapture(signal.copy(stabilityScore = .4f),now))
        assertFalse(t.canCapture(signal.copy(avgPitchDeg = Float.NaN),now))
        assertFalse(t.canCapture(null,now))
    }

    @Test fun `le GPS rejette le cache les points futurs ou indistincts et les rayons inconnus`() {
        val t = TreeHeightRules
        val start = 10_000_000_000L
        assertTrue(t.acceptableFix(start,start+2,start+1,3f))
        assertFalse(t.acceptableFix(start,start+1,start-1,3f))
        assertFalse(t.acceptableFix(start,start+1,start+2,3f))
        assertFalse(t.acceptableFix(start,start+5_000_000_001,start,3f))
        listOf(0f,-1f,16f,Float.NaN).forEach { assertFalse(t.acceptableFix(start,start,start,it)) }
        assertFalse(t.distinctFixes(6.0,3f,3f))
        assertFalse(t.distinctFixes(5.0,3f,3f))
        assertFalse(t.distinctFixes(Double.NaN,3f,3f))
        assertTrue(t.distinctFixes(20.0,3f,4f))
    }

    @Test fun `aucun report massif de hauteur sans une demande explicite`() {
        val t = TreeHeightRules
        val classes = listOf(25,30,35)
        assertNull(t.singleDestination(classes,emptyMap()))
        assertNull(t.singleDestination(classes,mapOf(35 to "10,0")))
        assertNull(t.singleDestination(classes,mapOf(25 to "18",35 to "19")))
        assertEquals(30,t.singleDestination(listOf(30),emptyMap()))
        assertNull(t.singleDestination(listOf(30),mapOf(30 to "14,5")))
    }

    @Test fun `la saisie decimale accepte la virgule et les angles signes`() {
        assertEquals(-4.3,TreeHeightRules.decimal(" -4,3 ") ?: 0.0,1e-10)
        assertEquals(1.65,TreeHeightRules.decimal("1.65") ?: 0.0,1e-10)
        listOf("", "NaN", "4,", "0x1p3", "12,3,4","1e10","Infinity").forEach {
            assertNull(TreeHeightRules.decimal(it))
        }
    }

    @Test fun `une transition de visee ou un mouvement renouvelle la fenetre`() {
        val window = AngleWindow()
        val rules = TreeHeightRules
        val start = 1_000_000_000L
        repeat(3) { assertFalse(rules.canCapture(window.add(start + it * 100_000_000L,24f),start + it * 100_000_000L)) }
        assertTrue(rules.canCapture(window.add(start+300_000_000,24f),start+300_000_000))
        assertFalse(rules.canCapture(window.add(start+310_000_000,10f),start+310_000_000))
        assertNull(window.add(start+320_000_000,null))
        assertFalse(rules.canCapture(window.add(start+340_000_000,24f),start+340_000_000))
        assertFalse(rules.canCapture(window.add(start+900_000_000,24f),start+900_000_000))
    }
}
