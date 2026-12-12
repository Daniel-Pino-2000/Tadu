package com.myapp.tadu.data

import com.myapp.tadu.data.remote.FakeSessionController
import com.myapp.tadu.data.remote.FakeTaskCloudService
import com.myapp.tadu.notifications.ReminderScheduler
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SignOutManagerTest {

    private val dao = FakeTaskDao()
    private val cloud = FakeTaskCloudService()
    private val repository = TaskRepository(dao, cloud, CoroutineScope(Dispatchers.Unconfined))
    private val session = FakeSessionController()
    private val scheduler = RecordingScheduler()
    private val manager = SignOutManager(repository, session, scheduler, flushTimeoutMillis = 200)

    /** Stores a task locally only, the way an offline write does. */
    private suspend fun localTask(title: String = "Offline task"): Task {
        cloud.failWrites = true
        val task = repository.addTask(Task(title = title))
        cloud.failWrites = false
        return task
    }

    @Test
    fun `logout uploads every local task before it clears them`(): Unit = runBlocking {
        localTask()
        localTask("Second task")

        val outcome = manager.signOut()

        assertEquals(SignOutOutcome.SignedOut, outcome)
        assertEquals(setOf("Offline task", "Second task"), cloud.saved.map { it.title }.toSet())
        assertTrue(dao.snapshot().isEmpty())
        assertTrue(session.signedOut)
        assertTrue(scheduler.cancelledAll)
    }

    @Test
    fun `logout keeps the tasks when one cannot be uploaded`(): Unit = runBlocking {
        localTask()
        cloud.failWrites = true

        val outcome = manager.signOut()

        assertTrue(outcome is SignOutOutcome.TasksNotSynced)
        assertEquals(1, dao.snapshot().size)
        assertFalse(session.signedOut)
        assertFalse(scheduler.cancelledAll)
    }

    @Test
    fun `logout keeps the tasks when the upload hangs`(): Unit = runBlocking {
        localTask()
        val gate = CompletableDeferred<Unit>()
        cloud.writeGate = gate

        val outcome = manager.signOut()
        gate.complete(Unit)

        assertTrue(outcome is SignOutOutcome.TasksNotSynced)
        assertEquals(1, dao.snapshot().size)
        assertFalse(session.signedOut)
    }

    @Test
    fun `a failed sign-out keeps the user signed in and restores the reminders`(): Unit = runBlocking {
        val task = repository.addTask(
            Task(title = "Call mom", reminderTime = 1_700_000_000_000L)
        )
        session.failSignOut = true

        val outcome = manager.signOut()

        assertTrue(outcome is SignOutOutcome.SignOutFailed)
        assertEquals(1, dao.snapshot().size)
        assertFalse(session.signedOut)
        // The alarms were cancelled before the attempt, so they must come back.
        assertTrue(scheduler.cancelledAll)
        assertEquals(listOf(task.id), scheduler.scheduled.map { it.id })
    }
}

/** Records what the logout sequence does to the alarms. */
private class RecordingScheduler : ReminderScheduler {
    var cancelledAll = false
    val scheduled = mutableListOf<Task>()

    override suspend fun schedule(task: Task) {
        scheduled += task
    }

    override suspend fun cancel(task: Task) = Unit

    override suspend fun cancelAll() {
        cancelledAll = true
    }
}
