package com.filament.sense.data.repository

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.room.withTransaction
import com.filament.sense.data.ble.BleDataParser
import com.filament.sense.data.ble.BleManager
import com.filament.sense.data.local.AppDatabase
import com.filament.sense.data.local.dao.MeasurementDao
import com.filament.sense.data.local.dao.SpoolDao
import com.filament.sense.data.local.entity.MeasurementEntity
import com.filament.sense.data.local.entity.SpoolEntity
import com.filament.sense.domain.model.ConfigData
import com.filament.sense.domain.model.DeviceState
import com.filament.sense.domain.model.EnvData
import com.filament.sense.domain.model.Measurement
import com.filament.sense.domain.model.SpoolSlot
import com.filament.sense.domain.repository.SpoolRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "SpoolRepository"
private const val BACKUP_VERSION = 1
private const val AUTO_BACKUP_SUBDIR = "FilamentSense"
private const val AUTO_BACKUP_FILENAME_PREFIX = "filamentsense_spools_backup_"
private const val AUTO_BACKUP_KEEP_COUNT = 5

private const val MEASUREMENT_INTERVAL_MS = 5 * 60 * 1000L
private const val MEASUREMENTS_PER_SPOOL = 1000

private const val BUCKET_8H_MS      = 8L  * 60 * 60 * 1000L  // розмір кошика для агрегації
private const val COMPACT_AFTER_MS  = 24L * 60 * 60 * 1000L  // ущільнювати дані старші за 24 год
const val HISTORY_WINDOW_MS         = 30L * 24 * 60 * 60 * 1000L // вікно для home-графіку (30 днів)

private const val PREF_THRESHOLD_WARNING = "threshold_warning"
private const val PREF_THRESHOLD_CRITICAL = "threshold_critical"
private const val PREF_THRESHOLD_EMPTY = "threshold_empty"

private data class BleSpoolData(
    val remainingGrams: Float,
    val grossWeightGrams: Float,
    val hasFilament: Boolean,
    val baselineWeight: Float,
    val baselineTimestamp: Long?,
    val syncTimestamp: Long,
)

@Singleton
class SpoolRepositoryImpl @Inject constructor(
    private val bleManager: BleManager,
    private val database: AppDatabase,
    private val spoolDao: SpoolDao,
    private val measurementDao: MeasurementDao,
    private val prefs: SharedPreferences,
    @ApplicationContext private val context: Context,
) : SpoolRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val envData: StateFlow<EnvData?> = bleManager.envData
    override val configData: StateFlow<ConfigData?> = bleManager.configData
    override val deviceState: StateFlow<DeviceState> = bleManager.deviceState

    // Live BLE дані для активної котушки (null = немає підключення)
    private val _liveBleData = MutableStateFlow<BleSpoolData?>(null)

    // DB — джерело правди; BLE live дані накладаються на активну котушку
    override val spools: Flow<List<SpoolSlot>> =
        spoolDao.getAllSpools().combine(_liveBleData) { entities, live ->
            entities.map { entity ->
                val domain = entity.toDomain()
                if (entity.isActive && live != null) {
                    domain.copy(
                        remainingGrams = live.remainingGrams,
                        grossWeightGrams = live.grossWeightGrams,
                        hasFilament = live.hasFilament,
                        baselineWeight = live.baselineWeight,
                        baselineTimestamp = live.baselineTimestamp,
                        syncTimestamp = live.syncTimestamp,
                    )
                } else domain
            }
        }

    private val _thresholds = MutableStateFlow(
        Triple(
            prefs.getInt(PREF_THRESHOLD_WARNING, 500),
            prefs.getInt(PREF_THRESHOLD_CRITICAL, 100),
            prefs.getInt(PREF_THRESHOLD_EMPTY, 10),
        )
    )
    override val thresholds: StateFlow<Triple<Int, Int, Int>> = _thresholds.asStateFlow()

    init {
        scope.launch {
            bleManager.spoolUpdates.collect { update ->
                // grossWeightGrams == 0 означає неготовність GATT (ESP32 ще не виміряв
                // після reconnect). Ігноруємо такі пакети щоб не затирати валідні дані.
                if (update.grossWeightGrams <= 0f) return@collect
                val syncTs = System.currentTimeMillis()
                _liveBleData.value = BleSpoolData(
                    remainingGrams = update.remainingGrams,
                    grossWeightGrams = update.grossWeightGrams,
                    hasFilament = update.hasFilament,
                    baselineWeight = update.baselineWeight,
                    baselineTimestamp = update.baselineTimestamp,
                    syncTimestamp = syncTs,
                )
                // Зберігаємо телеметрію в БД — щоб дані не зникали після зміни активної котушки
                spoolDao.updateActiveTelemetry(
                    grossWeight = update.grossWeightGrams,
                    remaining = update.remainingGrams,
                    hasFilament = update.hasFilament,
                    syncTs = syncTs,
                    baselineTs = update.baselineTimestamp,
                )
            }
        }

        // Без з'єднання live-даних немає: інакше цикл нижче писав би в історію останнє
        // отримане значення, доки живий процес (рівні лінії на графіках).
        scope.launch {
            bleManager.deviceState.collect { state ->
                if (state == DeviceState.DISCONNECTED || state == DeviceState.SCANNING) {
                    _liveBleData.value = null
                }
            }
        }

        scope.launch {
            while (true) {
                delay(MEASUREMENT_INTERVAL_MS)
                val live = _liveBleData.value ?: continue
                // Прошивка шле вагу щохвилини; старіші дані — це вже не поточний вимір.
                if (System.currentTimeMillis() - live.syncTimestamp > MEASUREMENT_INTERVAL_MS) continue
                val active = spoolDao.getActiveSpool() ?: continue
                val env = envData.value
                measurementDao.insert(
                    MeasurementEntity(
                        spoolId = active.id,
                        remainingGrams = live.remainingGrams,
                        temperature = env?.temperature,
                        humidity = env?.humidity,
                    )
                )
                measurementDao.trimSpoolToLimit(active.id, MEASUREMENTS_PER_SPOOL)
                // Ущільнення тут-таки (не окремим 8-год таймером): якщо процес довго
                // не жив (наприклад, кілька днів без BLE-підключення), окремий цикл
                // з delay(8h) міг би так ніколи й не спрацювати — а raw-записи тим часом
                // накопичувались би і trimSpoolToLimit(1000) з'їдав би історію набагато
                // швидше за очікувані ~30 днів.
                compactAllSpools()
            }
        }

        // Одноразовий прохід одразу при старті — покриває випадок, коли попередній
        // процес застосунку помер (наприклад, після 2 днів без підключення) і ущільнення
        // не встигало відбутись раніше.
        scope.launch { compactAllSpools() }
    }

    /** Для даних старших за 24 год залишає лише один запис на 8-год кошик (на котушку). */
    private suspend fun compactAllSpools() {
        val cutoff = System.currentTimeMillis() - COMPACT_AFTER_MS
        spoolDao.getAllSpools().first().forEach { entity ->
            measurementDao.compactOldMeasurements(entity.id, cutoff, BUCKET_8H_MS)
        }
    }

    override suspend fun setActiveSpool(id: Int) {
        val entities = spoolDao.getAllSpools().first()
        entities.forEach { entity ->
            spoolDao.upsert(entity.copy(isActive = entity.id == id))
        }
        val target = entities.find { it.id == id } ?: return
        bleManager.sendCommand(BleDataParser.buildSetNameCmd(0, target.name))
        bleManager.sendCommand(BleDataParser.buildSetTareCmd(0, target.baselineWeight, target.nominalWeightGrams))
    }

    override suspend fun saveBaseline(id: Int) {
        bleManager.sendCommand(BleDataParser.buildSaveBaselineCmd(0))
    }

    override suspend fun setMqttHost(host: String) {
        bleManager.writeConfig(BleDataParser.buildSetMqttHostJson(host))
    }

    override suspend fun sendManualReport() {
        bleManager.sendCommand(BleDataParser.buildManualReportCmd())
    }

    override suspend fun createSpool(
        name: String,
        colorArgb: Int,
        nominalWeight: Int,
        baselineWeight: Float,
    ) {
        spoolDao.upsert(
            SpoolEntity(
                id = 0,
                name = name,
                colorArgb = colorArgb,
                nominalWeightGrams = nominalWeight,
                baselineWeight = baselineWeight,
                startDate = System.currentTimeMillis(),
            )
        )
        bleManager.sendCommand(BleDataParser.buildSetNameCmd(0, name))
        bleManager.sendCommand(BleDataParser.buildSetTareCmd(0, baselineWeight, nominalWeight))
        autoBackupSpools()
    }

    override suspend fun updateSpoolConfig(
        id: Int,
        name: String,
        colorArgb: Int,
        nominalWeight: Int,
        baselineWeight: Float,
    ) {
        val existing = spoolDao.getById(id)
        spoolDao.upsert(
            SpoolEntity(
                id = id,
                name = name,
                colorArgb = colorArgb,
                nominalWeightGrams = nominalWeight,
                baselineWeight = baselineWeight,
                isActive = existing?.isActive ?: false,
                startDate = existing?.startDate ?: System.currentTimeMillis(),
                grossWeightGrams = existing?.grossWeightGrams ?: 0f,
                remainingGrams = existing?.remainingGrams ?: 0f,
                hasFilament = existing?.hasFilament ?: false,
                syncTimestamp = existing?.syncTimestamp,
                baselineTimestamp = existing?.baselineTimestamp,
            )
        )
        bleManager.sendCommand(BleDataParser.buildSetNameCmd(0, name))
        bleManager.sendCommand(BleDataParser.buildSetTareCmd(0, baselineWeight, nominalWeight))
        autoBackupSpools()
    }

    override suspend fun deleteSpool(id: Int) {
        spoolDao.deleteById(id)
        autoBackupSpools()
    }

    override suspend fun setThresholds(warning: Int, critical: Int, empty: Int) {
        prefs.edit()
            .putInt(PREF_THRESHOLD_WARNING, warning)
            .putInt(PREF_THRESHOLD_CRITICAL, critical)
            .putInt(PREF_THRESHOLD_EMPTY, empty)
            .apply()
        _thresholds.value = Triple(warning, critical, empty)
        bleManager.sendCommand(BleDataParser.buildSetThresholdCmd(warning, critical, empty))
    }

    override suspend fun exportSpoolsJson(): String {
        val entities = spoolDao.getAllSpools().first()
        val spoolsArray = JSONArray()
        entities.forEach { e ->
            spoolsArray.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("name", e.name)
                    put("colorArgb", e.colorArgb)
                    put("nominalWeightGrams", e.nominalWeightGrams)
                    put("baselineWeight", e.baselineWeight.toDouble())
                    put("isActive", e.isActive)
                    put("startDate", e.startDate ?: JSONObject.NULL)
                    put("grossWeightGrams", e.grossWeightGrams.toDouble())
                    put("remainingGrams", e.remainingGrams.toDouble())
                    put("hasFilament", e.hasFilament)
                    put("syncTimestamp", e.syncTimestamp ?: JSONObject.NULL)
                    put("baselineTimestamp", e.baselineTimestamp ?: JSONObject.NULL)
                }
            )
        }
        return JSONObject().apply {
            put("version", BACKUP_VERSION)
            put("exportedAt", System.currentTimeMillis())
            put("spools", spoolsArray)
        }.toString(2)
    }

    override suspend fun importSpoolsJson(json: String) {
        val root = try {
            JSONObject(json)
        } catch (e: Exception) {
            throw IllegalArgumentException("Файл не є коректним JSON-бекапом", e)
        }
        val spoolsArray = root.optJSONArray("spools")
            ?: throw IllegalArgumentException("У файлі відсутній список котушок")

        val entities = (0 until spoolsArray.length()).map { i ->
            val o = spoolsArray.getJSONObject(i)
            SpoolEntity(
                id = o.optInt("id", 0),
                name = o.optString("name", ""),
                colorArgb = o.optInt("colorArgb", -1),
                nominalWeightGrams = o.optInt("nominalWeightGrams", 1000),
                baselineWeight = o.optDouble("baselineWeight", 0.0).toFloat(),
                isActive = o.optBoolean("isActive", false),
                startDate = if (o.isNull("startDate")) null else o.optLong("startDate"),
                grossWeightGrams = o.optDouble("grossWeightGrams", 0.0).toFloat(),
                remainingGrams = o.optDouble("remainingGrams", 0.0).toFloat(),
                hasFilament = o.optBoolean("hasFilament", false),
                syncTimestamp = if (o.isNull("syncTimestamp")) null else o.optLong("syncTimestamp"),
                baselineTimestamp = if (o.isNull("baselineTimestamp")) null else o.optLong("baselineTimestamp"),
            )
        }

        // Активною може бути лише одна котушка.
        val firstActive = entities.indexOfFirst { it.isActive }
        val normalized = entities.mapIndexed { i, e ->
            if (e.isActive && i != firstActive) e.copy(isActive = false) else e
        }
        // measurements посилаються на spools з CASCADE: deleteAll() стер би всю історію.
        // Upsert оновлює наявні рядки на місці, тож історія котушок із бекапу лишається;
        // видаляються (з історією) лише котушки, яких у бекапі немає.
        database.withTransaction {
            if (normalized.isEmpty()) {
                spoolDao.deleteAll()
            } else {
                spoolDao.deleteAllExcept(normalized.map { it.id })
            }
            spoolDao.upsertAll(normalized)
        }
    }

    /**
     * Тихо пише свіжу резервну копію в Downloads/FilamentSense/ після зміни котушки.
     * Ніколи не кидає — збій бекапу не повинен ламати саму операцію створення/редагування.
     */
    private fun autoBackupSpools() {
        scope.launch {
            try {
                writeAutoBackupFile(exportSpoolsJson())
            } catch (e: Exception) {
                Log.e(TAG, "auto-backup failed", e)
            }
        }
    }

    private fun autoBackupRelativePath() = "${Environment.DIRECTORY_DOWNLOADS}/$AUTO_BACKUP_SUBDIR/"

    private fun writeAutoBackupFile(json: String) {
        val timestamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
        val fileName = "$AUTO_BACKUP_FILENAME_PREFIX$timestamp.json"

        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
            put(MediaStore.MediaColumns.RELATIVE_PATH, autoBackupRelativePath())
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("insert() into MediaStore.Downloads returned null")
        resolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
            ?: throw IllegalStateException("openOutputStream() returned null")
        Log.d(TAG, "auto-backup written: $fileName")

        pruneOldAutoBackups(resolver)
    }

    /** Лишає тільки [AUTO_BACKUP_KEEP_COUNT] найновіших авто-бекапів, видаляючи решту. */
    private fun pruneOldAutoBackups(resolver: ContentResolver) {
        val ids = mutableListOf<Long>()
        resolver.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.MediaColumns._ID),
            "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?",
            arrayOf(autoBackupRelativePath(), "$AUTO_BACKUP_FILENAME_PREFIX%"),
            "${MediaStore.MediaColumns.DISPLAY_NAME} ASC",
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            while (cursor.moveToNext()) ids += cursor.getLong(idCol)
        }

        if (ids.size <= AUTO_BACKUP_KEEP_COUNT) return
        ids.dropLast(AUTO_BACKUP_KEEP_COUNT).forEach { id ->
            resolver.delete(ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id), null, null)
        }
        Log.d(TAG, "auto-backup: pruned ${ids.size - AUTO_BACKUP_KEEP_COUNT} old file(s)")
    }

    override fun getSpoolById(id: Int): Flow<SpoolSlot?> =
        spools.map { list -> list.find { it.id == id } }

    override fun getMeasurements(spoolId: Int, sinceMs: Long): Flow<List<Measurement>> =
        measurementDao.getMeasurementsForSpool(spoolId, sinceMs)
            .map { entities -> entities.map { it.toDomain() } }

    override fun getBucketedMeasurements(spoolId: Int, sinceMs: Long): Flow<List<Measurement>> =
        measurementDao.getBucketedMeasurements(spoolId, sinceMs, BUCKET_8H_MS)
            .map { buckets ->
                buckets.map { b ->
                    Measurement(
                        spoolIndex = b.spoolId,
                        remainingGrams = b.remainingGrams,
                        temperature = null,
                        humidity = null,
                        timestamp = b.timestamp,
                    )
                }
            }

    private fun SpoolEntity.toDomain() = SpoolSlot(
        id = id,
        name = name,
        colorArgb = colorArgb,
        nominalWeightGrams = nominalWeightGrams,
        baselineWeight = baselineWeight,
        isActive = isActive,
        startDate = startDate,
        grossWeightGrams = grossWeightGrams,
        remainingGrams = remainingGrams,
        hasFilament = hasFilament,
        syncTimestamp = syncTimestamp,
        baselineTimestamp = baselineTimestamp,
    )

    private fun MeasurementEntity.toDomain() = Measurement(
        spoolIndex = spoolId,
        remainingGrams = remainingGrams,
        temperature = temperature,
        humidity = humidity,
        timestamp = timestamp,
    )
}
