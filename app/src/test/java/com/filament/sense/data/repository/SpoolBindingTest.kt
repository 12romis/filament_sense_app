package com.filament.sense.data.repository

import com.filament.sense.data.ble.GattConstants
import com.filament.sense.domain.model.DeviceSpoolState
import org.junit.Assert.assertEquals
import org.junit.Test

class SpoolBindingTest {
    private val known = setOf(1, 2, 3)

    @Test
    fun noSpoolOnDevice() {
        assertEquals(BindingAction.None, decideBinding(0, DeviceSpoolState.NONE, 1, known))
        assertEquals(BindingAction.None, decideBinding(2, DeviceSpoolState.NONE, 1, known))
    }

    @Test
    fun deviceTracksAnotherKnownSpool() {
        assertEquals(BindingAction.MarkActive(2), decideBinding(2, DeviceSpoolState.ACTIVE, 1, known))
        assertEquals(BindingAction.MarkActive(2), decideBinding(2, DeviceSpoolState.REMOVED, null, known))
        assertEquals(BindingAction.None, decideBinding(1, DeviceSpoolState.ACTIVE, 1, known))
    }

    @Test
    fun legacySpoolBindsToActive() {
        val legacy = GattConstants.LEGACY_SPOOL_ID
        assertEquals(BindingAction.BindLegacy(3), decideBinding(legacy, DeviceSpoolState.ACTIVE, 3, known))
        assertEquals(BindingAction.UnknownOnDevice, decideBinding(legacy, DeviceSpoolState.ACTIVE, null, known))
    }

    @Test
    fun unknownSpool() {
        assertEquals(BindingAction.UnknownOnDevice, decideBinding(99, DeviceSpoolState.ACTIVE, 1, known))
        assertEquals(BindingAction.UnknownOnDevice, decideBinding(0x7F000001L + 0x10000000L, DeviceSpoolState.ACTIVE, 1, known))
    }
}
