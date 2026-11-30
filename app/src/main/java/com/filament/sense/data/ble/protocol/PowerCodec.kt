package com.filament.sense.data.ble.protocol

import com.filament.sense.domain.model.PowerStatus
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** POWER characteristic (contract v2 §3a): 16 bytes, little-endian. */
object PowerCodec {
    const val SIZE = 16
    const val VERSION = 1

    object Flags {
        const val GRID = 1 shl 0
        const val CHARGING = 1 shl 1
        const val AC_ON = 1 shl 2
        const val DC_ON = 1 shl 3
        const val ON_BATTERY = 1 shl 4
        const val FRESH = 1 shl 5
        const val ENABLED = 1 shl 6
    }

    fun decode(bytes: ByteArray, receivedAtMs: Long = System.currentTimeMillis()): PowerStatus? {
        if (bytes.size != SIZE || bytes[0].toInt() != VERSION) return null
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        b.get()
        val soc = b.get().toInt() and 0xFF
        val acIn = b.short.toInt() and 0xFFFF
        val dcIn = b.short.toInt() and 0xFFFF
        val acOut = b.short.toInt() and 0xFFFF
        val dcOut = b.short.toInt() and 0xFFFF
        val grid = b.short.toInt() and 0xFFFF
        val runtime = b.short.toInt() and 0xFFFF
        val flags = b.get().toInt() and 0xFF
        val age = b.get().toInt() and 0xFF
        return status(soc, acIn, dcIn, acOut, dcOut, grid, runtime, flags, age, receivedAtMs - age * 60_000L)
    }

    /**
     * Power history record (contract v2 §7, flags bit 7): spool_id = soc | flags << 8 | runtime << 16,
     * gross = grid volts, remaining = AC out, temp = DC out, humidity = AC in, pressure = DC in (raw fields).
     */
    fun fromHistory(
        timestampMs: Long,
        spoolIdField: Long,
        grossField: Float,
        remainingField: Int,
        tempField: Int,
        humidityField: Int,
        pressureField: Int,
    ): PowerStatus = status(
        soc = (spoolIdField and 0xFF).toInt(),
        acIn = humidityField,
        dcIn = pressureField,
        acOut = remainingField.coerceAtLeast(0),
        dcOut = tempField.coerceAtLeast(0),
        gridX10 = if (grossField.isNaN()) 0 else (grossField * 10f + 0.5f).toInt(),
        runtime = ((spoolIdField shr 16) and 0xFFFF).toInt(),
        flags = ((spoolIdField shr 8) and 0xFF).toInt(),
        age = 0,
        timestampMs = timestampMs,
    )

    private fun status(
        soc: Int, acIn: Int, dcIn: Int, acOut: Int, dcOut: Int, gridX10: Int, runtime: Int,
        flags: Int, age: Int, timestampMs: Long,
    ) = PowerStatus(
        socPercent = soc,
        acInWatts = acIn,
        dcInWatts = dcIn,
        acOutWatts = acOut,
        dcOutWatts = dcOut,
        gridVolts = gridX10 / 10f,
        runtimeMinutes = runtime.takeIf { it > 0 },
        gridPresent = flags and Flags.GRID != 0,
        charging = flags and Flags.CHARGING != 0,
        acOn = flags and Flags.AC_ON != 0,
        dcOn = flags and Flags.DC_ON != 0,
        onBattery = flags and Flags.ON_BATTERY != 0,
        fresh = flags and Flags.FRESH != 0,
        enabled = flags and Flags.ENABLED != 0,
        ageMinutes = age,
        timestampMs = timestampMs,
    )
}
