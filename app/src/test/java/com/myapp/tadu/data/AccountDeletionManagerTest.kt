package com.myapp.tadu.data

import com.myapp.tadu.data.remote.User
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AccountDeletionManagerTest {

    private val eraser = FakeAccountEraser()
    private val manager = AccountDeletionManager(eraser)

    private val expectedSteps = listOf(
        "reauthenticate",
        "readProfile",
        "deleteTasks",
        "deleteProfile",
        "deleteAuthUser",
    )

    /** The step a failed outcome reports, ignoring the cause that went to the logs. */
    private fun errorOf(outcome: DeleteAccountOutcome): DeleteAccountError? =
        (outcome as? DeleteAccountOutcome.Failed)?.error

    @Test
    fun `a successful deletion runs every step in order`(): Unit = runBlocking {
        val outcome = manager.deleteAccount("secret")

        assertEquals(DeleteAccountOutcome.Deleted, outcome)
        assertEquals(expectedSteps, eraser.calls)
        assertEquals(emptyList<String>(), eraser.taskIds)
        assertNull(eraser.profile)
        assertNull(eraser.uid)
    }

    @Test
    fun `a wrong password deletes nothing`(): Unit = runBlocking {
        eraser.wrongPassword = true

        val outcome = manager.deleteAccount("wrong")

        assertEquals(DeleteAccountError.WRONG_PASSWORD, errorOf(outcome))
        assertEquals(listOf("reauthenticate"), eraser.calls)
        assertEquals(listOf("1", "2"), eraser.taskIds)
        assertEquals("user-a", eraser.profile?.uid)
        assertEquals("user-a", eraser.uid)
    }

    @Test
    fun `a failed password check deletes nothing`(): Unit = runBlocking {
        eraser.failReauthentication = true

        val outcome = manager.deleteAccount("secret")

        assertEquals(DeleteAccountError.REAUTHENTICATION_FAILED, errorOf(outcome))
        assertEquals(listOf("reauthenticate"), eraser.calls)
        assertEquals("user-a", eraser.uid)
    }

    @Test
    fun `an unreadable profile stops the deletion before anything is removed`(): Unit = runBlocking {
        eraser.failProfileRead = true

        val outcome = manager.deleteAccount("secret")

        assertEquals(DeleteAccountError.PROFILE_UNREADABLE, errorOf(outcome))
        assertEquals(listOf("reauthenticate", "readProfile"), eraser.calls)
        assertEquals(listOf("1", "2"), eraser.taskIds)
        assertEquals("user-a", eraser.profile?.uid)
    }

    @Test
    fun `a failed task deletion leaves the profile and the account`(): Unit = runBlocking {
        eraser.failTaskDeletion = true

        val outcome = manager.deleteAccount("secret")

        assertEquals(DeleteAccountError.TASKS, errorOf(outcome))
        assertEquals("user-a", eraser.profile?.uid)
        assertEquals("user-a", eraser.uid)
        assertEquals(listOf("reauthenticate", "readProfile", "deleteTasks"), eraser.calls)
    }

    @Test
    fun `a failed profile deletion leaves the account and the sign-in working`(): Unit = runBlocking {
        eraser.failProfileDeletion = true

        val outcome = manager.deleteAccount("secret")

        assertEquals(DeleteAccountError.PROFILE, errorOf(outcome))
        assertEquals("user-a", eraser.profile?.uid)
        assertEquals("user-a", eraser.uid)
        assertEquals(expectedSteps.dropLast(1), eraser.calls)
    }

    @Test
    fun `a failed account deletion writes the profile back`(): Unit = runBlocking {
        eraser.failAuthDeletion = true

        val outcome = manager.deleteAccount("secret")

        assertEquals(DeleteAccountError.AUTH, errorOf(outcome))
        assertEquals(expectedSteps + "restoreProfile", eraser.calls)
        assertEquals(
            User(uid = "user-a", firstName = "Ada", lastName = "Lovelace", email = "ada@example.com"),
            eraser.profile,
        )
        assertEquals("user-a", eraser.uid)
    }

    @Test
    fun `a blank password makes no request`(): Unit = runBlocking {
        val outcome = manager.deleteAccount("   ")

        assertEquals(DeleteAccountError.EMPTY_PASSWORD, errorOf(outcome))
        assertEquals(emptyList<String>(), eraser.calls)
    }

    @Test
    fun `without a session nothing is deleted`(): Unit = runBlocking {
        eraser.uid = null

        val outcome = manager.deleteAccount("secret")

        assertEquals(DeleteAccountError.NOT_SIGNED_IN, errorOf(outcome))
        assertEquals(emptyList<String>(), eraser.calls)
        assertEquals(listOf("1", "2"), eraser.taskIds)
    }

    @Test
    fun `a retry after a failed account deletion deletes the account`(): Unit = runBlocking {
        eraser.failAuthDeletion = true
        manager.deleteAccount("secret")
        eraser.failAuthDeletion = false
        eraser.calls.clear()

        val outcome = manager.deleteAccount("secret")

        assertEquals(DeleteAccountOutcome.Deleted, outcome)
        assertEquals(expectedSteps, eraser.calls)
        assertNull(eraser.profile)
        assertNull(eraser.uid)
    }
}
