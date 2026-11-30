package com.filament.sense.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.filament.sense.data.local.dao.PowerHistoryDao
import com.filament.sense.data.local.entity.PowerHistoryEntity
import com.filament.sense.data.local.dao.HistoryDao
import com.filament.sense.data.local.dao.SpoolDao
import com.filament.sense.data.local.entity.HistoryEntity
import com.filament.sense.data.local.entity.SpoolEntity

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE spools ADD COLUMN grossWeightGrams REAL NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE spools ADD COLUMN remainingGrams REAL NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE spools ADD COLUMN hasFilament INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE spools ADD COLUMN syncTimestamp INTEGER DEFAULT NULL")
        db.execSQL("ALTER TABLE spools ADD COLUMN baselineTimestamp INTEGER DEFAULT NULL")
    }
}

/** v4: optional empty-spool weight (ADR 0005 — core is optional, the device uses it if known). */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE spools ADD COLUMN coreWeightGrams INTEGER DEFAULT NULL")
    }
}

/** v5: net filament at registration for a partly used spool (sent to the device instead of the label). */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE spools ADD COLUMN startNetGrams INTEGER DEFAULT NULL")
    }
}

/**
 * v6: device history journal replaces the app-side 5-minute samples (A4). Old samples are
 * copied into device_history (environment flag set where temperature exists) and the
 * measurements table is dropped.
 */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS `device_history` (
                `timestamp` INTEGER NOT NULL, `spoolId` INTEGER NOT NULL, `grossGrams` REAL,
                `remainingGrams` REAL, `temperature` REAL, `humidity` REAL, `pressure` REAL,
                `flags` INTEGER NOT NULL, PRIMARY KEY(`timestamp`))"""
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_device_history_spoolId` ON `device_history` (`spoolId`)")
        db.execSQL(
            """INSERT OR IGNORE INTO device_history
                 (timestamp, spoolId, grossGrams, remainingGrams, temperature, humidity, pressure, flags)
               SELECT timestamp, spoolId, NULL, remainingGrams, temperature, humidity, NULL,
                      CASE WHEN temperature IS NULL THEN 0 ELSE 4 END
               FROM measurements"""
        )
        db.execSQL("DROP TABLE IF EXISTS measurements")
    }
}

/** F8: power station history next to the device history. */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS `power_history` (
                `timestamp` INTEGER NOT NULL, `socPercent` INTEGER NOT NULL, `acInWatts` INTEGER NOT NULL,
                `dcInWatts` INTEGER NOT NULL, `acOutWatts` INTEGER NOT NULL, `dcOutWatts` INTEGER NOT NULL,
                `gridVolts` REAL NOT NULL, `runtimeMinutes` INTEGER, `flags` INTEGER NOT NULL,
                PRIMARY KEY(`timestamp`))"""
        )
    }
}

@Database(
    entities = [SpoolEntity::class, HistoryEntity::class, PowerHistoryEntity::class],
    version = 7,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun spoolDao(): SpoolDao
    abstract fun historyDao(): HistoryDao
    abstract fun powerHistoryDao(): PowerHistoryDao
}
