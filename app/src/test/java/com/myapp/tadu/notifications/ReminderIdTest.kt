package com.myapp.tadu.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ReminderIdTest {

    @Test
    fun `reminder id is stable for the same task`() {
        assertEquals(reminderIdFor(42L), reminderIdFor(42L))
    }

    @Test
    fun `two tasks get different reminder ids`() {
        assertNotEquals(reminderIdFor(1L), reminderIdFor(2L))
    }

    @Test
    fun `reminder id follows the task id`() {
        assertEquals(42, reminderIdFor(42L))
    }
}
