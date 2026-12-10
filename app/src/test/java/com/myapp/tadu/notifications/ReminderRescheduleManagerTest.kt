package com.myapp.tadu.notifications

import com.myapp.tadu.data.FakeTaskDao
import com.myapp.tadu.data.Task
import com.myapp.tadu.data.TaskRepository
import com.myapp.tadu.data.remote.FakeTaskCloudService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderRescheduleManagerTest {

    private val dao = FakeTaskDao()
    private val repository = TaskRepository(dao, FakeTaskCloudService(), CoroutineScope(Dispatchers.Unconfined))
    private val scheduler = RecordingReminderScheduler()
    private val notificationsEnabled = MutableStateFlow(true)
    private val now = 1_000_000L
    private val manager = ReminderRescheduleManager(
        taskRepository = repository,
        scheduler = scheduler,
        notificationsEnabled = notificationsEnabled,
        clock = { now },
    )

    @Test
    fun `rescheduleAll schedules only reminders in the future`(): Unit = runBlocking {
        dao.addTask(Task(id = 1L, title = "Future", reminderTime = now + 60_000))
        dao.addTask(Task(id = 2L, title = "Past", reminderTime = now - 1))
        dao.addTask(Task(id = 3L, title = "No reminder"))

        manager.rescheduleAll()

        assertEquals(listOf(1L), scheduler.scheduled.map { it.id })
        // The old schedule is cleared first, so a stale alarm cannot fire.
        assertEquals(1, scheduler.cancelAllCalls)
    }

    @Test
    fun `rescheduleAll skips completed and deleted tasks`(): Unit = runBlocking {
        dao.addTask(Task(id = 1L, title = "Done", reminderTime = now + 60_000, isCompleted = true))
        dao.addTask(Task(id = 2L, title = "Deleted", reminderTime = now + 60_000, isDeleted = true))

        manager.rescheduleAll()

        assertTrue(scheduler.scheduled.isEmpty())
        assertEquals(1, scheduler.cancelAllCalls)
    }

    @Test
    fun `rescheduleAll cancels every alarm when notifications are off`(): Unit = runBlocking {
        notificationsEnabled.value = false
        dao.addTask(Task(id = 1L, title = "Future", reminderTime = now + 60_000))

        manager.rescheduleAll()

        assertEquals(1, scheduler.cancelAllCalls)
        assertTrue(scheduler.scheduled.isEmpty())
    }

    @Test
    fun `rescheduleAll schedules reminders again when notifications are back on`(): Unit = runBlocking {
        dao.addTask(Task(id = 1L, title = "Future", reminderTime = now + 60_000))
        notificationsEnabled.value = false
        manager.rescheduleAll()

        notificationsEnabled.value = true
        manager.rescheduleAll()

        assertEquals(listOf(1L), scheduler.scheduled.map { it.id })
        assertEquals(2, scheduler.cancelAllCalls)
    }
}

private class RecordingReminderScheduler : ReminderScheduler {

    val scheduled = mutableListOf<Task>()
    var cancelAllCalls = 0

    override suspend fun schedule(task: Task) {
        scheduled += task
    }

    override suspend fun cancel(task: Task) = Unit

    override suspend fun cancelAll() {
        cancelAllCalls += 1
    }
}
