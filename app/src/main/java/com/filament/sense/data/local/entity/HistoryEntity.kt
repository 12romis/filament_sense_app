package com.filament.sense.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One record of the device history journal (contract v2 §7). The device timestamp is the key,
 * so repeated syncs never duplicate rows. Not tied to spools by a foreign key: environment
 * history must survive deleting a spool.
 */
@Entity(tableName = "device_history", indices = [Index("spoolId")])
data class HistoryEntity(
    @PrimaryKey val timestamp: Long,  // Unix ms
    val spoolId: Long,                // 0 = no spool
    val grossGrams: Float?,
    val remainingGrams: Float?,
    val temperature: Float?,
    val humidity: Float?,
    val pressure: Float?,
    val flags: Int,
)
