package com.myapp.tadu.ui

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.myapp.tadu.data.SignOutManager
import com.myapp.tadu.data.Task
import com.myapp.tadu.data.TaskDatabase
import com.myapp.tadu.data.TaskRepository
import com.myapp.tadu.data.remote.CloudSnapshot
import com.myapp.tadu.data.remote.Result
import com.myapp.tadu.data.remote.SessionController
import com.myapp.tadu.data.remote.TaskCloudService
import com.myapp.tadu.data.remote.UserRepository
import com.myapp.tadu.notifications.ReminderScheduler
import com.myapp.tadu.settings.SettingsViewModel
import com.myapp.tadu.settings.createSettingsRepository
import com.myapp.tadu.view_model.AuthViewModel
import com.myapp.tadu.view_model.TaskViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * The real screens on an in-memory database, with no account and no network.
 *
 * Only the cloud, the alarms, and the session are faked, so the tests cover Room, the
 * ViewModels, and Compose together.
 */
class UiTestEnvironment(
    onSignOut: () -> Unit = {},
) {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private val database = Room.inMemoryDatabaseBuilder(context, TaskDatabase::class.java).build()

    val repository = TaskRepository(database.taskDao(), NoCloud)

    val taskViewModel = TaskViewModel(repository, NoAlarms)

    val settingsViewModel = SettingsViewModel(context.createSettingsRepository())

    val authViewModel: AuthViewModel by lazy {
        val users = UserRepository(FirebaseAuth.getInstance(), FirebaseFirestore.getInstance())
        val session = object : SessionController {
            override suspend fun signOut(): Result<Unit> {
                onSignOut()
                return Result.Success(Unit)
            }
        }
        AuthViewModel(
            taskRepository = repository,
            reminderScheduler = NoAlarms,
            userRepository = users,
            signOutManager = SignOutManager(repository, session, NoAlarms),
        )
    }

    fun insert(vararg tasks: Task): List<Task> = runBlocking { tasks.map { repository.addTask(it) } }

    fun allTasks(): List<Task> = runBlocking { repository.getTasks().first() }

    fun close() = database.close()

    private object NoCloud : TaskCloudService {
        override suspend fun saveTask(task: Task) = Result.Success(Unit)
        override suspend fun deleteTask(task: Task) = Result.Success(Unit)
        override suspend fun getAllTasks() = Result.Success(CloudSnapshot(emptyList(), isComplete = false))
    }

    private object NoAlarms : ReminderScheduler {
        override suspend fun schedule(task: Task) = Unit
        override suspend fun cancel(task: Task) = Unit
        override suspend fun cancelAll() = Unit
    }
}
