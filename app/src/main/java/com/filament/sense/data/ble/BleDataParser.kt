package com.filament.sense.data.ble

import com.filament.sense.data.ble.protocol.DeviceMessage
import com.filament.sense.domain.model.ConfigData
import com.filament.sense.domain.model.DeviceEvent
import com.filament.sense.domain.model.DeviceInfo
import com.filament.sense.domain.model.PrinterStatus
import org.json.JSONArray
import org.json.JSONObject

/** JSON payloads of contract v2 → domain models. */
object BleDataParser {

    /**
     * PRINTER characteristic / get_printer_status res:
     *   {"gs":"RUNNING","f":"file.3mf","nt":"254.9","ntt":255,
     *    "bt":"65.0","btt":65,"pct":67,"rem":22,"ly":95,"tly":166,"fil":true}
     */
    fun parsePrinterStatus(bytes: ByteArray): PrinterStatus? = try {
        parsePrinterStatus(JSONObject(bytes.toString(Charsets.UTF_8).trim()))
    } catch (_: Exception) {
        null
    }

    fun parsePrinterStatus(obj: JSONObject): PrinterStatus? {
        if (obj.length() == 0) return null
        return PrinterStatus(
            gcodeState = obj.optString("gs", ""),
            fileName = obj.optString("f", ""),
            nozzleTemp = obj.optString("nt", "").toFloatOrNull(),
            nozzleTarget = if (obj.has("ntt")) obj.optInt("ntt") else null,
            bedTemp = obj.optString("bt", "").toFloatOrNull(),
            bedTarget = if (obj.has("btt")) obj.optInt("btt") else null,
            progress = obj.optInt("pct", 0),
            remainingMinutes = obj.optInt("rem", 0),
            layerNum = obj.optInt("ly", 0),
            totalLayers = obj.optInt("tly", 0),
            printError = if (obj.has("err")) obj.optInt("err").takeIf { it != 0 } else null,
            filamentInExtruder = if (obj.has("fil")) obj.optBoolean("fil") else null,
        )
    }

    /** list_files res: {"files":["a_plate_1.gcode", ...]} (most recent first). */
    fun parseFilesList(res: JSONObject): List<String> {
        val arr = res.optJSONArray("files") ?: JSONArray()
        return (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotEmpty() }
    }

    /** get_config res (contract v2 §8). */
    fun parseConfig(res: JSONObject): ConfigData {
        val alerts = res.optJSONObject("alerts") ?: JSONObject()
        val printer = res.optJSONObject("printer") ?: JSONObject()
        val bambu = res.optJSONObject("bambu") ?: JSONObject()
        val wifi = res.optJSONObject("wifi") ?: JSONObject()
        val telegram = res.optJSONObject("telegram") ?: JSONObject()
        return ConfigData(
            mqttHost = bambu.optString("host", ""),
            warnGrams = alerts.optDouble("warn", 300.0).toInt(),
            critGrams = alerts.optDouble("crit", 100.0).toInt(),
            reprintBedCelsius = printer.optInt("reprint_bed_c", 55),
            loadTempCelsius = printer.optInt("load_temp_c", 220),
            wifiSsid = wifi.optString("ssid", ""),
            telegramEnabled = telegram.optBoolean("enabled", false),
            bambuEnabled = bambu.optBoolean("enabled", false),
        )
    }

    fun parseInfo(res: JSONObject) = DeviceInfo(
        firmware = res.optString("fw"),
        idf = res.optString("idf"),
        protocol = res.optInt("proto"),
        mac = res.optString("mac"),
        uptimeSeconds = res.optLong("uptime"),
        heapMin = res.optLong("heap_min"),
        wifiRssi = res.optInt("rssi"),
        resetReason = res.optString("reset"),
    )

    fun parseEvent(event: DeviceMessage.Event): DeviceEvent {
        val b = event.body
        fun f(key: String) = b.optDouble(key, 0.0).toFloat()
        return when (event.name) {
            "spool_removed" -> DeviceEvent.SpoolRemoved(f("gross"))
            "spool_returned" -> DeviceEvent.SpoolReturned(f("gross"), b.optLong("spool_id"))
            "suspect_new" -> DeviceEvent.SuspectNewSpool(f("gross"), f("delta"))
            "spool_finished" -> DeviceEvent.SpoolFinished(b.optLong("spool_id"))
            "threshold" -> DeviceEvent.Threshold(b.optString("level") == "crit", f("remaining"))
            "humidity" -> DeviceEvent.Humidity(b.optString("level"), f("h"))
            "print" -> DeviceEvent.Print(b.optString("type"), b.optString("file"), b.optString("reason"))
            "config_changed" -> DeviceEvent.ConfigChanged(
                b.optJSONArray("keys")?.let { arr -> (0 until arr.length()).map { arr.optString(it) } } ?: emptyList()
            )
            else -> DeviceEvent.Other(event.name)
        }
    }
}
