package com.myapp.tadu.view_model

import com.myapp.tadu.data.FakeTaskDao
import com.myapp.tadu.data.Task
import com.myapp.tadu.data.TaskRepository
import com.myapp.tadu.data.remote.FakeTaskCloudService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReminderPromptViewModelTest {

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
    fun `a future reminder asks for the battery prompt`() = runTest(dispatcher) {
        val dao = FakeTaskDao()
        val repository = TaskRepository(dao, FakeTaskCloudService(), this)
        val viewModel = ReminderPromptViewModel(repository)

        dao.addTask(
            Task(
                id = 1L,
                title = "Call the dentist",
                reminderTime = System.currentTimeMillis() + 60_000,
            ),
        )

        assertTrue(viewModel.hasUpcomingReminder.value)
    }

    @Test
    fun `a past reminder does not ask for the battery prompt`() = runTest(dispatcher) {
        val dao = FakeTaskDao()
        val repository = TaskRepository(dao, FakeTaskCloudService(), this)
        val viewModel = ReminderPromptViewModel(repository)

        dao.addTask(
            Task(
                id = 1L,
                title = "Old reminder",
                reminderTime = System.currentTimeMillis() - 60_000,
            ),
        )

        assertFalse(viewModel.hasUpcomingReminder.value)
    }

    @Test
    fun `a task without a reminder does not ask for the battery prompt`() = runTest(dispatcher) {
        val dao = FakeTaskDao()
        val repository = TaskRepository(dao, FakeTaskCloudService(), this)
        val viewModel = ReminderPromptViewModel(repository)

        dao.addTask(Task(id = 1L, title = "No reminder"))

        assertFalse(viewModel.hasUpcomingReminder.value)
    }
}
