package com.myapp.tadu.ui

import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.printToString
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.test.StandardTestDispatcher

/**
 * The Compose rule for every UI test.
 *
 * The default dispatcher of the rule resumes an effect on the thread that woke it. A Room query
 * then writes Compose state from a database thread while the main thread composes, and Compose
 * can miss that change: the database has the task, but the list stays empty. This dispatcher
 * queues the effect and runs it on the main thread, as the app does.
 *
 * Call [closeScreen] after each test.
 */
@OptIn(ExperimentalTestApi::class)
fun createUiTestRule() = createAndroidComposeRule<ComponentActivity>(effectContext = StandardTestDispatcher())

/**
 * Closes the activity and runs the effects that this cancels, on the main thread.
 *
 * Without it the rule runs them on the test thread, where lifecycle observers may not be removed.
 */
fun AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>.closeScreen() {
    activityRule.scenario.close()
    mainClock.advanceTimeByFrame()
}

/**
 * How long a UI test waits, in real time.
 *
 * `waitUntil` looks at the screen only between frames. On a loaded emulator one frame, such as
 * the first one of the task sheet, can take several seconds, so 5 seconds allowed only one or
 * two looks. A wait still ends as soon as its condition is true.
 */
const val UI_WAIT_MILLIS = 30_000L

/**
 * Gives late effects and window animations a second to finish, for a check that nothing else
 * happened. It keeps the Compose clock moving, because `waitForIdle` alone does not run an effect
 * that is only queued.
 */
fun ComposeTestRule.settle() {
    val end = SystemClock.elapsedRealtime() + 1_000
    do {
        waitForIdle()
        mainClock.advanceTimeByFrame()
        Thread.sleep(10)
    } while (SystemClock.elapsedRealtime() < end)
    waitForIdle()
}

/**
 * Waits until [condition] is true, and reports what was on screen when it never was.
 *
 * Each look moves the Compose clock forward by a frame. To wait for the database while something
 * on screen is timed, such as a snackbar, use [UiTestEnvironment.waitForTasks].
 */
fun ComposeTestRule.waitFor(description: String, condition: () -> Boolean) {
    val start = SystemClock.elapsedRealtime()
    var looks = 0
    try {
        waitUntil(UI_WAIT_MILLIS) {
            looks++
            condition()
        }
    } catch (timeout: ComposeTimeoutException) {
        val elapsed = SystemClock.elapsedRealtime() - start
        val screen = runCatching { onAllNodes(isRoot()).printToString(maxDepth = Int.MAX_VALUE) }
            .getOrElse { "not readable: $it" }
        throw AssertionError("No $description after $elapsed ms and $looks looks. On screen:\n$screen", timeout)
    }
}

fun ComposeTestRule.waitForText(text: String) =
    waitFor("text \"$text\"") { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

fun ComposeTestRule.waitUntilGone(text: String) =
    waitFor("end of text \"$text\"") { onAllNodesWithText(text).fetchSemanticsNodes().isEmpty() }

/**
 * Taps the screen with real input, because a tap outside a dialog never reaches its Compose tree.
 *
 * The empty activity that ends the test before can cover the screen for some seconds on a slow
 * device. It belongs to the test package, so Android 12 and later drop a tap that passes through
 * it. Wait for its window to go first.
 */
fun ComposeTestRule.tapScreen(x: Int, y: Int) {
    val testPackage = InstrumentationRegistry.getInstrumentation().context.packageName
    waitFor("end of the last test's window") { testPackage !in shell("dumpsys window windows") }
    shell("input tap $x $y")
}

/** Sends a real Back key, which goes to the window that has the focus. */
fun pressBack() {
    shell("input keyevent KEYCODE_BACK")
}

private fun shell(command: String): String {
    val output = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
    return ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes().decodeToString() }
}
