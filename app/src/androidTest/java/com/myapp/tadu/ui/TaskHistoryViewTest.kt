package com.myapp.tadu.ui

import android.graphics.Bitmap
import android.graphics.Color
import android.os.ParcelFileDescriptor
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.myapp.tadu.R
import com.myapp.tadu.TaskHistoryView
import com.myapp.tadu.data.Task
import com.myapp.tadu.ui.theme.MyToDoAppTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.Rule
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TaskHistoryViewTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val env = UiTestEnvironment()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @After
    fun tearDown() = env.close()

    private fun string(id: Int) = compose.activity.getString(id)

    private fun waitForText(text: String) =
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun waitUntilGone(text: String) =
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty() }

    private fun showHistory() {
        env.insert(Task(title = "Buy milk", isCompleted = true, completionDate = System.currentTimeMillis()))
        compose.setContent {
            MyToDoAppTheme(darkTheme = false) {
                TaskHistoryView(env.taskViewModel, env.settingsViewModel, rememberNavController())
            }
        }
        waitForText("Buy milk")
    }

    private fun openTaskSheet() {
        showHistory()
        compose.onNodeWithText("Buy milk").performClick()
        waitForText(string(R.string.action_delete))
        settle()
    }

    private fun openDeleteDialog() {
        compose.onNodeWithText(string(R.string.action_delete)).performClick()
        waitForText(string(R.string.delete_task_title))
        settle()
    }

    private fun openDeleteHistoryDialog() {
        compose.onNodeWithContentDescription(string(R.string.action_delete_history)).performClick()
        waitForText(string(R.string.history_delete_message))
        settle()
    }

    /** Waits for window animations, which Compose does not track. */
    private fun settle() {
        compose.waitForIdle()
        Thread.sleep(1_000)
    }

    /** Sends real input, because a tap outside a dialog never reaches its Compose tree. */
    private fun shell(command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
            .use { it.readBytes() }
    }

    /** How much of its brightness the pixel kept between the two screenshots. */
    private fun keptBrightness(before: Bitmap, after: Bitmap, x: Int, y: Int): Float {
        fun brightness(bitmap: Bitmap) = bitmap.getPixel(x, y).let { Color.red(it) + Color.green(it) + Color.blue(it) }
        return brightness(after).toFloat() / brightness(before)
    }

    @Test
    fun deleteDialogDimsTheScreenEvenly() {
        openTaskSheet()
        val before = instrumentation.uiAutomation.takeScreenshot()

        openDeleteDialog()
        val after = instrumentation.uiAutomation.takeScreenshot()

        // Above the card: one point at the screen edge, one in the middle.
        val y = after.height / 5
        assertEquals(
            keptBrightness(before, after, x = 4, y = y),
            keptBrightness(before, after, x = after.width / 2, y = y),
            0.05f,
        )
    }

    @Test
    fun tapOutsideTheCardClosesTheDeleteDialog() {
        openTaskSheet()
        openDeleteDialog()

        val screen = compose.activity.resources.displayMetrics
        shell("input tap ${screen.widthPixels / 2} ${screen.heightPixels / 5}")

        waitUntilGone(string(R.string.delete_task_title))
        assertEquals("Buy milk", env.allTasks().single().title)
    }

    @Test
    fun backClosesTheDeleteDialog() {
        openTaskSheet()
        openDeleteDialog()

        shell("input keyevent KEYCODE_BACK")

        waitUntilGone(string(R.string.delete_task_title))
        assertEquals("Buy milk", env.allTasks().single().title)
    }

    @Test
    fun tapOnARowBehindTheDeleteHistoryDialogOnlyClosesIt() {
        showHistory()
        val row = compose.onNodeWithText("Buy milk").fetchSemanticsNode()
        val position = row.positionOnScreen
        val x = (position.x + row.size.width / 2).toInt()
        val y = (position.y + row.size.height / 2).toInt()
        openDeleteHistoryDialog()

        shell("input tap $x $y")

        waitUntilGone(string(R.string.history_delete_message))
        settle()
        // The task sheet, which the row opens, stayed closed.
        compose.onNodeWithText(string(R.string.action_delete)).assertDoesNotExist()
        assertEquals("Buy milk", env.allTasks().single().title)
    }

    @Test
    fun backClosesTheDeleteHistoryDialog() {
        showHistory()
        openDeleteHistoryDialog()

        shell("input keyevent KEYCODE_BACK")

        waitUntilGone(string(R.string.history_delete_message))
        compose.onNodeWithText("Buy milk").assertExists()
        assertEquals("Buy milk", env.allTasks().single().title)
    }

    @Test
    fun cancelClosesTheDeleteHistoryDialogAndDeletesNothing() {
        showHistory()
        openDeleteHistoryDialog()

        compose.onNodeWithText(string(R.string.action_cancel)).performClick()

        waitUntilGone(string(R.string.history_delete_message))
        assertEquals("Buy milk", env.allTasks().single().title)
    }

    @Test
    fun confirmingTwiceDeletesTheHistoryOnce() {
        showHistory()
        openDeleteHistoryDialog()
        val confirm = compose.onNodeWithText(string(R.string.action_delete)).fetchSemanticsNode()
        val click = requireNotNull(confirm.config[SemanticsActions.OnClick].action)

        // Both clicks arrive before the dialog can leave the screen.
        compose.runOnUiThread {
            click()
            click()
        }

        waitUntilGone(string(R.string.history_delete_message))
        compose.waitUntil(5_000) { env.allTasks().isEmpty() }
        compose.waitUntil(5_000) { env.cloudDeletes.get() >= 1 }
        settle()
        assertEquals(1, env.cloudDeletes.get())
    }
}
