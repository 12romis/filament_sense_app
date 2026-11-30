package com.filament.sense.ui.screen.settings

import com.filament.sense.domain.model.ConfigData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildChangesTest {
    private val original = ConfigData(wifiSsid = "home", timezone = "UTC0", mqttHost = "192.168.0.10", wifiHasPassword = true)

    @Test
    fun unchangedDraftSendsNothing() {
        val r = buildChanges(original, ConfigDraft.from(original))
        assertNull(r.error)
        assertTrue(r.changes.isEmpty())
    }

    @Test
    fun onlyChangedFieldsAndTypedSecrets() {
        val d = ConfigDraft.from(original).copy(wifiSsid = " lab ", warn = "250", wifiPass = "secret", bambuEnabled = true)
        val r = buildChanges(original, d)
        assertNull(r.error)
        assertEquals("lab", r.changes["wifi.ssid"])
        assertEquals(250, r.changes["alerts.warn"])
        assertEquals("secret", r.changes["wifi.pass"])
        assertEquals(true, r.changes["bambu.enabled"])
        assertFalse(r.changes.containsKey("telegram.token"))  // empty secret = keep the stored one
        assertFalse(r.changes.containsKey("alerts.crit"))
    }

    @Test
    fun validatesRangesAndOrder() {
        val base = ConfigDraft.from(original)
        assertNotNull(buildChanges(original, base.copy(warn = "abc")).error)
        assertNotNull(buildChanges(original, base.copy(reprintBed = "150")).error)
        assertNotNull(buildChanges(original, base.copy(crit = "400")).error)          // crit >= warn
        assertNotNull(buildChanges(original, base.copy(humCrit = "30")).error)        // hum_crit <= hum_warn
        assertNotNull(buildChanges(original, base.copy(timezone = " ")).error)
        assertTrue(buildChanges(original, base.copy(reprintBed = "60")).changes["printer.reprint_bed_c"] == 60)
    }

    @Test
    fun powerStationSettings() {
        val base = ConfigDraft.from(original)
        val r = buildChanges(original, base.copy(bluettiEnabled = true, bluettiPoll = "120", pausePrintSoc = "20"))
        assertNull(r.error)
        assertEquals(mapOf("bluetti.enabled" to true, "bluetti.poll_s" to 120, "power.pause_print_soc" to 20), r.changes)

        assertNotNull(buildChanges(original, base.copy(bluettiPoll = "10")).error)       // below 20 s
        assertNotNull(buildChanges(original, base.copy(powerCapacity = "50")).error)
        assertNotNull(buildChanges(original, base.copy(socCrit = "30")).error)           // crit >= warn
        assertNotNull(buildChanges(original, base.copy(outageDelay = "5")).error)
        assertNotNull(buildChanges(original, base.copy(pausePrintSoc = "60")).error)
    }
}
