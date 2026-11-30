package com.filament.sense.domain.model

/** Spool state as the device sees it (contract v2 §3, same order as on the wire). */
enum class DeviceSpoolState { NONE, ACTIVE, REMOVED, SUSPECT_NEW, FINISHED }

/**
 * One STATE packet. Null fields mean "not valid right now" — never 0 (fixes the v1
 * "0 means not ready" heuristics, R9).
 */
data class DeviceSnapshot(
    val spoolState: DeviceSpoolState,
    val grossGrams: Float?,
    val remainingGrams: Float?,
    val consumedGrams: Float?,
    val toleranceGrams: Int,
    /** 0 = no spool; [com.filament.sense.data.ble.GattConstants.LEGACY_SPOOL_ID] = migrated from Arduino. */
    val spoolId: Long,
    val baselineTimestampMs: Long?,
    val env: EnvData?,
    val weightStable: Boolean,
    val duringPrint: Boolean,
    val wifiUp: Boolean,
    val printerLink: Boolean,
    val timeSynced: Boolean,
    val calibrated: Boolean,
    /** null = printer has not reported its filament sensor yet. */
    val filamentPresent: Boolean?,
    val pairingWindow: Boolean,
    val configIncomplete: Boolean,
    val spoolPlausible: Boolean,
    /** F8: the device has fresh data from the power station. */
    val powerLink: Boolean = false,
    /** F8: power outage confirmed, the station runs on battery. */
    val powerOnBattery: Boolean = false,
    val printerState: String,
    /** Stepped bed heating or reprint wait in progress on the device. */
    val printerBusy: Boolean,
    val deviceTimeMs: Long?,
    val uptimeSeconds: Long,
    val receivedAtMs: Long,
) {
    /** Gross weight at registration: current gross + filament used since then. */
    val baselineGrams: Float?
        get() = if (grossGrams != null && consumedGrams != null) grossGrams + consumedGrams else null
}
