package com.filament.sense.ui.events

import android.content.SharedPreferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.filament.sense.domain.model.DeviceEvent
import com.filament.sense.domain.repository.DeviceRepository
import com.filament.sense.domain.repository.SpoolRepository
import com.filament.sense.ui.screen.settings.PREF_NOTIFICATIONS_ENABLED
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/** A decision the user should make about something the device just reported. */
sealed interface DeviceDialog {
    data class SuspectNewSpool(val grossGrams: Int) : DeviceDialog
    data class SpoolFinished(val spoolId: Int, val name: String) : DeviceDialog
}

/** Activity-wide handling of contract v2 §5.3 events, whatever screen is open. */
@HiltViewModel
class DeviceEventsViewModel @Inject constructor(
    deviceRepository: DeviceRepository,
    private val spoolRepository: SpoolRepository,
    private val notifier: DeviceNotifier,
    private val prefs: SharedPreferences,
) : ViewModel() {

    private val _dialog = MutableStateFlow<DeviceDialog?>(null)
    val dialog: StateFlow<DeviceDialog?> = _dialog.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init {
        viewModelScope.launch {
            deviceRepository.events.collect { handle(it) }
        }
    }

    private suspend fun handle(event: DeviceEvent) {
        val notifyEnabled = prefs.getBoolean(PREF_NOTIFICATIONS_ENABLED, false)
        when (event) {
            is DeviceEvent.SpoolRemoved -> _message.value = "Котушку знято з ваг"
            is DeviceEvent.SpoolReturned -> _message.value = "Котушку повернуто на ваги"
            is DeviceEvent.SuspectNewSpool -> _dialog.value = DeviceDialog.SuspectNewSpool(event.grossGrams.toInt())
            is DeviceEvent.SpoolFinished -> {
                val id = event.spoolId.toInt()
                val name = spoolRepository.getSpoolById(id).first()?.name ?: "котушка"
                _dialog.value = DeviceDialog.SpoolFinished(id, name)
                if (notifyEnabled) notifier.notify(1, "Котушка закінчилась", "«$name»: датчик філаменту принтера більше не бачить прутка")
            }
            is DeviceEvent.Threshold -> {
                val text = "${if (event.critical) "Критично мало" else "Закінчується"} філамент: ${event.remainingGrams.toInt()} г"
                _message.value = text
                if (notifyEnabled) notifier.notify(2, "Мало філаменту", text)
            }
            is DeviceEvent.Humidity -> {
                val text = when (event.level) {
                    "crit" -> "Критична вологість у боксі: ${event.humidity.toInt()} %"
                    "warn" -> "Висока вологість у боксі: ${event.humidity.toInt()} % — перевір силікагель"
                    else -> "Вологість у боксі знову в нормі: ${event.humidity.toInt()} %"
                }
                _message.value = text
                if (notifyEnabled && event.level != "ok") notifier.notify(3, "Вологість у боксі", text)
            }
            is DeviceEvent.Print -> _message.value = when (event.type) {
                "started" -> "Друк розпочався: ${event.file}"
                "finished" -> "Друк завершився: ${event.file}"
                "paused" -> "Друк на паузі: ${event.file}"
                else -> "Друк зупинився: ${event.file}"
            }
            is DeviceEvent.ConfigChanged, is DeviceEvent.CalibRaw, is DeviceEvent.Other -> Unit
        }
    }

    fun clearMessage() { _message.value = null }
    fun dismissDialog() { _dialog.value = null }

    fun archive(spoolId: Int) {
        _dialog.value = null
        viewModelScope.launch { _message.value = spoolRepository.archiveSpool(spoolId).text }
    }
}
