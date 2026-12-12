package com.myapp.tadu.data.remote

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SignedInUserTest {

    private val profile = User(
        uid = "user-1",
        firstName = "Ada",
        lastName = "Lovelace",
        email = "ada@example.com",
    )

    @Test
    fun `a profile that reads is used as it is`(): Unit = runBlocking {
        val user = signedInUser("user-1", "ada@example.com") { profile }

        assertEquals(profile, user)
    }

    @Test
    fun `a failed profile read still signs the user in`(): Unit = runBlocking {
        val user = signedInUser("user-1", "ada@example.com") {
            throw IllegalStateException("offline")
        }

        assertEquals("user-1", user.uid)
        assertEquals("ada@example.com", user.email)
        assertEquals("", user.firstName)
        assertEquals("", user.lastName)
    }

    @Test
    fun `a missing profile still signs the user in`(): Unit = runBlocking {
        val user = signedInUser("user-1", "ada@example.com") { null }

        assertEquals("user-1", user.uid)
        assertEquals("ada@example.com", user.email)
    }

    @Test
    fun `an account without an email signs in with an empty value`(): Unit = runBlocking {
        val user = signedInUser("user-1", null) { null }

        assertEquals("", user.email)
    }

    @Test
    fun `a cancelled sign-in is not turned into a fallback profile`(): Unit = runBlocking {
        var cancelled = false
        try {
            signedInUser("user-1", "ada@example.com") { throw CancellationException("cancelled") }
        } catch (e: CancellationException) {
            cancelled = true
        }

        assertTrue(cancelled)
    }
}
