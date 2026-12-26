package com.myapp.tadu.ui

import android.os.Looper
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The rule that the UI tests share must run effects where the app runs them. */
@RunWith(AndroidJUnit4::class)
class UiTestRuleTest {

    @get:Rule
    val compose = createUiTestRule()

    @After
    fun tearDown() = compose.closeScreen()

    @Test
    fun anEffectWokenByABackgroundThreadResumesOnTheMainThread() {
        var resumedOn by mutableStateOf<Thread?>(null)
        compose.setContent {
            LaunchedEffect(Unit) {
                withContext(Dispatchers.IO) { Thread.sleep(50) }
                resumedOn = Thread.currentThread()
            }
        }

        compose.waitFor("resumed effect") { resumedOn != null }

        assertEquals(Looper.getMainLooper().thread, resumedOn)
    }
}
