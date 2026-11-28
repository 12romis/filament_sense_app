package com.filament.sense.data.repository

import com.filament.sense.data.ble.BleDataParser
import com.filament.sense.data.ble.BleManager
import com.filament.sense.data.ble.BleResult
import com.filament.sense.domain.model.CommandOutcome
import com.filament.sense.domain.model.ConfigData
import com.filament.sense.domain.model.DeviceEvent
import com.filament.sense.domain.model.DeviceInfo
import com.filament.sense.domain.model.DeviceSnapshot
import com.filament.sense.domain.model.DeviceState
import com.filament.sense.domain.model.LinkIssue
import com.filament.sense.domain.repository.DeviceRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DeviceRepositoryImpl @Inject constructor(
    private val bleManager: BleManager,
) : DeviceRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val deviceState: StateFlow<DeviceState> = bleManager.deviceState
    override val deviceName: StateFlow<String> = bleManager.deviceName
    override val lastConnectedMac: String? get() = bleManager.lastConnectedMac
    override val wasManualDisconnect: Boolean get() = bleManager.wasManualDisconnect
    override val snapshot: StateFlow<DeviceSnapshot?> = bleManager.snapshot
    override val events: SharedFlow<DeviceEvent> = bleManager.events
    override val linkIssue: StateFlow<LinkIssue> = bleManager.linkIssue

    private val _config = MutableStateFlow<ConfigData?>(null)
    override val config: StateFlow<ConfigData?> = _config.asStateFlow()

    private val _info = MutableStateFlow<DeviceInfo?>(null)
    override val info: StateFlow<DeviceInfo?> = _info.asStateFlow()

    init {
        scope.launch {
            bleManager.deviceState.collect { state ->
                if (state == DeviceState.CONNECTED) {
                    refreshConfig()
                    (bleManager.command("get_info") as? BleResult.Ok)?.let { _info.value = BleDataParser.parseInfo(it.res) }
                }
            }
        }
        scope.launch {
            bleManager.events.collect { if (it is DeviceEvent.ConfigChanged) refreshConfig() }
        }
    }

    override suspend fun startScan() = bleManager.startScan()
    override fun stopScan() = bleManager.stopScan()
    override suspend fun connectToDevice(address: String) = bleManager.connectByAddress(address)
    override suspend fun disconnect() = bleManager.disconnect()
    override fun autoConnect() = bleManager.autoConnect()
    override fun cancelConnection() = bleManager.cancelConnection()

    override suspend fun refreshConfig() {
        (bleManager.command("get_config") as? BleResult.Ok)?.let { _config.value = BleDataParser.parseConfig(it.res) }
    }

    private suspend fun setConfig(patch: JSONObject, successMessage: String): CommandOutcome {
        val outcome = bleManager.command("set_config", JSONObject().put("patch", patch)).toOutcome(successMessage)
        if (outcome.isSuccess) refreshConfig()
        return outcome
    }

    override suspend fun setMqttHost(host: String): CommandOutcome =
        setConfig(JSONObject().put("bambu", JSONObject().put("host", host)), "Адресу принтера збережено")

    override suspend fun setAlertThresholds(warnGrams: Int, critGrams: Int): CommandOutcome =
        setConfig(
            JSONObject().put("alerts", JSONObject().put("warn", warnGrams).put("crit", critGrams)),
            "Пороги збережено на пристрої",
        )

    override suspend fun sendManualReport(): CommandOutcome =
        when (val r = bleManager.command("manual_report")) {
            is BleResult.Ok ->
                if (r.res.optBoolean("queued")) CommandOutcome.Success("Звіт поставлено в чергу Telegram")
                else CommandOutcome.Failure("telegram_off", "Telegram на пристрої вимкнено або не налаштовано")
            is BleResult.Error -> r.toOutcome("")
        }
}
