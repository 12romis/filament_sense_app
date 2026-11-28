package com.filament.sense.ui.events

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.filament.sense.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** System notifications for important device events (only while the app holds the BLE link). */
@Singleton
class DeviceNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val channelId = "device_alerts"

    init {
        val channel = NotificationChannel(channelId, "Сповіщення FilamentSense", NotificationManager.IMPORTANCE_DEFAULT)
        channel.description = "Мало філаменту, котушка закінчилась, вологість у боксі"
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun notify(id: Int, title: String, text: String) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) return
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_nav_spools)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(id, notification)
    }
}
