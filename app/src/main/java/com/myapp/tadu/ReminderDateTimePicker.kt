package com.myapp.tadu

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myapp.tadu.ui.theme.LocalDynamicColors

import java.text.SimpleDateFormat
import java.util.*


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderDateTimePicker(
    modifier: Modifier = Modifier,
    onReminderSet: (ReminderDateTime) -> Unit,
    onReminderCleared: () -> Unit,
    initialDateTime: ReminderDateTime? = null
) {
    var reminderDateTime by remember {
        mutableStateOf(initialDateTime ?: ReminderDateTime())
    }
    val context = LocalContext.current

    // Date and time formatters
    val locale = LocalConfiguration.current.locales[0]
    val dateFormat = SimpleDateFormat("MMM dd, yyyy", locale)
    val timeFormat = SimpleDateFormat("hh:mm a", locale)
    val calendar = Calendar.getInstance()

    // Initialize calendar with current reminder or current time
    if (reminderDateTime.timestamp > 0) {
        calendar.timeInMillis = reminderDateTime.timestamp
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (reminderDateTime.isSet) {
                LocalDynamicColors.current.niceColor.copy(alpha = 0.06f)
            } else {
                Color.Gray.copy(alpha = 0.03f)
            }
        ),
        shape = RoundedCornerShape(14.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = if (reminderDateTime.isSet) {
            BorderStroke(
                1.dp,
                LocalDynamicColors.current.niceColor.copy(alpha = 0.2f)
            )
        } else null
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.reminder_set_title),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (reminderDateTime.isSet)
                        LocalDynamicColors.current.accentText
                    else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )

                if (reminderDateTime.isSet) {
                    TextButton(
                        onClick = {
                            reminderDateTime = ReminderDateTime()
                            onReminderCleared()
                        }
                    ) {
                        Text(
                            text = stringResource(R.string.reminder_clear),
                            color = LocalDynamicColors.current.accentText,
                            fontSize = 14.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Date Picker Button
            OutlinedCard(
                onClick = {
                    DatePickerDialog(
                        context,
                        { _, year, month, dayOfMonth ->
                            calendar.set(Calendar.YEAR, year)
                            calendar.set(Calendar.MONTH, month)
                            calendar.set(Calendar.DAY_OF_MONTH, dayOfMonth)

                            val selectedDate = dateFormat.format(calendar.time)
                            reminderDateTime = reminderDateTime.copy(
                                date = selectedDate,
                                timestamp = calendar.timeInMillis
                            )

                            // If time is also set, trigger the callback
                            if (reminderDateTime.time.isNotEmpty()) {
                                val updatedDateTime = reminderDateTime.copy(isSet = true)
                                reminderDateTime = updatedDateTime
                                onReminderSet(updatedDateTime)
                            }
                        },
                        calendar.get(Calendar.YEAR),
                        calendar.get(Calendar.MONTH),
                        calendar.get(Calendar.DAY_OF_MONTH)
                    ).apply {
                        // Set minimum date to today
                        datePicker.minDate = System.currentTimeMillis()
                    }.show()
                },
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.outlinedCardColors(
                    containerColor = if (reminderDateTime.date.isNotEmpty())
                        LocalDynamicColors.current.niceColor.copy(alpha = 0.05f)
                    else Color.Transparent
                ),
                border = BorderStroke(
                    1.dp,
                    if (reminderDateTime.date.isNotEmpty())
                        LocalDynamicColors.current.niceColor.copy(alpha = 0.3f)
                    else Color.Gray.copy(alpha = 0.3f)
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.CalendarToday,
                        contentDescription = stringResource(R.string.reminder_date_label),
                        tint = if (reminderDateTime.date.isNotEmpty())
                            LocalDynamicColors.current.accentText
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )

                    Spacer(modifier = Modifier.width(12.dp))

                    Text(
                        text = if (reminderDateTime.date.isNotEmpty())
                            reminderDateTime.date
                        else stringResource(R.string.reminder_select_date),
                        fontSize = 15.sp,
                        color = if (reminderDateTime.date.isNotEmpty())
                            LocalDynamicColors.current.accentText
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Time Picker Button
            OutlinedCard(
                onClick = {
                    TimePickerDialog(
                        context,
                        { _, hourOfDay, minute ->
                            calendar.set(Calendar.HOUR_OF_DAY, hourOfDay)
                            calendar.set(Calendar.MINUTE, minute)
                            calendar.set(Calendar.SECOND, 0)
                            calendar.set(Calendar.MILLISECOND, 0)

                            val selectedTime = timeFormat.format(calendar.time)
                            reminderDateTime = reminderDateTime.copy(
                                time = selectedTime,
                                timestamp = calendar.timeInMillis
                            )

                            // If date is also set, trigger the callback
                            if (reminderDateTime.date.isNotEmpty()) {
                                val updatedDateTime = reminderDateTime.copy(isSet = true)
                                reminderDateTime = updatedDateTime
                                onReminderSet(updatedDateTime)
                            }
                        },
                        calendar.get(Calendar.HOUR_OF_DAY),
                        calendar.get(Calendar.MINUTE),
                        false // Use 12-hour format
                    ).show()
                },
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.outlinedCardColors(
                    containerColor = if (reminderDateTime.time.isNotEmpty())
                        LocalDynamicColors.current.niceColor.copy(alpha = 0.05f)
                    else Color.Transparent
                ),
                border = BorderStroke(
                    1.dp,
                    if (reminderDateTime.time.isNotEmpty())
                        LocalDynamicColors.current.niceColor.copy(alpha = 0.3f)
                    else Color.Gray.copy(alpha = 0.3f)
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.AccessTime,
                        contentDescription = stringResource(R.string.reminder_time_label),
                        tint = if (reminderDateTime.time.isNotEmpty())
                            LocalDynamicColors.current.accentText
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )

                    Spacer(modifier = Modifier.width(12.dp))

                    Text(
                        text = if (reminderDateTime.time.isNotEmpty())
                            reminderDateTime.time
                        else stringResource(R.string.reminder_select_time),
                        fontSize = 15.sp,
                        color = if (reminderDateTime.time.isNotEmpty())
                            LocalDynamicColors.current.accentText
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Show confirmation message when both date and time are set
            if (reminderDateTime.isSet) {
                Spacer(modifier = Modifier.height(16.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = LocalDynamicColors.current.niceColor.copy(alpha = 0.1f)
                    ),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "✓",
                            color = LocalDynamicColors.current.accentText,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(modifier = Modifier.width(8.dp))

                        Text(
                            text = stringResource(
                                R.string.reminder_set_for,
                                reminderDateTime.date,
                                reminderDateTime.time
                            ),
                            fontSize = 13.sp,
                            color = LocalDynamicColors.current.accentText,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Helper text
            if (!reminderDateTime.isSet) {
                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = stringResource(R.string.reminder_select_both),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

// Extension function to get timestamp from ReminderDateTime
fun ReminderDateTime.getTimestampOrNull(): Long? {
    return if (isSet && timestamp > 0) timestamp else null
}

// Extension function to create ReminderDateTime from timestamp
fun Long.toReminderDateTime(): ReminderDateTime {
    val calendar = Calendar.getInstance().apply { timeInMillis = this@toReminderDateTime }
    val dateFormat = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
    val timeFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())

    return ReminderDateTime(
        date = dateFormat.format(calendar.time),
        time = timeFormat.format(calendar.time),
        timestamp = this,
        isSet = true
    )
}