package com.myapp.tadu

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.myapp.tadu.data.Deadline
import java.time.LocalDate
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.layout.imePadding
import com.myapp.tadu.ui.theme.LocalDynamicColors
import java.time.ZoneId
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.window.DialogProperties
import com.myapp.tadu.view_model.TaskViewModel

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun ScrollableRow(viewModel: TaskViewModel, isHistoryMode: Boolean) {
    var scrollState = rememberScrollState()

    Row(
        modifier = Modifier
            .horizontalScroll(scrollState)
            .height(76.dp)
            .fillMaxWidth()
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        // Address field
        OutlinedTextField(
            value = viewModel.taskAddressState,
            onValueChange = { viewModel.onAddressChanged(it) },
            maxLines = 1,
            label = {
                Text(
                    stringResource(R.string.address_hint),
                    color = if (isHistoryMode)
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            enabled = !isHistoryMode,
            trailingIcon = {
                val context = LocalContext.current
                IconButton(
                    onClick = {
                        if (!isHistoryMode) {
                            openAddressInMaps(context, viewModel.taskAddressState)
                        }
                    },
                    enabled = viewModel.taskAddressState.isNotBlank() && !isHistoryMode
                ) {
                    Icon(
                        imageVector = Icons.Default.Launch,
                        contentDescription = stringResource(R.string.action_open_in_maps),
                        tint = if (viewModel.taskAddressState.isNotBlank())
                            LocalDynamicColors.current.niceColor
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    )
                }
            },
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                cursorColor = LocalDynamicColors.current.niceColor,
                focusedBorderColor = LocalDynamicColors.current.niceColor,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                disabledBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.38f),
                disabledTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                disabledLabelColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                disabledLeadingIconColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                disabledTrailingIconColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.width(16.dp))

        // Priority button
        DropUpPriorityButton(viewModel, isHistoryMode)

        Spacer(modifier = Modifier.width(16.dp))

        // Deadline button
        DeadlinePickerButton(viewModel, isHistoryMode) { selectedDate ->
            viewModel.onTaskDeadlineChanged(selectedDate)
        }

        Spacer(modifier = Modifier.width(16.dp))

        // Label button
        LabelButton(viewModel, isHistoryMode)
    }
}

/** Tighter than the Material 3 default of 24 dp, so more of the row fits on screen. */
private val FormChipPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun DeadlinePickerButton(
    viewModel: TaskViewModel,
    isHistoryMode: Boolean,
    onDateSelected: (String) -> Unit
) {
    // Saved, so a rotation while the picker is open brings it back instead of losing it.
    var showDialog by rememberSaveable { mutableStateOf(false) }

    if (showDialog) {
        DatePicker(
            onDateSelected = { selectedDate ->
                showDialog = false
                onDateSelected(selectedDate)
            },
            onDismiss = { showDialog = false },
        )
    }

    // Use OutlinedButton to match OutlinedTextField appearance
    OutlinedButton(
        onClick = { if (!isHistoryMode) showDialog = true },
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        enabled = !isHistoryMode,
        modifier = Modifier.height(62.dp).padding(top = 7.dp).focusable(false),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Color.Transparent,
            contentColor = LocalDynamicColors.current.niceColor,
            disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        ),
        contentPadding = FormChipPadding
    ) {
        Icon(Icons.Default.Alarm, contentDescription = null, tint = LocalDynamicColors.current.niceColor)
        Spacer(modifier = Modifier.width(4.dp))

        if (viewModel.taskDeadline.isEmpty()) {
            Text(stringResource(R.string.deadline_label))
        } else {
            val today by viewModel.today.collectAsStateWithLifecycle()
            val deadlineDate = Deadline.parse(viewModel.taskDeadline, today.year)
            if (deadlineDate == null) {
                Text(stringResource(id = R.string.deadline_date_missing))
            } else {
                Text(Deadline.withYear(deadlineDate))
            }

            // Enhanced delete button with better design
            if (!isHistoryMode) {
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f))
                        .clickable {
                            viewModel.onTaskDeadlineChanged("")
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_clear_deadline),
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun DropUpPriorityButton(viewModel: TaskViewModel, isHistoryMode: Boolean) {
    var expanded by remember { mutableStateOf(false) }

    val red = colorResource(id = R.color.red_yesterday)
    val orange = colorResource(id = R.color.orange)
    val blue = colorResource(id = R.color.blue_today)
    val gray = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)

    val priority = viewModel.taskPriority

    // Determine icon text and tint based on priority
    val (iconTint, labelText) = when (priority) {
        "1" -> Pair(red, stringResource(R.string.priority_n, 1))
        "2" -> Pair(orange, stringResource(R.string.priority_n, 2))
        "3" -> Pair(blue, stringResource(R.string.priority_n, 3))
        "4" -> Pair(gray, stringResource(R.string.priority_n, 4))
        else -> Pair(LocalDynamicColors.current.niceColor, stringResource(R.string.priority_label))
    }

    Box {
        OutlinedButton(
            onClick = { expanded = true },
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            enabled = !isHistoryMode,
            modifier = Modifier
                .height(62.dp)
                .focusable(false)
                .padding(top = 7.dp),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = Color.Transparent,
                contentColor = LocalDynamicColors.current.niceColor,
                disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            ),
            contentPadding = FormChipPadding
        ) {
            Icon(Icons.Default.Flag, contentDescription = null, tint = iconTint)
            Spacer(modifier = Modifier.width(4.dp))
            Text(labelText)
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            offset = DpOffset(x = 0.dp, y = (-160).dp),
            modifier = Modifier.background(MaterialTheme.colorScheme.surface)
        ) {
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(R.string.priority_n, 1),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                leadingIcon = { Icon(Icons.Default.Flag, contentDescription = null, tint = red) },
                onClick = {
                    expanded = false
                    viewModel.onTaskPriorityChanged("1")
                }
            )

            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(R.string.priority_n, 2),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                leadingIcon = { Icon(Icons.Default.Flag, contentDescription = null, tint = orange) },
                onClick = {
                    expanded = false
                    viewModel.onTaskPriorityChanged("2")
                }
            )

            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(R.string.priority_n, 3),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                leadingIcon = { Icon(Icons.Default.Flag, contentDescription = null, tint = blue) },
                onClick = {
                    expanded = false
                    viewModel.onTaskPriorityChanged("3")
                }
            )

            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(R.string.priority_n, 4),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                leadingIcon = { Icon(Icons.Default.Flag, contentDescription = null, tint = gray) },
                onClick = {
                    expanded = false
                    viewModel.onTaskPriorityChanged("4")
                }
            )
        }
    }
}

@RequiresApi(Build.VERSION_CODES.O)
fun addTaskToCalendar(context: Context, title: String, deadline: String) {
    try {

        val parsedDate = Deadline.parse(deadline, LocalDate.now().year)
            ?: throw IllegalArgumentException("deadline is not a readable date")

        val startMillis = parsedDate
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

        // Primary approach: Calendar app intent with proper MIME type
        val calendarIntent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            type = "vnd.android.cursor.dir/event"
            putExtra(CalendarContract.Events.TITLE, title)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, startMillis + 60 * 60 * 1000)
        }


        // Now resolveActivity should work better with the queries declaration
        val resolvedActivity = calendarIntent.resolveActivity(context.packageManager)
        if (resolvedActivity != null) {
            context.startActivity(calendarIntent)
            return
        }

        // Fallback approaches if primary fails
        val success = trySpecificCalendarApps(context, title, startMillis) ||
                tryGenericCalendarIntent(context, title, startMillis)

        if (!success) {
            Toast.makeText(context, context.getString(R.string.calendar_no_app), Toast.LENGTH_SHORT).show()
        }

    } catch (e: Exception) {
        Log.e("AddToCalendar", "Failed to parse date or launch calendar", e)
        Toast.makeText(context, context.getString(R.string.calendar_add_failed), Toast.LENGTH_SHORT).show()
    }
}

private fun tryLaunchIntent(context: Context, intent: Intent): Boolean {
    return try {
        context.startActivity(intent)
        true
    } catch (e: Exception) {
        Log.d("AddToCalendar", "Primary intent failed: ${e.message}")
        false
    }
}

private fun trySpecificCalendarApps(context: Context, title: String, startMillis: Long): Boolean {
    val calendarApps = listOf(
        "com.google.android.calendar", // Google Calendar
        "com.samsung.android.calendar", // Samsung Calendar
        "com.android.calendar",         // AOSP Calendar
        "com.htc.calendar",            // HTC Calendar
        "com.lge.calendar",            // LG Calendar
        "com.miui.calendar",           // Xiaomi Calendar
        "com.huawei.calendar"          // Huawei Calendar
    )

    for (packageName in calendarApps) {
        try {
            val intent = Intent(Intent.ACTION_INSERT).apply {
                data = CalendarContract.Events.CONTENT_URI
                type = "vnd.android.cursor.dir/event"
                putExtra(CalendarContract.Events.TITLE, title)
                putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
                putExtra(CalendarContract.EXTRA_EVENT_END_TIME, startMillis + 60 * 60 * 1000)
            }

            context.startActivity(intent)
            return true
        } catch (e: Exception) {
            Log.d("AddToCalendar", "Failed to launch $packageName: ${e.message}")
        }
    }
    return false
}

private fun tryGenericCalendarIntent(context: Context, title: String, startMillis: Long): Boolean {
    return try {
        // Fallback: Use ACTION_EDIT instead of ACTION_INSERT
        val editIntent = Intent(Intent.ACTION_EDIT).apply {
            data = CalendarContract.Events.CONTENT_URI
            type = "vnd.android.cursor.dir/event"
            putExtra(CalendarContract.Events.TITLE, title)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, startMillis + 60 * 60 * 1000)
        }
        context.startActivity(editIntent)
        true
    } catch (e: Exception) {
        Log.d("AddToCalendar", "Generic calendar intent failed: ${e.message}")

        // Last resort: Try to open any calendar app without pre-filling data
        try {
            val basicIntent = Intent().apply {
                action = Intent.ACTION_MAIN
                addCategory(Intent.CATEGORY_APP_CALENDAR)
            }
            context.startActivity(basicIntent)
            Toast.makeText(context, context.getString(R.string.calendar_opened_manually), Toast.LENGTH_LONG).show()
            true
        } catch (e2: Exception) {
            Log.d("AddToCalendar", "Basic calendar intent failed: ${e2.message}")
            false
        }
    }
}

// Label Button Component
@Composable
fun LabelButton(
    viewModel: TaskViewModel,
    isHistoryMode: Boolean,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    var showNewLabelDialog by remember { mutableStateOf(false) }
    val availableLabels by viewModel.getAllLabels.collectAsStateWithLifecycle(initialValue = emptyList())

    // Get display text for button
    val displayText = when {
        viewModel.taskLabel.isEmpty() -> stringResource(R.string.label_default)
        else -> viewModel.taskLabel
    }

    // Color based on whether labels are selected
    val iconTint = if (viewModel.taskLabel.isNotEmpty())
        LocalDynamicColors.current.niceColor
    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)

    Box {
        OutlinedButton(
            onClick = { if (!isHistoryMode) expanded = true },
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            enabled = !isHistoryMode,
            modifier = modifier
                .height(62.dp)
                .focusable(false)
                .padding(top = 7.dp),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = Color.Transparent,
                contentColor = LocalDynamicColors.current.niceColor,
                disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            ),
            contentPadding = FormChipPadding
        ) {
            Icon(
                imageVector = Icons.Default.Label,
                contentDescription = null,
                tint = iconTint
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(displayText)

            // Enhanced delete button with better design
            if (viewModel.taskLabel.isNotEmpty() && !isHistoryMode) {
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f))
                        .clickable {
                            viewModel.onTaskLabelsChanged("")
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_clear_label),
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            offset = DpOffset(x = 0.dp, y = (-200).dp),
            modifier = Modifier
                .widthIn(min = 200.dp)
                .background(MaterialTheme.colorScheme.surface)
        ) {
            // Show available labels
            if (availableLabels.isNotEmpty()) {
                availableLabels.forEach { label ->
                    if (label.isNotEmpty()) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    label,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Label,
                                    contentDescription = null,
                                    tint = LocalDynamicColors.current.niceColor,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            onClick = {
                                viewModel.onTaskLabelsChanged(label)
                                expanded = false
                            }
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
            }

            // Add new label option
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(R.string.create_new_label),
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = LocalDynamicColors.current.niceColor,
                        modifier = Modifier.size(16.dp)
                    )
                },
                onClick = {
                    expanded = false
                    showNewLabelDialog = true
                }
            )
        }
    }

    // New Label Dialog
    if (showNewLabelDialog) {
        NewLabelDialog(
            onDismiss = { showNewLabelDialog = false },
            onConfirm = { newLabel ->
                viewModel.onTaskLabelsChanged(newLabel)
                showNewLabelDialog = false
            }
        )
    }
}

// New Label Dialog Component
@Composable
fun NewLabelDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var labelText by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(min = 280.dp, max = 320.dp)
                    .background(
                        MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp)
                    )
                    .padding(20.dp),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.create_new_label),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                OutlinedTextField(
                    value = labelText,
                    onValueChange = { labelText = it },
                    label = {
                        Text(
                            stringResource(R.string.label_name_hint),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                    colors = OutlinedTextFieldDefaults.colors(
                        cursorColor = LocalDynamicColors.current.niceColor,
                        focusedBorderColor = LocalDynamicColors.current.niceColor,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    ),
                    keyboardOptions = KeyboardOptions.Default.copy(
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (labelText.isNotBlank()) {
                                onConfirm(labelText.trim())
                            }
                        }
                    )
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.action_cancel),
                            color = LocalDynamicColors.current.niceColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    TextButton(
                        onClick = {
                            if (labelText.isNotBlank()) {
                                onConfirm(labelText.trim())
                            }
                        },
                        enabled = labelText.isNotBlank(),
                        modifier = Modifier.padding(horizontal = 4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.action_add),
                            color = if (labelText.isNotBlank())
                                LocalDynamicColors.current.niceColor
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}