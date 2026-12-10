package com.myapp.tadu.notifications

import com.myapp.tadu.data.Task

/**
 * Schedules and cancels task reminders.
 *
 * The methods are suspending so a caller can wait for the work to finish. That matters
 * in a [android.content.BroadcastReceiver]: the process may be killed as soon as
 * `onReceive` returns, before a fire-and-forget coroutine sets the alarm.
 */
interface ReminderScheduler {
    suspend fun schedule(task: Task)
    suspend fun cancel(task: Task)
    suspend fun cancelAll()
}
