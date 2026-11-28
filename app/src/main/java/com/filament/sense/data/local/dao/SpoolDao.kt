package com.filament.sense.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import com.filament.sense.data.local.entity.SpoolEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SpoolDao {

    @Query("SELECT * FROM spools ORDER BY id ASC")
    fun getAllSpools(): Flow<List<SpoolEntity>>

    @Query("SELECT * FROM spools WHERE id = :id LIMIT 1")
    suspend fun getById(id: Int): SpoolEntity?

    @Query("SELECT * FROM spools WHERE isActive = 1 LIMIT 1")
    suspend fun getActiveSpool(): SpoolEntity?

    @Upsert
    suspend fun upsert(spool: SpoolEntity)

    @Insert
    suspend fun insert(spool: SpoolEntity): Long

    /** Робить активною лише котушку [id] (або жодну, якщо такої немає). */
    @Query("UPDATE spools SET isActive = (id = :id)")
    suspend fun setOnlyActive(id: Int)

    @Query("UPDATE spools SET baselineWeight = :baseline, baselineTimestamp = :baselineTs WHERE id = :id")
    suspend fun updateBaseline(id: Int, baseline: Float, baselineTs: Long?)

    @Upsert
    suspend fun upsertAll(spools: List<SpoolEntity>)

    @Query("DELETE FROM spools WHERE id = :id")
    suspend fun deleteById(id: Int)

    @Query("DELETE FROM spools")
    suspend fun deleteAll()

    /** Видаляє котушки, яких немає в [keepIds] (разом із їхньою історією — CASCADE). */
    @Query("DELETE FROM spools WHERE id NOT IN (:keepIds)")
    suspend fun deleteAllExcept(keepIds: List<Int>)

    @Query("""
        UPDATE spools SET
            grossWeightGrams = :grossWeight,
            remainingGrams   = :remaining,
            hasFilament      = :hasFilament,
            syncTimestamp    = :syncTs,
            baselineTimestamp = :baselineTs,
            baselineWeight    = :baseline
        WHERE id = :id
    """)
    suspend fun updateTelemetry(
        id: Int,
        baseline: Float,
        grossWeight: Float,
        remaining: Float,
        hasFilament: Boolean,
        syncTs: Long,
        baselineTs: Long?,
    )
}
