package com.filament.sense.ui.screen.spools

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.filament.sense.domain.model.DeviceState
import com.filament.sense.domain.repository.DeviceRepository
import com.filament.sense.domain.usecase.CreateSpoolUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SpoolFormUiState(
    val name: String = "",
    val colorArgb: Int = Color.White.toArgb(),
    val nominalWeightGrams: Int = 1000,
    val coreWeightGrams: Int? = null,
    val isActive: Boolean = false,
    val registerOnDevice: Boolean = true,
    val deviceConnected: Boolean = false,
    val isSaving: Boolean = false,
)

@HiltViewModel
class SpoolCreateViewModel @Inject constructor(
    private val createSpool: CreateSpoolUseCase,
    deviceRepository: DeviceRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(SpoolFormUiState())
    val state: StateFlow<SpoolFormUiState> = _state.asStateFlow()

    /** Outcome text; the screen shows it and goes back. */
    private val _done = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val done: SharedFlow<String> = _done.asSharedFlow()

    init {
        viewModelScope.launch {
            deviceRepository.deviceState.collect { s ->
                _state.value = _state.value.copy(deviceConnected = s == DeviceState.CONNECTED)
            }
        }
    }

    fun onNameChange(value: String) { _state.value = _state.value.copy(name = value) }
    fun onColorChange(argb: Int) { _state.value = _state.value.copy(colorArgb = argb) }
    fun onNominalWeightChange(value: Int) { _state.value = _state.value.copy(nominalWeightGrams = value) }
    fun onCoreWeightChange(value: Int?) { _state.value = _state.value.copy(coreWeightGrams = value) }
    fun onRegisterOnDeviceChange(value: Boolean) { _state.value = _state.value.copy(registerOnDevice = value) }

    fun save() {
        val s = _state.value
        if (s.isSaving) return
        _state.value = s.copy(isSaving = true)
        viewModelScope.launch {
            val outcome = createSpool(
                name = s.name,
                colorArgb = s.colorArgb,
                nominalWeight = s.nominalWeightGrams,
                coreWeight = s.coreWeightGrams,
                registerOnDevice = s.registerOnDevice && s.deviceConnected,
            )
            _state.value = _state.value.copy(isSaving = false)
            _done.emit(outcome.text)
        }
    }
}
