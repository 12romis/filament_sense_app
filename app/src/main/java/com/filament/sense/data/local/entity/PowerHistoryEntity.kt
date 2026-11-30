package com.filament.sense.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Power station history (F8, contract v2 §7 power records). Device timestamp is the key. */
@Entity(tableName = "power_history")
data class PowerHistoryEntity(
    @PrimaryKey val timestamp: Long,  // Unix ms
    val socPercent: Int,
    val acInWatts: Int,
    val dcInWatts: Int,
    val acOutWatts: Int,
    val dcOutWatts: Int,
    val gridVolts: Float,
    val runtimeMinutes: Int?,
    /** POWER flags (contract v2 §3a): grid, charging, ac_on, dc_on, on_battery, … */
    val flags: Int,
)
