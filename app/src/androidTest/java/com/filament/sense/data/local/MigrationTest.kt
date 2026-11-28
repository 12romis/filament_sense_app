package com.filament.sense.data.local

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * v5 → v6 with real SQLite (R8): app-side samples move into device_history, spools stay,
 * and Room's schema validation must accept the migrated database.
 * Run on a device/emulator: ./gradlew :app:connectedDebugAndroidTest
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "migration-test.db"

    @After
    fun cleanUp() {
        context.deleteDatabase(name)
    }

    private fun createVersion5() {
        context.deleteDatabase(name)
        val db = SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null)
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `spools` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
                "`colorArgb` INTEGER NOT NULL, `nominalWeightGrams` INTEGER NOT NULL, `baselineWeight` REAL NOT NULL, " +
                "`isActive` INTEGER NOT NULL, `startDate` INTEGER, `grossWeightGrams` REAL NOT NULL, " +
                "`remainingGrams` REAL NOT NULL, `hasFilament` INTEGER NOT NULL, `syncTimestamp` INTEGER, " +
                "`baselineTimestamp` INTEGER, `coreWeightGrams` INTEGER, `startNetGrams` INTEGER)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `measurements` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`spoolId` INTEGER NOT NULL, `remainingGrams` REAL NOT NULL, `temperature` REAL, `humidity` REAL, " +
                "`timestamp` INTEGER NOT NULL, FOREIGN KEY(`spoolId`) REFERENCES `spools`(`id`) ON DELETE CASCADE)"
        )
        db.execSQL(
            "INSERT INTO spools (id, name, colorArgb, nominalWeightGrams, baselineWeight, isActive, grossWeightGrams, " +
                "remainingGrams, hasFilament) VALUES (3, 'eSun PLA+', -1, 1000, 1243.0, 1, 1043.0, 800.0, 1)"
        )
        db.execSQL("INSERT INTO measurements (spoolId, remainingGrams, temperature, humidity, timestamp) VALUES (3, 900, 22.5, 38, 1000)")
        db.execSQL("INSERT INTO measurements (spoolId, remainingGrams, temperature, humidity, timestamp) VALUES (3, 850, NULL, NULL, 2000)")
        db.version = 5
        db.close()
    }

    @Test
    fun migrate5To6KeepsSpoolsAndMovesSamples() = runBlocking {
        createVersion5()
        val room = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
            .build()
        try {
            val spools = room.spoolDao().getAllSpools().first()
            assertEquals(1, spools.size)
            assertEquals("eSun PLA+", spools[0].name)

            val history = room.historyDao().forSpool(3, 0).first()
            assertEquals(listOf(1000L, 2000L), history.map { it.timestamp })
            assertEquals(22.5f, history[0].temperature!!, 0.01f)
            assertEquals(4, history[0].flags)  // env flag where temperature existed
            assertNull(history[1].temperature)
            assertEquals(0, history[1].flags)
            assertEquals(1, room.historyDao().environment(0).first().size)
        } finally {
            room.close()
        }
    }
}
