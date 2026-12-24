package com.myapp.tadu.view_model

import com.myapp.tadu.ReminderTimeLeft
import com.myapp.tadu.data.FakeTaskDao
import com.myapp.tadu.data.Task
import com.myapp.tadu.data.TaskRepository
import com.myapp.tadu.data.remote.FakeTaskCloudService
import com.myapp.tadu.notifications.ReminderScheduler
import com.myapp.tadu.reminderTimeLeft
import com.myapp.tadu.time.CurrentDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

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
        val viewModel = TaskViewModel(repository, scheduler, CurrentDate(emptyFlow()), ioDispatcher = dispatcher)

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

    @Test
    fun `today is read again when a screen returns`() = runTest(dispatcher) {
        var now = Instant.parse("2026-12-24T12:00:00Z")
        val viewModel = TaskViewModel(
            TaskRepository(FakeTaskDao(), FakeTaskCloudService(), this),
            FakeReminderScheduler(),
            CurrentDate(emptyFlow()) { Clock.fixed(now, ZoneOffset.UTC) },
            ioDispatcher = dispatcher,
        )
        val firstVisit = launch { viewModel.today.collect {} }
        assertEquals(LocalDate.of(2026, 12, 24), viewModel.today.value)
        firstVisit.cancel()

        now = Instant.parse("2026-12-25T08:00:00Z")
        val secondVisit = launch { viewModel.today.collect {} }

        assertEquals(LocalDate.of(2026, 12, 25), viewModel.today.value)
        secondVisit.cancel()
    }

    @Test
    fun `a reminder counts down and expires only while a screen is open`() = runTest(dispatcher) {
        val start = Instant.parse("2026-12-24T10:00:30Z")
        val reminder = Instant.parse("2026-12-24T10:03:00Z").toEpochMilli()
        var clockReads = 0
        val viewModel = TaskViewModel(
            TaskRepository(FakeTaskDao(), FakeTaskCloudService(), this),
            FakeReminderScheduler(),
            CurrentDate(emptyFlow()) {
                clockReads++
                Clock.fixed(start.plusMillis(currentTime), ZoneOffset.UTC)
            },
            ioDispatcher = dispatcher,
        )
        val labels = mutableListOf<ReminderTimeLeft>()
        val screen = launch { viewModel.now.collect { labels += reminderTimeLeft(reminder, it) } }

        advanceTimeBy(150_000)
        runCurrent()

        assertEquals(
            listOf(
                ReminderTimeLeft.Minutes(2),
                ReminderTimeLeft.Minutes(2),
                ReminderTimeLeft.Minutes(1),
                ReminderTimeLeft.Expired,
            ),
            labels,
        )

        screen.cancel()
        runCurrent()
        val readsWhenHidden = clockReads
        advanceTimeBy(600_000)
        assertEquals(readsWhenHidden, clockReads)
        assertTrue(readsWhenHidden > 0)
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
