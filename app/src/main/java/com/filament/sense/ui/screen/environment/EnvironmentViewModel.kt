package com.filament.sense.ui.screen.environment

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.filament.sense.domain.model.EnvData
import com.filament.sense.domain.model.Measurement
import com.filament.sense.domain.repository.SpoolRepository
import com.filament.sense.domain.usecase.GetMeasurementsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class EnvironmentViewModel @Inject constructor(
    spoolRepository: SpoolRepository,
    getMeasurements: GetMeasurementsUseCase,
) : ViewModel() {

    val env: StateFlow<EnvData?> = spoolRepository.envData

    /** Until the device history sync (A4/F5) the charts use the active spool's 5-minute samples. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val history: StateFlow<List<Measurement>> = spoolRepository.spools
        .map { list -> list.firstOrNull { it.isActive }?.id }
        .distinctUntilChanged()
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else getMeasurements(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}
