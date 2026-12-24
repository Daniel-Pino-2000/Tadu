package com.myapp.tadu.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.myapp.tadu.MainActivity
import com.myapp.tadu.R

/**
 * Creates the reminder channel. Channels need API 26 and the manifest still supports
 * API 24, so the call must be guarded: `@RequiresApi` does not stop a call at runtime.
 * The platform ignores repeats, and this is the only place that creates the channel.
 */
fun ensureReminderChannel(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

    val channel = NotificationChannel(
        CHANNEL_ID,
        context.getString(R.string.notification_channel_name),
        NotificationManager.IMPORTANCE_HIGH,
    ).apply {
        description = context.getString(R.string.notification_channel_description)
        enableLights(true)
        enableVibration(true)
        setShowBadge(true)
    }
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    manager.createNotificationChannel(channel)
}

fun showNotification(
    context: Context,
    taskId: Long,
    taskTitle: String,
    taskDescription: String = "",
    reminderText: String = ""
) {
    try {
        // Permission check for Android 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            Log.w("NotificationUtils", "POST_NOTIFICATIONS permission not granted")
            return
        }

        // Check if notifications are enabled for the app
        val notificationManager = NotificationManagerCompat.from(context)
        if (!notificationManager.areNotificationsEnabled()) {
            Log.w("NotificationUtils", "Notifications are disabled for the app")
            return
        }

        ensureReminderChannel(context)

        val notificationId = reminderIdFor(taskId)
        val notification = buildReminderNotification(
            context, taskId, taskTitle, taskDescription, reminderText
        )

        // The task id is the notification id, so a second reminder for the same task
        // updates its notification and each task keeps a stable id that can be cancelled.
        notificationManager.notify(notificationId, notification)

        Log.d(
            "NotificationUtils",
            "Notification displayed with ID: $notificationId for task $taskId"
        )

    } catch (e: SecurityException) {
        Log.e("NotificationUtils", "Security exception when showing notification", e)
    } catch (e: Exception) {
        Log.e("NotificationUtils", "Error showing notification for task $taskId", e)
    }
}

/**
 * Builds the full reminder. It is private, so a lock screen that hides sensitive content
 * shows [buildLockScreenVersion] instead. The channel sets no lock screen visibility of its
 * own, which leaves the decision to this notification, also on existing installs.
 */
internal fun buildReminderNotification(
    context: Context,
    taskId: Long,
    taskTitle: String,
    taskDescription: String = "",
    reminderText: String = "",
): Notification {
    // The task id travels with the tap so MainActivity can open that task. CLEAR_TOP
    // with SINGLE_TOP delivers the intent to the running activity instead of
    // rebuilding the whole task stack.
    val intent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_CLEAR_TOP or
            Intent.FLAG_ACTIVITY_SINGLE_TOP
        putExtra(EXTRA_TASK_ID, taskId)
    }

    val pendingIntent = PendingIntent.getActivity(
        context,
        reminderIdFor(taskId),
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    // Improved notification text content
    val (notificationTitle, contentText, expandedText) = buildNotificationText(
        taskTitle, taskDescription, reminderText, context.getString(R.string.notification_tap_to_open)
    )

    return NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_stat_reminder)
        .setContentTitle(notificationTitle)
        .setContentText(contentText)
        .setStyle(NotificationCompat.BigTextStyle().bigText(expandedText))
        .setContentIntent(pendingIntent)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setCategory(NotificationCompat.CATEGORY_REMINDER)
        .setAutoCancel(true)
        .setDefaults(NotificationCompat.DEFAULT_ALL) // Better than manual vibration
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setPublicVersion(buildLockScreenVersion(context))
        .setWhen(System.currentTimeMillis())
        .setShowWhen(true)
        .build()
}

/** What a locked screen shows when sensitive content is hidden. It must hold no task text. */
private fun buildLockScreenVersion(context: Context): Notification =
    NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_stat_reminder)
        .setContentTitle(context.getString(R.string.notification_lock_screen_title))
        .setCategory(NotificationCompat.CATEGORY_REMINDER)
        .setWhen(System.currentTimeMillis())
        .setShowWhen(true)
        .build()

/**
* Builds well-formatted notification text following Material Design guidelines.
* Returns Triple of (title, contentText, expandedText)
*/
private fun buildNotificationText(
    taskTitle: String,
    taskDescription: String,
    reminderText: String,
    tapHint: String,
): Triple<String, String, String> {
    // Always include task title in the notification title
    val title = "Task Reminder: $taskTitle"

    // Content text (collapsed view) → prefer description, then reminder, then fallback
    val contentText = when {
        taskDescription.isNotBlank() -> taskDescription.take(50).let {
            if (taskDescription.length > 50) "$it..." else it
        }

        reminderText.isNotBlank() -> reminderText.take(50).let {
            if (reminderText.length > 50) "$it..." else it
        }

        else -> "Don't forget: $taskTitle"
    }

    // Expanded text (big view) → only show non-empty parts, clean spacing
    val expandedText = buildString {
        if (taskDescription.isNotBlank()) {
            append("Description: $taskDescription")
        }

        if (reminderText.isNotBlank()) {
            if (isNotEmpty()) append("\n\n") // spacing only if description exists
            append("Reminder: $reminderText")
        }

        if (isNotEmpty()) append("\n\n")
        append(tapHint)
    }

    return Triple(title, contentText, expandedText)
}


/**
 * Check if the app can show notifications (system + app-level settings).
 */
fun canShowNotifications(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        if (ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
    }

    val notificationManager = NotificationManagerCompat.from(context)
    return notificationManager.areNotificationsEnabled()
}
