package com.myapp.tadu

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.myapp.tadu.notifications.CHANNEL_ID

class TaskListApp : Application() {

    override fun onCreate() {
        super.onCreate()

        createReminderChannel()
        Graph.provide(this)
    }

    /**
     * Notification channels exist from API 26. The manifest still supports API 24, so
     * this call must be guarded: [androidx.annotation.RequiresApi] does not stop a call
     * from running on an older device.
     */
    private fun createReminderChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            "Channel Name",
            NotificationManager.IMPORTANCE_HIGH,
        )
        val notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.createNotificationChannel(channel)
    }
}
