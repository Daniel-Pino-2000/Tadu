package com.myapp.tadu.view_model

import com.myapp.tadu.data.FakeTaskDao
import com.myapp.tadu.data.Task
import com.myapp.tadu.data.TaskRepository
import com.myapp.tadu.data.remote.FakeTaskCloudService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SyncViewModelTest {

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
    fun `sync reports success and copies remote tasks into the local database`() =
        runTest(dispatcher) {
            val dao = FakeTaskDao()
            val cloud = FakeTaskCloudService().apply {
                remote = listOf(Task(id = 9L, title = "From another device"))
            }
            val repository = TaskRepository(dao, cloud, this)
            val viewModel = SyncViewModel(repository, ioDispatcher = dispatcher)

            viewModel.sync()

            assertEquals(SyncState.Synced, viewModel.syncState.value)
            assertEquals(listOf(9L), dao.snapshot().map { it.id })
        }

    @Test
    fun `sync reports a failure and keeps local tasks when the cloud read fails`() =
        runTest(dispatcher) {
            val dao = FakeTaskDao()
            val cloud = FakeTaskCloudService().apply { failReads = true }
            val repository = TaskRepository(dao, cloud, this)
            repository.addTask(Task(id = 3L, title = "Local task"))
            val viewModel = SyncViewModel(repository, ioDispatcher = dispatcher)

            viewModel.sync()

            assertEquals(SyncState.Failed, viewModel.syncState.value)
            assertEquals(listOf(3L), dao.snapshot().map { it.id })
        }

    @Test
    fun `sync can be retried after a failed pull`() = runTest(dispatcher) {
        val cloud = FakeTaskCloudService().apply { failReads = true }
        val repository = TaskRepository(FakeTaskDao(), cloud, this)
        val viewModel = SyncViewModel(repository, ioDispatcher = dispatcher)

        viewModel.sync()
        assertEquals(SyncState.Failed, viewModel.syncState.value)

        cloud.failReads = false
        viewModel.sync()

        assertEquals(SyncState.Synced, viewModel.syncState.value)
    }

    @Test
    fun `sync exposes the syncing state until the pull finishes`() = runTest {
        val mainDispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(mainDispatcher)
        val cloud = FakeTaskCloudService()
        val repository = TaskRepository(FakeTaskDao(), cloud, this)
        val viewModel = SyncViewModel(repository, ioDispatcher = mainDispatcher)

        viewModel.sync()

        assertEquals(SyncState.Syncing, viewModel.syncState.value)

        advanceUntilIdle()

        assertEquals(SyncState.Synced, viewModel.syncState.value)
    }

    @Test
    fun `sync ignores a second call while a pull is running`() = runTest {
        val mainDispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(mainDispatcher)
        val cloud = FakeTaskCloudService()
        val repository = TaskRepository(FakeTaskDao(), cloud, this)
        val viewModel = SyncViewModel(repository, ioDispatcher = mainDispatcher)

        viewModel.sync()
        viewModel.sync()

        advanceUntilIdle()

        assertEquals(1, cloud.readCalls)
        assertEquals(SyncState.Synced, viewModel.syncState.value)
    }

    @Test
    fun `stop cancels an in-flight pull and clears the state`() = runTest {
        val mainDispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(mainDispatcher)
        val dao = FakeTaskDao()
        val cloud = FakeTaskCloudService().apply {
            remote = listOf(Task(id = 11L, title = "From the previous user"))
        }
        val repository = TaskRepository(dao, cloud, this)
        val viewModel = SyncViewModel(repository, ioDispatcher = mainDispatcher)

        viewModel.sync()
        viewModel.stop()

        advanceUntilIdle()

        assertEquals(SyncState.Idle, viewModel.syncState.value)
        assertTrue(dao.snapshot().isEmpty())
    }
}
