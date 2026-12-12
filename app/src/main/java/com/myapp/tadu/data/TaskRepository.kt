package com.myapp.tadu.data

import com.myapp.tadu.data.remote.Result
import com.myapp.tadu.data.remote.TaskCloudService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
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
    /**
     * Uid of the signed-in account. Every local row is stamped with it on write and
     * filtered by it on read, so two accounts never see each other's tasks.
     *
     * `null` means "no session is known", which the JVM tests use: they then run without
     * scoping, the behaviour before this column existed.
     */
    private val currentUserId: () -> String? = { null },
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

        val stored = stamped(taskWithId)
        taskDao.addTask(stored)
        mirror { cloudService.saveTask(stored) }
        return stored
    }

    // Get tasks. Each read only returns rows that belong to the signed-in account.
    fun getTasks(): Flow<List<Task>> = visible(taskDao.getAllTasks())
    fun getPendingTasks(): Flow<List<Task>> = visible(taskDao.getPendingTasks())
    fun getCompletedTasks(): Flow<List<Task>> = visible(taskDao.getCompletedTasks())
    fun getDeletedTasks(): Flow<List<Task>> = visible(taskDao.getDeletedTasks())
    fun getFinishedTasks(): Flow<List<Task>> = visible(taskDao.getFinishedTasks())
    fun getTasksWithReminders(): Flow<List<Task>> = visible(taskDao.getTasksWithReminders())
    fun getAllLabels(): Flow<List<String>> = taskDao.getAllLabels(currentUserId())
    fun getTasksByLabel(label: String): Flow<List<Task>> = visible(taskDao.getTasksByLabel(label))
    fun getTaskById(id: Long): Flow<Task?> = taskDao.getTaskById(id).map { task ->
        task?.takeIf { isVisible(it) }
    }

    // Soft delete a task
    suspend fun softDeleteTask(taskId: Long) {
        // The same time stamps the delete and the write, so a pull can order them.
        val now = System.currentTimeMillis()
        taskDao.softDeleteTask(taskId, now)
        // Another delete may have removed the row already; then there is nothing to mirror.
        taskDao.getTaskById(taskId).first()?.let { task -> mirror { cloudService.saveTask(task) } }
    }

    // Mark a task as completed
    suspend fun markTaskCompleted(taskId: Long) {
        taskDao.markTaskCompleted(taskId, System.currentTimeMillis())
        taskDao.getTaskById(taskId).first()?.let { task -> mirror { cloudService.saveTask(task) } }
    }

    // Mark a task as pending (uncompleted)
    suspend fun markTaskPending(taskId: Long) {
        taskDao.markTaskPending(taskId, System.currentTimeMillis())
        taskDao.getTaskById(taskId).first()?.let { task -> mirror { cloudService.saveTask(task) } }
    }

    // Restore a deleted task
    suspend fun restoreTask(taskId: Long) {
        taskDao.restoreTask(taskId, System.currentTimeMillis())
        taskDao.getTaskById(taskId).first()?.let { task -> mirror { cloudService.saveTask(task) } }
    }

    // Update a task
    suspend fun updateATask(task: Task) {
        val stored = stamped(task)
        taskDao.updateATask(stored)
        mirror { cloudService.saveTask(stored) }
    }

    // Delete a task permanently
    suspend fun deleteATask(task: Task) {
        taskDao.deleteATask(task)
        mirror { cloudService.deleteTask(task) }
    }

    /**
     * Pulls the cloud copy into Room and merges it, newest write wins.
     *
     * Room stays the source of truth, so a failed pull leaves the local rows untouched
     * and only reports `false`. A pull that started before [clearLocalTasks] also reports
     * `false` and writes nothing, so it cannot restore the previous user's rows. The merge
     * rules are in [mergePulledTasks].
     */
    suspend fun syncFromCloud(): Boolean {
        val version = localWriteMutex.withLock { sessionVersion }
        return when (val result = cloudService.getAllTasks()) {
            is Result.Success -> localWriteMutex.withLock {
                if (version != sessionVersion) {
                    false
                } else {
                    mergePulledTasks(result.data)
                    true
                }
            }
            is Result.Error -> false
        }
    }

    /**
     * Merges a cloud snapshot into Room. The copy with the newer [Task.updatedAt] wins:
     *
     * - A newer remote row replaces the local row. That covers an edit from another
     *   device and a remote delete, because a delete is a row with `isDeleted` set.
     * - A newer local row is kept and pushed, so an offline edit is not reverted.
     * - Equal times take the remote row. Two devices that hold the same state then end
     *   on the same copy instead of pushing each other's version back and forth.
     * - A row that exists only locally is kept and pushed: it never reached the cloud,
     *   or it was written after the snapshot was taken.
     *
     * Only the signed-in account's rows take part. A leftover row from another account
     * on the same device is not compared and not pushed to the cloud.
     */
    private suspend fun mergePulledTasks(remote: List<Task>) {
        val localById = taskDao.getAllTasksOnce()
            .filter { isPushable(it) }
            .associateBy { it.id }

        remote.forEach { remoteTask ->
            val incoming = owned(withIsoDeadline(remoteTask))
            val local = localById[incoming.id]
            if (local != null && local.updatedAt > incoming.updatedAt) {
                mirror { cloudService.saveTask(local) }
            } else {
                taskDao.upsertTask(incoming)
                // A legacy deadline was rewritten on the way in, so store the ISO value
                // in the cloud too instead of leaving the old text there.
                if (incoming != remoteTask) mirror { cloudService.saveTask(incoming) }
            }
        }

        val remoteIds = remote.mapTo(HashSet()) { it.id }
        localById.values
            .filter { it.id !in remoteIds }
            .forEach { local -> mirror { cloudService.saveTask(local) } }
    }

    /**
     * Gives the rows written before the owner column existed to the signed-in account.
     *
     * Without this an upgrade would hide the current user's own tasks, because their rows
     * would keep an empty owner. It runs once per process start, next to the deadline
     * migration.
     */
    suspend fun claimLegacyTasks() {
        val uid = currentUserId() ?: return
        taskDao.claimOrphanTasks(uid)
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
     * Pushes every local row of the signed-in account to Firestore.
     *
     * Sign-out calls this first: a task that only exists in Room would be lost when the
     * local table is erased. Stops at the first failure and returns it, so the caller can
     * keep the local rows instead of clearing them. Writes are sequential to keep the
     * failure easy to report.
     *
     * Rows owned by another account are skipped. A row left behind by a failed logout
     * must not land in the next user's Firestore document.
     */
    suspend fun flushLocalTasksToCloud(): Result<Unit> {
        taskDao.getAllTasksOnce().filter { isPushable(it) }.forEach { task ->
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
     * Stamps a local write with the owner and the write time. The time decides which copy
     * wins when the same task was changed on two devices.
     */
    private fun stamped(task: Task, now: Long = System.currentTimeMillis()): Task =
        owned(withIsoDeadline(task)).copy(updatedAt = now)

    /**
     * Stamps a row with the signed-in account, so a later read can tell whose task it is.
     * Without a session the row keeps the owner it already has.
     */
    private fun owned(task: Task): Task {
        val uid = currentUserId() ?: return task
        return if (task.ownerUid == uid) task else task.copy(ownerUid = uid)
    }

    /**
     * Keeps the rows that belong to the signed-in account. An unowned row stays visible,
     * so a task written during the upgrade is not hidden before it is claimed.
     */
    private fun isVisible(task: Task): Boolean {
        val uid = currentUserId() ?: return true
        return task.ownerUid == uid || task.ownerUid.isEmpty()
    }

    /**
     * True when the row may be sent to Firestore for the signed-in account.
     *
     * It is the same rule as [isVisible]: the account's own rows, plus the unowned rows
     * that [claimLegacyTasks] gives to this account. A row owned by another account stays
     * on the device and is never uploaded.
     */
    private fun isPushable(task: Task): Boolean = isVisible(task)

    private fun visible(tasks: Flow<List<Task>>): Flow<List<Task>> =
        tasks.map { list -> list.filter { isVisible(it) } }

    /**
     * Writes only span ISO dates. A legacy display value is converted here, and an
     * unreadable one is kept so the user can pick the deadline again.
     */
    private fun withIsoDeadline(task: Task): Task {
        val normalized = Deadline.normalize(task.deadline, LocalDate.now().year) ?: return task
        return if (normalized == task.deadline) task else task.copy(deadline = normalized)
    }
}
