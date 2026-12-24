package com.myapp.tadu.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.myapp.tadu.HomeView
import com.myapp.tadu.R
import com.myapp.tadu.data.Deadline
import com.myapp.tadu.data.Task
import com.myapp.tadu.ui.theme.MyToDoAppTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Duration
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class HomeScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val env = UiTestEnvironment()

    @After
    fun tearDown() = env.close()

    private fun showHome() {
        compose.setContent {
            MyToDoAppTheme {
                HomeView(rememberNavController(), env.taskViewModel, env.settingsViewModel)
            }
        }
    }

    private fun todayTask(title: String) = Task(title = title, deadline = Deadline.from(LocalDate.now()))

    private fun groupHeader(title: String) = compose.activity.getString(R.string.group_header, title, 1)

    private fun dateHeader(date: LocalDate) =
        groupHeader(date.format(DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH)))

    /** Drags the row slowly, so only the distance decides and not a fling. */
    private fun dragRow(title: String, fractionOfWidth: Float) {
        val width = compose.activity.resources.displayMetrics.widthPixels
        compose.onNodeWithText(title).performTouchInput {
            down(center)
            repeat(40) { moveBy(Offset(width * fractionOfWidth / 40, 0f), delayMillis = 25) }
            repeat(10) { moveBy(Offset.Zero, delayMillis = 50) }
            up()
        }
        compose.waitForIdle()
    }

    private fun waitForText(text: String) =
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun shortSwipeLeftKeepsTheTask() {
        env.insert(todayTask("Buy milk"))
        showHome()
        waitForText("Buy milk")

        dragRow("Buy milk", -0.3f)
        Thread.sleep(500)

        assertFalse("A short swipe deleted the task", env.allTasks().single().isDeleted)
    }

    @Test
    fun shortSwipeRightDoesNotOpenThePicker() {
        env.insert(todayTask("Buy milk"))
        showHome()
        waitForText("Buy milk")

        dragRow("Buy milk", 0.3f)

        assertFalse("A short swipe opened the date picker", env.taskViewModel.uiState.value.showDatePicker)
    }

    @Test
    fun fullSwipeLeftDeletesAndUndoBringsTheRowBack() {
        env.insert(todayTask("Buy milk"))
        showHome()
        waitForText("Buy milk")

        dragRow("Buy milk", -0.85f)
        compose.waitUntil(5_000) { env.allTasks().single().isDeleted }

        val undo = compose.activity.getString(R.string.action_undo)
        waitForText(undo)
        compose.onAllNodesWithText(undo).assertCountEquals(1)
        compose.onNodeWithText(undo).performClick()

        compose.waitUntil(5_000) { !env.allTasks().single().isDeleted }
        waitForText("Buy milk")
        compose.waitForIdle()
        compose.onNodeWithText("Buy milk").assertIsDisplayed()
    }

    @Test
    fun addedTaskShowsOnToday() {
        showHome()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.action_add_task)).performClick()
        val hint = compose.activity.getString(R.string.task_title_hint)
        waitForText(hint)
        compose.onNodeWithText(hint).performTextInput("Call the bank")
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.action_submit_task)).performClick()

        waitForText("Call the bank")
        assertEquals(Deadline.from(LocalDate.now()), env.allTasks().single().deadline)
    }

    @Test
    fun todayFollowsTheClockWhileTheAppStaysOpen() {
        val today = LocalDate.now()
        val tomorrow = today.plusDays(1)
        env.insert(todayTask("Buy milk"), Task(title = "Call the bank", deadline = Deadline.from(tomorrow)))
        showHome()
        waitForText("Buy milk")
        waitForText(dateHeader(today))
        compose.onAllNodesWithText("Call the bank").assertCountEquals(0)

        env.moveClockBy(Duration.ofDays(1))

        waitForText("Call the bank")
        waitForText(dateHeader(tomorrow))
        waitForText(groupHeader(compose.activity.getString(R.string.overdue)))
        waitForText(compose.activity.getString(R.string.task_date_yesterday))
        compose.onAllNodesWithText(dateHeader(today)).assertCountEquals(0)
    }

    @Test
    fun reminderBellChangesWhenTheTimePassesWhileTheListStaysOpen() {
        val reminderTime = System.currentTimeMillis() + Duration.ofMinutes(5).toMillis()
        env.insert(todayTask("Buy milk").copy(reminderTime = reminderTime))
        showHome()
        waitForText("Buy milk")
        val upcoming = bellImage()

        env.moveClockBy(Duration.ofMinutes(6))

        compose.waitUntil(5_000) { !bellImage().sameAs(upcoming) }
    }

    /** The bell as drawn, because only its colour says whether the reminder time has passed. */
    private fun bellImage() = compose
        .onNodeWithContentDescription(compose.activity.getString(R.string.task_has_reminder), useUnmergedTree = true)
        .captureToImage()
        .asAndroidBitmap()

    @Test
    fun saveButtonShowsItsIcon() {
        showHome()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.action_add_task)).performClick()
        val submit = compose.activity.getString(R.string.action_submit_task)
        compose.waitUntil(5_000) {
            compose.onAllNodesWithContentDescription(submit, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription(submit, useUnmergedTree = true).assertWidthIsAtLeast(20.dp)
    }

    @Test
    fun recreationKeepsUnsavedText() {
        env.insert(todayTask("Buy milk"))
        showHome()
        waitForText("Buy milk")
        compose.onNodeWithText("Buy milk").performClick()
        compose.waitUntil(5_000) { env.taskViewModel.taskTitleState == "Buy milk" }
        env.taskViewModel.onTaskTitleChanged("Buy oat milk")
        compose.activityRule.scenario.recreate()
        showHomeAfterRecreate()
        repeat(10) {
            compose.waitForIdle()
            Thread.sleep(100)
        }
        assertEquals("Buy oat milk", env.taskViewModel.taskTitleState)
        assertTrue(env.taskViewModel.taskHasBeenChanged)
    }

    private fun showHomeAfterRecreate() {
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContentForTest {
                MyToDoAppTheme {
                    HomeView(rememberNavController(), env.taskViewModel, env.settingsViewModel)
                }
            }
        }
    }
}

private fun ComponentActivity.setContentForTest(content: @Composable () -> Unit) {
    setContentView(ComposeView(this).apply { setContent(content) })
}
