package com.myapp.tadu.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.google.firebase.firestore.Exclude
import java.util.Date

@Entity(tableName = "task-table")
data class Task(
    @PrimaryKey(autoGenerate = true)
    var id: Long = 0L,
    @ColumnInfo(name = "task-title")
    var title: String = "",
    @ColumnInfo(name = "task-description")
    var description: String = "",
    @ColumnInfo(name = "task-date")
    var date: Long = Date().time,
    @ColumnInfo(name = "task-address")
    var address: String = "",
    @ColumnInfo(name = "task-priority")
    var priority: String = "",  // ADDED DEFAULT VALUE
    @ColumnInfo(name = "task-deadline")
    var deadline: String = Deadline.EMPTY,

    @ColumnInfo(name = "task-deleted")
    var isDeleted: Boolean = false,
    @ColumnInfo(name = "task-deletion-date")
    var deletionDate: Long? = null,
    @ColumnInfo(name = "task-completed")
    var isCompleted: Boolean = false,
    @ColumnInfo(name = "task-completion-date")
    var completionDate: Long? = null,

    @ColumnInfo(name = "task-label")
    var label: String = "",  // Changed to var

    @ColumnInfo(name = "task-reminder-time")
    var reminderTime: Long? = null,

    @ColumnInfo(name = "task-reminder-text")
    var reminderText: String? = null,

    // Uid of the account that owns the row. Rows written before this column existed keep
    // an empty value until the signed-in user claims them.
    @ColumnInfo(name = "task-owner", defaultValue = "")
    var ownerUid: String = "",

    // Time of the last local or remote write. The newest copy wins when two devices
    // changed the same task. `0` means the row was written before this column existed.
    @ColumnInfo(name = "task-updated-at", defaultValue = "0")
    var updatedAt: Long = 0L,

    // The updatedAt value the cloud is known to hold, or null when the row was never
    // confirmed there. It is local bookkeeping, so it is not sent to Firestore. Equal to
    // updatedAt means "nothing to upload"; a row like that which is missing from the
    // cloud was deleted on another device.
    @get:Exclude
    @ColumnInfo(name = "task-cloud-version")
    val cloudVersion: Long? = null
)