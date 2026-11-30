package com.filament.sense.data.ble

import com.filament.sense.data.ble.protocol.DeviceMessage
import com.filament.sense.domain.model.CalibrationInfo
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
        val wifi = res.optJSONObject("wifi") ?: JSONObject()
        val telegram = res.optJSONObject("telegram") ?: JSONObject()
        val bambu = res.optJSONObject("bambu") ?: JSONObject()
        val alerts = res.optJSONObject("alerts") ?: JSONObject()
        val printer = res.optJSONObject("printer") ?: JSONObject()
        val ble = res.optJSONObject("ble") ?: JSONObject()
        val bluetti = res.optJSONObject("bluetti") ?: JSONObject()
        val power = res.optJSONObject("power") ?: JSONObject()
        val d = ConfigData()
        return ConfigData(
            wifiSsid = wifi.optString("ssid", ""),
            wifiHasPassword = wifi.optBoolean("has_pass", false),
            timezone = res.optString("tz", ""),
            telegramEnabled = telegram.optBoolean("enabled", false),
            telegramHasToken = telegram.optBoolean("has_token", false),
            telegramChat = telegram.optString("chat", ""),
            bambuEnabled = bambu.optBoolean("enabled", false),
            mqttHost = bambu.optString("host", ""),
            bambuSerial = bambu.optString("serial", ""),
            bambuHasCode = bambu.optBoolean("has_code", false),
            warnGrams = alerts.optDouble("warn", d.warnGrams.toDouble()).toInt(),
            critGrams = alerts.optDouble("crit", d.critGrams.toDouble()).toInt(),
            humWarnPct = alerts.optDouble("hum_warn", d.humWarnPct.toDouble()).toInt(),
            humCritPct = alerts.optDouble("hum_crit", d.humCritPct.toDouble()).toInt(),
            bedStepCelsius = printer.optInt("bed_step_c", d.bedStepCelsius),
            bedStepSeconds = printer.optInt("bed_step_s", d.bedStepSeconds),
            reprintBedCelsius = printer.optInt("reprint_bed_c", d.reprintBedCelsius),
            loadTempCelsius = printer.optInt("load_temp_c", d.loadTempCelsius),
            bleName = ble.optString("name", d.bleName),
            bluettiEnabled = bluetti.optBoolean("enabled", d.bluettiEnabled),
            bluettiPollSeconds = bluetti.optInt("poll_s", d.bluettiPollSeconds),
            powerCapacityWh = power.optInt("capacity_wh", d.powerCapacityWh),
            powerSocWarn = power.optInt("soc_warn", d.powerSocWarn),
            powerSocCrit = power.optInt("soc_crit", d.powerSocCrit),
            powerOutageDelaySeconds = power.optInt("outage_delay_s", d.powerOutageDelaySeconds),
            powerPausePrintSoc = power.optInt("pause_print_soc", d.powerPausePrintSoc),
        )
    }

    /** Dotted keys ("alerts.warn") → nested set_config patch ({"alerts":{"warn":…}}). */
    fun buildPatch(changes: Map<String, Any>): JSONObject {
        val patch = JSONObject()
        changes.forEach { (key, value) ->
            val dot = key.indexOf('.')
            if (dot < 0) {
                patch.put(key, value)
            } else {
                val section = key.substring(0, dot)
                val obj = patch.optJSONObject(section) ?: JSONObject().also { patch.put(section, it) }
                obj.put(key.substring(dot + 1), value)
            }
        }
        return patch
    }

    fun parseCalibration(res: JSONObject) = CalibrationInfo(
        offset = res.optLong("offset"),
        unitsPerGram = res.optDouble("upg", 0.0),
        calibrated = res.optBoolean("calibrated", false),
    )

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
            "calib_raw" -> DeviceEvent.CalibRaw(b.optLong("raw"), f("g"), b.optBoolean("stable"))
            else -> DeviceEvent.Other(event.name)
        }
    }
}
