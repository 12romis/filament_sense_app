package com.filament.sense.domain.repository

import com.filament.sense.domain.model.CommandOutcome
import com.filament.sense.domain.model.ConfigData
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
    val events: SharedFlow<DeviceEvent>
    val linkIssue: StateFlow<LinkIssue>
    /** Device settings (get_config), refreshed on connect and on config_changed. */
    val config: StateFlow<ConfigData?>
    val info: StateFlow<DeviceInfo?>

    suspend fun startScan()
    fun stopScan()
    suspend fun connectToDevice(address: String)
    suspend fun disconnect()
    /** Пряме підключення до останнього відомого MAC без сканування. */
    fun autoConnect()
    /** Скасовує поточну спробу підключення (timeout-скасування, не ручне відключення). */
    fun cancelConnection()

    suspend fun refreshConfig()
    suspend fun setMqttHost(host: String): CommandOutcome
    suspend fun setAlertThresholds(warnGrams: Int, critGrams: Int): CommandOutcome
    suspend fun sendManualReport(): CommandOutcome
}
