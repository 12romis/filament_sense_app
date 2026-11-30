package com.filament.sense.data.repository

import com.filament.sense.data.ble.BleResult
import com.filament.sense.data.ble.protocol.HistoryRecordDto
import com.filament.sense.data.local.dao.HistoryBucket
import com.filament.sense.data.local.dao.HistoryDao
import com.filament.sense.data.local.dao.PowerHistoryDao
import com.filament.sense.data.local.entity.PowerHistoryEntity
import com.filament.sense.data.local.entity.HistoryEntity
import com.filament.sense.domain.repository.HistorySyncState
import com.filament.sense.fakes.FakeDeviceLink
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryRepositoryTest {

    private class FakePowerHistoryDao : PowerHistoryDao {
        val rows = mutableListOf<PowerHistoryEntity>()
        override suspend fun insertAll(records: List<PowerHistoryEntity>) { rows += records }
        override suspend fun newestTimestamp(): Long? = rows.maxOfOrNull { it.timestamp }
        override fun since(sinceMs: Long) = kotlinx.coroutines.flow.flowOf(rows.filter { it.timestamp >= sinceMs })
    }

    private class FakeHistoryDao : HistoryDao {
        val rows = MutableStateFlow<Map<Long, HistoryEntity>>(emptyMap())
        override suspend fun insertAll(records: List<HistoryEntity>) {
            rows.value = rows.value + records.filter { it.timestamp !in rows.value }.associateBy { it.timestamp }
        }
        override suspend fun newestTimestamp(): Long? = rows.value.keys.maxOrNull()
        override suspend fun count(): Int = rows.value.size
        override fun forSpool(spoolId: Long, sinceMs: Long): Flow<List<HistoryEntity>> =
            rows.map { m -> m.values.filter { it.spoolId == spoolId && it.timestamp >= sinceMs }.sortedBy { it.timestamp } }
        override fun forSpoolBucketed(spoolId: Long, sinceMs: Long, bucketMs: Long): Flow<List<HistoryBucket>> =
            rows.map { emptyList() }
        override fun environment(sinceMs: Long): Flow<List<HistoryEntity>> =
            rows.map { m -> m.values.filter { it.temperature != null }.sortedBy { it.timestamp } }
    }

    private fun rec(sec: Long, temp: Float? = 22f) = HistoryRecordDto(sec * 1000, 3, 1000f, 800f, temp, temp?.let { 40f }, null, 0)

    @Test
    fun firstSyncAsksForEverythingAndCountsNewRows() = runTest {
        val link = FakeDeviceLink()
        val dao = FakeHistoryDao()
        link.historyBatches = listOf(listOf(rec(100), rec(400), rec(700, temp = null)))
        val repo = HistoryRepositoryImpl(link, dao, FakePowerHistoryDao())
        repo.sync()
        assertEquals(listOf(0L), link.historySince)  // short page = done
        assertEquals(HistorySyncState.Done::class, repo.syncState.value::class)
        assertEquals(3L, (repo.syncState.value as HistorySyncState.Done).newRecords)
    }

    @Test
    fun nextSyncStartsAfterNewestStoredRecordAndDeduplicates() = runTest {
        val link = FakeDeviceLink()
        val dao = FakeHistoryDao()
        dao.insertAll(listOf(HistoryEntity(1_795_000_000_000, 3, null, 800f, null, null, null, 0)))
        link.historyBatches = listOf(listOf(rec(1_795_000_000), rec(1_795_000_300)))  // first one already stored
        val repo = HistoryRepositoryImpl(link, dao, FakePowerHistoryDao())
        repo.sync()
        assertEquals(listOf(1_795_000_001L), link.historySince)
        assertEquals(1L, (repo.syncState.value as HistorySyncState.Done).newRecords)
        assertEquals(2, dao.count())
    }

    @Test
    fun failureIsReportedInUkrainian() = runTest {
        val link = FakeDeviceLink()
        link.historyResult = BleResult.Error("timeout", "x")
        val repo = HistoryRepositoryImpl(link, FakeHistoryDao(), FakePowerHistoryDao())
        repo.sync()
        val state = repo.syncState.value
        assertTrue(state is HistorySyncState.Failed && state.message.contains("не відповів"))
    }

    @Test
    fun fullPagesContinueFromTheNewestRecord() = runTest {
        val link = FakeDeviceLink()
        val dao = FakeHistoryDao()
        val firstPage = (1..HISTORY_PAGE).map { rec(it.toLong() * 300) }
        link.historyBatches = listOf(firstPage, listOf(rec(HISTORY_PAGE * 300L + 300)))
        val repo = HistoryRepositoryImpl(link, dao, FakePowerHistoryDao())
        repo.sync()
        assertEquals(listOf(0L, HISTORY_PAGE * 300L + 1), link.historySince)
        assertEquals((HISTORY_PAGE + 1).toLong(), (repo.syncState.value as HistorySyncState.Done).newRecords)
    }
}
