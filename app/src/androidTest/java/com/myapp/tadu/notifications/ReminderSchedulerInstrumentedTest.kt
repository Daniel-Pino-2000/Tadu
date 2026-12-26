package com.myapp.tadu.notifications

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.myapp.tadu.Graph
import com.myapp.tadu.data.Task
import com.myapp.tadu.settings.createSettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Device tests for the reminder alarms.
 *
 * The JVM tests use a fake scheduler, so they cannot show that a real
 * [android.app.AlarmManager] alarm is registered, that it fires at the right time, or that
 * [AndroidReminderScheduler.cancelAll] clears it. A PendingIntent alone is not proof: the
 * alarm call can fail after the PendingIntent exists, so these tests also read
 * `dumpsys alarm`.
 */
@RunWith(AndroidJUnit4::class)
class ReminderSchedulerInstrumentedTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val scheduler = AndroidReminderScheduler(context)
    private val settingsRepository = context.createSettingsRepository()

    private var notificationsWereEnabled = true

    @Before
    fun setUp() = runBlocking {
        grantNotificationPermission()
        notificationsWereEnabled = settingsRepository.notificationsEnabled.first()
        settingsRepository.setNotificationsEnabled(true)
        scheduler.cancelAll()
        assertEquals("Expected no alarms before the test", 0, alarmCount())
    }

    @After
    fun tearDown() = runBlocking {
        scheduler.cancelAll()
        settingsRepository.setNotificationsEnabled(notificationsWereEnabled)
    }

    @Test
    fun scheduleRegistersAnAlarmAtTheReminderTimeAndCancelAllRemovesIt() = runBlocking {
        val reminderTime = System.currentTimeMillis() + 600_000
        val task = Task(id = TASK_ID, title = "Device reminder", reminderTime = reminderTime)

        scheduler.schedule(task)

        assertEquals("Expected one registered alarm", 1, alarmCount())
        val registeredTime = registeredTriggerTime()
        assertTrue(
            "Alarm time $registeredTime is not within 2s of the reminder time $reminderTime",
            registeredTime != null && kotlin.math.abs(registeredTime - reminderTime) < 2_000,
        )

        scheduler.cancelAll()
        assertEquals("cancelAll() left an alarm behind", 0, alarmCount())
    }

    @Test
    fun scheduleSkipsTheAlarmWhenNotificationsAreOff() = runBlocking {
        settingsRepository.setNotificationsEnabled(false)
        val task = Task(
            id = TASK_ID,
            title = "Notifications off",
            reminderTime = System.currentTimeMillis() + 600_000,
        )

        scheduler.schedule(task)

        assertEquals("An alarm was set while notifications were off", 0, alarmCount())
        assertNull(pendingIntentFor(task.id))
    }

    @Test
    fun turningNotificationsOffCancelsPendingAlarms() = runBlocking {
        val task = Task(
            id = TASK_ID,
            title = "Toggle off",
            reminderTime = System.currentTimeMillis() + 600_000,
        )
        scheduler.schedule(task)
        assertEquals("Expected an alarm before the toggle", 1, alarmCount())

        settingsRepository.setNotificationsEnabled(false)
        ReminderRescheduleManager(
            taskRepository = Graph.taskRepository,
            scheduler = scheduler,
            notificationsEnabled = settingsRepository.notificationsEnabled,
        ).rescheduleAll()

        assertEquals("Disabling notifications left an alarm behind", 0, alarmCount())
    }

    @Test
    fun triggerTimeIsReadFromTheAlarmHeaderOfOldAndNewAndroidVersions() {
        // Header lines copied from `dumpsys alarm` on API 28 and API 32 emulators.
        assertEquals(
            1798321026561L,
            triggerTimeOf("Alarm{2004fd9 type 0 when 1798321026561 com.myapp.tadu}"),
        )
        assertEquals(
            1798321734388L,
            triggerTimeOf("Alarm{1bfb5f8 type 0 origWhen 1798321734388 whenElapsed 675602 com.myapp.tadu}"),
        )
    }

    private fun grantNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED

        if (!granted) {
            try {
                instrumentation.uiAutomation
                    .grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
            } catch (e: Exception) {
                fail("Could not grant POST_NOTIFICATIONS: ${e.message}")
            }
        }
        val nowGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        assertTrue("POST_NOTIFICATIONS is not granted, the schedule path cannot run", nowGranted)
    }

    /**
     * Number of active alarms for this app. The tag string also appears in the pending
     * intent history after an alarm is cancelled, so count the alarm header lines only.
     */
    private fun alarmCount(): Int = ALARM_HEADER.findAll(shell("dumpsys alarm")).count()

    /**
     * Trigger time of the app's alarm, from its alarm header line. Returns null when the
     * alarm is missing or the format changes.
     */
    private fun registeredTriggerTime(): Long? {
        val header = ALARM_HEADER.find(shell("dumpsys alarm"))?.value ?: return null
        return triggerTimeOf(header)
    }

    /** Older versions, such as Android 9, print `when <millis>`; newer ones `origWhen <millis>`. */
    private fun triggerTimeOf(header: String): Long? =
        TRIGGER_TIME.find(header)?.groupValues?.get(1)?.toLongOrNull()

    private fun shell(command: String): String {
        val pfd: ParcelFileDescriptor = InstrumentationRegistry.getInstrumentation()
            .uiAutomation
            .executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(pfd).bufferedReader().use { it.readText() }
    }

    private fun pendingIntentFor(id: Long): PendingIntent? = PendingIntent.getBroadcast(
        context,
        id.toInt(),
        scheduler.reminderIntent(Task(id = id)),
        PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
    )

    private companion object {
        const val TASK_ID = 90001L
        val ALARM_HEADER = Regex("""Alarm\{[^}]*com\.myapp\.tadu\}""")
        val TRIGGER_TIME = Regex("""\b(?:origWhen|when) (\d+)""")
    }
}
