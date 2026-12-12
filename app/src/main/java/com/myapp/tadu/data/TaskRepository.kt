package com.myapp.tadu.data

import com.myapp.tadu.data.remote.Result
import com.myapp.tadu.data.remote.TaskCloudService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.util.UUID

class TaskRepository(
    private val taskDao: TaskDao,
    private val cloudService: TaskCloudService,
    /**
     * Runs the best-effort Firestore mirror. Local writes happen on the caller's
     * coroutine, so a slow or offline network never delays the local result.
     */
    private val syncScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    /**
     * Serialises local writes with [clearLocalTasks]. A pull reads [sessionVersion]
     * before the network call; if a clear runs while the read is in flight, the pull
     * drops its rows instead of writing the previous user's data back.
     */
    private val localWriteMutex = Mutex()
    private var sessionVersion = 0L
    /**
     * Inserts a new task and mirrors it to the cloud.
     *
     * The id is assigned here when the caller leaves it at `0`, so the returned instance
     * is the only one that carries the real id. Callers must use it for follow-up work,
     * for example scheduling the task's reminder.
     */
    suspend fun addTask(task: Task): Task {
        // Assign a stable id if this is a new task. A random Long keeps ids unique
        // across devices, which a Room auto-increment value would not.
        val taskWithId = if (task.id == 0L) {
            task.copy(id = UUID.randomUUID().mostSignificantBits and Long.MAX_VALUE)
        } else {
            task
        }

        val stored = withIsoDeadline(taskWithId)
        taskDao.addTask(stored)
        mirror { cloudService.saveTask(stored) }
        return stored
    }

    // Get tasks
    fun getTasks(): Flow<List<Task>> = taskDao.getAllTasks()
    fun getPendingTasks(): Flow<List<Task>> = taskDao.getPendingTasks()
    fun getCompletedTasks(): Flow<List<Task>> = taskDao.getCompletedTasks()
    fun getDeletedTasks(): Flow<List<Task>> = taskDao.getDeletedTasks()
    fun getFinishedTasks(): Flow<List<Task>> = taskDao.getFinishedTasks()
    fun getTasksWithReminders(): Flow<List<Task>> = taskDao.getTasksWithReminders()
    fun getAllLabels(): Flow<List<String>> = taskDao.getAllLabels()
    fun getTasksByLabel(label: String): Flow<List<Task>> = taskDao.getTasksByLabel(label)
    fun getTaskById(id: Long): Flow<Task?> = taskDao.getTaskById(id)

    // Soft delete a task
    suspend fun softDeleteTask(taskId: Long) {
        taskDao.softDeleteTask(taskId)
        // Another delete may have removed the row already; then there is nothing to mirror.
        taskDao.getTaskById(taskId).first()?.let { task -> mirror { cloudService.saveTask(task) } }
    }

    // Mark a task as completed
    suspend fun markTaskCompleted(taskId: Long) {
        taskDao.markTaskCompleted(taskId)
        taskDao.getTaskById(taskId).first()?.let { task -> mirror { cloudService.saveTask(task) } }
    }

    // Mark a task as pending (uncompleted)
    suspend fun markTaskPending(taskId: Long) {
        taskDao.markTaskPending(taskId)
        taskDao.getTaskById(taskId).first()?.let { task -> mirror { cloudService.saveTask(task) } }
    }

    // Restore a deleted task
    suspend fun restoreTask(taskId: Long) {
        taskDao.restoreTask(taskId)
        taskDao.getTaskById(taskId).first()?.let { task -> mirror { cloudService.saveTask(task) } }
    }

    // Update a task
    suspend fun updateATask(task: Task) {
        val stored = withIsoDeadline(task)
        taskDao.updateATask(stored)
        mirror { cloudService.saveTask(stored) }
    }

    // Delete a task permanently
    suspend fun deleteATask(task: Task) {
        taskDao.deleteATask(task)
        mirror { cloudService.deleteTask(task) }
    }

    /**
     * Pulls the cloud copy into Room.
     *
     * Room stays the source of truth, so a failed pull leaves the local rows untouched
     * and only reports `false`. A pull that started before [clearLocalTasks] also reports
     * `false` and writes nothing, so it cannot restore the previous user's rows. Merge
     * rules for edits made on two devices are still open (see `docs/ARCHITECTURE.md`).
     */
    suspend fun syncFromCloud(): Boolean {
        val version = localWriteMutex.withLock { sessionVersion }
        return when (val result = cloudService.getAllTasks()) {
            is Result.Success -> localWriteMutex.withLock {
                if (version != sessionVersion) {
                    false
                } else {
                    result.data.forEach { remote ->
                        val task = withIsoDeadline(remote)
                        taskDao.upsertTask(task)
                        if (task != remote) mirror { cloudService.saveTask(task) }
                    }
                    true
                }
            }
            is Result.Error -> false
        }
    }

    /**
     * Rewrites deadlines stored as display text by older versions into ISO local dates.
     *
     * The migration runs once per process start. A value that cannot be read is left
     * untouched: the UI marks it as needing a new date, so the user does not lose a
     * record silently.
     */
    suspend fun normalizeStoredDeadlines() {
        val currentYear = LocalDate.now().year
        taskDao.getAllTasksOnce().forEach { task ->
            val normalized = Deadline.normalize(task.deadline, currentYear) ?: return@forEach
            if (normalized != task.deadline) taskDao.updateDeadline(task.id, normalized)
        }
    }

    /**
     * Pushes every local row to Firestore.
     *
     * Sign-out calls this first: a task that only exists in Room would be lost when the
     * local table is erased. Stops at the first failure and returns it, so the caller can
     * keep the local rows instead of clearing them. Writes are sequential to keep the
     * failure easy to report.
     */
    suspend fun flushLocalTasksToCloud(): Result<Unit> {
        taskDao.getAllTasksOnce().forEach { task ->
            val result = cloudService.saveTask(withIsoDeadline(task))
            if (result is Result.Error) return result
        }
        return Result.Success(Unit)
    }

    /**
     * Wipes the local table and starts a new local session, so a pull that is already
     * in flight cannot write rows after the wipe.
     */
    suspend fun clearLocalTasks() = localWriteMutex.withLock {
        sessionVersion += 1
        taskDao.clearAllTasks()
    }

    /**
     * Mirrors one write to Firestore without blocking the caller.
     *
     * A Firestore write does not complete while the device is offline, so awaiting it
     * would stop a new task's reminder from being scheduled. Failures are logged by the
     * cloud service; the outbox in `docs/ARCHITECTURE.md` will make retries durable.
     */
    private fun mirror(write: suspend () -> Unit) {
        syncScope.launch { write() }
    }

    /**
     * Writes only span ISO dates. A legacy display value is converted here, and an
     * unreadable one is kept so the user can pick the deadline again.
     */
    private fun withIsoDeadline(task: Task): Task {
        val normalized = Deadline.normalize(task.deadline, LocalDate.now().year) ?: return task
        return if (normalized == task.deadline) task else task.copy(deadline = normalized)
    }
}
