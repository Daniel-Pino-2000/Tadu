package com.myapp.tadu.view_model

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.myapp.tadu.data.TaskRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Tells the screen whether a future reminder exists. The battery prompt waits for this,
 * so a new user is not asked about battery settings before anything needs reminding.
 */
class ReminderPromptViewModel(
    taskRepository: TaskRepository,
) : ViewModel() {

    val hasUpcomingReminder: StateFlow<Boolean> = taskRepository.getTasksWithReminders()
        .map { tasks -> tasks.any { (it.reminderTime ?: 0L) > System.currentTimeMillis() } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = false,
        )
}

class ReminderPromptViewModelFactory(
    private val taskRepository: TaskRepository,
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ReminderPromptViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return ReminderPromptViewModel(taskRepository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
