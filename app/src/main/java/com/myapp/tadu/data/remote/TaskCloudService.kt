package com.myapp.tadu.data.remote

import com.myapp.tadu.data.Task

/**
 * The user's cloud copy of the task list.
 *
 * Implementations must not throw: a network, quota, or rules failure is returned as
 * [Result.Error] so the caller can keep working from the local database.
 */
interface TaskCloudService {
    suspend fun saveTask(task: Task): Result<Unit>
    suspend fun deleteTask(task: Task): Result<Unit>
    suspend fun getAllTasks(): Result<CloudSnapshot>
}

/**
 * The tasks read from the cloud.
 *
 * [isComplete] is false when the device was offline and the answer came from Firestore's
 * local cache. A task missing from such a list may still exist, so it must not be deleted.
 */
data class CloudSnapshot(val tasks: List<Task>, val isComplete: Boolean)
