package com.myapp.tadu.data.remote

import com.myapp.tadu.data.Task
import kotlinx.coroutines.CompletableDeferred

/** In-memory [TaskCloudService] that can be told to fail, for JVM tests. */
class FakeTaskCloudService : TaskCloudService {

    val saved = mutableListOf<Task>()
    val deleted = mutableListOf<Task>()
    var remote: List<Task> = emptyList()

    var failWrites = false
    var failReads = false

    /** When true, reads answer from the cache, so a missing task proves nothing. */
    var offline = false
    var readCalls = 0

    /** When set, a read waits here, so a test can act while the pull is in flight. */
    var readGate: CompletableDeferred<Unit>? = null

    /** When set, a write waits here, so a test can act while the write is in flight. */
    var writeGate: CompletableDeferred<Unit>? = null

    override suspend fun saveTask(task: Task): Result<Unit> {
        writeGate?.await()
        if (failWrites) return Result.Error(IllegalStateException("cloud write failed"))
        saved += task
        return Result.Success(Unit)
    }

    override suspend fun deleteTask(task: Task): Result<Unit> {
        if (failWrites) return Result.Error(IllegalStateException("cloud write failed"))
        deleted += task
        return Result.Success(Unit)
    }

    override suspend fun getAllTasks(): Result<CloudSnapshot> {
        readCalls++
        readGate?.await()
        if (failReads) return Result.Error(IllegalStateException("cloud read failed"))
        return Result.Success(CloudSnapshot(remote, isComplete = !offline))
    }
}
