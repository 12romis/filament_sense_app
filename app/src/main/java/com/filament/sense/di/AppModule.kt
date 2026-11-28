package com.filament.sense.di

import android.content.Context
import android.content.SharedPreferences
import androidx.room.Room
import com.filament.sense.data.local.AppDatabase
import com.filament.sense.data.local.MIGRATION_2_3
import com.filament.sense.data.local.MIGRATION_3_4
import com.filament.sense.data.local.MIGRATION_4_5
import com.filament.sense.data.local.dao.MeasurementDao
import com.filament.sense.data.local.dao.SpoolDao
import com.filament.sense.data.repository.DeviceRepositoryImpl
import com.filament.sense.data.repository.PrinterRepositoryImpl
import com.filament.sense.data.repository.SpoolRepositoryImpl
import com.filament.sense.domain.repository.DeviceRepository
import com.filament.sense.domain.repository.PrinterRepository
import com.filament.sense.domain.repository.SpoolRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AppModule {

    @Binds
    @Singleton
    abstract fun bindDeviceRepository(impl: DeviceRepositoryImpl): DeviceRepository

    @Binds
    @Singleton
    abstract fun bindSpoolRepository(impl: SpoolRepositoryImpl): SpoolRepository

    @Binds
    @Singleton
    abstract fun bindPrinterRepository(impl: PrinterRepositoryImpl): PrinterRepository

    companion object {

        @Provides
        @Singleton
        fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase =
            Room.databaseBuilder(
                context,
                AppDatabase::class.java,
                "filament_sense.db",
            ).addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).fallbackToDestructiveMigration().build()

        @Provides
        @Singleton
        fun provideSharedPreferences(@ApplicationContext context: Context): SharedPreferences =
            context.getSharedPreferences("filament_prefs", Context.MODE_PRIVATE)

        @Provides
        @Singleton
        fun provideSpoolDao(db: AppDatabase): SpoolDao = db.spoolDao()

        @Provides
        @Singleton
        fun provideMeasurementDao(db: AppDatabase): MeasurementDao = db.measurementDao()
    }
}