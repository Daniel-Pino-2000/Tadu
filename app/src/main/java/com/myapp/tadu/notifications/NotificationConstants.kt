package com.myapp.tadu.notifications

const val CHANNEL_ID = "reminder_channel"

/** Key for the task a reminder belongs to. Shared by the alarm, receiver, and tap intent. */
const val EXTRA_TASK_ID = "TASK_ID"

/** Task ids start at 1, so this value means "no task". */
const val NO_TASK_ID = -1L

/**
 * Notification ids and PendingIntent request codes come from the task id, so a task
 * always updates its own notification and two reminders cannot overwrite each other.
 */
fun reminderIdFor(taskId: Long): Int = taskId.toInt()
