package com.filament.sense.fakes

import com.filament.sense.data.ble.BleResult
import com.filament.sense.data.ble.DeviceConnector
import com.filament.sense.data.ble.DeviceLink
import com.filament.sense.data.ble.protocol.HistoryRecordDto
import com.filament.sense.domain.model.DeviceEvent
import com.filament.sense.domain.model.DeviceSnapshot
import com.filament.sense.domain.model.DeviceState
import com.filament.sense.domain.model.LinkIssue
import com.filament.sense.domain.model.PowerStatus
import com.filament.sense.domain.model.PrinterStatus
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject

/** Scriptable connector: each connect attempt ends with the next queued state. */
class FakeDeviceConnector(var mac: String? = "AA:BB:CC:DD:EE:FF") : DeviceConnector {
    override val deviceState = MutableStateFlow(DeviceState.DISCONNECTED)
    override val lastConnectedMac: String? get() = mac
    override var wasManualDisconnect: Boolean = false
    override val linkIssue = MutableStateFlow(LinkIssue.NONE)

    /** Result of the next attempts; CONNECTING = never answers (attempt times out). */
    val outcomes = ArrayDeque<DeviceState>()
    var connectCalls = 0
    var cancelCalls = 0

    override fun connectByAddress(address: String) {
        connectCalls++
        wasManualDisconnect = false
        deviceState.value = DeviceState.CONNECTING
        deviceState.value = outcomes.removeFirstOrNull() ?: DeviceState.CONNECTED
    }

    override fun cancelConnection() {
        cancelCalls++
        if (deviceState.value != DeviceState.SCANNING) deviceState.value = DeviceState.DISCONNECTED
    }

    override fun disconnect() {
        wasManualDisconnect = true
        deviceState.value = DeviceState.DISCONNECTED
    }
}

/** Contract v2 session without Bluetooth: canned command answers and history batches. */
class FakeDeviceLink : DeviceLink {
    override val deviceState = MutableStateFlow(DeviceState.DISCONNECTED)
    override val snapshot = MutableStateFlow<DeviceSnapshot?>(null)
    override val printerStatus = MutableStateFlow<PrinterStatus?>(null)
    override val powerStatus = MutableStateFlow<PowerStatus?>(null)
    override val events = MutableSharedFlow<DeviceEvent>(extraBufferCapacity = 16)
    override val linkIssue = MutableStateFlow(LinkIssue.NONE)

    val commands = mutableListOf<Pair<String, JSONObject>>()
    var answer: (String, JSONObject) -> BleResult = { _, _ -> BleResult.Ok(JSONObject()) }

    var historyBatches: List<List<HistoryRecordDto>> = emptyList()
    var historyResult: BleResult = BleResult.Ok(JSONObject())
    val historySince = mutableListOf<Long>()

    override suspend fun command(cmd: String, args: JSONObject, timeoutMs: Long): BleResult {
        commands += cmd to args
        return answer(cmd, args)
    }

    /** Every call returns the next page of [historyBatches] (one list = one page). */
    val historyKinds = mutableListOf<String?>()

    override suspend fun syncHistory(sinceSeconds: Long, limit: Int, kind: String?, onBatch: suspend (List<HistoryRecordDto>) -> Unit): BleResult {
        historyKinds += kind
        if (kind == "power") return BleResult.Ok(JSONObject().put("count", 0))
        historySince += sinceSeconds
        val page = historyBatches.getOrNull(historySince.size - 1) ?: emptyList()
        if (page.isNotEmpty()) onBatch(page)
        val r = historyResult
        return if (r is BleResult.Ok) BleResult.Ok(JSONObject().put("count", page.size)) else r
    }
}
