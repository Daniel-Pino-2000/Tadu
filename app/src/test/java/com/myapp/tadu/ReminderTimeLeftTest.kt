package com.myapp.tadu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class ReminderTimeLeftTest {

    private val now = Instant.parse("2026-12-24T10:00:00Z")

    private fun left(duration: Duration) = reminderTimeLeft(now.plus(duration).toEpochMilli(), now)

    @Test
    fun `a reminder expires at the moment it is due`() {
        assertFalse(isReminderExpired(now.toEpochMilli() + 1, now))
        assertTrue(isReminderExpired(now.toEpochMilli(), now))
        assertEquals(ReminderTimeLeft.Expired, left(Duration.ZERO))
        assertEquals(ReminderTimeLeft.Expired, left(Duration.ofDays(-1)))
    }

    @Test
    fun `the time left uses the largest whole unit`() {
        assertEquals(ReminderTimeLeft.LessThanAMinute, left(Duration.ofMillis(59_999)))
        assertEquals(ReminderTimeLeft.Minutes(1), left(Duration.ofMinutes(1)))
        assertEquals(ReminderTimeLeft.Minutes(59), left(Duration.ofSeconds(3_599)))
        assertEquals(ReminderTimeLeft.Hours(1), left(Duration.ofHours(1)))
        assertEquals(ReminderTimeLeft.Hours(23), left(Duration.ofMinutes(1_439)))
        assertEquals(ReminderTimeLeft.Days(1), left(Duration.ofDays(1)))
    }
}
