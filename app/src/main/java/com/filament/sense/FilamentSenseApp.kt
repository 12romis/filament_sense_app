package com.filament.sense

import android.app.Application
import com.filament.sense.data.connection.ConnectionManager
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class FilamentSenseApp : Application() {
    @Inject lateinit var connectionManager: ConnectionManager

    override fun onCreate() {
        super.onCreate()
        connectionManager.start()
    }
}
