package com.myapp.tadu.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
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
    val compose = createUiTestRule()

    private val env = UiTestEnvironment()

    private val reminderTime = System.currentTimeMillis() + Duration.ofDays(2).toMillis()

    private val original = Task(
        title = "Buy milk",
        deadline = Deadline.from(LocalDate.now()),
        reminderTime = reminderTime,
        reminderText = "In two days",
    )

    @After
    fun tearDown() = compose.closeScreen()

    private fun string(id: Int) = compose.activity.getString(id)

    /** Opens the task and changes its fields. */
    private fun openChangedSheet() {
        env.insert(original)
        compose.setContent {
            MyToDoAppTheme(darkTheme = false) {
                HomeView(rememberNavController(), env.taskViewModel, env.settingsViewModel)
            }
        }
        compose.waitForText("Buy milk")
        compose.onNodeWithText("Buy milk").performClick()
        compose.waitFor("filled task sheet") { env.taskViewModel.taskTitleState == "Buy milk" }
        compose.settle()
        compose.runOnUiThread {
            env.taskViewModel.onTaskTitleChanged("Buy oat milk")
            env.taskViewModel.onTaskPriorityChanged("1")
            env.taskViewModel.onTaskDeadlineChanged(Deadline.from(LocalDate.now().plusDays(1)))
            env.taskViewModel.onTaskLabelsChanged("Shopping")
        }
        compose.settle()
    }

    private fun openDiscardDialog() {
        openChangedSheet()
        pressBack()
        waitForDiscardDialog()
    }

    private fun waitForDiscardDialog() {
        compose.waitForText(string(R.string.discard_changes_title))
        compose.settle()
    }

    private fun tapOutsideTheCard(heightFraction: Float) {
        val screen = compose.activity.resources.displayMetrics
        compose.tapScreen(screen.widthPixels / 2, (screen.heightPixels * heightFraction).toInt())
    }

    /** Saving from the sheet shows that it stayed open and still held every change. */
    private fun assertSheetKeptTheChanges() {
        compose.waitUntilGone(string(R.string.discard_changes_title))
        compose.settle()
        compose.onNodeWithContentDescription(string(R.string.action_submit_task)).performClick()
        compose.waitFor("saved title") { env.allTasks().single().title == "Buy oat milk" }

        val saved = env.allTasks().single()
        assertEquals("1", saved.priority)
        assertEquals(Deadline.from(LocalDate.now().plusDays(1)), saved.deadline)
        assertEquals("Shopping", saved.label)
        assertEquals(reminderTime, saved.reminderTime)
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

        pressBack()

        assertSheetKeptTheChanges()
    }

    @Test
    fun swipingTheSheetDownAsksAndKeepsTheChanges() {
        openChangedSheet()
        val distance = compose.activity.resources.displayMetrics.heightPixels * 0.4f

        compose.onNodeWithText(string(R.string.reminder_card_label)).performTouchInput {
            down(center)
            repeat(40) { moveBy(Offset(0f, distance / 40), delayMillis = 25) }
            repeat(10) { moveBy(Offset.Zero, delayMillis = 50) }
            up()
        }
        waitForDiscardDialog()
        compose.onNodeWithText(string(R.string.action_cancel)).performClick()

        assertSheetKeptTheChanges()
    }

    @Test
    fun tapOutsideTheSheetAsksAndKeepsTheChanges() {
        openChangedSheet()

        tapOutsideTheCard(0.1f)
        waitForDiscardDialog()
        compose.onNodeWithText(string(R.string.action_cancel)).performClick()

        assertSheetKeptTheChanges()
    }

    @Test
    fun discardClosesTheSheetAndKeepsTheStoredTask() {
        openDiscardDialog()

        compose.onNodeWithText(string(R.string.action_discard)).performClick()

        compose.waitUntilGone(string(R.string.discard_changes_title))
        compose.waitFor("closed task sheet") { !env.taskViewModel.uiState.value.showBottomSheet }
        val stored = env.allTasks().single()
        assertEquals("Buy milk", stored.title)
        assertEquals(original.deadline, stored.deadline)
        assertEquals(reminderTime, stored.reminderTime)
    }
}
