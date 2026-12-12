package com.myapp.tadu.data

import com.myapp.tadu.data.remote.Result
import com.myapp.tadu.data.remote.SessionController
import com.myapp.tadu.notifications.ReminderScheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** What happened when the user asked to log out. */
sealed interface SignOutOutcome {
    /** Every local task reached the cloud, the session ended, and the rows were removed. */
    data object SignedOut : SignOutOutcome

    /**
     * At least one local task could not reach the cloud, so nothing was cleared and the
     * user is still signed in. [cause] is `null` when the flush timed out.
     */
    data class TasksNotSynced(val cause: Throwable?) : SignOutOutcome

    /** The remote sign-out failed. The user stays signed in and keeps the local rows. */
    data class SignOutFailed(val cause: Throwable?) : SignOutOutcome
}

/**
 * Logs the user out without losing a task.
 *
 * Order matters: the local rows are the only copy of a task that never reached Firestore.
 * So the rows are pushed first, the session ends second, and the rows are erased last.
 * A failure at any step stops the sequence and leaves the local data in place.
 */
class SignOutManager(
    private val taskRepository: TaskRepository,
    private val session: SessionController,
    private val reminderScheduler: ReminderScheduler,
    private val flushTimeoutMillis: Long = DEFAULT_FLUSH_TIMEOUT_MILLIS,
) {
    companion object {
        /**
         * Firestore does not fail a write while the device is offline; it waits. Without a
         * deadline an offline logout would hang, so a timeout counts as "not synced".
         */
        const val DEFAULT_FLUSH_TIMEOUT_MILLIS = 15_000L
    }

    suspend fun signOut(): SignOutOutcome {
        // 1. Push every local row. A task that only exists locally must not be erased.
        val flush = withTimeoutOrNull(flushTimeoutMillis) {
            taskRepository.flushLocalTasksToCloud()
        }
        if (flush == null) return SignOutOutcome.TasksNotSynced(null)
        if (flush is Result.Error) return SignOutOutcome.TasksNotSynced(flush.exception)

        // 2. Cancel the alarms before the session ends, so no reminder fires for an
        //    account that has already signed out.
        reminderScheduler.cancelAll()

        // 3. End the session. On failure the rows stay, so the user keeps their tasks.
        val signOut = session.signOut()
        if (signOut is Result.Error) {
            restoreReminders()
            return SignOutOutcome.SignOutFailed(signOut.exception)
        }

        // 4. Only now remove the rows: they are in the cloud and the session has ended.
        taskRepository.clearLocalTasks()
        return SignOutOutcome.SignedOut
    }

    /** Puts the alarms back after a failed sign-out, so the user's reminders still fire. */
    private suspend fun restoreReminders() {
        taskRepository.getTasksWithReminders().first().forEach { task ->
            reminderScheduler.schedule(task)
        }
    }
}
