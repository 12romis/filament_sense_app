package com.filament.sense.data.repository

import com.filament.sense.data.ble.BleDataParser
import com.filament.sense.data.ble.BleManager
import com.filament.sense.data.ble.BleResult
import com.filament.sense.data.connection.ConnectionManager
import com.filament.sense.domain.model.BluettiStatus
import com.filament.sense.domain.model.PowerStatus
import com.filament.sense.domain.model.CalibrationInfo
import com.filament.sense.domain.model.CommandOutcome
import com.filament.sense.domain.model.ConfigData
import com.filament.sense.domain.model.ConnectionPhase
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
    private val connectionManager: ConnectionManager,
) : DeviceRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val deviceState: StateFlow<DeviceState> = bleManager.deviceState
    override val deviceName: StateFlow<String> = bleManager.deviceName
    override val lastConnectedMac: String? get() = bleManager.lastConnectedMac
    override val wasManualDisconnect: Boolean get() = bleManager.wasManualDisconnect
    override val snapshot: StateFlow<DeviceSnapshot?> = bleManager.snapshot
    override val powerStatus: StateFlow<PowerStatus?> = bleManager.powerStatus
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

    override val connectionPhase: StateFlow<ConnectionPhase> = connectionManager.phase
    override fun retryConnection() = connectionManager.retry()
    override fun disconnectByUser() = connectionManager.disconnectByUser()

    override suspend fun startScan() = bleManager.startScan()
    override fun stopScan() = bleManager.stopScan()
    override suspend fun connectToDevice(address: String) = bleManager.connectByAddress(address)
    override suspend fun disconnect() = bleManager.disconnect()
    override fun autoConnect() = bleManager.autoConnect()
    override fun cancelConnection() = bleManager.cancelConnection()

    override suspend fun refreshConfig() {
        (bleManager.command("get_config") as? BleResult.Ok)?.let { _config.value = BleDataParser.parseConfig(it.res) }
    }

    override suspend fun updateConfig(changes: Map<String, Any>, successMessage: String): CommandOutcome {
        if (changes.isEmpty()) return CommandOutcome.Success("Змін немає")
        val patch = BleDataParser.buildPatch(changes)
        val r = bleManager.command("set_config", JSONObject().put("patch", patch))
        if (r is BleResult.Ok) refreshConfig()
        val restarted = (r as? BleResult.Ok)?.res?.optJSONArray("restart")
            ?.let { arr -> (0 until arr.length()).map { arr.optString(it) } }.orEmpty()
        val suffix = if (restarted.isEmpty()) "" else " (перезапущено: ${restarted.joinToString()})"
        return r.toOutcome(successMessage + suffix)
    }

    override suspend fun setMqttHost(host: String): CommandOutcome =
        updateConfig(mapOf("bambu.host" to host), "Адресу принтера збережено")

    override suspend fun setAlertThresholds(warnGrams: Int, critGrams: Int): CommandOutcome =
        updateConfig(mapOf("alerts.warn" to warnGrams, "alerts.crit" to critGrams), "Пороги збережено на пристрої")

    override suspend fun bluettiStatus(forget: Boolean): BluettiStatus? {
        val args = if (forget) JSONObject().put("forget", true) else JSONObject()
        val res = (bleManager.command("bluetti_status", args) as? BleResult.Ok)?.res ?: return null
        return BluettiStatus(
            enabled = res.optBoolean("enabled"),
            found = res.optBoolean("found"),
            name = res.optString("name"),
            polls = res.optLong("polls"),
            failures = res.optLong("failures"),
            lastError = res.optString("last_error"),
            lastPollMs = res.optLong("poll_ms"),
            fresh = res.optBoolean("fresh"),
        )
    }

    override suspend fun calibrationInfo(): CalibrationInfo? =
        (bleManager.command("calib_get") as? BleResult.Ok)?.let { BleDataParser.parseCalibration(it.res) }

    override suspend fun calibrateZero(): CommandOutcome =
        bleManager.command("calib_zero", timeoutMs = 20_000).toOutcome("Нуль збережено")

    override suspend fun calibrateKnown(grams: Float): CommandOutcome {
        val r = bleManager.command("calib_known", JSONObject().put("grams", grams.toDouble()), 20_000)
        val check = (r as? BleResult.Ok)?.res?.optDouble("check_g") ?: 0.0
        return r.toOutcome("Калібрування збережено: ваги показують %.1f г".format(check))
    }

    override suspend fun setCalibrationStream(on: Boolean): CommandOutcome =
        bleManager.command("calib_stream", JSONObject().put("on", on)).toOutcome("")

    override suspend fun factoryReset(scope: String): CommandOutcome {
        val r = bleManager.command("factory_reset", JSONObject().put("scope", scope))
        if (r is BleResult.Ok && scope != "all") refreshConfig()
        return r.toOutcome(if (scope == "all") "Пристрій скинуто і перезавантажується" else "Скинуто: $scope")
    }

    override suspend fun sendManualReport(): CommandOutcome =
        when (val r = bleManager.command("manual_report")) {
            is BleResult.Ok ->
                if (r.res.optBoolean("queued")) CommandOutcome.Success("Звіт поставлено в чергу Telegram")
                else CommandOutcome.Failure("telegram_off", "Telegram на пристрої вимкнено або не налаштовано")
            is BleResult.Error -> r.toOutcome("")
        }
}
