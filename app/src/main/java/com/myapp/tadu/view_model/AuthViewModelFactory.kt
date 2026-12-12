package com.myapp.tadu.view_model

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.myapp.tadu.data.TaskRepository
import com.myapp.tadu.data.remote.UserRepository
import com.myapp.tadu.notifications.ReminderScheduler

class AuthViewModelFactory(
    private val taskRepository: TaskRepository,
    private val reminderScheduler: ReminderScheduler,
    private val userRepository: UserRepository,
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(AuthViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return AuthViewModel(
                taskRepository = taskRepository,
                reminderScheduler = reminderScheduler,
                userRepository = userRepository,
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
