package com.myapp.tadu.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
abstract class TaskDao {

    // ABORT is deliberate: a duplicate id must fail loudly instead of dropping the row.
    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun addTask(taskEntity: Task)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertTask(task: Task)


    // Get active tasks only
    @Query("SELECT * FROM `task-table` WHERE `task-deleted` = 0")
    abstract fun getActiveTasks(): Flow<List<Task>>

    // Loads all task from the task table
    @Query("Select * from `task-table`")
    abstract fun getAllTasks():Flow<List<Task>>

    // One-off read for migration work, not for the UI.
    @Query("Select * from `task-table`")
    abstract suspend fun getAllTasksOnce(): List<Task>

    // Used by the deadline migration, which rewrites legacy display text in place.
    @Query("UPDATE `task-table` SET `task-deadline` = :deadline WHERE id = :id")
    abstract suspend fun updateDeadline(id: Long, deadline: String)

    // Records which version of the row the cloud holds. It is not an edit, so the write
    // time stays the same.
    @Query("UPDATE `task-table` SET `task-cloud-version` = :version WHERE id = :id")
    abstract suspend fun markInCloud(id: Long, version: Long)

    @Update
    abstract suspend fun updateATask(taskEntity: Task)

    // Hard delete (permanently remove from database)
    @Delete
    abstract suspend fun deleteATask(taskEntity: Task)

    // Soft delete (mark as deleted). Both dates move with the write, so a pull can tell
    // a newer delete from an older edit.
    @Query("UPDATE `task-table` SET `task-deleted` = 1, `task-deletion-date` = :timestamp, `task-updated-at` = :timestamp WHERE id = :id")
    abstract suspend fun softDeleteTask(id: Long, timestamp: Long = System.currentTimeMillis())

    // Null when the row is gone, for example after two quick deletes.
    @Query("Select * from `task-table` where id =:id")
    abstract fun getTaskById(id: Long): Flow<Task?>

    @Query("Select * from `task-table` where `task-deleted` = 0 AND `task-completed` = 0")
    abstract fun  getPendingTasks():Flow<List<Task>>

    @Query("Select * from `task-table` where `task-reminder-time` IS NOT NULL AND `task-deleted` = 0 AND `task-completed` = 0  ")
    abstract fun getTasksWithReminders():Flow<List<Task>>

    @Query("Select * from `task-table` where `task-deleted` = 1 AND `task-completed` = 0")
    abstract fun  getDeletedTasks():Flow<List<Task>>

    @Query("Select * from `task-table` where `task-deleted` = 0 AND `task-completed` = 1")
    abstract fun  getCompletedTasks():Flow<List<Task>>

    @Query("Select * from `task-table` where `task-deleted` = 1 OR `task-completed` = 1")
    abstract fun  getFinishedTasks():Flow<List<Task>>

    // Mark task as completed
    @Query("UPDATE `task-table` SET `task-completed` = 1, `task-completion-date` = :timestamp, `task-updated-at` = :timestamp WHERE id = :id")
    abstract suspend fun markTaskCompleted(id: Long, timestamp: Long = System.currentTimeMillis())

    // Mark task as pending (uncompleted)
    @Query("UPDATE `task-table` SET `task-completed` = 0, `task-completion-date` = NULL, `task-updated-at` = :timestamp WHERE id = :id")
    abstract suspend fun markTaskPending(id: Long, timestamp: Long = System.currentTimeMillis())

    // Restore deleted task
    @Query("UPDATE `task-table` SET `task-deleted` = 0, `task-deletion-date` = NULL, `task-completed` = 0, `task-completion-date` = NULL, `task-updated-at` = :timestamp WHERE id = :id")
    abstract suspend fun restoreTask(id: Long, timestamp: Long = System.currentTimeMillis())

    // Permanently delete old completed/deleted tasks
    @Query("DELETE FROM `task-table` WHERE (`task-deleted` = 1 OR `task-completed` = 1) AND (`task-deletion-date` < :cutoffTime OR `task-completion-date` < :cutoffTime)")
    abstract suspend fun permanentlyDeleteOldTasks(cutoffTime: Long)

    // Get task count by status
    @Query("SELECT COUNT(*) FROM `task-table` WHERE `task-deleted` = 0 AND `task-completed` = 0")
    abstract fun getPendingTaskCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM `task-table` WHERE `task-completed` = 1 AND `task-deleted` = 0")
    abstract fun getCompletedTaskCount(): Flow<Int>

    // 1. Get all unique labels (for dropdown/filter options). A null uid means "no
    // scoping", which the unit tests use; unowned rows stay visible until claimed.
    @Query(
        "SELECT DISTINCT `task-label` FROM `task-table` WHERE `task-deleted` = 0 " +
            "AND (:uid IS NULL OR `task-owner` = :uid OR `task-owner` = '') ORDER BY `task-label`"
    )
    abstract fun getAllLabels(uid: String?): Flow<List<String>>

    // Gives rows written before the owner column existed to the signed-in user, so an
    // upgrade does not hide the current user's tasks.
    @Query("UPDATE `task-table` SET `task-owner` = :uid WHERE `task-owner` = ''")
    abstract suspend fun claimOrphanTasks(uid: String)

    // 2. Get tasks by specific label
    @Query("SELECT * FROM `task-table` WHERE `task-label` = :label AND `task-deleted` = 0")
    abstract fun getTasksByLabel(label: String): Flow<List<Task>>

    @Query("DELETE FROM `task-table`")
    abstract suspend fun clearAllTasks()

}