package com.filament.sense.data.ble

import java.util.UUID

/**
 * BLE contract v2 (filament_sense/docs/shared/02_ble_contract_v2.md).
 * Base UUID 6ab7xxxx-cf0c-4a31-bff2-b42590dc21b7; v1 UUIDs are gone on purpose.
 */
object GattConstants {
    const val DEVICE_NAME = "FilamentSense"
    const val PROTOCOL_VERSION = 2

    private fun v2(short: Int): UUID = UUID.fromString("6ab7%04x-cf0c-4a31-bff2-b42590dc21b7".format(short))

    val SERVICE_UUID: UUID = v2(0x0001)
    /** Read + Notify (encrypted): 44-byte binary snapshot of all live data. */
    val STATE_UUID: UUID = v2(0x0010)
    /** Read + Notify (encrypted): printer telemetry JSON. */
    val PRINTER_UUID: UUID = v2(0x0011)
    /** Read + Notify (encrypted): 16-byte power station snapshot (F8, contract v2 §3a). */
    val POWER_UUID: UUID = v2(0x0012)
    /** Write with response (encrypted): JSON command with "seq". */
    val CMD_UUID: UUID = v2(0x0020)
    /** Notify: framed JSON — command responses and async events. */
    val EVT_UUID: UUID = v2(0x0021)
    /** Notify: history records (firmware F5). */
    val HISTORY_UUID: UUID = v2(0x0030)

    val DIS_SERVICE_UUID: UUID = UUID.fromString("0000180a-0000-1000-8000-00805f9b34fb")
    val DIS_FIRMWARE_REV_UUID: UUID = UUID.fromString("00002a26-0000-1000-8000-00805f9b34fb")
    val DIS_SOFTWARE_REV_UUID: UUID = UUID.fromString("00002a28-0000-1000-8000-00805f9b34fb")

    /** Spool id the firmware gives to the spool migrated from the Arduino build. */
    const val LEGACY_SPOOL_ID: Long = 0xFFFFFFFFL
}
