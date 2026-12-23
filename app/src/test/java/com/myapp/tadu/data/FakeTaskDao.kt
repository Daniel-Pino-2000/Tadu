package com.myapp.tadu.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * In-memory [TaskDao] for JVM tests.
 *
 * The read queries mirror the SQL in [TaskDao]. Writes that no test needs yet fail
 * loudly, so a test cannot silently depend on behaviour this fake does not model.
 */
class FakeTaskDao : TaskDao() {

    private val tasks = linkedMapOf<Long, Task>()
    private val rows = MutableStateFlow<List<Task>>(emptyList())

    /** Every stored row, in insertion order. */
    fun snapshot(): List<Task> = rows.value

    private fun publish() {
        rows.value = tasks.values.toList()
    }

    override suspend fun addTask(taskEntity: Task) {
        check(!tasks.containsKey(taskEntity.id)) { "duplicate id ${taskEntity.id}" }
        tasks[taskEntity.id] = taskEntity
        publish()
    }

    override suspend fun upsertTask(task: Task) {
        tasks[task.id] = task
        publish()
    }

    override fun getAllTasks(): Flow<List<Task>> = rows

    override suspend fun getAllTasksOnce(): List<Task> = tasks.values.toList()

    override suspend fun updateDeadline(id: Long, deadline: String) {
        val task = tasks[id] ?: error("No task with id $id")
        tasks[id] = task.copy(deadline = deadline)
        publish()
    }

    override fun getTaskById(id: Long): Flow<Task?> = rows.map { list ->
        list.firstOrNull { it.id == id }
    }

    override suspend fun clearAllTasks() {
        tasks.clear()
        publish()
    }

    override fun getActiveTasks(): Flow<List<Task>> = rows.map { list ->
        list.filter { !it.isDeleted }
    }

    override fun getPendingTasks(): Flow<List<Task>> = rows.map { list ->
        list.filter { !it.isDeleted && !it.isCompleted }
    }

    override fun getTasksWithReminders(): Flow<List<Task>> = rows.map { list ->
        list.filter { it.reminderTime != null && !it.isDeleted && !it.isCompleted }
    }

    override fun getDeletedTasks(): Flow<List<Task>> = rows.map { list ->
        list.filter { it.isDeleted && !it.isCompleted }
    }

    override fun getCompletedTasks(): Flow<List<Task>> = rows.map { list ->
        list.filter { !it.isDeleted && it.isCompleted }
    }

    override fun getFinishedTasks(): Flow<List<Task>> = rows.map { list ->
        list.filter { it.isDeleted || it.isCompleted }
    }

    override fun getPendingTaskCount(): Flow<Int> = getPendingTasks().map { it.size }

    override fun getCompletedTaskCount(): Flow<Int> = getCompletedTasks().map { it.size }

    override fun getAllLabels(uid: String?): Flow<List<String>> = rows.map { list ->
        list.filter { !it.isDeleted && (uid == null || it.ownerUid == uid || it.ownerUid.isEmpty()) }
            .map { it.label }
            .distinct()
            .sorted()
    }

    override suspend fun claimOrphanTasks(uid: String) {
        val claimed = tasks.mapValues { (_, task) ->
            if (task.ownerUid.isEmpty()) task.copy(ownerUid = uid) else task
        }
        tasks.clear()
        tasks.putAll(claimed)
        publish()
    }

    override fun getTasksByLabel(label: String): Flow<List<Task>> = rows.map { list ->
        list.filter { it.label == label && !it.isDeleted }
    }

    override suspend fun updateATask(taskEntity: Task) {
        if (!tasks.containsKey(taskEntity.id)) return
        tasks[taskEntity.id] = taskEntity
        publish()
    }

    override suspend fun deleteATask(taskEntity: Task) {
        tasks.remove(taskEntity.id)
        publish()
    }

    override suspend fun markInCloud(id: Long, version: Long) {
        val task = tasks[id] ?: return
        tasks[id] = task.copy(cloudVersion = version)
        publish()
    }

    override suspend fun softDeleteTask(id: Long, timestamp: Long) {
        val task = tasks[id] ?: return
        tasks[id] = task.copy(isDeleted = true, deletionDate = timestamp, updatedAt = timestamp)
        publish()
    }

    override suspend fun markTaskCompleted(id: Long, timestamp: Long) {
        val task = tasks[id] ?: return
        tasks[id] = task.copy(isCompleted = true, completionDate = timestamp, updatedAt = timestamp)
        publish()
    }

    override suspend fun markTaskPending(id: Long, timestamp: Long) {
        val task = tasks[id] ?: return
        tasks[id] = task.copy(isCompleted = false, completionDate = null, updatedAt = timestamp)
        publish()
    }

    override suspend fun restoreTask(id: Long, timestamp: Long) {
        val task = tasks[id] ?: return
        tasks[id] = task.copy(
            isDeleted = false,
            deletionDate = null,
            isCompleted = false,
            completionDate = null,
            updatedAt = timestamp,
        )
        publish()
    }

    override suspend fun permanentlyDeleteOldTasks(cutoffTime: Long) {
        notUsed()
    }

    private fun notUsed(): Nothing = error("FakeTaskDao does not implement this write")
}
