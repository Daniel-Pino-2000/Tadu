package com.myapp.tadu.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.myapp.tadu.R
import com.myapp.tadu.TaskCalendarView
import com.myapp.tadu.data.Deadline
import com.myapp.tadu.data.Task
import com.myapp.tadu.ui.theme.MyToDoAppTheme
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class TaskCalendarViewTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val env = UiTestEnvironment()

    @After
    fun tearDown() = env.close()

    @Test
    fun monthGridShowsTheTaskCountOfADay() {
        val today = LocalDate.now()
        env.insert(
            Task(title = "Buy milk", deadline = Deadline.from(today)),
            Task(title = "Call the bank", deadline = Deadline.from(today)),
        )
        compose.setContent {
            MyToDoAppTheme {
                TaskCalendarView(env.taskViewModel, onTaskClick = {})
            }
        }

        val count = compose.activity.resources.getQuantityString(R.plurals.calendar_task_count, 2, 2)
        val todayWithCount = hasText(today.dayOfMonth.toString()) and hasContentDescription(count)
        compose.waitUntil(5_000) { compose.onAllNodes(todayWithCount).fetchSemanticsNodes().size == 1 }
    }
}
