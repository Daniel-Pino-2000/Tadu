package com.myapp.tadu

import java.time.Duration
import java.time.Instant

/** How much time is left before a reminder, in the largest whole unit. */
sealed interface ReminderTimeLeft {
    data object Expired : ReminderTimeLeft
    data object LessThanAMinute : ReminderTimeLeft
    data class Minutes(val count: Int) : ReminderTimeLeft
    data class Hours(val count: Int) : ReminderTimeLeft
    data class Days(val count: Int) : ReminderTimeLeft
}

/** A reminder is expired from the exact moment it is due. */
fun isReminderExpired(reminderTime: Long, now: Instant): Boolean = reminderTime <= now.toEpochMilli()

fun reminderTimeLeft(reminderTime: Long, now: Instant): ReminderTimeLeft {
    if (isReminderExpired(reminderTime, now)) return ReminderTimeLeft.Expired
    val left = Duration.ofMillis(reminderTime - now.toEpochMilli())
    return when {
        left.toMinutes() < 1 -> ReminderTimeLeft.LessThanAMinute
        left.toHours() < 1 -> ReminderTimeLeft.Minutes(left.toMinutes().toInt())
        left.toDays() < 1 -> ReminderTimeLeft.Hours(left.toHours().toInt())
        else -> ReminderTimeLeft.Days(left.toDays().toInt())
    }
}
