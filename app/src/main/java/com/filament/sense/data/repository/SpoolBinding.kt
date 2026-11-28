package com.filament.sense.data.repository

import com.filament.sense.data.ble.GattConstants
import com.filament.sense.domain.model.DeviceSpoolState

/**
 * What to do when the device reports which spool it tracks. The device owns the active
 * spool and its baseline (ADR 0005); the app keeps the catalogue of spools.
 */
sealed interface BindingAction {
    data object None : BindingAction
    /** The device tracks a spool we know: make it the active one in the app too. */
    data class MarkActive(val spoolId: Int) : BindingAction
    /** Spool migrated from the Arduino firmware: bind it to the app's active spool, keeping its baseline. */
    data class BindLegacy(val appSpoolId: Int) : BindingAction
    /** The device tracks a spool the app does not know (e.g. created from the console). */
    data object UnknownOnDevice : BindingAction
}

fun decideBinding(
    deviceSpoolId: Long,
    deviceState: DeviceSpoolState,
    activeAppSpoolId: Int?,
    knownSpoolIds: Set<Int>,
): BindingAction {
    if (deviceState == DeviceSpoolState.NONE || deviceSpoolId == 0L) return BindingAction.None
    if (deviceSpoolId == GattConstants.LEGACY_SPOOL_ID) {
        return activeAppSpoolId?.let { BindingAction.BindLegacy(it) } ?: BindingAction.UnknownOnDevice
    }
    val id = deviceSpoolId.toInt()
    if (deviceSpoolId > Int.MAX_VALUE || id !in knownSpoolIds) return BindingAction.UnknownOnDevice
    return if (id == activeAppSpoolId) BindingAction.None else BindingAction.MarkActive(id)
}
