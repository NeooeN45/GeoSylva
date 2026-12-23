package com.forestry.counter.data.packs

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.zip.DeflaterOutputStream
import org.junit.Assert.*
import org.junit.Test
import com.forestry.counter.domain.location.ParcelGeometry

class CompactPackTest {
    private fun zip(bytes: ByteArray) = ByteArrayOutputStream().apply {
        DeflaterOutputStream(this).use { it.write(bytes) }
    }.toByteArray()

    @Test fun refuseLesBlocsTronquesOuExpansifs() {
        val raw = ByteArray(9_000) { 7 }
        val z = zip(raw)
        assertArrayEquals(raw, CompactPack.inflate(z, raw.size))
        for (size in listOf(0, 8999, 9001, 1_000_001)) {
            assertTrue(runCatching { CompactPack.inflate(z, size) }.isFailure)
        }
        assertTrue(runCatching { CompactPack.inflate(z.dropLast(2).toByteArray(), raw.size) }.isFailure)
        assertTrue(runCatching { CompactPack.inflate(z + z, raw.size) }.isFailure)
    }

    @Test fun anneauAvecLongitudeNegativeEtGrandSaut() {
        val b = ByteBuffer.allocate(64)
        b.putShort(1).putShort(1).putShort(4).putInt(-10_000).putInt(450_000_000)
        b.putShort(100).putShort(10).putShort(Short.MIN_VALUE).putInt(90_000).putInt(450_100_000)
        b.putShort(Short.MIN_VALUE).putInt(-10_000).putInt(450_000_000)
        val data = b.array().copyOf(b.position())
        val g = ParcelGeometry.fromGeoJson(CompactPack.geometry(data))
        assertEquals(-0.001, g.bounds.west, 1e-10)
        assertEquals(45.01, g.bounds.north, 1e-10)
        assertTrue(runCatching { CompactPack.geometry(data + 0.toByte()) }.isFailure)
        assertTrue(runCatching { CompactPack.geometry(data.copyOf(data.size - 1)) }.isFailure)
    }

    @Test fun refuseLesDimensionsEtTaillesFalsifiees() {
        for (v in listOf(-1, 0, Int.MAX_VALUE)) {
            val b = ByteBuffer.allocate(26).putInt(0).putInt(0).putInt(1).putInt(1)
                .putInt(v).putInt(1).putShort(1).array()
            assertTrue(runCatching { CompactPack.read(b, 1, null, 100) { _, _ -> true } }.isFailure)
        }
        assertTrue(runCatching { CompactPack.geometry(byteArrayOf(127, 127)) }.isFailure)
    }
}
