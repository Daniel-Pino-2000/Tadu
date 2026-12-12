package com.myapp.tadu.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.myapp.tadu.data.Task
import com.myapp.tadu.settings.createSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class AndroidReminderScheduler(
    private val context: Context
) : ReminderScheduler {

    private val alarmManager = context.getSystemService(AlarmManager::class.java)
    private val settingsRepository = context.createSettingsRepository()

    /**
     * Every request code this app has scheduled an alarm for. Without it there is no way
     * to cancel alarms for tasks that no longer exist, so "disable notifications" could
     * not clear pending reminders.
     */
    private val alarmStore = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override suspend fun schedule(task: Task) = withContext(Dispatchers.IO) {
        // Only schedule if reminder time is set and in the future
        val reminderTime = task.reminderTime
        if (reminderTime == null || reminderTime <= System.currentTimeMillis()) {
            Log.d(TAG, "Skipping reminder for task ${task.id}: invalid time")
            return@withContext
        }

        try {
            // Check if notifications are enabled in app settings
            val notificationsEnabled = settingsRepository.notificationsEnabled.first()
            if (!notificationsEnabled) {
                Log.d(TAG, "Notifications disabled in settings, skipping schedule for task ${task.id}")
                return@withContext
            }

            // Check system permissions
            if (!hasRequiredPermissions()) {
                Log.w(TAG, "Missing required permissions for scheduling exact alarms")
                return@withContext
            }

            scheduleAlarm(task, reminderTime)
            rememberScheduledAlarm(task.id)
        } catch (e: Exception) {
            Log.e(TAG, "Error checking settings for task ${task.id}", e)
        }
    }

    private fun scheduleAlarm(task: Task, reminderTime: Long) {
        try {
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                task.id.toInt(),
                reminderIntent(task),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            // canScheduleExactAlarms() exists from Android 12, so don't call it below that.
            val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                alarmManager.canScheduleExactAlarms()

            if (exact) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    reminderTime,
                    pendingIntent
                )
                Log.d(TAG, "Scheduled exact alarm for task ${task.id} at $reminderTime")
            } else {
                // Fallback to an inexact alarm if exact alarms aren't allowed
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    reminderTime,
                    pendingIntent
                )
                Log.d(TAG, "Scheduled inexact alarm for task ${task.id} at $reminderTime (inexact)")
            }

        } catch (e: SecurityException) {
            Log.e(TAG, "Security exception when scheduling alarm for task ${task.id}", e)
        } catch (e: Exception) {
            Log.e(TAG, "Error scheduling alarm for task ${task.id}", e)
        }
    }

    override suspend fun cancel(task: Task) {
        withContext(Dispatchers.IO) {
            try {
                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    task.id.toInt(),
                    reminderIntent(task),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
                forgetScheduledAlarm(task.id)
                Log.d(TAG, "Cancelled alarm for task ${task.id}")

            } catch (e: Exception) {
                Log.e(TAG, "Error cancelling alarm for task ${task.id}", e)
            }
        }
    }

    /**
     * Cancels every alarm this app scheduled, including alarms for tasks that were
     * removed from the database while their reminder was still pending.
     */
    override suspend fun cancelAll() {
        withContext(Dispatchers.IO) {
            scheduledAlarmIds().forEach { id ->
                try {
                    val pendingIntent = PendingIntent.getBroadcast(
                        context,
                        id.toInt(),
                        Intent(context, ReminderReceiver::class.java),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    alarmManager.cancel(pendingIntent)
                    pendingIntent.cancel()
                } catch (e: Exception) {
                    Log.e(TAG, "Error cancelling alarm for task $id", e)
                }
            }
            forgetAllScheduledAlarms()
            Log.d(TAG, "Cancelled all scheduled reminders")
        }
    }

    /** Shared with the device tests so they cancel and look up the same PendingIntent. */
    internal fun reminderIntent(task: Task) = Intent(context, ReminderReceiver::class.java).apply {
        putExtra(EXTRA_TASK_ID, task.id)
        putExtra("TASK_TITLE", task.title)
        putExtra("TASK_DESCRIPTION", task.description)
        putExtra("REMINDER_TEXT", task.reminderText)
    }

    private fun hasRequiredPermissions(): Boolean {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            }
            else -> true // No special permission needed for older versions
        }
    }

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    private fun scheduledAlarmIds(): Set<Long> =
        alarmStore.getStringSet(KEY_SCHEDULED_IDS, emptySet())
            .orEmpty()
            .mapNotNull { it.toLongOrNull() }
            .toSet()

    private fun rememberScheduledAlarm(id: Long) {
        val ids = scheduledAlarmIds().map { it.toString() }.toSet() + id.toString()
        alarmStore.edit().putStringSet(KEY_SCHEDULED_IDS, ids).apply()
    }

    private fun forgetScheduledAlarm(id: Long) {
        val ids = scheduledAlarmIds().map { it.toString() }.toSet() - id.toString()
        alarmStore.edit().putStringSet(KEY_SCHEDULED_IDS, ids).apply()
    }

    private fun forgetAllScheduledAlarms() {
        alarmStore.edit().remove(KEY_SCHEDULED_IDS).apply()
    }

    private companion object {
        const val TAG = "ReminderScheduler"
        const val PREFS_NAME = "reminder_alarms"
        const val KEY_SCHEDULED_IDS = "scheduled_task_ids"
    }
}
