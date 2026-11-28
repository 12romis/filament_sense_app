package com.filament.sense.data.ble.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class HistoryCodecTest {
    private fun frame(vararg records: ByteArray, type: Int = 1, chunk: Int = 3): ByteArray {
        val b = ByteBuffer.allocate(4 + records.size * 24).order(ByteOrder.LITTLE_ENDIAN)
        b.put(type.toByte()).put(records.size.toByte()).putShort(chunk.toShort())
        records.forEach { b.put(it) }
        return b.array()
    }

    private fun record(ts: Int, gross: Float = 1043.5f, remaining: Short = 800, temp: Short = 2345, flags: Int = 0b101) =
        ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(ts); putInt(7); putFloat(gross); putShort(remaining); putShort(temp)
            putShort(3800); putShort(10132); put(flags.toByte()); put(0); putShort(0)
        }.array()

    @Test
    fun decodesDataFrame() {
        val f = HistoryCodec.decode(frame(record(1_795_000_000), record(1_795_000_300)))
        f as HistoryFrame.Data
        assertEquals(3, f.chunkSeq)
        assertEquals(2, f.records.size)
        val r = f.records[0]
        assertEquals(1_795_000_000_000L, r.timestampMs)
        assertEquals(7L, r.spoolId)
        assertEquals(1043.5f, r.grossGrams!!, 0.01f)
        assertEquals(800f, r.remainingGrams!!, 0.01f)
        assertEquals(23.45f, r.temperature!!, 0.001f)
        assertEquals(38f, r.humidity!!, 0.001f)
        assertEquals(1013.2f, r.pressure!!, 0.01f)
        assertTrue(r.envValid)
    }

    @Test
    fun invalidFieldsAreNull() {
        val f = HistoryCodec.decode(frame(record(1, gross = Float.NaN, remaining = Short.MIN_VALUE, flags = 0))) as HistoryFrame.Data
        val r = f.records.single()
        assertNull(r.grossGrams)
        assertNull(r.remainingGrams)
        assertNull(r.temperature)   // env flag not set
    }

    @Test
    fun endFrameAndGarbage() {
        assertEquals(HistoryFrame.End(42), HistoryCodec.decode(byteArrayOf(2, 0, 42, 0)))
        assertNull(HistoryCodec.decode(byteArrayOf(1, 2, 0)))
        assertNull(HistoryCodec.decode(byteArrayOf(1, 2, 0, 0) + ByteArray(24)))  // truncated
        assertNull(HistoryCodec.decode(byteArrayOf(9, 0, 0, 0)))
    }
}
