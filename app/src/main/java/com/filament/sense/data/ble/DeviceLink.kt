package com.filament.sense.data.ble

import com.filament.sense.data.ble.protocol.HistoryRecordDto
import com.filament.sense.domain.model.DeviceEvent
import com.filament.sense.domain.model.DeviceSnapshot
import com.filament.sense.domain.model.DeviceState
import com.filament.sense.domain.model.LinkIssue
import com.filament.sense.domain.model.PowerStatus
import com.filament.sense.domain.model.PrinterStatus
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/**
 * Contract v2 session as the repositories see it. [BleManager] is the real implementation;
 * tests use a fake, so repository logic runs without Bluetooth.
 */
interface DeviceLink {
    val deviceState: StateFlow<DeviceState>
    val snapshot: StateFlow<DeviceSnapshot?>
    val printerStatus: StateFlow<PrinterStatus?>
    /** F8: power station snapshot (POWER characteristic); null until the first read. */
    val powerStatus: StateFlow<PowerStatus?>
    val events: SharedFlow<DeviceEvent>
    val linkIssue: StateFlow<LinkIssue>

    /** Never throws: transport problems come back as [BleResult.Error]. */
    suspend fun command(cmd: String, args: JSONObject = JSONObject(), timeoutMs: Long = 5_000): BleResult

    /**
     * One history_sync page: records with ts >= [sinceSeconds], at most [limit]. The result's
     * res has "count" = records received; fewer than [limit] means the device has no more.
     */
    suspend fun syncHistory(
        sinceSeconds: Long,
        limit: Int,
        kind: String? = null,
        onBatch: suspend (List<HistoryRecordDto>) -> Unit,
    ): BleResult
}

/** Connection control used by [com.filament.sense.data.connection.ConnectionManager]. */
interface DeviceConnector {
    val deviceState: StateFlow<DeviceState>
    val lastConnectedMac: String?
    /** true after the user disconnected on purpose: no automatic reconnects until they ask. */
    val wasManualDisconnect: Boolean
    /** Pairing rejected / wrong firmware: retrying automatically would only spam pairing requests. */
    val linkIssue: StateFlow<LinkIssue>
    /** A pairing is in progress: the system "Pair" dialog may be waiting for the user. */
    val isBonding: Boolean get() = false

    fun connectByAddress(address: String)
    /** Drops the link or a pending attempt without marking it as the user's choice. */
    fun cancelConnection()
    /** User's choice: stays disconnected until [connectByAddress] is called again. */
    fun disconnect()
}
