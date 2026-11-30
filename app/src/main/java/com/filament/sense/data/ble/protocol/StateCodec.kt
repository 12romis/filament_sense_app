package com.filament.sense.data.ble.protocol

import com.filament.sense.domain.model.DeviceSnapshot
import com.filament.sense.domain.model.DeviceSpoolState
import com.filament.sense.domain.model.EnvData
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** STATE characteristic, contract v2 §3 (44 bytes, little-endian, version byte 1). */
object StateCodec {
    const val SIZE = 44
    const val VERSION = 1

    object Flags {
        const val WEIGHT_VALID = 1 shl 0
        const val WEIGHT_STABLE = 1 shl 1
        const val DURING_PRINT = 1 shl 2
        const val ENV_VALID = 1 shl 3
        const val WIFI_UP = 1 shl 4
        const val PRINTER_LINK = 1 shl 5
        const val TIME_SYNCED = 1 shl 6
        const val CALIBRATED = 1 shl 7
        const val FILAMENT_KNOWN = 1 shl 8
        const val FILAMENT_PRESENT = 1 shl 9
        const val PAIRING_WINDOW = 1 shl 10
        const val CONFIG_INCOMPLETE = 1 shl 11
        const val SPOOL_PLAUSIBLE = 1 shl 12
        const val CLOUD_LINK = 1 shl 13
        const val POWER_ON_BATTERY = 1 shl 14
        const val POWER_LINK = 1 shl 15
    }

    private val PRINTER_STATES =
        listOf("UNKNOWN", "IDLE", "PREPARE", "RUNNING", "PAUSE", "FINISH", "FAILED", "OFFLINE")

    /** Returns null for a packet of the wrong size or version. */
    fun decode(bytes: ByteArray, receivedAtMs: Long = System.currentTimeMillis()): DeviceSnapshot? {
        if (bytes.size != SIZE || bytes[0].toInt() != VERSION) return null
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        b.get() // version
        val spoolState = b.get().toInt() and 0xFF
        val flags = b.short.toInt() and 0xFFFF
        val gross = b.float
        val remaining = b.float
        val consumed = b.float
        val tolerance = b.short.toInt() and 0xFFFF
        b.short // reserved
        val spoolId = b.int.toLong() and 0xFFFFFFFFL
        val baselineTs = b.int.toLong() and 0xFFFFFFFFL
        val tempX100 = b.short.toInt()
        val humidityX100 = b.short.toInt() and 0xFFFF
        val pressureX10 = b.short.toInt() and 0xFFFF
        val printerState = b.get().toInt() and 0xFF
        val printerCmdState = b.get().toInt() and 0xFF
        val deviceTs = b.int.toLong() and 0xFFFFFFFFL
        val uptime = b.int.toLong() and 0xFFFFFFFFL

        fun has(flag: Int) = flags and flag != 0
        fun valid(v: Float) = if (v.isNaN()) null else v

        return DeviceSnapshot(
            spoolState = DeviceSpoolState.entries.getOrElse(spoolState) { DeviceSpoolState.NONE },
            grossGrams = if (has(Flags.WEIGHT_VALID)) valid(gross) else null,
            remainingGrams = valid(remaining),
            consumedGrams = valid(consumed),
            toleranceGrams = tolerance,
            spoolId = spoolId,
            baselineTimestampMs = if (baselineTs == 0L) null else baselineTs * 1000L,
            env = if (has(Flags.ENV_VALID) && tempX100 != Short.MIN_VALUE.toInt()) {
                EnvData(
                    temperature = tempX100 / 100f,
                    humidity = humidityX100 / 100f,
                    pressure = pressureX10 / 10f,
                )
            } else {
                null
            },
            weightStable = has(Flags.WEIGHT_STABLE),
            duringPrint = has(Flags.DURING_PRINT),
            wifiUp = has(Flags.WIFI_UP),
            printerLink = has(Flags.PRINTER_LINK),
            timeSynced = has(Flags.TIME_SYNCED),
            calibrated = has(Flags.CALIBRATED),
            filamentPresent = if (has(Flags.FILAMENT_KNOWN)) has(Flags.FILAMENT_PRESENT) else null,
            pairingWindow = has(Flags.PAIRING_WINDOW),
            configIncomplete = has(Flags.CONFIG_INCOMPLETE),
            spoolPlausible = has(Flags.SPOOL_PLAUSIBLE),
            powerLink = has(Flags.POWER_LINK),
            powerOnBattery = has(Flags.POWER_LINK) && has(Flags.POWER_ON_BATTERY),
            printerState = PRINTER_STATES.getOrElse(printerState) { "UNKNOWN" },
            printerBusy = printerCmdState != 0,
            deviceTimeMs = if (deviceTs == 0L) null else deviceTs * 1000L,
            uptimeSeconds = uptime,
            receivedAtMs = receivedAtMs,
        )
    }
}
