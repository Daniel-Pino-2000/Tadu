package com.myapp.tadu

import android.content.Context
import androidx.room.Room
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.myapp.tadu.data.TaskDatabase
import com.myapp.tadu.data.TaskRepository
import com.myapp.tadu.data.remote.FirestoreTaskCloudService
import com.myapp.tadu.data.remote.UserRepository
import com.myapp.tadu.notifications.AndroidReminderScheduler
import com.myapp.tadu.notifications.ReminderRescheduleManager
import com.myapp.tadu.notifications.ReminderScheduler
import com.myapp.tadu.settings.createSettingsRepository
import com.myapp.tadu.time.CurrentDate
import com.myapp.tadu.time.systemDateChanges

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
            // Read the uid on every call: the account can change while the repository lives.
            currentUserId = { FirebaseAuth.getInstance().currentUser?.uid },
        )
    }

    /**
     * The auth and profile repository. It owns the Firebase Auth session, so no screen
     * or ViewModel builds one.
     */
    val userRepository by lazy {
        UserRepository(
            auth = FirebaseAuth.getInstance(),
            firestore = FirebaseFirestore.getInstance(),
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

    /** The current date for the screens. It changes at midnight and with the system clock. */
    val currentDate by lazy { CurrentDate(changes = appContext.systemDateChanges()) }

    fun provide(context: Context) {
        appContext = context.applicationContext
        database = Room.databaseBuilder(
            context = context,
            TaskDatabase::class.java,
            "todolist.db"
        )
            .addMigrations(
                TaskDatabase.MIGRATION_1_2,
                TaskDatabase.MIGRATION_2_3,
                TaskDatabase.MIGRATION_3_4,
            )
            .build()

        reminderScheduler = AndroidReminderScheduler(context)
    }
}