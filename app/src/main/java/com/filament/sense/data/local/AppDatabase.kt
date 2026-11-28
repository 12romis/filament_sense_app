package com.filament.sense.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.filament.sense.data.local.dao.MeasurementDao
import com.filament.sense.data.local.dao.SpoolDao
import com.filament.sense.data.local.entity.MeasurementEntity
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

@Database(
    entities = [SpoolEntity::class, MeasurementEntity::class],
    version = 5,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun spoolDao(): SpoolDao
    abstract fun measurementDao(): MeasurementDao
}
