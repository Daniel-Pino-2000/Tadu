package com.myapp.tadu.notifications

import com.myapp.tadu.data.TaskRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/**
 * Puts the alarm schedule back in sync with the tasks in Room.
 *
 * Alarms do not survive a reboot, and the system drops them when the app is updated,
 * when the clock or the time zone changes, or when the user clears the app's alarms.
 * Android does not tell us which alarms were lost, so the safe move is to schedule
 * every future reminder again, and to clear everything when notifications are off.
 */
class ReminderRescheduleManager(
    private val taskRepository: TaskRepository,
    private val scheduler: ReminderScheduler,
    private val notificationsEnabled: Flow<Boolean>,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    /**
     * Schedules every future reminder, or cancels all of them when notifications are off.
     *
     * Alarms are cancelled first. That drops alarms for tasks that were deleted or
     * completed while the app was not running, so a stale alarm cannot fire after the
     * schedule is rebuilt.
     */
    suspend fun rescheduleAll() {
        scheduler.cancelAll()

        if (!notificationsEnabled.first()) return

        val now = clock()
        taskRepository.getTasksWithReminders().first()
            .filter { task -> (task.reminderTime ?: 0L) > now }
            .forEach { task -> scheduler.schedule(task) }
    }
}
