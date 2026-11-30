package com.filament.sense.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.filament.sense.data.local.entity.PowerHistoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PowerHistoryDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(records: List<PowerHistoryEntity>)

    @Query("SELECT MAX(timestamp) FROM power_history")
    suspend fun newestTimestamp(): Long?

    @Query("SELECT * FROM power_history WHERE timestamp >= :sinceMs ORDER BY timestamp ASC")
    fun since(sinceMs: Long): Flow<List<PowerHistoryEntity>>
}
