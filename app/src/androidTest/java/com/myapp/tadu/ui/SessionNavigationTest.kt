package com.myapp.tadu.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.myapp.tadu.R
import com.myapp.tadu.navigation.Navigation
import com.myapp.tadu.navigation.Screen
import com.myapp.tadu.ui.theme.MyToDoAppTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SessionNavigationTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var loggedIn by mutableStateOf(true)
    private val env = UiTestEnvironment(onSignOut = { loggedIn = false })
    private lateinit var navController: NavHostController

    @After
    fun tearDown() = env.close()

    private fun route() = navController.currentBackStackEntry?.destination?.route

    private fun open(route: String) {
        compose.runOnUiThread { navController.navigate(route) }
        compose.waitUntil(5_000) { route() == route }
        compose.waitForIdle()
    }

    @Test
    fun settingsStayOpenAfterLogoutAndANewSignIn() {
        compose.setContent {
            navController = rememberNavController()
            MyToDoAppTheme {
                Navigation(
                    navController = navController,
                    isLoggedIn = loggedIn,
                    settingsViewModel = env.settingsViewModel,
                    authViewModel = env.authViewModel,
                )
            }
        }
        compose.waitForIdle()

        repeat(5) { round ->
            open(Screen.Settings.route)
            val logout = compose.activity.getString(R.string.settings_logout)
            compose.onNodeWithText(logout).performClick()
            compose.waitForIdle()
            compose.onAllNodesWithText(logout).onLast().performClick()
            compose.waitUntil(5_000) { route() == Screen.LoginScreen.route }
            Thread.sleep(700)
            compose.waitForIdle()

            loggedIn = true
            compose.waitUntil(5_000) { route() == Screen.Home.route }
            open(Screen.Settings.route)
            Thread.sleep(700)
            compose.waitForIdle()
            assertEquals("round $round", Screen.Settings.route, route())
            compose.runOnUiThread { navController.popBackStack() }
            compose.waitForIdle()
        }
    }
}
