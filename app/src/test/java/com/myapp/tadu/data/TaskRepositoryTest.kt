package com.myapp.tadu.data

import com.myapp.tadu.data.remote.FakeTaskCloudService
import com.myapp.tadu.data.remote.Result
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskRepositoryTest {

    private val dao = FakeTaskDao()
    private val cloud = FakeTaskCloudService()
    // Unconfined runs the fire-and-forget mirror inline, so assertions are deterministic.
    private val repository = TaskRepository(dao, cloud, CoroutineScope(Dispatchers.Unconfined))
    // The same fakes, seen by the account "user-b".
    private val scoped = TaskRepository(
        dao,
        cloud,
        CoroutineScope(Dispatchers.Unconfined),
        currentUserId = { "user-b" },
    )

    @Test
    fun `addTask stores the task and returns the generated id`(): Unit = runBlocking {
        val saved = repository.addTask(Task(title = "Buy milk"))

        assertNotEquals(0L, saved.id)
        assertEquals("Buy milk", saved.title)
        assertEquals(listOf(saved.id), dao.snapshot().map { it.id })
        assertEquals(saved.id, cloud.saved.single().id)
    }

    @Test
    fun `addTask keeps an id that the caller already set`(): Unit = runBlocking {
        val saved = repository.addTask(Task(id = 42L, title = "Write report"))

        assertEquals(42L, saved.id)
        assertEquals(listOf(42L), dao.snapshot().map { it.id })
    }

    @Test
    fun `addTask still stores the task when the cloud write fails`(): Unit = runBlocking {
        cloud.failWrites = true

        val saved = repository.addTask(Task(title = "Offline task"))

        assertNotEquals(0L, saved.id)
        assertEquals(1, dao.snapshot().size)
        assertTrue(cloud.saved.isEmpty())
    }

    @Test
    fun `syncFromCloud copies remote tasks into the local database`(): Unit = runBlocking {
        cloud.remote = listOf(Task(id = 7L, title = "From another device"))

        assertTrue(repository.syncFromCloud())
        assertEquals(listOf(7L), dao.snapshot().map { it.id })
    }

    @Test
    fun `syncFromCloud keeps local tasks when the cloud read fails`(): Unit = runBlocking {
        repository.addTask(Task(id = 5L, title = "Local task"))
        cloud.failReads = true

        assertFalse(repository.syncFromCloud())
        assertEquals(listOf(5L), dao.snapshot().map { it.id })
    }

    @Test
    fun `syncFromCloud drops a pull that overlaps a local clear`(): Unit = runBlocking {
        val gate = CompletableDeferred<Unit>()
        cloud.remote = listOf(Task(id = 99L, title = "Previous user"))
        cloud.readGate = gate

        val pull = async { repository.syncFromCloud() }
        // Let the pull reach the cloud read before the local table is cleared.
        while (cloud.readCalls == 0) yield()

        repository.clearLocalTasks()
        gate.complete(Unit)

        assertFalse(pull.await())
        assertTrue(dao.snapshot().isEmpty())
    }

    @Test
    fun `normalizeStoredDeadlines rewrites legacy values in place`(): Unit = runBlocking {
        dao.addTask(Task(id = 1L, title = "Old", deadline = "Nov 21 2026"))
        dao.addTask(Task(id = 2L, title = "Damaged", deadline = "Tue Dec 10 01:06:11 UTC 2019"))

        repository.normalizeStoredDeadlines()

        val rows = dao.snapshot().associateBy { it.id }
        assertEquals("2026-11-21", rows.getValue(1L).deadline)
        assertEquals("Tue Dec 10 01:06:11 UTC 2019", rows.getValue(2L).deadline)
        assertEquals("Damaged", rows.getValue(2L).title)
    }

    @Test
    fun `deleting a task that is already gone does not crash`(): Unit = runBlocking {
        repository.softDeleteTask(404L)

        assertTrue(dao.snapshot().isEmpty())
        assertTrue(cloud.saved.isEmpty())
    }

    @Test
    fun `completing a task whose row is gone does not crash`(): Unit = runBlocking {
        repository.markTaskCompleted(404L)

        assertTrue(cloud.saved.isEmpty())
    }

    @Test
    fun `softDeleteTask marks the task and mirrors it`(): Unit = runBlocking {
        repository.addTask(Task(id = 3L, title = "Keep me"))
        cloud.saved.clear()

        repository.softDeleteTask(3L)

        assertTrue(dao.snapshot().single().isDeleted)
        assertEquals(3L, cloud.saved.single().id)
    }

    @Test
    fun `a newer edit from another device replaces the local row`(): Unit = runBlocking {
        dao.addTask(Task(id = 5L, title = "Old title", updatedAt = 100L))
        cloud.remote = listOf(Task(id = 5L, title = "New title", updatedAt = 200L))

        assertTrue(repository.syncFromCloud())

        assertEquals("New title", dao.snapshot().single().title)
        assertTrue(cloud.saved.isEmpty())
    }

    @Test
    fun `a newer local edit is kept and pushed back`(): Unit = runBlocking {
        dao.addTask(Task(id = 5L, title = "Local edit", updatedAt = 300L))
        cloud.remote = listOf(Task(id = 5L, title = "Remote edit", updatedAt = 200L))

        assertTrue(repository.syncFromCloud())

        assertEquals("Local edit", dao.snapshot().single().title)
        assertEquals("Local edit", cloud.saved.single().title)
    }

    @Test
    fun `a newer delete from another device removes the task`(): Unit = runBlocking {
        dao.addTask(Task(id = 5L, title = "Delete me", updatedAt = 100L))
        cloud.remote = listOf(
            Task(id = 5L, title = "Delete me", isDeleted = true, deletionDate = 200L, updatedAt = 200L)
        )

        assertTrue(repository.syncFromCloud())

        assertTrue(dao.snapshot().single().isDeleted)
    }

    @Test
    fun `a task that only exists locally is kept and pushed`(): Unit = runBlocking {
        dao.addTask(Task(id = 6L, title = "Offline", updatedAt = 50L))

        assertTrue(repository.syncFromCloud())

        assertEquals(listOf("Offline"), dao.snapshot().map { it.title })
        assertEquals(listOf(6L), cloud.saved.map { it.id })
    }

    @Test
    fun `equal write times take the remote copy`(): Unit = runBlocking {
        dao.addTask(Task(id = 5L, title = "Local", updatedAt = 100L))
        cloud.remote = listOf(Task(id = 5L, title = "Remote", updatedAt = 100L))

        assertTrue(repository.syncFromCloud())

        assertEquals("Remote", dao.snapshot().single().title)
    }

    @Test
    fun `a read only returns the tasks of the signed-in account`(): Unit = runBlocking {
        dao.addTask(Task(id = 1L, title = "A's task", ownerUid = "user-a"))
        dao.addTask(Task(id = 2L, title = "B's task", ownerUid = "user-b"))

        val visible = scoped.getPendingTasks().first()

        assertEquals(listOf("B's task"), visible.map { it.title })
    }

    @Test
    fun `getTaskById hides a task that belongs to another account`(): Unit = runBlocking {
        dao.addTask(Task(id = 1L, title = "A's task", ownerUid = "user-a"))

        assertNull(scoped.getTaskById(1L).first())
    }

    @Test
    fun `a new task is stamped with the signed-in account`(): Unit = runBlocking {
        val saved = scoped.addTask(Task(title = "Mine"))

        assertEquals("user-b", saved.ownerUid)
        assertEquals("user-b", dao.snapshot().single().ownerUid)
        assertEquals("user-b", cloud.saved.single().ownerUid)
    }

    @Test
    fun `rows written before the owner column stay visible and are claimed`(): Unit = runBlocking {
        dao.addTask(Task(id = 1L, title = "Old row"))

        assertEquals(listOf("Old row"), scoped.getPendingTasks().first().map { it.title })

        scoped.claimLegacyTasks()

        assertEquals("user-b", dao.snapshot().single().ownerUid)
    }

    @Test
    fun `syncFromCloud stamps the signed-in account on the pulled rows`(): Unit = runBlocking {
        cloud.remote = listOf(Task(id = 9L, title = "From another device"))

        assertTrue(scoped.syncFromCloud())

        assertEquals("user-b", dao.snapshot().single().ownerUid)
    }

    @Test
    fun `the logout flush only uploads the signed-in account's tasks`(): Unit = runBlocking {
        dao.addTask(Task(id = 1L, title = "A's task", ownerUid = "user-a"))
        dao.addTask(Task(id = 2L, title = "B's task", ownerUid = "user-b"))
        dao.addTask(Task(id = 3L, title = "Unclaimed", ownerUid = ""))

        assertTrue(scoped.flushLocalTasksToCloud() is Result.Success)

        assertEquals(listOf(2L, 3L), cloud.saved.map { it.id })
        assertTrue(cloud.saved.none { it.ownerUid == "user-a" })
    }

    @Test
    fun `a pull never pushes another account's local rows back`(): Unit = runBlocking {
        dao.addTask(Task(id = 1L, title = "A's task", ownerUid = "user-a", updatedAt = 500L))
        dao.addTask(Task(id = 2L, title = "B's edit", ownerUid = "user-b", updatedAt = 300L))
        cloud.remote = listOf(
            Task(id = 2L, title = "B's older copy", ownerUid = "user-b", updatedAt = 100L)
        )

        assertTrue(scoped.syncFromCloud())

        // B's newer row wins and is pushed; A's row is neither pushed nor overwritten.
        assertEquals(listOf(2L), cloud.saved.map { it.id })
        assertEquals("B's edit", cloud.saved.single().title)
        assertEquals("A's task", dao.snapshot().first { it.id == 1L }.title)
    }

    @Test
    fun `syncFromCloud stores remote deadlines as iso dates`(): Unit = runBlocking {
        cloud.remote = listOf(Task(id = 9L, title = "Remote", deadline = "Nov 21 2026"))

        assertTrue(repository.syncFromCloud())

        assertEquals("2026-11-21", dao.snapshot().single().deadline)
        assertEquals("2026-11-21", cloud.saved.single().deadline)
    }

    @Test
    fun `a task deleted for good on another device is not uploaded again`(): Unit = runBlocking {
        cloud.remote = listOf(Task(id = 1L, title = "Old history", updatedAt = 10L))
        repository.syncFromCloud()

        cloud.remote = emptyList()
        assertTrue(repository.syncFromCloud())

        assertTrue(dao.snapshot().isEmpty())
        assertTrue(cloud.saved.isEmpty())
    }

    @Test
    fun `an offline pull never deletes a local task`(): Unit = runBlocking {
        cloud.remote = listOf(Task(id = 1L, title = "Keep me", updatedAt = 10L))
        repository.syncFromCloud()

        cloud.remote = emptyList()
        cloud.offline = true
        repository.syncFromCloud()

        assertEquals("Keep me", dao.snapshot().single().title)
    }

    @Test
    fun `an unsynced edit survives a delete on another device`(): Unit = runBlocking {
        cloud.remote = listOf(Task(id = 1L, title = "Before", updatedAt = 10L))
        repository.syncFromCloud()
        cloud.failWrites = true
        repository.updateATask(Task(id = 1L, title = "After"))
        cloud.failWrites = false

        cloud.remote = emptyList()
        repository.syncFromCloud()

        assertEquals("After", dao.snapshot().single().title)
        assertEquals(listOf("After"), cloud.saved.map { it.title })
    }

    @Test
    fun `the logout flush skips tasks the cloud already has`(): Unit = runBlocking {
        repository.addTask(Task(title = "Synced"))
        cloud.saved.clear()

        assertTrue(repository.flushLocalTasksToCloud() is Result.Success)

        assertTrue(cloud.saved.isEmpty())
    }

    @Test
    fun `labels follow the account that is signed in when the screen reads them`(): Unit = runBlocking {
        var uid = "user-a"
        val switching = TaskRepository(
            dao,
            cloud,
            CoroutineScope(Dispatchers.Unconfined),
            currentUserId = { uid },
        )
        val labels = switching.getAllLabels()
        dao.addTask(Task(id = 1L, label = "Work", ownerUid = "user-a"))
        dao.addTask(Task(id = 2L, label = "Home", ownerUid = "user-b"))
        assertEquals(listOf("Work"), labels.first())

        uid = "user-b"

        assertEquals(listOf("Home"), labels.first())
    }
}
