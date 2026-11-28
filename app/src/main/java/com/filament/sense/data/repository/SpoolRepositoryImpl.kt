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
import com.filament.sense.data.ble.BleManager
import com.filament.sense.data.ble.BleResult
import com.filament.sense.data.ble.protocol.CommandJson
import com.filament.sense.data.local.AppDatabase
import com.filament.sense.data.local.dao.MeasurementDao
import com.filament.sense.data.local.dao.SpoolDao
import com.filament.sense.data.local.entity.MeasurementEntity
import com.filament.sense.data.local.entity.SpoolEntity
import com.filament.sense.domain.model.CommandOutcome
import com.filament.sense.domain.model.DeviceSnapshot
import com.filament.sense.domain.model.DeviceSpoolState
import com.filament.sense.domain.model.DeviceState
import com.filament.sense.domain.model.EnvData
import com.filament.sense.domain.model.Measurement
import com.filament.sense.domain.model.SpoolSlot
import com.filament.sense.domain.repository.CreatedSpool
import com.filament.sense.domain.repository.DeviceRepository
import com.filament.sense.domain.repository.SpoolRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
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

private const val PREF_THRESHOLD_EMPTY = "threshold_empty"
private const val NEW_SPOOL_TIMEOUT_MS = 20_000L      // device waits up to 15 s for a stable reading
private const val TELEMETRY_PERSIST_MS = 30_000L      // STATE comes up to 2 Hz; Room does not need that

@Singleton
class SpoolRepositoryImpl @Inject constructor(
    private val bleManager: BleManager,
    private val deviceRepository: DeviceRepository,
    private val database: AppDatabase,
    private val spoolDao: SpoolDao,
    private val measurementDao: MeasurementDao,
    private val prefs: SharedPreferences,
    @ApplicationContext private val context: Context,
) : SpoolRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val deviceState: StateFlow<DeviceState> = bleManager.deviceState

    // Environment is independent of the spool now (contract v2 STATE).
    override val envData: StateFlow<EnvData?> = bleManager.snapshot
        .map { it?.env }
        .stateIn(scope, SharingStarted.Eagerly, null)

    // Room = catalogue; the STATE packet overlays the spool whose id the device tracks.
    override val spools: Flow<List<SpoolSlot>> =
        spoolDao.getAllSpools().combine(bleManager.snapshot) { entities, snap ->
            entities.map { entity ->
                val domain = entity.toDomain()
                if (snap != null && snap.spoolId == entity.id.toLong()) domain.withLive(snap) else domain
            }
        }

    private val _thresholds = MutableStateFlow(Triple(300, 100, prefs.getInt(PREF_THRESHOLD_EMPTY, 10)))
    override val thresholds: StateFlow<Triple<Int, Int, Int>> = _thresholds.asStateFlow()

    private var lastPersistMs = 0L
    private var lastPersistedBaseline: Float? = null

    init {
        // Warning / critical thresholds live on the device.
        scope.launch {
            deviceRepository.config.filterNotNull().collect { cfg ->
                _thresholds.value = Triple(cfg.warnGrams, cfg.critGrams, _thresholds.value.third)
            }
        }

        // Bind the device's spool to the catalogue once per change of (spool id, state).
        scope.launch {
            bleManager.snapshot.filterNotNull()
                .map { it.spoolId to it.spoolState }
                .distinctUntilChanged()
                .collect { bindDeviceSpool(bleManager.snapshot.value ?: return@collect) }
        }

        // Persist telemetry of the tracked spool (fixes R4: baseline now follows the device).
        scope.launch {
            bleManager.snapshot.filterNotNull().collect { snap -> persistTelemetry(snap) }
        }

        scope.launch {
            while (true) {
                delay(MEASUREMENT_INTERVAL_MS)
                val snap = bleManager.snapshot.value ?: continue
                // STATE comes at least once a minute; anything older is not a current reading.
                if (System.currentTimeMillis() - snap.receivedAtMs > MEASUREMENT_INTERVAL_MS) continue
                val remaining = snap.remainingGrams ?: continue
                if (snap.spoolState != DeviceSpoolState.ACTIVE || snap.spoolId > Int.MAX_VALUE) continue
                val spoolId = snap.spoolId.toInt()
                if (spoolDao.getById(spoolId) == null) continue
                measurementDao.insert(
                    MeasurementEntity(
                        spoolId = spoolId,
                        remainingGrams = remaining,
                        temperature = snap.env?.temperature,
                        humidity = snap.env?.humidity,
                    )
                )
                measurementDao.trimSpoolToLimit(spoolId, MEASUREMENTS_PER_SPOOL)
                // Ущільнення тут-таки: окремий 8-годинний таймер міг би не спрацювати,
                // якщо процес довго не жив.
                compactAllSpools()
            }
        }

        // Одноразовий прохід одразу при старті — на випадок, якщо попередній процес помер
        // до ущільнення.
        scope.launch { compactAllSpools() }
    }

    private fun SpoolSlot.withLive(snap: DeviceSnapshot) = copy(
        remainingGrams = snap.remainingGrams ?: remainingGrams,
        remainingToleranceGrams = snap.toleranceGrams,
        grossWeightGrams = snap.grossGrams ?: grossWeightGrams,
        baselineWeight = snap.baselineGrams ?: baselineWeight,
        baselineTimestamp = snap.baselineTimestampMs ?: baselineTimestamp,
        hasFilament = snap.spoolState == DeviceSpoolState.ACTIVE,
        syncTimestamp = snap.receivedAtMs,
        deviceState = snap.spoolState,
    )

    private suspend fun persistTelemetry(snap: DeviceSnapshot) {
        if (snap.spoolId == 0L || snap.spoolId > Int.MAX_VALUE) return
        val gross = snap.grossGrams ?: return
        val remaining = snap.remainingGrams ?: return
        val baseline = snap.baselineGrams ?: return
        val now = snap.receivedAtMs
        val baselineChanged = lastPersistedBaseline?.let { kotlin.math.abs(it - baseline) > 0.5f } ?: true
        if (!baselineChanged && now - lastPersistMs < TELEMETRY_PERSIST_MS) return
        lastPersistMs = now
        lastPersistedBaseline = baseline
        spoolDao.updateTelemetry(
            id = snap.spoolId.toInt(),
            baseline = baseline,
            grossWeight = gross,
            remaining = remaining,
            hasFilament = snap.spoolState == DeviceSpoolState.ACTIVE,
            syncTs = now,
            baselineTs = snap.baselineTimestampMs,
        )
    }

    private suspend fun bindDeviceSpool(snap: DeviceSnapshot) {
        val entities = spoolDao.getAllSpools().first()
        val active = entities.firstOrNull { it.isActive }
        when (val action = decideBinding(snap.spoolId, snap.spoolState, active?.id, entities.map { it.id }.toSet())) {
            BindingAction.None -> Unit
            is BindingAction.MarkActive -> {
                Log.i(TAG, "device tracks spool ${action.spoolId}: marking it active")
                spoolDao.setOnlyActive(action.spoolId)
            }
            is BindingAction.BindLegacy -> {
                val entity = entities.first { it.id == action.appSpoolId }
                val baseline = snap.baselineGrams ?: return
                Log.i(TAG, "binding the migrated Arduino spool to \"${entity.name}\"")
                val r = bleManager.command("activate_spool", activateArgs(entity, baseline, snap.baselineTimestampMs))
                if (r is BleResult.Ok) spoolDao.updateBaseline(entity.id, baseline, snap.baselineTimestampMs)
            }
            BindingAction.UnknownOnDevice ->
                Log.w(TAG, "device tracks spool ${snap.spoolId} that the app does not know")
        }
    }

    private fun spoolArgs(entity: SpoolEntity): JSONObject = JSONObject()
        .put("spool_id", entity.id)
        .put("name", CommandJson.utf8Prefix(entity.name))
        .put("nominal", entity.startNetGrams ?: entity.nominalWeightGrams)
        .apply { if (entity.startNetGrams == null) entity.coreWeightGrams?.let { put("core", it) } }

    private fun activateArgs(entity: SpoolEntity, baseline: Float, baselineTsMs: Long?): JSONObject =
        spoolArgs(entity)
            .put("baseline", baseline.toDouble())
            .put("baseline_ts", (baselineTsMs ?: 0L) / 1000L)

    /** new_spool: the device takes a fresh stable reading as the baseline. */
    private suspend fun registerSpool(entity: SpoolEntity): CommandOutcome {
        return when (val r = bleManager.command("new_spool", spoolArgs(entity), NEW_SPOOL_TIMEOUT_MS)) {
            is BleResult.Ok -> {
                val gross = r.res.optDouble("gross", 0.0).toFloat()
                val ts = r.res.optLong("baseline_ts", 0L).takeIf { it > 0 }?.times(1000L)
                database.withTransaction {
                    spoolDao.updateBaseline(entity.id, gross, ts)
                    spoolDao.setOnlyActive(entity.id)
                }
                val implied = r.res.optDouble("implied_core", 0.0).toInt()
                // A partly used spool has no meaningful implied core.
                if (r.res.optBoolean("plausible", true) || entity.startNetGrams != null) {
                    CommandOutcome.Success("Котушку зареєстровано: ${gross.toInt()} г на вагах")
                } else {
                    CommandOutcome.Success(
                        "Зареєстровано, але схоже на помилку: вага порожньої котушки виходить $implied г. " +
                            "Перевір номінал, чи котушка повністю на платформі і калібрування ваг",
                        needsReview = true,
                    )
                }
            }
            is BleResult.Error -> r.toOutcome("")
        }
    }

    override suspend fun createSpool(
        name: String,
        colorArgb: Int,
        nominalWeight: Int,
        coreWeight: Int?,
        startNet: Int?,
        registerOnDevice: Boolean,
    ): CreatedSpool {
        val id = spoolDao.insert(
            SpoolEntity(
                id = 0,
                name = name,
                colorArgb = colorArgb,
                nominalWeightGrams = nominalWeight,
                coreWeightGrams = coreWeight,
                startNetGrams = startNet,
                startDate = System.currentTimeMillis(),
            )
        ).toInt()
        autoBackupSpools()
        if (!registerOnDevice) return CreatedSpool(id, CommandOutcome.Success("Котушку збережено"))
        val entity = spoolDao.getById(id)
            ?: return CreatedSpool(id, CommandOutcome.Failure("internal", "Котушку не знайдено"))
        val outcome = registerSpool(entity)
        return CreatedSpool(
            id,
            if (outcome.isSuccess) outcome
            else CommandOutcome.Failure("not_registered", "Котушку збережено, але не зареєстровано: ${outcome.text}"),
        )
    }

    override suspend fun setActiveSpool(id: Int): CommandOutcome {
        val entity = spoolDao.getById(id) ?: return CommandOutcome.Failure("internal", "Котушку не знайдено")
        if (entity.baselineWeight <= 0f) return registerSpool(entity)  // never weighed yet
        val r = bleManager.command(
            "activate_spool",
            activateArgs(entity, entity.baselineWeight, entity.baselineTimestamp),
        )
        if (r is BleResult.Ok) spoolDao.setOnlyActive(id)
        return r.toOutcome("«${entity.name}» тепер активна")
    }

    override suspend fun saveBaseline(id: Int): CommandOutcome {
        val entity = spoolDao.getById(id) ?: return CommandOutcome.Failure("internal", "Котушку не знайдено")
        return registerSpool(entity)
    }

    override suspend fun updateSpoolConfig(
        id: Int,
        name: String,
        colorArgb: Int,
        nominalWeight: Int,
        coreWeight: Int?,
        startNet: Int?,
    ): CommandOutcome {
        val existing = spoolDao.getById(id) ?: return CommandOutcome.Failure("internal", "Котушку не знайдено")
        spoolDao.upsert(
            existing.copy(
                name = name,
                colorArgb = colorArgb,
                nominalWeightGrams = nominalWeight,
                coreWeightGrams = coreWeight,
                startNetGrams = startNet,
            )
        )
        autoBackupSpools()
        // Only the spool the device tracks is updated there (fixes R3).
        val tracked = bleManager.snapshot.value?.spoolId == id.toLong()
        if (!tracked) return CommandOutcome.Success("Котушку збережено")
        val args = JSONObject()
            .put("spool_id", id)
            .put("name", CommandJson.utf8Prefix(name))
            .put("nominal", startNet ?: nominalWeight)
            .put("core", if (startNet == null) coreWeight ?: 0 else 0)  // 0 clears a known core on the device
        return bleManager.command("update_spool", args).toOutcome("Котушку збережено і оновлено на пристрої")
    }

    override suspend fun deleteSpool(id: Int): CommandOutcome {
        if (bleManager.snapshot.value?.spoolId == id.toLong()) {
            val r = bleManager.command("archive_spool", JSONObject().put("spool_id", id))
            if (r is BleResult.Error) return r.toOutcome("")
        }
        spoolDao.deleteById(id)
        autoBackupSpools()
        return CommandOutcome.Success("Котушку видалено")
    }

    override suspend fun archiveSpool(id: Int): CommandOutcome {
        if (bleManager.snapshot.value?.spoolId == id.toLong()) {
            val r = bleManager.command("archive_spool", JSONObject().put("spool_id", id))
            if (r is BleResult.Error) return r.toOutcome("")
        }
        spoolDao.setOnlyActive(-1)
        return CommandOutcome.Success("Котушку архівовано")
    }

    override suspend fun setThresholds(warning: Int, critical: Int, empty: Int): CommandOutcome {
        prefs.edit().putInt(PREF_THRESHOLD_EMPTY, empty).apply()
        _thresholds.value = _thresholds.value.copy(third = empty)
        return deviceRepository.setAlertThresholds(warning, critical)
    }

    override suspend fun sendManualReport(): CommandOutcome = deviceRepository.sendManualReport()

    /** Для даних старших за 24 год залишає лише один запис на 8-год кошик (на котушку). */
    private suspend fun compactAllSpools() {
        val cutoff = System.currentTimeMillis() - COMPACT_AFTER_MS
        spoolDao.getAllSpools().first().forEach { entity ->
            measurementDao.compactOldMeasurements(entity.id, cutoff, BUCKET_8H_MS)
        }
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
                    put("coreWeightGrams", e.coreWeightGrams ?: JSONObject.NULL)
                    put("startNetGrams", e.startNetGrams ?: JSONObject.NULL)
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
                coreWeightGrams = if (!o.has("coreWeightGrams") || o.isNull("coreWeightGrams")) null
                                  else o.optInt("coreWeightGrams"),
                startNetGrams = if (!o.has("startNetGrams") || o.isNull("startNetGrams")) null
                                else o.optInt("startNetGrams"),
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
        coreWeightGrams = coreWeightGrams,
        startNetGrams = startNetGrams,
    )

    private fun MeasurementEntity.toDomain() = Measurement(
        spoolIndex = spoolId,
        remainingGrams = remainingGrams,
        temperature = temperature,
        humidity = humidity,
        timestamp = timestamp,
    )
}
