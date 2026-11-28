package com.filament.sense.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.filament.sense.data.local.entity.HistoryEntity
import kotlinx.coroutines.flow.Flow

/** Bucket average for long-range charts. */
data class HistoryBucket(
    val spoolId: Long,
    val remainingGrams: Float?,
    val timestamp: Long,
)

@Dao
interface HistoryDao {
    /** Already synced timestamps are ignored. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(records: List<HistoryEntity>)

    @Query("SELECT MAX(timestamp) FROM device_history")
    suspend fun newestTimestamp(): Long?

    @Query("SELECT COUNT(*) FROM device_history")
    suspend fun count(): Int

    @Query("SELECT * FROM device_history WHERE spoolId = :spoolId AND timestamp >= :sinceMs ORDER BY timestamp ASC")
    fun forSpool(spoolId: Long, sinceMs: Long): Flow<List<HistoryEntity>>

    @Query(
        """SELECT spoolId,
                  CAST(AVG(remainingGrams) AS REAL)   AS remainingGrams,
                  CAST(AVG(timestamp)      AS INTEGER) AS timestamp
           FROM device_history
           WHERE spoolId = :spoolId AND timestamp >= :sinceMs AND remainingGrams IS NOT NULL
           GROUP BY (timestamp / :bucketMs)
           ORDER BY (timestamp / :bucketMs) ASC"""
    )
    fun forSpoolBucketed(spoolId: Long, sinceMs: Long, bucketMs: Long): Flow<List<HistoryBucket>>

    /** Storage conditions regardless of the spool. */
    @Query("SELECT * FROM device_history WHERE timestamp >= :sinceMs AND temperature IS NOT NULL ORDER BY timestamp ASC")
    fun environment(sinceMs: Long): Flow<List<HistoryEntity>>
}
