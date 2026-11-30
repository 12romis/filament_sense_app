package com.filament.sense.domain.repository

import com.filament.sense.domain.model.Measurement
import com.filament.sense.domain.model.PowerStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

sealed interface HistorySyncState {
    data object Idle : HistorySyncState
    data class Syncing(val received: Long) : HistorySyncState
    data class Done(val newRecords: Long, val atMs: Long) : HistorySyncState
    data class Failed(val message: String) : HistorySyncState
}

/** Device history journal mirrored in Room (contract v2 §7, A4). */
interface HistoryRepository {
    val syncState: StateFlow<HistorySyncState>

    /** Pulls everything newer than the last stored record; runs automatically on connect. */
    suspend fun sync()

    fun spoolHistory(spoolId: Int, sinceMs: Long = 0L): Flow<List<Measurement>>
    /** 8-hour bucket averages of the remaining weight. */
    fun spoolHistoryBucketed(spoolId: Int, sinceMs: Long): Flow<List<Measurement>>
    /** Temperature / humidity in the box, independent of spools. */
    fun environment(sinceMs: Long): Flow<List<Measurement>>
    /** F8: power station history (charge, grid, load), oldest first. */
    fun powerHistory(sinceMs: Long): Flow<List<PowerStatus>>
}
