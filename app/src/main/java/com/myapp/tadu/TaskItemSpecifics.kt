package com.myapp.tadu

import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myapp.tadu.data.Deadline
import com.myapp.tadu.data.Task
import com.myapp.tadu.logging.toRedactedTrace
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Calendar
import androidx.compose.animation.core.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.myapp.tadu.ui.theme.LocalDynamicColors
import com.myapp.tadu.view_model.TaskViewModel

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun TaskItem(
    task: Task,
    viewModel: TaskViewModel,
    currentRoute: String,
    today: LocalDate,
    undoToastManager: UndoToastManager,
    onClick: () -> Unit,
) {
    var isChecked by remember { mutableStateOf(task.isCompleted) }
    val coroutineScope = rememberCoroutineScope()

    // Read the minute tick only inside derivedStateOf, so the row recomposes when the
    // reminder expires and not every minute.
    val now = viewModel.now.collectAsStateWithLifecycle()
    val reminderExpired by remember(task.reminderTime) {
        derivedStateOf { task.reminderTime?.let { isReminderExpired(it, now.value) } == true }
    }

    val elevationValue = 8.dp // Original elevation

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 15.dp, end = 15.dp), // Original padding
        onClick = { onClick() },
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer // Visible card in dark mode
        ),
        shape = RoundedCornerShape(15.dp), // Original radius
        elevation = CardDefaults.cardElevation(defaultElevation = elevationValue)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 12.dp, start = 8.dp, end = 8.dp), // Original padding
                verticalAlignment = Alignment.Top
            ) {
                Spacer(modifier = Modifier.width(6.dp)) // Original spacer
                val priority: Int = if (task.priority.isNotEmpty()) {
                    task.priority.toInt()
                } else {
                    4
                }

                CircularCheckbox(
                    checked = isChecked,
                    priority = task.priority,
                    onCheckedChange = { checked ->
                        if (checked) {
                            // Start the animation immediately
                            isChecked = checked

                            coroutineScope.launch {
                                // Wait for animation to complete
                                delay(350)

                                // Show undo toast and complete the task immediately
                                undoToastManager.showTaskCompletedToast(
                                    taskName = task.title,
                                    onComplete = {
                                        // This executes immediately - complete the task
                                        viewModel.completeTask(task.id)
                                    },
                                    onRestore = {
                                        // This executes if user taps undo
                                        isChecked = false // Reset checkbox state
                                        viewModel.restoreTask(task.id) // Your existing restore function
                                    }
                                )
                            }
                        } else {
                            // Handle unchecking if needed
                            isChecked = checked
                        }
                    }
                )

                Spacer(modifier = Modifier.width(8.dp)) // Original spacer

                Box(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                end = when {
                                    task.address.isNotEmpty() && task.reminderTime != null -> 48.dp // Both icons
                                    task.address.isNotEmpty() || task.reminderTime != null -> 24.dp // One icon
                                    else -> 0.dp // No icons
                                }
                            )
                    ) {
                        // Title and Label Row
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = task.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f, fill = false)
                            )

                            if (task.label.isNotEmpty()) {
                                Spacer(modifier = Modifier.width(8.dp))
                                ModernLabel(
                                    text = task.label,
                                    modifier = Modifier.widthIn(max = 120.dp) // Original width
                                )
                            }
                        }

                        if (task.description.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp)) // Original spacing
                            Text(
                                modifier = Modifier.padding(start = 3.dp),
                                text = task.description,
                                maxLines = 1, // Original single line
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant // Subtle secondary text
                            )

                            Spacer(modifier = Modifier.height(4.dp)) // Original spacing
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (task.deadline.isNotEmpty()) {
                                DeadlineItem(task, currentRoute, today)
                            }

                            Spacer(modifier = Modifier.weight(1f)) // Original spacer
                        }
                    }

                    // Icons in the bottom-right corner
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomEnd),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Reminder indicator - show first (leftmost)
                        if (task.reminderTime != null) {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = stringResource(R.string.task_has_reminder),
                                modifier = Modifier.size(16.dp), // Original size
                                tint = if (reminderExpired) colorResource(id = R.color.orange)
                                else MaterialTheme.colorScheme.primary // Blue for future reminders
                            )

                            // Add spacing if there's also a location icon
                            if (task.address.isNotEmpty()) {
                                Spacer(modifier = Modifier.width(6.dp)) // Original spacing
                            }
                        }

                        // Location indicator - show second (rightmost)
                        if (task.address.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = stringResource(R.string.task_has_address),
                                modifier = Modifier
                                    .size(16.dp), // Original size
                                tint = MaterialTheme.colorScheme.onSurface, // Theme-aware color
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ModernLabel(
    text: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(
                color = LocalDynamicColors.current.niceColor.copy(alpha = 0.08f), // Much more subtle background like original
                shape = RoundedCornerShape(6.dp)
            )
            .padding(horizontal = 6.dp, vertical = 2.dp), // Original padding
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = LocalDynamicColors.current.accentText, // Accent color text
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            lineHeight = 12.sp, // keeps text height close to font size
            overflow = TextOverflow.Ellipsis
        )
    }
}


private enum class DateStatus { UNKNOWN, TODAY, YESTERDAY, PAST, TOMORROW, FUTURE }

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun DeadlineItem(task: Task, currentRoute: String, today: LocalDate) {
    val currentYear = today.year

    val yesterday = today.minusDays(1)
    val tomorrow = today.plusDays(1)

    // A legacy display value or a damaged row can fail to parse. Never throw during
    // composition: mark the deadline as needing a new date instead.
    val parsedDate = Deadline.parse(task.deadline, currentYear)

    val dateStatus = when {
        parsedDate == null -> DateStatus.UNKNOWN
        parsedDate.isEqual(today) -> DateStatus.TODAY
        parsedDate.isEqual(yesterday) -> DateStatus.YESTERDAY
        parsedDate.isBefore(today) -> DateStatus.PAST
        parsedDate.isEqual(tomorrow) -> DateStatus.TOMORROW
        else -> DateStatus.FUTURE
    }

    val iconColor = when (dateStatus) {
        DateStatus.TODAY -> LocalDynamicColors.current.blueToday
        DateStatus.PAST, DateStatus.YESTERDAY -> LocalDynamicColors.current.redYesterday
        DateStatus.FUTURE, DateStatus.TOMORROW -> LocalDynamicColors.current.greenTomorrow
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    // Build display text
    val dateText = if (parsedDate == null) {
        stringResource(id = R.string.deadline_date_missing)
    } else {
        when (dateStatus) {
            DateStatus.TODAY -> stringResource(R.string.task_date_today)
            DateStatus.YESTERDAY -> stringResource(R.string.task_date_yesterday)
            DateStatus.TOMORROW -> stringResource(R.string.task_date_tomorrow)
            else -> if (parsedDate.year != currentYear) {
                Deadline.withYear(parsedDate) // include year
            } else {
                Deadline.withoutYear(parsedDate) // omit year
            }
        }
    }

    if (currentRoute != "today" || dateStatus != DateStatus.TODAY) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.DateRange,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.padding(end = 2.dp))
            Text(
                text = dateText,
                color = iconColor,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}


@Composable
fun CircularCheckbox(
    checked: Boolean,
    priority: String = "4",
    onCheckedChange: (Boolean) -> Unit,
) {
    val size: Dp = 23.dp // Original size
    val checkedColor: Color = colorResource(id = R.color.nice_color) // Original color
    val checkmarkColor: Color = Color.White // Original color
    var intPriority = 4

    val hapticFeedback = LocalHapticFeedback.current

    if (priority.isNotEmpty()) {
        intPriority = priority.toInt()
    }

    val borderColor: Color = if (intPriority < 4) {
        PriorityUtils.getBorderColor(intPriority)
    } else {
        Color.Gray // Original fallback
    }

    val uncheckedColor = PriorityUtils.getColor(intPriority) // Original logic

    val border: Dp = if (intPriority < 4) {
        2.dp
    } else {
        1.dp // Original border
    }

    // Smooth scale animation for the whole checkbox
    val checkboxScale by animateFloatAsState(
        targetValue = if (checked) 1.05f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "checkbox_scale"
    )

    // Background color transition
    val backgroundProgress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(
            durationMillis = 200,
            easing = FastOutSlowInEasing
        ),
        label = "background_progress"
    )

    // Checkmark animations
    val checkmarkScale by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "checkmark_scale"
    )

    val checkmarkRotation by animateFloatAsState(
        targetValue = if (checked) 0f else -90f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "checkmark_rotation"
    )

    Box(
        modifier = Modifier
            .size(size)
            .scale(checkboxScale)
            .clip(CircleShape)
            .background(
                // Smooth color interpolation - back to original logic
                Color(
                    red = uncheckedColor.red + (borderColor.red - uncheckedColor.red) * backgroundProgress,
                    green = uncheckedColor.green + (borderColor.green - uncheckedColor.green) * backgroundProgress,
                    blue = uncheckedColor.blue + (borderColor.blue - uncheckedColor.blue) * backgroundProgress,
                    alpha = 1f
                )
            )
            .border(border, borderColor, CircleShape)
            .clickable {
                hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                onCheckedChange(!checked)
            },
        contentAlignment = Alignment.Center
    ) {
        // Clean checkmark animation
        if (checkmarkScale > 0f) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = stringResource(R.string.task_checked),
                tint = checkmarkColor,
                modifier = Modifier
                    .size(size * 0.65f)
                    .scale(checkmarkScale)
                    .rotate(checkmarkRotation)
            )
        }
    }
}

/**
 * Shows the platform date picker for as long as this composable is in the composition.
 *
 * The dialog belongs to the composition. A rotation or a hidden screen closes it in
 * [DisposableEffect]'s cleanup, and the next composition opens a fresh one, so two dialogs
 * never stack up. Resetting the "picker is open" state belongs in [onDateSelected] and
 * [onDismiss]; nothing is written while composing.
 */
@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun DatePicker(
    onDateSelected: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    // The callbacks can change while the dialog lives, for example when the edited task id
    // changes. Read the newest one at call time instead of the one captured here.
    val currentOnDateSelected by rememberUpdatedState(onDateSelected)
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    DisposableEffect(context) {
        val today = Calendar.getInstance()
        var disposed = false

        val dialog = DatePickerDialog(
            context,
            { _, selectedYear, selectedMonth, selectedDay ->
                val selectedLocalDate = LocalDate.of(selectedYear, selectedMonth + 1, selectedDay)
                currentOnDateSelected(Deadline.from(selectedLocalDate))
            },
            today.get(Calendar.YEAR),
            today.get(Calendar.MONTH),
            today.get(Calendar.DAY_OF_MONTH),
        ).apply {
            // A cancelled picker must close the caller's state, but the cleanup below also
            // dismisses the window and must not report that as a user cancel.
            setOnCancelListener { if (!disposed) currentOnDismiss() }
            setOnDismissListener { if (!disposed) currentOnDismiss() }
        }
        dialog.show()

        onDispose {
            disposed = true
            dialog.dismiss()
        }
    }
}

fun openAddressInMaps(context: Context, address: String) {
    try {
        val encodedLocation = Uri.encode(address.trim())
        val gmmIntentUri = Uri.parse("geo:0,0?q=$encodedLocation")
        val mapIntent = Intent(Intent.ACTION_VIEW, gmmIntentUri)
        mapIntent.setPackage("com.google.android.apps.maps")

        if (mapIntent.resolveActivity(context.packageManager) != null) {
            context.startActivity(mapIntent)
        } else {
            val fallbackIntent = Intent(Intent.ACTION_VIEW, gmmIntentUri)
            context.startActivity(fallbackIntent)
        }
    } catch (e: Exception) {
        // The exception message repeats the geo: URI, which holds the address.
        Log.e("MapsLaunch", "Failed to open maps: ${e.toRedactedTrace()}")
        Toast.makeText(context, context.getString(R.string.maps_open_failed), Toast.LENGTH_SHORT).show()
    }
}