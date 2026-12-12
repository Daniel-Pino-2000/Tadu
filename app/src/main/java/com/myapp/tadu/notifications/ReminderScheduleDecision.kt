package com.myapp.tadu.notifications

/** Why a task's reminder alarm is or is not scheduled. */
internal enum class ReminderScheduleDecision {
    SCHEDULE,
    SKIP_NO_TIME,
    SKIP_IN_PAST,
    SKIP_NOTIFICATIONS_OFF,
    SKIP_NO_PERMISSION,
}

/**
 * Decides whether a task's reminder gets an alarm. The Android scheduler calls this, so
 * the rules can be tested on the JVM without an AlarmManager or a device.
 */
internal fun decideReminderSchedule(
    reminderTime: Long?,
    now: Long,
    notificationsEnabled: Boolean,
    hasNotificationPermission: Boolean,
): ReminderScheduleDecision = when {
    reminderTime == null -> ReminderScheduleDecision.SKIP_NO_TIME
    reminderTime <= now -> ReminderScheduleDecision.SKIP_IN_PAST
    !notificationsEnabled -> ReminderScheduleDecision.SKIP_NOTIFICATIONS_OFF
    !hasNotificationPermission -> ReminderScheduleDecision.SKIP_NO_PERMISSION
    else -> ReminderScheduleDecision.SCHEDULE
}
