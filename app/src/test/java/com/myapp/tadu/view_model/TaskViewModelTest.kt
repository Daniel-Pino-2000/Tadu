package com.myapp.tadu.view_model

import com.myapp.tadu.data.FakeTaskDao
import com.myapp.tadu.data.Task
import com.myapp.tadu.data.TaskRepository
import com.myapp.tadu.data.remote.FakeTaskCloudService
import com.myapp.tadu.notifications.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TaskViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `addTask schedules the reminder with the id that was stored`() = runTest(dispatcher) {
        val dao = FakeTaskDao()
        val scheduler = FakeReminderScheduler()
        val repository = TaskRepository(dao, FakeTaskCloudService(), this)
        val viewModel = TaskViewModel(repository, scheduler, ioDispatcher = dispatcher)

        viewModel.addTask(
            Task(
                title = "Call the dentist",
                reminderTime = System.currentTimeMillis() + 60_000,
            ),
        )

        val storedId = dao.snapshot().single().id
        assertNotEquals(0L, storedId)
        assertEquals(storedId, scheduler.scheduled.single().id)
    }
}

private class FakeReminderScheduler : ReminderScheduler {

    val scheduled = mutableListOf<Task>()

    override suspend fun schedule(task: Task) {
        scheduled += task
    }

    override suspend fun cancel(task: Task) = Unit

    override suspend fun cancelAll() = Unit
}
