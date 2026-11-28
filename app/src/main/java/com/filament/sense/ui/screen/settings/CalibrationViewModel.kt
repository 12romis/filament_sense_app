package com.filament.sense.ui.screen.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.filament.sense.domain.model.CalibrationInfo
import com.filament.sense.domain.model.DeviceEvent
import com.filament.sense.domain.repository.DeviceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class CalibrationStep { ZERO, KNOWN, DONE }

data class CalibrationUiState(
    val step: CalibrationStep = CalibrationStep.ZERO,
    val info: CalibrationInfo? = null,
    val raw: Long? = null,
    val grams: Float? = null,
    val stable: Boolean = false,
    val knownGrams: String = "",
    val busy: Boolean = false,
    val message: String? = null,
    val result: String? = null,
)

/** Two-step wizard: zero the empty platform, then a known weight (contract v2 §4.3). */
@HiltViewModel
class CalibrationViewModel @Inject constructor(
    private val deviceRepository: DeviceRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(CalibrationUiState())
    val state: StateFlow<CalibrationUiState> = _state.asStateFlow()

    private var streamKeeper: Job? = null

    init {
        viewModelScope.launch {
            deviceRepository.events.collect { e ->
                if (e is DeviceEvent.CalibRaw) {
                    _state.value = _state.value.copy(raw = e.raw, grams = e.grams, stable = e.stable)
                }
            }
        }
        viewModelScope.launch { _state.value = _state.value.copy(info = deviceRepository.calibrationInfo()) }
        // The device stops streaming after 2 minutes; renew while the wizard is open.
        streamKeeper = viewModelScope.launch {
            while (true) {
                deviceRepository.setCalibrationStream(true)
                delay(100_000)
            }
        }
    }

    fun onKnownChange(v: String) {
        _state.value = _state.value.copy(knownGrams = v.filter { it.isDigit() || it == '.' || it == ',' })
    }

    fun clearMessage() { _state.value = _state.value.copy(message = null) }

    fun zero() = runStep {
        val outcome = deviceRepository.calibrateZero()
        _state.value = _state.value.copy(
            message = outcome.text,
            step = if (outcome.isSuccess) CalibrationStep.KNOWN else _state.value.step,
        )
    }

    fun skipZero() { _state.value = _state.value.copy(step = CalibrationStep.KNOWN) }

    fun known() {
        val grams = _state.value.knownGrams.replace(',', '.').toFloatOrNull()
        if (grams == null || grams <= 0f) {
            _state.value = _state.value.copy(message = "Введи вагу еталона в грамах")
            return
        }
        runStep {
            val outcome = deviceRepository.calibrateKnown(grams)
            _state.value = if (outcome.isSuccess) {
                _state.value.copy(step = CalibrationStep.DONE, result = outcome.text, info = deviceRepository.calibrationInfo())
            } else {
                _state.value.copy(message = outcome.text)
            }
        }
    }

    private fun runStep(block: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.value = _state.value.copy(busy = true)
        viewModelScope.launch {
            block()
            _state.value = _state.value.copy(busy = false)
        }
    }

    /** Leaving the wizard: stop the 5 Hz stream now (the device would stop it after 2 min anyway). */
    fun stopStream() {
        streamKeeper?.cancel()
        viewModelScope.launch { deviceRepository.setCalibrationStream(false) }
    }
}
