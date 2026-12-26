package com.myapp.tadu.ui

import android.os.ParcelFileDescriptor
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.myapp.tadu.HomeView
import com.myapp.tadu.R
import com.myapp.tadu.data.Deadline
import com.myapp.tadu.data.Task
import com.myapp.tadu.ui.theme.MyToDoAppTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Duration
import java.time.LocalDate

/** The dialog that guards the unsaved changes of the task sheet. */
@RunWith(AndroidJUnit4::class)
class DiscardChangesDialogTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val env = UiTestEnvironment()

    private val reminderTime = System.currentTimeMillis() + Duration.ofDays(2).toMillis()

    private val original = Task(
        title = "Buy milk",
        deadline = Deadline.from(LocalDate.now()),
        reminderTime = reminderTime,
        reminderText = "In two days",
    )

    @After
    fun tearDown() = env.close()

    private fun string(id: Int) = compose.activity.getString(id)

    private fun waitForText(text: String) =
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun waitUntilGone(text: String) =
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty() }

    /** Waits for window animations, which Compose does not track. */
    private fun settle() {
        compose.waitForIdle()
        Thread.sleep(1_000)
    }

    /** Sends real input, because a tap outside a dialog never reaches its Compose tree. */
    private fun shell(command: String) {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).use { it.readBytes() }
    }

    /** Opens the task, changes its fields, and presses Back to bring up the dialog. */
    private fun openDiscardDialog() {
        env.insert(original)
        compose.setContent {
            MyToDoAppTheme(darkTheme = false) {
                HomeView(rememberNavController(), env.taskViewModel, env.settingsViewModel)
            }
        }
        waitForText("Buy milk")
        compose.onNodeWithText("Buy milk").performClick()
        compose.waitUntil(5_000) { env.taskViewModel.taskTitleState == "Buy milk" }
        settle()
        compose.runOnUiThread {
            env.taskViewModel.onTaskTitleChanged("Buy oat milk")
            env.taskViewModel.onTaskPriorityChanged("1")
            env.taskViewModel.onTaskDeadlineChanged(Deadline.from(LocalDate.now().plusDays(1)))
            env.taskViewModel.onTaskLabelsChanged("Shopping")
        }
        settle()
        shell("input keyevent KEYCODE_BACK")
        waitForText(string(R.string.discard_changes_title))
        settle()
    }

    private fun tapOutsideTheCard(heightFraction: Float) {
        val screen = compose.activity.resources.displayMetrics
        shell("input tap ${screen.widthPixels / 2} ${(screen.heightPixels * heightFraction).toInt()}")
    }

    /** Saving from the sheet shows that it stayed open and still held every change. */
    private fun assertSheetKeptTheChanges() {
        waitUntilGone(string(R.string.discard_changes_title))
        settle()
        compose.onNodeWithContentDescription(string(R.string.action_submit_task)).performClick()
        compose.waitUntil(5_000) { env.allTasks().single().title == "Buy oat milk" }

        val saved = env.allTasks().single()
        assertEquals("1", saved.priority)
        assertEquals(Deadline.from(LocalDate.now().plusDays(1)), saved.deadline)
        assertEquals("Shopping", saved.label)
        assertEquals(reminderTime, saved.reminderTime)

        // The database closes after the test, so the queries that follow a save must end first.
        compose.waitUntil(5_000) { !env.taskViewModel.uiState.value.showBottomSheet }
        settle()
    }

    @Test
    fun tapAboveTheCardKeepsTheSheetAndItsChanges() {
        openDiscardDialog()

        tapOutsideTheCard(0.2f)

        assertSheetKeptTheChanges()
    }

    @Test
    fun tapBelowTheCardKeepsTheSheetAndItsChanges() {
        openDiscardDialog()

        tapOutsideTheCard(0.8f)

        assertSheetKeptTheChanges()
    }

    @Test
    fun backKeepsTheSheetAndItsChanges() {
        openDiscardDialog()

        shell("input keyevent KEYCODE_BACK")

        assertSheetKeptTheChanges()
    }

    @Test
    fun discardClosesTheSheetAndKeepsTheStoredTask() {
        openDiscardDialog()

        compose.onNodeWithText(string(R.string.action_discard)).performClick()

        waitUntilGone(string(R.string.discard_changes_title))
        compose.waitUntil(5_000) { !env.taskViewModel.uiState.value.showBottomSheet }
        val stored = env.allTasks().single()
        assertEquals("Buy milk", stored.title)
        assertEquals(original.deadline, stored.deadline)
        assertEquals(reminderTime, stored.reminderTime)
    }
}
