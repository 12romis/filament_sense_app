package com.filament.sense.domain.repository

import com.filament.sense.domain.model.ConfigData
import com.filament.sense.domain.model.DeviceState
import com.filament.sense.domain.model.EnvData
import com.filament.sense.domain.model.Measurement
import com.filament.sense.domain.model.SpoolSlot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface SpoolRepository {
    val spools: Flow<List<SpoolSlot>>
    fun getSpoolById(id: Int): Flow<SpoolSlot?>
    val envData: StateFlow<EnvData?>
    val thresholds: StateFlow<Triple<Int, Int, Int>>
    val configData: StateFlow<ConfigData?>
    val deviceState: StateFlow<DeviceState>

    suspend fun setActiveSpool(id: Int)
    suspend fun saveBaseline(id: Int)
    suspend fun createSpool(name: String, colorArgb: Int, nominalWeight: Int, baselineWeight: Float)
    suspend fun updateSpoolConfig(id: Int, name: String, colorArgb: Int, nominalWeight: Int, baselineWeight: Float)
    suspend fun deleteSpool(id: Int)
    suspend fun setThresholds(warning: Int, critical: Int, empty: Int)
    suspend fun setMqttHost(host: String)
    suspend fun sendManualReport()

    /** Серіалізує всі котушки (без історії вимірювань) у портативний JSON-бекап. */
    suspend fun exportSpoolsJson(): String

    /**
     * Відновлює котушки з JSON, створеного [exportSpoolsJson].
     * Замінює список котушок вмістом бекапу в одній транзакції. Історія вимірювань котушок,
     * що є в бекапі, зберігається; котушки, яких у бекапі немає, видаляються разом з історією.
     * @throws IllegalArgumentException якщо формат файлу невірний
     */
    suspend fun importSpoolsJson(json: String)

    fun getMeasurements(spoolId: Int, sinceMs: Long): Flow<List<Measurement>>

    /** Усереднені вимірювання по 8-годинних кошиках за останні [sinceMs] мс. */
    fun getBucketedMeasurements(spoolId: Int, sinceMs: Long): Flow<List<Measurement>>
}
