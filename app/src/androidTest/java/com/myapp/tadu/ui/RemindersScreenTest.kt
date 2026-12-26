package com.myapp.tadu.ui

import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.myapp.tadu.HomeView
import com.myapp.tadu.R
import com.myapp.tadu.TaskRemindersScreen
import com.myapp.tadu.data.Deadline
import com.myapp.tadu.data.Task
import com.myapp.tadu.ui.theme.MyToDoAppTheme
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Duration
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class RemindersScreenTest {

    @get:Rule
    val compose = createUiTestRule()

    private val env = UiTestEnvironment()

    @After
    fun tearDown() {
        env.close()
        compose.closeScreen()
    }

    private fun insertReminder(inTime: Duration) {
        env.insert(
            Task(
                title = "Buy milk",
                deadline = Deadline.from(LocalDate.now()),
                reminderTime = System.currentTimeMillis() + inTime.toMillis(),
            ),
        )
    }

    private fun string(id: Int, vararg args: Any) = compose.activity.getString(id, *args)

    private fun isShown(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun aReminderCountsDownAndExpiresWhileTheScreenStaysOpen() {
        // The extra 50 seconds keep a slow test run inside the same minute.
        insertReminder(Duration.ofMinutes(5).plusSeconds(50))
        compose.setContent {
            MyToDoAppTheme { TaskRemindersScreen(env.taskViewModel, rememberNavController()) }
        }
        compose.waitForText(string(R.string.reminder_minutes_left, 5))
        compose.waitForText(string(R.string.reminder_active_count, 1))

        env.moveClockBy(Duration.ofMinutes(2))
        compose.waitForText(string(R.string.reminder_minutes_left, 3))

        env.moveClockBy(Duration.ofMinutes(6))
        compose.waitForText(string(R.string.reminder_expired))
        compose.waitForText(string(R.string.reminder_expired_count, 1))
        compose.waitUntilGone(string(R.string.reminder_active_count, 1))
    }

    @Test
    fun theReminderCardExpiresWhileTheTaskSheetStaysOpen() {
        insertReminder(Duration.ofMinutes(5))
        compose.setContent {
            MyToDoAppTheme { HomeView(rememberNavController(), env.taskViewModel, env.settingsViewModel) }
        }
        compose.waitForText("Buy milk")
        compose.onNodeWithText("Buy milk").performClick()
        // The title and chip also depend on the permissions of the device, so check the state only.
        compose.waitFor("loaded reminder") { env.taskViewModel.taskReminderTime != null }
        compose.settle()
        check(!isShown(string(R.string.reminder_state_expired)))

        env.moveClockBy(Duration.ofMinutes(6))

        compose.waitForText(string(R.string.reminder_state_expired))
    }
}
