package com.myapp.tadu.data

import com.myapp.tadu.data.remote.FakeTaskCloudService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskRepositoryTest {

    private val dao = FakeTaskDao()
    private val cloud = FakeTaskCloudService()
    // Unconfined runs the fire-and-forget mirror inline, so assertions are deterministic.
    private val repository = TaskRepository(dao, cloud, CoroutineScope(Dispatchers.Unconfined))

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
}
