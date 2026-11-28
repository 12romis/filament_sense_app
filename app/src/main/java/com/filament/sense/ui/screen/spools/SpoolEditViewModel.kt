package com.filament.sense.ui.screen.spools

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.filament.sense.domain.usecase.DeleteSpoolUseCase
import com.filament.sense.domain.usecase.GetSpoolsUseCase
import com.filament.sense.domain.usecase.UpdateSpoolConfigUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SpoolEditViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val getSpools: GetSpoolsUseCase,
    private val updateSpoolConfig: UpdateSpoolConfigUseCase,
    private val deleteSpool: DeleteSpoolUseCase,
) : ViewModel() {

    private val id: Int = checkNotNull(savedStateHandle["id"])

    private val _state = MutableStateFlow(SpoolFormUiState())
    val state: StateFlow<SpoolFormUiState> = _state.asStateFlow()

    /** Outcome text; the screen shows it and goes back. */
    private val _navigateBack = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val navigateBack: SharedFlow<String> = _navigateBack.asSharedFlow()

    /** Outcome text after deletion; the screen returns to the spool list. */
    private val _deleted = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val deleted: SharedFlow<String> = _deleted.asSharedFlow()

    init {
        viewModelScope.launch {
            val spool = getSpools().first().find { it.id == id } ?: return@launch
            _state.value = SpoolFormUiState(
                name = spool.name,
                colorArgb = spool.colorArgb,
                nominalWeightGrams = spool.nominalWeightGrams,
                coreWeightGrams = spool.coreWeightGrams,
                isPartlyUsed = spool.startNetGrams != null,
                startNetGrams = spool.startNetGrams,
                isActive = spool.isActive,
            )
        }
    }

    fun onNameChange(value: String) { _state.value = _state.value.copy(name = value) }
    fun onColorChange(argb: Int) { _state.value = _state.value.copy(colorArgb = argb) }
    fun onNominalWeightChange(value: Int) { _state.value = _state.value.copy(nominalWeightGrams = value) }
    fun onCoreWeightChange(value: Int?) { _state.value = _state.value.copy(coreWeightGrams = value) }
    fun onPartlyUsedChange(value: Boolean) { _state.value = _state.value.copy(isPartlyUsed = value) }
    fun onStartNetChange(value: Int?) { _state.value = _state.value.copy(startNetGrams = value) }

    fun save() {
        val s = _state.value
        if (s.isSaving) return
        _state.value = s.copy(isSaving = true)
        viewModelScope.launch {
            val outcome = updateSpoolConfig(
                id = id,
                name = s.name,
                colorArgb = s.colorArgb,
                nominalWeight = s.nominalWeightGrams,
                coreWeight = if (s.isPartlyUsed) null else s.coreWeightGrams,
                startNet = if (s.isPartlyUsed) s.startNetGrams else null,
            )
            _state.value = _state.value.copy(isSaving = false)
            _navigateBack.emit(outcome.text)
        }
    }

    fun delete() {
        viewModelScope.launch { _deleted.emit(deleteSpool(id).text) }
    }
}
