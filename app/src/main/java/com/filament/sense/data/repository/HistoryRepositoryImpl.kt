package com.filament.sense.data.repository

import android.util.Log
import com.filament.sense.data.ble.DeviceLink
import com.filament.sense.data.ble.BleResult
import com.filament.sense.data.ble.protocol.HistoryRecordDto
import com.filament.sense.data.local.dao.HistoryDao
import com.filament.sense.data.local.entity.HistoryEntity
import com.filament.sense.domain.model.DeviceState
import com.filament.sense.domain.model.Measurement
import com.filament.sense.domain.repository.HistoryRepository
import com.filament.sense.domain.repository.HistorySyncState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "HistoryRepository"
private const val BUCKET_8H_MS = 8L * 60 * 60 * 1000L
/** Page size: the device answers other commands between pages (contract v2 §4.4). */
const val HISTORY_PAGE = 500

@Singleton
class HistoryRepositoryImpl @Inject constructor(
    private val bleManager: DeviceLink,
    private val historyDao: HistoryDao,
) : HistoryRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _syncState = MutableStateFlow<HistorySyncState>(HistorySyncState.Idle)
    override val syncState: StateFlow<HistorySyncState> = _syncState.asStateFlow()

    init {
        scope.launch {
            bleManager.deviceState.collect { if (it == DeviceState.CONNECTED) sync() }
        }
    }

    override suspend fun sync() {
        if (_syncState.value is HistorySyncState.Syncing) return
        // Device timestamps are unique per record; +1 s skips the newest one we already have.
        val since = (historyDao.newestTimestamp() ?: 0L) / 1000L + 1
        val before = historyDao.count()
        var received = 0L
        _syncState.value = HistorySyncState.Syncing(0)
        var cursor = if (since <= 1) 0L else since
        var result: BleResult
        while (true) {
            var newest = 0L
            result = bleManager.syncHistory(cursor, HISTORY_PAGE) { batch ->
                historyDao.insertAll(batch.map(::toEntity))
                received += batch.size
                newest = maxOf(newest, batch.maxOf { it.timestampMs })
                _syncState.value = HistorySyncState.Syncing(received)
            }
            val page = (result as? BleResult.Ok)?.res?.optLong("count") ?: 0L
            if (result !is BleResult.Ok || page < HISTORY_PAGE || newest == 0L) break
            cursor = newest / 1000L + 1
        }
        _syncState.value = when (result) {
            is BleResult.Ok -> HistorySyncState.Done((historyDao.count() - before).toLong(), System.currentTimeMillis())
            is BleResult.Error -> HistorySyncState.Failed(errorText(result.code, result.message)).also {
                Log.w(TAG, "history sync failed: ${result.code} ${result.message}")
            }
        }
    }

    override fun spoolHistory(spoolId: Int, sinceMs: Long): Flow<List<Measurement>> =
        historyDao.forSpool(spoolId.toLong(), sinceMs).map { list -> list.mapNotNull { it.toMeasurement() } }

    override fun spoolHistoryBucketed(spoolId: Int, sinceMs: Long): Flow<List<Measurement>> =
        historyDao.forSpoolBucketed(spoolId.toLong(), sinceMs, BUCKET_8H_MS).map { buckets ->
            buckets.mapNotNull { b ->
                b.remainingGrams?.let { Measurement(b.spoolId.toInt(), it, null, null, b.timestamp) }
            }
        }

    override fun environment(sinceMs: Long): Flow<List<Measurement>> =
        historyDao.environment(sinceMs).map { list ->
            list.map { Measurement(it.spoolId.toInt(), it.remainingGrams ?: 0f, it.temperature, it.humidity, it.timestamp) }
        }

    private fun toEntity(r: HistoryRecordDto) = HistoryEntity(
        timestamp = r.timestampMs,
        spoolId = r.spoolId,
        grossGrams = r.grossGrams,
        remainingGrams = r.remainingGrams,
        temperature = r.temperature,
        humidity = r.humidity,
        pressure = r.pressure,
        flags = r.flags,
    )

    private fun HistoryEntity.toMeasurement(): Measurement? = remainingGrams?.let {
        Measurement(spoolId.toInt(), it, temperature, humidity, timestamp)
    }
}
