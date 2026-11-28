package com.filament.sense.data.connection

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.filament.sense.data.ble.DeviceConnector
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Qualifier
import javax.inject.Singleton

/** Marks the "app is visible" flow, so a bare StateFlow<Boolean> never leaks into the graph. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AppForeground

@Module
@InstallIn(SingletonComponent::class)
object ConnectionModule {

    /** true while any activity of the app is started (ProcessLifecycleOwner ON_START..ON_STOP). */
    @Provides
    @Singleton
    @AppForeground
    fun provideForeground(): StateFlow<Boolean> {
        val visible = MutableStateFlow(false)
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) { visible.value = true }
            override fun onStop(owner: LifecycleOwner) { visible.value = false }
        })
        return visible
    }

    @Provides
    @Singleton
    fun provideConnectionManager(connector: DeviceConnector, @AppForeground foreground: StateFlow<Boolean>): ConnectionManager =
        // Main dispatcher: BLE callbacks and lifecycle events arrive there too.
        ConnectionManager(connector, foreground, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))
}
