package com.filament.sense.ui.screen.environment

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.filament.sense.domain.model.EnvData
import com.filament.sense.domain.model.Measurement
import com.filament.sense.domain.repository.HistoryRepository
import com.filament.sense.domain.repository.HistorySyncState
import com.filament.sense.domain.repository.SpoolRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

private const val ENV_WINDOW_MS = 30L * 24 * 60 * 60 * 1000L

@HiltViewModel
class EnvironmentViewModel @Inject constructor(
    spoolRepository: SpoolRepository,
    historyRepository: HistoryRepository,
) : ViewModel() {

    val env: StateFlow<EnvData?> = spoolRepository.envData

    /** Device journal, independent of spools: last 30 days. */
    val history: StateFlow<List<Measurement>> =
        historyRepository.environment(System.currentTimeMillis() - ENV_WINDOW_MS)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val syncState: StateFlow<HistorySyncState> = historyRepository.syncState
}
