package com.filament.sense.domain.repository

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
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

interface DeviceRepository {
    val deviceState: StateFlow<DeviceState>
    val deviceName: StateFlow<String>
    val lastConnectedMac: String?
    /** true якщо останнє відключення було ініційоване користувачем */
    val wasManualDisconnect: Boolean

    /** Latest STATE packet; null without a connection. */
    val snapshot: StateFlow<DeviceSnapshot?>
    /** F8: power station snapshot from the device; null until the first POWER packet. */
    val powerStatus: StateFlow<PowerStatus?>
    val events: SharedFlow<DeviceEvent>
    val linkIssue: StateFlow<LinkIssue>
    /** Device settings (get_config), refreshed on connect and on config_changed. */
    val config: StateFlow<ConfigData?>
    val info: StateFlow<DeviceInfo?>

    /** What the automatic connection is doing (foreground connect, retries, background pause). */
    val connectionPhase: StateFlow<ConnectionPhase>
    /** "Connect" button: tries again right now, forgetting earlier failures. */
    fun retryConnection()
    /** User disconnects on purpose: no automatic reconnects until [retryConnection]. */
    fun disconnectByUser()

    suspend fun startScan()
    fun stopScan()
    suspend fun connectToDevice(address: String)
    suspend fun disconnect()
    /** Пряме підключення до останнього відомого MAC без сканування. */
    fun autoConnect()
    /** Скасовує поточну спробу підключення (timeout-скасування, не ручне відключення). */
    fun cancelConnection()

    suspend fun refreshConfig()
    /**
     * Applies dotted-key changes ("wifi.ssid" → "home", "alerts.warn" → 250) in one set_config.
     * Secrets ("wifi.pass", "telegram.token", "bambu.code") are write-only.
     */
    suspend fun updateConfig(changes: Map<String, Any>, successMessage: String = "Налаштування збережено"): CommandOutcome
    suspend fun setMqttHost(host: String): CommandOutcome
    suspend fun setAlertThresholds(warnGrams: Int, critGrams: Int): CommandOutcome
    suspend fun sendManualReport(): CommandOutcome

    suspend fun calibrationInfo(): CalibrationInfo?
    /** F8: bluetti_status; [forget] makes the device search for the station again. */
    suspend fun bluettiStatus(forget: Boolean = false): BluettiStatus?
    /** Empty platform → zero offset. */
    suspend fun calibrateZero(): CommandOutcome
    /** Known weight on the platform → units per gram; the message carries the check reading. */
    suspend fun calibrateKnown(grams: Float): CommandOutcome
    /** 5 Hz CalibRaw events for up to 2 minutes. */
    suspend fun setCalibrationStream(on: Boolean): CommandOutcome
    /** scope: config | spool | calib | history | all (all also removes bonds and reboots). */
    suspend fun factoryReset(scope: String): CommandOutcome
}
