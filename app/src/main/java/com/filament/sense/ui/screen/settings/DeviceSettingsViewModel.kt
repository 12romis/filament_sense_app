package com.filament.sense.ui.screen.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.filament.sense.domain.model.ConfigData
import com.filament.sense.domain.model.DeviceInfo
import com.filament.sense.domain.model.DeviceSnapshot
import com.filament.sense.domain.repository.DeviceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Editable copy of the device config; numbers stay text until saved. */
data class ConfigDraft(
    val wifiSsid: String = "",
    val wifiPass: String = "",
    val timezone: String = "",
    val telegramEnabled: Boolean = false,
    val telegramToken: String = "",
    val telegramChat: String = "",
    val bambuEnabled: Boolean = false,
    val bambuHost: String = "",
    val bambuSerial: String = "",
    val bambuCode: String = "",
    val warn: String = "",
    val crit: String = "",
    val humWarn: String = "",
    val humCrit: String = "",
    val bedStepC: String = "",
    val bedStepS: String = "",
    val reprintBed: String = "",
    val loadTemp: String = "",
) {
    companion object {
        fun from(c: ConfigData) = ConfigDraft(
            wifiSsid = c.wifiSsid,
            timezone = c.timezone,
            telegramEnabled = c.telegramEnabled,
            telegramChat = c.telegramChat,
            bambuEnabled = c.bambuEnabled,
            bambuHost = c.mqttHost,
            bambuSerial = c.bambuSerial,
            warn = c.warnGrams.toString(),
            crit = c.critGrams.toString(),
            humWarn = c.humWarnPct.toString(),
            humCrit = c.humCritPct.toString(),
            bedStepC = c.bedStepCelsius.toString(),
            bedStepS = c.bedStepSeconds.toString(),
            reprintBed = c.reprintBedCelsius.toString(),
            loadTemp = c.loadTempCelsius.toString(),
        )
    }
}

data class DeviceSettingsUiState(
    val config: ConfigData? = null,
    val draft: ConfigDraft = ConfigDraft(),
    val info: DeviceInfo? = null,
    val snapshot: DeviceSnapshot? = null,
    val isSaving: Boolean = false,
    val message: String? = null,
    val confirmReset: Boolean = false,
)

/** Timezone presets (POSIX TZ strings for newlib on the device). */
val TIMEZONE_PRESETS = listOf(
    "Київ" to "EET-2EEST,M3.5.0/3,M10.5.0/4",
    "Варшава / Берлін" to "CET-1CEST,M3.5.0,M10.5.0/3",
    "Лондон" to "GMT0BST,M3.5.0/1,M10.5.0",
    "UTC" to "UTC0",
)

@HiltViewModel
class DeviceSettingsViewModel @Inject constructor(
    private val deviceRepository: DeviceRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(DeviceSettingsUiState())
    val state: StateFlow<DeviceSettingsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            deviceRepository.config.collect { cfg ->
                val current = _state.value
                // First load (or after a save) replaces the draft; edits in progress are kept otherwise.
                val keepDraft = current.config != null && current.draft != ConfigDraft.from(current.config)
                _state.value = current.copy(
                    config = cfg,
                    draft = if (cfg != null && !keepDraft) ConfigDraft.from(cfg) else current.draft,
                )
            }
        }
        viewModelScope.launch { deviceRepository.info.collect { _state.value = _state.value.copy(info = it) } }
        viewModelScope.launch { deviceRepository.snapshot.collect { _state.value = _state.value.copy(snapshot = it) } }
        viewModelScope.launch { deviceRepository.refreshConfig() }
    }

    fun edit(transform: ConfigDraft.() -> ConfigDraft) {
        _state.value = _state.value.copy(draft = _state.value.draft.transform())
    }

    fun clearMessage() { _state.value = _state.value.copy(message = null) }

    fun save() {
        val original = _state.value.config ?: return
        val result = buildChanges(original, _state.value.draft)
        if (result.error != null) {
            _state.value = _state.value.copy(message = result.error)
            return
        }
        _state.value = _state.value.copy(isSaving = true)
        viewModelScope.launch {
            val outcome = deviceRepository.updateConfig(result.changes)
            _state.value = _state.value.copy(
                isSaving = false,
                message = outcome.text,
                // Secrets are write-only: clear the inputs once they reached the device.
                draft = if (outcome.isSuccess) _state.value.draft.copy(wifiPass = "", telegramToken = "", bambuCode = "")
                        else _state.value.draft,
            )
        }
    }

    fun askReset(show: Boolean) { _state.value = _state.value.copy(confirmReset = show) }

    fun resetConfig() {
        _state.value = _state.value.copy(confirmReset = false)
        viewModelScope.launch {
            _state.value = _state.value.copy(message = deviceRepository.factoryReset("config").text)
        }
    }
}

data class ConfigChanges(val changes: Map<String, Any>, val error: String? = null)

/** Only changed fields go to the device; secrets only when typed in. Pure, unit-tested. */
fun buildChanges(original: ConfigData, d: ConfigDraft): ConfigChanges {
    fun num(text: String, name: String, range: IntRange): Pair<Int?, String?> {
        val v = text.trim().toIntOrNull() ?: return null to "$name: введи число"
        return if (v in range) v to null else null to "$name: допустимо ${range.first}…${range.last}"
    }
    val checks = listOf(
        Triple("alerts.warn", num(d.warn, "Попередження", 0..5000), original.warnGrams),
        Triple("alerts.crit", num(d.crit, "Критичний поріг", 0..5000), original.critGrams),
        Triple("alerts.hum_warn", num(d.humWarn, "Вологість — попередження", 0..100), original.humWarnPct),
        Triple("alerts.hum_crit", num(d.humCrit, "Вологість — критично", 0..100), original.humCritPct),
        Triple("printer.bed_step_c", num(d.bedStepC, "Крок нагріву", 1..30), original.bedStepCelsius),
        Triple("printer.bed_step_s", num(d.bedStepS, "Пауза між кроками", 5..120), original.bedStepSeconds),
        Triple("printer.reprint_bed_c", num(d.reprintBed, "Стіл перед друком", 0..110), original.reprintBedCelsius),
        Triple("printer.load_temp_c", num(d.loadTemp, "Температура завантаження", 150..300), original.loadTempCelsius),
    )
    checks.firstOrNull { it.second.second != null }?.let { return ConfigChanges(emptyMap(), it.second.second) }
    val values = checks.associate { it.first to it.second.first!! }
    if (values.getValue("alerts.crit") >= values.getValue("alerts.warn")) {
        return ConfigChanges(emptyMap(), "Критичний поріг має бути меншим за попередження")
    }
    if (values.getValue("alerts.hum_crit") <= values.getValue("alerts.hum_warn")) {
        return ConfigChanges(emptyMap(), "Критична вологість має бути більшою за попередження")
    }

    val changes = linkedMapOf<String, Any>()
    checks.forEach { (key, parsed, old) -> if (parsed.first != old) changes[key] = parsed.first!! }
    fun str(key: String, new: String, old: String) { if (new.trim() != old) changes[key] = new.trim() }
    str("wifi.ssid", d.wifiSsid, original.wifiSsid)
    str("tz", d.timezone, original.timezone)
    str("telegram.chat", d.telegramChat, original.telegramChat)
    str("bambu.host", d.bambuHost, original.bambuHost())
    str("bambu.serial", d.bambuSerial, original.bambuSerial)
    if (d.telegramEnabled != original.telegramEnabled) changes["telegram.enabled"] = d.telegramEnabled
    if (d.bambuEnabled != original.bambuEnabled) changes["bambu.enabled"] = d.bambuEnabled
    if (d.wifiPass.isNotEmpty()) changes["wifi.pass"] = d.wifiPass
    if (d.telegramToken.isNotBlank()) changes["telegram.token"] = d.telegramToken.trim()
    if (d.bambuCode.isNotBlank()) changes["bambu.code"] = d.bambuCode.trim()
    if (d.timezone.isBlank()) return ConfigChanges(emptyMap(), "Часовий пояс не може бути порожнім")
    return ConfigChanges(changes)
}

private fun ConfigData.bambuHost() = mqttHost
