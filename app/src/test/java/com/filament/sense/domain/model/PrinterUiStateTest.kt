package com.filament.sense.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class PrinterUiStateTest {
    private fun snap(link: Boolean, busy: Boolean = false) = DeviceSnapshot(
        spoolState = DeviceSpoolState.NONE, grossGrams = null, remainingGrams = null, consumedGrams = null,
        toleranceGrams = 0, spoolId = 0, baselineTimestampMs = null, env = null, weightStable = false,
        duringPrint = false, wifiUp = true, printerLink = link, timeSynced = true, calibrated = true,
        filamentPresent = null, pairingWindow = false, configIncomplete = false, spoolPlausible = true,
        printerState = "", printerBusy = busy, deviceTimeMs = null, uptimeSeconds = 0, receivedAtMs = 0,
    )

    private fun of(state: String, busy: Boolean = false) =
        PrinterUiState.of(DeviceState.CONNECTED, snap(true, busy), PrinterStatus(gcodeState = state))

    @Test
    fun alwaysHasAState() {
        assertEquals(PrinterUiState.NO_DEVICE, PrinterUiState.of(DeviceState.DISCONNECTED, null, null))
        assertEquals(PrinterUiState.NO_DEVICE, PrinterUiState.of(DeviceState.SCANNING, null, null))
        assertEquals(PrinterUiState.CONNECTING, PrinterUiState.of(DeviceState.CONNECTING, null, null))
        assertEquals(PrinterUiState.OFFLINE, PrinterUiState.of(DeviceState.CONNECTED, snap(false), PrinterStatus("RUNNING")))
        assertEquals(PrinterUiState.NO_DATA, PrinterUiState.of(DeviceState.CONNECTED, snap(true), null))
        assertEquals(PrinterUiState.NO_DATA, of(""))
    }

    @Test
    fun mapsPrinterStates() {
        assertEquals(PrinterUiState.PRINTING, of("RUNNING"))
        assertEquals(PrinterUiState.PREPARING, of("PREPARE"))
        assertEquals(PrinterUiState.FINISHED, of("FINISH"))
        assertEquals(PrinterUiState.HEATING, of("FINISH", busy = true))
        assertEquals(PrinterUiState.ERROR, of("FAILED"))
    }
}
