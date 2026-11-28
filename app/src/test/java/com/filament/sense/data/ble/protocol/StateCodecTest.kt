package com.filament.sense.data.ble.protocol

import com.filament.sense.domain.model.DeviceSpoolState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Same sample as filament_sense/test/host/test_state_codec.cpp — both sides must agree. */
class StateCodecTest {

    private fun sample(
        flags: Int = StateCodec.Flags.WEIGHT_VALID or StateCodec.Flags.WEIGHT_STABLE or StateCodec.Flags.TIME_SYNCED,
        gross: Float = 1043.5f,
        temp: Short = -1250,
    ): ByteArray = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
        put(1)                          // version
        put(1)                          // spool ACTIVE
        putShort(flags.toShort())
        putFloat(gross)
        putFloat(800f)                  // remaining
        putFloat(200f)                  // consumed
        putShort(30)                    // tolerance
        putShort(0)                     // reserved
        putInt(0xA1B2C3D4.toInt())      // spool_id
        putInt(1_795_000_000)           // baseline_ts
        putShort(temp)
        putShort(4321)                  // humidity x100
        putShort(10132)                 // pressure x10
        put(3)                          // printer RUNNING
        put(1)                          // HEATING
        putInt(1_795_003_600)           // device_ts
        putInt(3600)                    // uptime
    }.array()

    @Test
    fun decodesContractSample() {
        val s = StateCodec.decode(sample(flags = StateCodec.Flags.WEIGHT_VALID or StateCodec.Flags.ENV_VALID), 42L)
        assertNotNull(s)
        s!!
        assertEquals(DeviceSpoolState.ACTIVE, s.spoolState)
        assertEquals(1043.5f, s.grossGrams!!, 0.001f)
        assertEquals(800f, s.remainingGrams!!, 0.001f)
        assertEquals(1243.5f, s.baselineGrams!!, 0.001f)
        assertEquals(30, s.toleranceGrams)
        assertEquals(0xA1B2C3D4L, s.spoolId)                 // unsigned
        assertEquals(1_795_000_000_000L, s.baselineTimestampMs)
        assertEquals(-12.5f, s.env!!.temperature, 0.001f)
        assertEquals(43.21f, s.env!!.humidity, 0.001f)
        assertEquals(1013.2f, s.env!!.pressure, 0.001f)
        assertEquals("RUNNING", s.printerState)
        assertTrue(s.printerBusy)
        assertEquals(3600L, s.uptimeSeconds)
        assertEquals(42L, s.receivedAtMs)
    }

    @Test
    fun flagsDriveValidity() {
        val s = StateCodec.decode(sample())!!
        assertTrue(s.weightStable)
        assertTrue(s.timeSynced)
        assertNull(s.env)                 // ENV_VALID not set
        assertNull(s.filamentPresent)     // FILAMENT_KNOWN not set
        val noWeight = StateCodec.decode(sample(flags = 0))!!
        assertNull(noWeight.grossGrams)
        assertNull(noWeight.baselineGrams)
        val fil = StateCodec.decode(
            sample(flags = StateCodec.Flags.FILAMENT_KNOWN or StateCodec.Flags.PAIRING_WINDOW)
        )!!
        assertFalse(fil.filamentPresent!!)
        assertTrue(fil.pairingWindow)
    }

    @Test
    fun nanMeansInvalid() {
        val s = StateCodec.decode(sample(gross = Float.NaN))!!
        assertNull(s.grossGrams)
    }

    @Test
    fun rejectsWrongSizeOrVersion() {
        assertNull(StateCodec.decode(ByteArray(43)))
        val bytes = sample()
        bytes[0] = 2
        assertNull(StateCodec.decode(bytes))
    }
}
