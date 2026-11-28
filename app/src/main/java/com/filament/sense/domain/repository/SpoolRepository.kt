package com.filament.sense.domain.repository

import com.filament.sense.domain.model.CommandOutcome
import com.filament.sense.domain.model.DeviceState
import com.filament.sense.domain.model.EnvData
import com.filament.sense.domain.model.Measurement
import com.filament.sense.domain.model.SpoolSlot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

data class CreatedSpool(val id: Int, val outcome: CommandOutcome)

interface SpoolRepository {
    /** Room is the catalogue; live device data overlays the spool the device tracks. */
    val spools: Flow<List<SpoolSlot>>
    fun getSpoolById(id: Int): Flow<SpoolSlot?>
    val envData: StateFlow<EnvData?>
    /** warning / critical come from the device, "empty" is kept only in the app (A3 drops it). */
    val thresholds: StateFlow<Triple<Int, Int, Int>>
    val deviceState: StateFlow<DeviceState>

    /** Activates a spool on the device (activate_spool, or new_spool if it was never weighed). */
    suspend fun setActiveSpool(id: Int): CommandOutcome
    /** Re-registers the spool from a fresh stable reading (e.g. after putting it back on). */
    suspend fun saveBaseline(id: Int): CommandOutcome
    /**
     * Creates a spool in the app. With [registerOnDevice] the spool must already be on the
     * scale: the device takes a fresh stable reading and the spool becomes active.
     */
    suspend fun createSpool(
        name: String,
        colorArgb: Int,
        nominalWeight: Int,
        coreWeight: Int?,
        startNet: Int?,
        registerOnDevice: Boolean,
    ): CreatedSpool
    suspend fun updateSpoolConfig(
        id: Int,
        name: String,
        colorArgb: Int,
        nominalWeight: Int,
        coreWeight: Int?,
        startNet: Int?,
    ): CommandOutcome
    suspend fun deleteSpool(id: Int): CommandOutcome
    /** Spool is used up: the device stops tracking it, the app keeps it as an inactive record. */
    suspend fun archiveSpool(id: Int): CommandOutcome
    suspend fun setThresholds(warning: Int, critical: Int, empty: Int): CommandOutcome
    suspend fun sendManualReport(): CommandOutcome

    /** Серіалізує всі котушки (без історії вимірювань) у портативний JSON-бекап. */
    suspend fun exportSpoolsJson(): String

    /**
     * Замінює список котушок вмістом бекапу в одній транзакції. Історія вимірювань котушок,
     * що є в бекапі, зберігається; котушки, яких у бекапі немає, видаляються разом з історією.
     * @throws IllegalArgumentException якщо формат файлу невірний
     */
    suspend fun importSpoolsJson(json: String)

    fun getMeasurements(spoolId: Int, sinceMs: Long): Flow<List<Measurement>>
    /** Усереднені вимірювання по 8-годинних кошиках за останні [sinceMs] мс. */
    fun getBucketedMeasurements(spoolId: Int, sinceMs: Long): Flow<List<Measurement>>
}
