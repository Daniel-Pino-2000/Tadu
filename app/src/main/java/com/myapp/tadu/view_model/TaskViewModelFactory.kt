package com.myapp.tadu.view_model

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.myapp.tadu.data.TaskRepository
import com.myapp.tadu.notifications.ReminderScheduler
import com.myapp.tadu.time.CurrentDate

class TaskViewModelFactory(
    private val taskRepository: TaskRepository,
    private val reminderScheduler: ReminderScheduler,
    private val currentDate: CurrentDate,
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(TaskViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return TaskViewModel(taskRepository, reminderScheduler, currentDate) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
