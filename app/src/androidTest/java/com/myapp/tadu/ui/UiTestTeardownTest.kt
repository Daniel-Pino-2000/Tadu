package com.myapp.tadu.ui

import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.myapp.tadu.HomeView
import com.myapp.tadu.data.Deadline
import com.myapp.tadu.data.Task
import com.myapp.tadu.ui.theme.MyToDoAppTheme
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** A UI test may end while a write is still running, so the teardown must leave the database usable. */
@RunWith(AndroidJUnit4::class)
class UiTestTeardownTest {

    @get:Rule
    val compose = createUiTestRule()

    private val cloud = CompletableDeferred<Unit>()

    private val env = UiTestEnvironment(onCloudSave = { cloud.await() })

    @After
    fun tearDown() = compose.closeScreen()

    @Test
    fun aWriteThatOutlivesTheScreenStillReachesTheDatabase() {
        val task = env.insert(Task(title = "Buy milk", deadline = Deadline.from(LocalDate.now()))).single()
        compose.setContent {
            MyToDoAppTheme { HomeView(rememberNavController(), env.taskViewModel, env.settingsViewModel) }
        }
        compose.waitForText("Buy milk")
        env.taskViewModel.completeTask(task.id)

        compose.closeScreen()
        cloud.complete(Unit)

        env.waitForTasks { tasks -> tasks.single().let { it.isCompleted && it.cloudVersion == it.updatedAt } }
    }
}
