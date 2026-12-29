package com.myapp.tadu

import android.annotation.SuppressLint
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.navigation.NavHostController
import com.myapp.tadu.data.Task
import com.myapp.tadu.settings.SettingsViewModel
import com.myapp.tadu.ui.theme.LocalDynamicColors
import com.myapp.tadu.view_model.TaskViewModel
import java.text.SimpleDateFormat
import java.util.*
import kotlin.collections.forEach

@RequiresApi(Build.VERSION_CODES.O)
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
@Composable
fun TaskHistoryView(viewModel: TaskViewModel, settingsViewModel: SettingsViewModel, navController: NavHostController) {

    val taskList = viewModel.getFinishedTasks.collectAsStateWithLifecycle(initialValue = listOf())
    val tasks = taskList.value

    val currentRoute = navController.currentBackStackEntry?.destination?.route

    // Observe UI state for keyboard management
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val selectedTaskId = uiState.currentId
    val selectedTask by viewModel.getTaskById(selectedTaskId).collectAsStateWithLifecycle(initialValue = null)

    var showDeleteDialog by remember { mutableStateOf(false) }

    var backPressed by remember { mutableStateOf(false) }

    // Sort tasks by completion/deletion date (most recent first)
    val sortedTasks = tasks.sortedByDescending { task ->
        task.completionDate ?: task.deletionDate
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.history_title),
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.titleLarge, // Larger and bolder by default
                        modifier = Modifier.padding(start = 8.dp)
                    )

                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (!backPressed) {
                            backPressed = true
                            navController.popBackStack()
                        }
                    },
                    enabled = !backPressed
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back), tint = LocalDynamicColors.current.dropMenuIconGray
                        )
                    }
                },
                actions = {
                    if (sortedTasks.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                showDeleteDialog = true
                            }
                        ) {
                            Icon(
                                Icons.Outlined.DeleteForever,
                                contentDescription = stringResource(R.string.action_delete_history),
                                tint = LocalDynamicColors.current.dropMenuIconGray,
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->

        if (sortedTasks.isEmpty()) {
            // Empty state
            EmptyHistoryState(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding), // ✅ <-- This fixes the overlap
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                itemsIndexed(sortedTasks) { index, task ->
                    Column {
                        TaskHistoryItem(task, viewModel) {
                            viewModel.setId(task.id)
                            viewModel.setTaskBeingEdited(true)
                            viewModel.setShowBottomSheet(true)
                        }

                        if (index < sortedTasks.size - 1) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
            }
        }

        // Show bottom sheet UI conditionally:
        if (uiState.showBottomSheet) {
            AddTaskView(
                id = uiState.currentId,
                viewModel = viewModel,
                settingsViewModel = settingsViewModel,
                onDismiss = {
                    viewModel.setShowBottomSheet(false)
                    viewModel.setTaskBeingEdited(false)
                    viewModel.resetFormFields()
                    viewModel.resetUiState()
                },
                onSubmit = { task ->
                    // In history mode, we restore the task (make it active again)
                    viewModel.restoreTask(task.id) // You'll need to implement this method
                    viewModel.setShowBottomSheet(false)
                    viewModel.setTaskBeingEdited(false)
                    viewModel.resetFormFields()
                    viewModel.resetUiState()
                },
                isHistoryMode = true, // This is the key difference
                onDelete = { taskId ->
                    selectedTask?.let { task ->
                        viewModel.permanentlyDeleteTask(task)
                    }
                    viewModel.resetFormFields()
                    viewModel.resetUiState()
                }
            )
        }
    }

    if (showDeleteDialog) {
        deleteHistoryDialog(viewModel, tasks) {
            showDeleteDialog = false
        }
    }
}

@Composable
fun EmptyHistoryState(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Icon
            Icon(
                imageVector = Icons.Outlined.History,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(64.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Title
            Text(
                text = stringResource(R.string.history_empty_title),
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Description
            Text(
                text = stringResource(R.string.history_empty_subtitle),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp)
            )
        }
    }
}

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun TaskHistoryItem(task: Task, viewModel: TaskViewModel, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Status icon
        Icon(
            imageVector = if (task.isCompleted) Icons.Default.Check else Icons.Default.Delete,
            contentDescription = if (task.isCompleted) {
                stringResource(R.string.history_completed_cd)
            } else {
                stringResource(R.string.history_deleted_cd)
            },
            tint = if (task.isCompleted)
                MaterialTheme.colorScheme.primary
            else
                MaterialTheme.colorScheme.error.copy(alpha = 0.7f),
            modifier = Modifier.size(24.dp)
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = task.title,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            val dateText = formatDate(task.completionDate ?: task.deletionDate)
            Text(
                text = if (task.isCompleted) {
                    stringResource(R.string.history_completed_at, dateText)
                } else {
                    stringResource(R.string.history_deleted_at, dateText)
                },
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Priority chip
        val priorityInt = task.priority?.toIntOrNull() ?: 4
        val priorityColor = LocalDynamicColors.current.priority(priorityInt).icon
        val priorityLabel = when (priorityInt) {
            1 -> stringResource(R.string.priority_high)
            2 -> stringResource(R.string.priority_medium)
            3 -> stringResource(R.string.priority_low)
            4 -> stringResource(R.string.priority_normal)
            else -> null
        }

        if (priorityLabel != null) {
            Box(
                modifier = Modifier
                    .background(priorityColor.copy(alpha = 0.2f), shape = CircleShape)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = priorityLabel,
                    fontSize = 12.sp,
                    // Blended with the text colour, so it is readable on its own tint in both themes
                    color = lerp(priorityColor, MaterialTheme.colorScheme.onSurface, 0.5f),
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun formatDate(timestamp: Long?): String {
    return if (timestamp != null) {
        val formatter = SimpleDateFormat("MMM dd, yyyy 'at' HH:mm", LocalConfiguration.current.locales[0])
        formatter.format(Date(timestamp))
    } else {
        stringResource(R.string.task_unknown_date)
    }
}

fun cleanHistory(tasks: List<Task>, viewModel: TaskViewModel) {
    tasks.forEach { task ->
        viewModel.permanentlyDeleteTask(task)
    }
}

@Composable
fun deleteHistoryDialog(viewModel: TaskViewModel, tasks: List<Task>, onDismiss: () -> Unit) {
    // A second tap can arrive before the dialog has left the screen.
    var confirmed by remember { mutableStateOf(false) }

    // A window of its own: Back and a tap outside close it, and nothing behind it gets taps.
    Dialog(onDismissRequest = onDismiss) {
        ConfirmationDialogCard(
            title = stringResource(R.string.delete_task_title),
            message = stringResource(R.string.history_delete_message),
            confirmText = stringResource(R.string.action_delete),
            confirmColor = MaterialTheme.colorScheme.error,
            onConfirm = {
                if (!confirmed) {
                    confirmed = true
                    onDismiss()
                    cleanHistory(tasks, viewModel)
                }
            },
            onCancel = onDismiss,
        )
    }
}
