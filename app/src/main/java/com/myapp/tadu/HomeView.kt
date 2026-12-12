package com.myapp.tadu

import android.annotation.SuppressLint
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.myapp.tadu.data.Deadline
import com.myapp.tadu.navigation.Screen
import com.myapp.tadu.navigation.screenInBottom
import com.myapp.tadu.settings.SettingsViewModel
import com.myapp.tadu.ui.theme.LocalDynamicColors
import com.myapp.tadu.view_model.TaskViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate

@SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun HomeView(
    navController: NavHostController,
    viewModel: TaskViewModel,
    settingsViewModel: SettingsViewModel,
    openTaskId: Long? = null,
    onOpenTaskHandled: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val undoToastManager = remember { UndoToastManager(snackbarHostState, coroutineScope) }
    val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute by viewModel.currentRoute.collectAsStateWithLifecycle()

    val hapticFeedback = LocalHapticFeedback.current

    // Opens the task a reminder tap named. The id is consumed either way: a task that was
    // deleted while its notification stayed on screen has nothing left to open.
    LaunchedEffect(openTaskId) {
        val taskId = openTaskId ?: return@LaunchedEffect
        val taskExists = viewModel.getTaskById(taskId).first() != null
        onOpenTaskHandled()
        if (!taskExists) return@LaunchedEffect

        viewModel.setId(taskId)
        viewModel.setTaskBeingEdited(true)
        viewModel.setShowBottomSheet(true)
    }

    LaunchedEffect(currentRoute) {
        currentRoute?.let { route ->
            if (route != Screen.History.route && route != Screen.Calendar.route) {
                val screen = screenInBottom.find { it.bRoute == route }
                if (screen != null) {
                    viewModel.setCurrentScreen(screen)
                }
            }
        }
    }

    Scaffold(
        bottomBar = {
            if (currentRoute != null && currentScreen is Screen.BottomScreen) {
                BottomBar(currentScreen, currentRoute, viewModel)
            }
        },
        containerColor = MaterialTheme.colorScheme.background,

        topBar = {
            if (currentRoute in setOf(
                    Screen.BottomScreen.Today.bRoute,
                    Screen.BottomScreen.Inbox.bRoute,
                    Screen.BottomScreen.Search.bRoute,
                    Screen.History.route,
                    Screen.Calendar.route
                )
            ) {
                (currentScreen as? Screen.BottomScreen)?.let { screen ->
                    AppBarView(title = screen.title, navController = navController)
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                modifier = Modifier.padding(20.dp),
                contentColor = Color.White,
                shape = RoundedCornerShape(16.dp),
                containerColor = LocalDynamicColors.current.niceColor,
                onClick = {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.setTaskBeingEdited(false)
                    viewModel.setShowBottomSheet(true)
                    viewModel.setId(0L)
                }
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = stringResource(R.string.action_add_task),
                    tint = Color.White,
                )
            }
        }
    ) { innerPadding ->
        when (currentRoute) {
            Screen.BottomScreen.Today.bRoute,
            Screen.BottomScreen.Inbox.bRoute,
            Screen.BottomScreen.Search.bRoute -> {
                BottomNavScreens(
                    viewModel = viewModel,
                    currentRoute = currentRoute,
                    undoToastManager = undoToastManager,
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }
    }

    // The dialog closes itself; the state changes only in its callbacks. Writing the
    // state here during composition was the bug in #25.
    if (uiState.showDatePicker) {
        DatePicker(
            onDateSelected = { selectedDate ->
                viewModel.setShowDatePicker(false)
                viewModel.onTaskDeadlineChanged(selectedDate)

                coroutineScope.launch {
                    // The task can be gone if it was deleted while the picker was open.
                    val task = viewModel.getTaskById(uiState.currentId).first() ?: return@launch
                    viewModel.updateTask(task.copy(deadline = selectedDate))
                }
            },
            // A cancelled picker leaves the task unchanged, and the swipe row has already
            // sprung back, so only the dialog state needs to close.
            onDismiss = { viewModel.setShowDatePicker(false) },
        )
    }

    // AddTaskView owns its own ModalBottomSheet and its own close animation.
    // The callbacks below are only invoked AFTER the sheet has fully animated away,
    // so calling setShowBottomSheet(false) here will never cut off any animation.
    if (uiState.showBottomSheet) {
        AddTaskView(
            uiState.currentId,
            viewModel,
            settingsViewModel,
            onDismiss = {
                viewModel.setShowBottomSheet(false)
                viewModel.setTaskBeingEdited(false)
                viewModel.resetFormFields()
                viewModel.resetUiState()
            },
            onSubmit = { task ->
                if (!uiState.taskBeingEdited) {
                    // Set today's date as deadline if we're on Today screen and deadline is empty
                    if (currentRoute == Screen.BottomScreen.Today.bRoute && task.deadline.isEmpty()) {
                        val todayFormatted = Deadline.from(LocalDate.now())

                        val updatedTask = task.copy(deadline = todayFormatted)
                        viewModel.addTask(updatedTask)
                    } else {
                        viewModel.addTask(task)
                    }
                } else {
                    viewModel.updateTask(task)
                }
                viewModel.setShowBottomSheet(false)
                viewModel.setTaskBeingEdited(false)
                viewModel.resetFormFields()
                viewModel.resetUiState()
            }
        )
    }
}