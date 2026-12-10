package com.myapp.tadu

import android.content.Context
import androidx.room.Room
import com.myapp.tadu.data.TaskDatabase
import com.myapp.tadu.data.TaskRepository
import com.myapp.tadu.data.remote.FirestoreTaskCloudService
import com.myapp.tadu.notifications.AndroidReminderScheduler
import com.myapp.tadu.notifications.ReminderRescheduleManager
import com.myapp.tadu.notifications.ReminderScheduler
import com.myapp.tadu.settings.createSettingsRepository

object Graph {
    lateinit var database: TaskDatabase
        private set

    lateinit var reminderScheduler: ReminderScheduler
        private set

    private lateinit var appContext: Context

    val taskRepository by lazy {
        TaskRepository(
            taskDao = database.taskDao(),
            cloudService = FirestoreTaskCloudService(),
        )
    }

    /**
     * Schedules reminders again after a reboot, an app update, or a clock change.
     * It reads the notification setting, so it also cancels alarms when they are off.
     */
    val reminderRescheduleManager by lazy {
        ReminderRescheduleManager(
            taskRepository = taskRepository,
            scheduler = reminderScheduler,
            notificationsEnabled = appContext.createSettingsRepository().notificationsEnabled,
        )
    }

    fun provide(context: Context) {
        appContext = context.applicationContext
        database = Room.databaseBuilder(
            context = context,
            TaskDatabase::class.java,
            "todolist.db"
        ).build()

        reminderScheduler = AndroidReminderScheduler(context)
    }
}