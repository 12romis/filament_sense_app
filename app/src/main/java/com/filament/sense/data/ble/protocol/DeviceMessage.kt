package com.filament.sense.data.ble.protocol

import org.json.JSONException
import org.json.JSONObject

/** A complete EVT message: either the answer to a command or an asynchronous event. */
sealed interface DeviceMessage {
    data class Response(
        val seq: Int,
        val ok: Boolean,
        val res: JSONObject,
        val err: String,
        val msg: String,
    ) : DeviceMessage

    data class Event(val name: String, val body: JSONObject) : DeviceMessage

    companion object {
        fun parse(text: String): DeviceMessage? {
            val obj = try {
                JSONObject(text)
            } catch (_: JSONException) {
                return null
            }
            if (obj.has("seq")) {
                return Response(
                    seq = obj.optInt("seq"),
                    ok = obj.optBoolean("ok", false),
                    res = obj.optJSONObject("res") ?: JSONObject(),
                    err = obj.optString("err", ""),
                    msg = obj.optString("msg", ""),
                )
            }
            val name = obj.optString("evt", "")
            return if (name.isEmpty()) null else Event(name, obj)
        }
    }
}

/** Builds CMD payloads; JSONObject escapes names and file names (fixes v1 string templates). */
object CommandJson {
    const val MAX_BYTES = 512
    /** Spool names on the device are FixedStr<32>: at most 31 UTF-8 bytes (contract v2 §4.2). */
    const val MAX_NAME_BYTES = 31

    /** Cuts [text] to [maxBytes] of UTF-8 without splitting a character. */
    fun utf8Prefix(text: String, maxBytes: Int = MAX_NAME_BYTES): String {
        var bytes = 0
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val n = String(Character.toChars(cp)).toByteArray(Charsets.UTF_8).size
            if (bytes + n > maxBytes) break
            out.appendCodePoint(cp)
            bytes += n
            i += Character.charCount(cp)
        }
        return out.toString()
    }

    fun build(seq: Int, cmd: String, args: JSONObject = JSONObject()): String =
        JSONObject(args.toString()).put("seq", seq).put("cmd", cmd).toString()
}
