package com.filament.sense.data.ble.protocol

/**
 * EVT framing, contract v2 §5.1: `[hdr][msg_id][UTF-8 JSON fragment]`, hdr bit0 = more
 * fragments follow. Not thread-safe: feed it from the BLE callback thread only.
 */
class EvtReassembler(private val maxMessage: Int = 2048) {
    private var msgId = -1
    private val buffer = java.io.ByteArrayOutputStream()
    private var overflow = false

    /** Returns the complete message text, or null while fragments are still missing. */
    fun push(frame: ByteArray): String? {
        if (frame.size < 2) return null
        val more = frame[0].toInt() and 0x01 != 0
        val id = frame[1].toInt() and 0xFF
        if (id != msgId) {
            msgId = id
            buffer.reset()
            overflow = false
        }
        if (buffer.size() + frame.size - 2 > maxMessage) {
            overflow = true
        } else if (!overflow) {
            buffer.write(frame, 2, frame.size - 2)
        }
        if (more) return null
        msgId = -1
        if (overflow) return null
        return buffer.toString(Charsets.UTF_8.name())
    }
}
