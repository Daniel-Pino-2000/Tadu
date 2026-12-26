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
import com.myapp.tadu.time.CurrentDate
import com.myapp.tadu.view_model.AuthViewModel
import com.myapp.tadu.view_model.TaskViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.time.Clock
import java.time.Duration
import java.util.concurrent.atomic.AtomicInteger

/**
 * The real screens on an in-memory database, with no account and no network.
 *
 * Only the cloud, the alarms, and the session are faked, so the tests cover Room, the
 * ViewModels, and Compose together.
 */
class UiTestEnvironment(
    onSignOut: () -> Unit = {},
    private val onCloudSave: suspend () -> Unit = {},
) {
    private val context: Context = ApplicationProvider.getApplicationContext()

    /**
     * Never closed: it lives in memory and goes away with the test process.
     *
     * Closing the screen does not stop all work on it. A write from a ViewModel, its cloud mirror,
     * or a query that the screen started can still run on a background thread, and on a closed
     * database that throws and crashes the whole test run.
     */
    private val database = Room.inMemoryDatabaseBuilder(context, TaskDatabase::class.java).build()

    /** How many times a task was deleted in the cloud. */
    val cloudDeletes = AtomicInteger()

    val repository = TaskRepository(database.taskDao(), NoCloud())

    private val clockOffset = MutableStateFlow(Duration.ZERO)

    private val currentDate = CurrentDate(changes = clockOffset.map { }) {
        Clock.offset(Clock.systemDefaultZone(), clockOffset.value)
    }

    val taskViewModel = TaskViewModel(repository, NoAlarms, currentDate)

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

    /** Sets how far the app's clock is ahead, as if the app stayed open for [time]. */
    fun moveClockBy(time: Duration) {
        clockOffset.value = time
    }

    fun allTasks(): List<Task> = runBlocking { repository.getTasks().first() }

    /**
     * Waits until the stored tasks match [condition], without moving the Compose clock.
     *
     * A snackbar lives on that clock, so a wait that moves it can outlast the Undo action while
     * the database is still slow.
     */
    fun waitForTasks(condition: (List<Task>) -> Boolean) {
        runBlocking { withTimeout(UI_WAIT_MILLIS) { repository.getTasks().first(condition) } }
    }

    private inner class NoCloud : TaskCloudService {
        override suspend fun saveTask(task: Task): Result<Unit> {
            onCloudSave()
            return Result.Success(Unit)
        }
        override suspend fun deleteTask(task: Task): Result<Unit> {
            cloudDeletes.incrementAndGet()
            return Result.Success(Unit)
        }
        override suspend fun getAllTasks() = Result.Success(CloudSnapshot(emptyList(), isComplete = false))
    }

    private object NoAlarms : ReminderScheduler {
        override suspend fun schedule(task: Task) = Unit
        override suspend fun cancel(task: Task) = Unit
        override suspend fun cancelAll() = Unit
    }
}
