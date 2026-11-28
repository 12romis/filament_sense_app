package com.filament.sense.domain.usecase

import com.filament.sense.domain.model.Measurement
import com.filament.sense.domain.repository.HistoryRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GetMeasurementsUseCase @Inject constructor(
    private val historyRepository: HistoryRepository,
) {
    /** Device history records of [spoolId] (synced from FilamentSense). */
    operator fun invoke(spoolId: Int): Flow<List<Measurement>> = historyRepository.spoolHistory(spoolId)
}
