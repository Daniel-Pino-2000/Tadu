package com.myapp.tadu.notifications

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.myapp.tadu.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Checks that a locked screen can show a reminder without any task text. */
@RunWith(AndroidJUnit4::class)
class ReminderNotificationPrivacyTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private val notification = buildReminderNotification(
        context = context,
        taskId = 90002L,
        taskTitle = TITLE,
        taskDescription = DESCRIPTION,
        reminderText = REMINDER,
    )

    @Test
    fun lockScreenVersionHoldsNoTaskText() {
        assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility)
        val lockScreen = notification.publicVersion
        assertNotNull("Expected a lock screen version", lockScreen)

        assertEquals(
            context.getString(R.string.notification_lock_screen_title),
            lockScreen.extras.getCharSequence(Notification.EXTRA_TITLE).toString(),
        )
        val shown = TEXT_EXTRAS.mapNotNull { lockScreen.extras.getCharSequence(it) } +
            listOfNotNull(lockScreen.tickerText)
        listOf(TITLE, DESCRIPTION, REMINDER).forEach { secret ->
            assertFalse("The lock screen version shows task text", shown.any { secret in it })
        }
    }

    @Test
    fun unlockedNotificationKeepsTheTaskText() {
        val extras = notification.extras
        assertTrue(TITLE in extras.getCharSequence(Notification.EXTRA_TITLE)!!)
        assertEquals(DESCRIPTION, extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        val expanded = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)!!
        assertTrue(DESCRIPTION in expanded)
        assertTrue(REMINDER in expanded)
        assertNotNull(notification.contentIntent)
    }

    /** A channel override would win over the notification and could not be changed later. */
    @Test
    fun channelLeavesLockScreenVisibilityToTheNotification() {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
        ensureReminderChannel(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // NotificationManager.VISIBILITY_NO_OVERRIDE, which is not in the public SDK.
        assertEquals(-1000, manager.getNotificationChannel(CHANNEL_ID).lockscreenVisibility)
    }

    private companion object {
        const val TITLE = "Secret title"
        const val DESCRIPTION = "Secret description"
        const val REMINDER = "Secret reminder"
        val TEXT_EXTRAS = listOf(
            Notification.EXTRA_TITLE,
            Notification.EXTRA_TITLE_BIG,
            Notification.EXTRA_TEXT,
            Notification.EXTRA_BIG_TEXT,
            Notification.EXTRA_SUB_TEXT,
            Notification.EXTRA_SUMMARY_TEXT,
            Notification.EXTRA_INFO_TEXT,
        )
    }
}
