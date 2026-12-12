package com.myapp.tadu.notifications

import com.myapp.tadu.notifications.ReminderScheduleDecision.SCHEDULE
import com.myapp.tadu.notifications.ReminderScheduleDecision.SKIP_IN_PAST
import com.myapp.tadu.notifications.ReminderScheduleDecision.SKIP_NOTIFICATIONS_OFF
import com.myapp.tadu.notifications.ReminderScheduleDecision.SKIP_NO_PERMISSION
import com.myapp.tadu.notifications.ReminderScheduleDecision.SKIP_NO_TIME
import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderScheduleDecisionTest {

    private val now = 1_000_000L

    @Test
    fun `a future reminder with notifications and permission is scheduled`() {
        assertEquals(SCHEDULE, decideReminderSchedule(now + 1, now, true, true))
    }

    @Test
    fun `a task without a reminder is skipped`() {
        assertEquals(SKIP_NO_TIME, decideReminderSchedule(null, now, true, true))
    }

    @Test
    fun `a reminder at the current time is skipped`() {
        assertEquals(SKIP_IN_PAST, decideReminderSchedule(now, now, true, true))
    }

    @Test
    fun `a reminder in the past is skipped`() {
        assertEquals(SKIP_IN_PAST, decideReminderSchedule(now - 1, now, true, true))
    }

    @Test
    fun `notifications turned off skip the alarm`() {
        assertEquals(SKIP_NOTIFICATIONS_OFF, decideReminderSchedule(now + 1, now, false, true))
    }

    @Test
    fun `a missing permission skips the alarm`() {
        assertEquals(SKIP_NO_PERMISSION, decideReminderSchedule(now + 1, now, true, false))
    }

    @Test
    fun `no time wins over the other reasons`() {
        assertEquals(SKIP_NO_TIME, decideReminderSchedule(null, now, false, false))
    }
}
