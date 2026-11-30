package com.filament.sense.data.ble.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class PowerCodecTest {

    // Same layout the firmware encodes (components/protocol/src/power_codec.cpp).
    private fun packet(soc: Int, acIn: Int, acOut: Int, dcOut: Int, gridX10: Int, runtime: Int, flags: Int, age: Int) =
        ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN).apply {
            put(1); put(soc.toByte())
            putShort(acIn.toShort()); putShort(0)
            putShort(acOut.toShort()); putShort(dcOut.toShort())
            putShort(gridX10.toShort()); putShort(runtime.toShort())
            put(flags.toByte()); put(age.toByte())
        }.array()

    @Test
    fun decodesPowerPacket() {
        val flags = PowerCodec.Flags.GRID or PowerCodec.Flags.CHARGING or PowerCodec.Flags.AC_ON or
            PowerCodec.Flags.FRESH or PowerCodec.Flags.ENABLED
        val s = PowerCodec.decode(packet(61, 316, 583, 18, 2113, 280, flags, 2), receivedAtMs = 1_000_000L)
        assertNotNull(s)
        s!!
        assertEquals(61, s.socPercent)
        assertEquals(316, s.inWatts)
        assertEquals(601, s.outWatts)
        assertEquals(211.3f, s.gridVolts, 0.01f)
        assertEquals(280, s.runtimeMinutes)
        assertTrue(s.gridPresent && s.charging && s.acOn && s.fresh && s.enabled)
        assertFalse(s.dcOn || s.onBattery)
        assertEquals(1_000_000L - 2 * 60_000L, s.timestampMs)
    }

    @Test
    fun rejectsWrongSizeOrVersion() {
        assertNull(PowerCodec.decode(ByteArray(15)))
        assertNull(PowerCodec.decode(ByteArray(16)))  // version 0
    }

    @Test
    fun zeroRuntimeMeansUnknown() {
        assertNull(PowerCodec.decode(packet(100, 0, 0, 0, 17, 0, 0, 0))!!.runtimeMinutes)
    }

    @Test
    fun historyPowerRecordIsDecodedSeparately() {
        // Power record: spool_id = soc | flags << 8 | runtime << 16, gross = grid V, remaining = AC out,
        // temp = DC out, humidity = AC in, pressure = DC in, flags bit 7.
        val flags = PowerCodec.Flags.GRID or PowerCodec.Flags.CHARGING
        val frame = ByteBuffer.allocate(4 + 24).order(ByteOrder.LITTLE_ENDIAN).apply {
            put(1); put(1); putShort(0)
            putInt(1_795_000_000)
            putInt(57 or (flags shl 8) or (600 shl 16))
            putFloat(204.0f)
            putShort(11); putShort(18); putShort(321); putShort(0)
            put(HistoryCodec.FLAG_POWER_RECORD.toByte()); put(0); putShort(0)
        }.array()
        val data = HistoryCodec.decode(frame) as HistoryFrame.Data
        val r = data.records.single()
        assertNull(r.grossGrams)
        assertNull(r.temperature)
        val p = r.power!!
        assertEquals(57, p.socPercent)
        assertEquals(321, p.acInWatts)
        assertEquals(11, p.acOutWatts)
        assertEquals(18, p.dcOutWatts)
        assertEquals(204.0f, p.gridVolts, 0.01f)
        assertEquals(600, p.runtimeMinutes)
        assertTrue(p.gridPresent && p.charging)
        assertEquals(1_795_000_000_000L, p.timestampMs)
    }
}
