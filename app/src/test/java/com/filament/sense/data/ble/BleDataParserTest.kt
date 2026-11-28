package com.filament.sense.data.ble

import com.filament.sense.data.ble.protocol.DeviceMessage
import com.filament.sense.data.repository.errorText
import com.filament.sense.domain.model.DeviceEvent
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BleDataParserTest {

    @Test
    fun parsesConfigFromContractExample() {
        val res = JSONObject(
            """{"v":1,"wifi":{"ssid":"home","has_pass":true},"tz":"EET",
               "telegram":{"enabled":true,"has_token":true,"chat":"1"},
               "bambu":{"enabled":true,"host":"192.168.0.103","serial":"x","has_code":true},
               "alerts":{"warn":300,"crit":100,"hyst":20,"hum_warn":40,"hum_crit":50},
               "printer":{"bed_step_c":9,"bed_step_s":15,"reprint_bed_c":60,"load_temp_c":230}}"""
        )
        val c = BleDataParser.parseConfig(res)
        assertEquals("192.168.0.103", c.mqttHost)
        assertEquals(300, c.warnGrams)
        assertEquals(100, c.critGrams)
        assertEquals(60, c.reprintBedCelsius)
        assertEquals(230, c.loadTempCelsius)
        assertEquals("home", c.wifiSsid)
        assertTrue(c.telegramEnabled)
    }

    @Test
    fun parsesEvents() {
        fun ev(json: String) = BleDataParser.parseEvent(DeviceMessage.parse(json) as DeviceMessage.Event)
        assertEquals(DeviceEvent.SpoolRemoved(3.5f), ev("""{"evt":"spool_removed","gross":3.5}"""))
        assertEquals(DeviceEvent.Threshold(true, 80f), ev("""{"evt":"threshold","level":"crit","remaining":80}"""))
        assertEquals(DeviceEvent.ConfigChanged(listOf("wifi", "alerts")), ev("""{"evt":"config_changed","keys":["wifi","alerts"]}"""))
        assertEquals(DeviceEvent.Other("history_done"), ev("""{"evt":"history_done","count":1}"""))
    }

    @Test
    fun parsesPrinterStatusAndFiles() {
        val st = BleDataParser.parsePrinterStatus(
            """{"gs":"RUNNING","f":"a.3mf","nt":"254.9","ntt":255,"pct":67,"fil":false}""".toByteArray()
        )!!
        assertEquals("RUNNING", st.gcodeState)
        assertEquals(254.9f, st.nozzleTemp!!, 0.01f)
        assertFalse(st.filamentInExtruder!!)
        assertNull(st.bedTemp)
        assertNull(BleDataParser.parsePrinterStatus("{}".toByteArray()))
        assertEquals(listOf("a_plate_1.gcode"), BleDataParser.parseFilesList(JSONObject("""{"files":["a_plate_1.gcode",""]}""")))
    }

    @Test
    fun errorCodesAreTranslated() {
        assertTrue(errorText("not_stable", "").contains("не стабілізувалась"))
        assertTrue(errorText("invalid_args", "alerts.crit").endsWith("alerts.crit"))
        assertTrue(errorText("weird", "").contains("weird"))
    }

    @Test
    fun buildsNestedPatchFromDottedKeys() {
        val patch = BleDataParser.buildPatch(mapOf("wifi.ssid" to "lab", "wifi.pass" to "p", "alerts.warn" to 250, "tz" to "UTC0"))
        assertEquals("lab", patch.getJSONObject("wifi").getString("ssid"))
        assertEquals("p", patch.getJSONObject("wifi").getString("pass"))
        assertEquals(250, patch.getJSONObject("alerts").getInt("warn"))
        assertEquals("UTC0", patch.getString("tz"))
    }

    @Test
    fun parsesCalibRawEvent() {
        val e = BleDataParser.parseEvent(
            DeviceMessage.parse("""{"evt":"calib_raw","raw":-87268,"g":1.5,"stable":true}""") as DeviceMessage.Event
        )
        assertEquals(DeviceEvent.CalibRaw(-87268, 1.5f, true), e)
    }
}
