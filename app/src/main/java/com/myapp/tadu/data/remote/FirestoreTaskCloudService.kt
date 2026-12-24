package com.myapp.tadu.data.remote

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import com.myapp.tadu.data.Task
import com.myapp.tadu.logging.toRedactedTrace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/**
 * Firestore implementation of [TaskCloudService].
 *
 * Firestore failures are caught here, logged, and returned as [Result.Error]. A failed
 * mirror write must never reach the UI as an exception: Room stays the source of truth.
 * There is no retry queue yet; see the known debt in `docs/ARCHITECTURE.md`.
 */
class FirestoreTaskCloudService(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) : TaskCloudService {

    private companion object {
        const val TAG = "TaskCloudService"
        const val NO_USER = "No signed-in user"
    }

    private fun userTasksCollection() =
        auth.currentUser?.let { user ->
            db.collection("users").document(user.uid).collection("tasks")
        }

    override suspend fun saveTask(task: Task): Result<Unit> {
        val collection = userTasksCollection()
            ?: return Result.Error(IllegalStateException(NO_USER))
        return attempt("Failed to save task ${task.id}") {
            collection.document(task.id.toString()).set(task, SetOptions.merge()).await()
            Unit
        }
    }

    override suspend fun deleteTask(task: Task): Result<Unit> {
        val collection = userTasksCollection()
            ?: return Result.Error(IllegalStateException(NO_USER))
        return attempt("Failed to delete task ${task.id}") {
            collection.document(task.id.toString()).delete().await()
            Unit
        }
    }

    override suspend fun getAllTasks(): Result<CloudSnapshot> {
        val collection = userTasksCollection()
            ?: return Result.Error(IllegalStateException(NO_USER))
        return attempt("Failed to read tasks") {
            val snapshot = collection.get().await()
            CloudSnapshot(
                tasks = snapshot.documents.mapNotNull { it.toObject(Task::class.java) },
                isComplete = !snapshot.metadata.isFromCache,
            )
        }
    }

    private suspend fun <T> attempt(operation: String, block: suspend () -> T): Result<T> = try {
        Result.Success(block())
    } catch (e: CancellationException) {
        // Cancelling the sync scope is not a cloud failure: let it propagate.
        throw e
    } catch (e: Exception) {
        // Firestore messages can quote document paths (with the user id) or field values.
        val code = (e as? FirebaseFirestoreException)?.code
        Log.w(TAG, "$operation (code: $code): ${e.toRedactedTrace()}")
        Result.Error(e)
    }
}
