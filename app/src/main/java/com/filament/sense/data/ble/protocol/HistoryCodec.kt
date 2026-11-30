package com.filament.sense.data.ble.protocol

import com.filament.sense.domain.model.PowerStatus

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** One device history record (contract v2 §7); null fields = not valid at that moment. */
data class HistoryRecordDto(
    val timestampMs: Long,
    val spoolId: Long,
    val grossGrams: Float?,
    val remainingGrams: Float?,
    val temperature: Float?,
    val humidity: Float?,
    val pressure: Float?,
    val flags: Int,
    /** Set for power station records (flags bit 7, F8): the other fields are then meaningless. */
    val power: PowerStatus? = null,
) {
    val envValid: Boolean get() = flags and HistoryCodec.FLAG_ENV_VALID != 0
}

sealed interface HistoryFrame {
    data class Data(val chunkSeq: Int, val records: List<HistoryRecordDto>) : HistoryFrame
    data class End(val totalFrames: Int) : HistoryFrame
}

/** HISTORY characteristic: `[type][count][chunk_seq u16]` + count × 24-byte records. */
object HistoryCodec {
    const val RECORD_SIZE = 24
    const val HEADER_SIZE = 4
    const val FLAG_WEIGHT_STABLE = 1 shl 0
    const val FLAG_DURING_PRINT = 1 shl 1
    const val FLAG_ENV_VALID = 1 shl 2
    const val FLAG_PRINTER_RUNNING = 1 shl 3
    const val FLAG_POWER_RECORD = 1 shl 7
    private const val NONE = Short.MIN_VALUE.toInt()

    fun decode(frame: ByteArray): HistoryFrame? {
        if (frame.size < HEADER_SIZE) return null
        val b = ByteBuffer.wrap(frame).order(ByteOrder.LITTLE_ENDIAN)
        val type = b.get().toInt() and 0xFF
        val count = b.get().toInt() and 0xFF
        val chunk = b.short.toInt() and 0xFFFF
        return when (type) {
            2 -> HistoryFrame.End(chunk)
            1 -> {
                if (frame.size < HEADER_SIZE + count * RECORD_SIZE) return null
                val records = (0 until count).map { i -> record(b, HEADER_SIZE + i * RECORD_SIZE) }
                HistoryFrame.Data(chunk, records)
            }
            else -> null
        }
    }

    private fun record(b: ByteBuffer, offset: Int): HistoryRecordDto {
        b.position(offset)
        val ts = b.int.toLong() and 0xFFFFFFFFL
        val spool = b.int.toLong() and 0xFFFFFFFFL
        val gross = b.float
        val remaining = b.short.toInt()
        val temp = b.short.toInt()
        val hum = b.short.toInt() and 0xFFFF
        val pres = b.short.toInt() and 0xFFFF
        val flags = b.get().toInt() and 0xFF
        if (flags and FLAG_POWER_RECORD != 0) {
            return HistoryRecordDto(
                timestampMs = ts * 1000L, spoolId = 0, grossGrams = null, remainingGrams = null,
                temperature = null, humidity = null, pressure = null, flags = flags,
                power = PowerCodec.fromHistory(ts * 1000L, spool, gross, remaining, temp, hum, pres),
            )
        }
        val env = flags and FLAG_ENV_VALID != 0 && temp != NONE
        return HistoryRecordDto(
            timestampMs = ts * 1000L,
            spoolId = spool,
            grossGrams = if (gross.isNaN()) null else gross,
            remainingGrams = if (remaining == NONE) null else remaining.toFloat(),
            temperature = if (env) temp / 100f else null,
            humidity = if (env) hum / 100f else null,
            pressure = if (env) pres / 10f else null,
            flags = flags,
        )
    }
}
