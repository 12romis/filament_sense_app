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
    val isPartlyUsed: Boolean = false,
    val startNetGrams: Int? = null,
    val isActive: Boolean = false,
    val deviceConnected: Boolean = false,
    val isSaving: Boolean = false,
    /** «Котушка вже стоїть на вагах?» is open (create screen, connected). */
    val askOnScale: Boolean = false,
)

/** Result of saving; [reviewSpoolId] set when the device flagged an implausible weight. */
data class SpoolSaveResult(val message: String, val reviewSpoolId: Int? = null)

@HiltViewModel
class SpoolCreateViewModel @Inject constructor(
    private val createSpool: CreateSpoolUseCase,
    deviceRepository: DeviceRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(SpoolFormUiState())
    val state: StateFlow<SpoolFormUiState> = _state.asStateFlow()

    /** Outcome text; the screen shows it and goes back. */
    private val _done = MutableSharedFlow<SpoolSaveResult>(extraBufferCapacity = 1)
    val done: SharedFlow<SpoolSaveResult> = _done.asSharedFlow()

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
    fun onPartlyUsedChange(value: Boolean) { _state.value = _state.value.copy(isPartlyUsed = value) }
    fun onStartNetChange(value: Int?) { _state.value = _state.value.copy(startNetGrams = value) }

    /** Save button: asks whether the spool is on the scale when the device is connected. */
    fun save() {
        val s = _state.value
        if (s.isSaving) return
        if (s.deviceConnected) _state.value = s.copy(askOnScale = true) else create(registerOnDevice = false)
    }

    fun answerOnScale(onScale: Boolean) {
        _state.value = _state.value.copy(askOnScale = false)
        create(registerOnDevice = onScale)
    }

    fun dismissOnScale() { _state.value = _state.value.copy(askOnScale = false) }

    private fun create(registerOnDevice: Boolean) {
        val s = _state.value
        _state.value = s.copy(isSaving = true)
        viewModelScope.launch {
            val created = createSpool(
                name = s.name,
                colorArgb = s.colorArgb,
                nominalWeight = s.nominalWeightGrams,
                coreWeight = if (s.isPartlyUsed) null else s.coreWeightGrams,
                startNet = if (s.isPartlyUsed) s.startNetGrams else null,
                registerOnDevice = registerOnDevice,
            )
            _state.value = _state.value.copy(isSaving = false)
            val outcome = created.outcome
            val review = (outcome as? com.filament.sense.domain.model.CommandOutcome.Success)?.needsReview == true
            _done.emit(SpoolSaveResult(outcome.text, if (review) created.id else null))
        }
    }
}
