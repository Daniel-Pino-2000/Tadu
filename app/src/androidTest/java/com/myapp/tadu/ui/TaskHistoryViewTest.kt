package com.myapp.tadu.ui

import android.graphics.Bitmap
import android.graphics.Color
import android.os.ParcelFileDescriptor
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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

    private fun openTaskSheet() {
        env.insert(Task(title = "Buy milk", isCompleted = true, completionDate = System.currentTimeMillis()))
        compose.setContent {
            MyToDoAppTheme(darkTheme = false) {
                TaskHistoryView(env.taskViewModel, env.settingsViewModel, rememberNavController())
            }
        }
        waitForText("Buy milk")
        compose.onNodeWithText("Buy milk").performClick()
        waitForText(string(R.string.action_delete))
        settle()
    }

    private fun openDeleteDialog() {
        compose.onNodeWithText(string(R.string.action_delete)).performClick()
        waitForText(string(R.string.delete_task_title))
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
}
