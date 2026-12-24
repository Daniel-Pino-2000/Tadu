package com.myapp.tadu.view_model

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myapp.tadu.Graph
import com.myapp.tadu.data.Task
import com.myapp.tadu.data.TaskRepository
import com.myapp.tadu.data.UiState
import com.myapp.tadu.notifications.ReminderScheduler
import com.myapp.tadu.time.CurrentDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate

class TaskViewModel(
    private val taskRepository: TaskRepository = Graph.taskRepository,
    private val reminderScheduler: ReminderScheduler,
    currentDate: CurrentDate,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    /**
     * The current date. It stops with the last visible screen and reads the clock again when
     * a screen returns, so the app never shows yesterday as today.
     */
    val today: StateFlow<LocalDate> = currentDate.dates
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), currentDate.today())

    /** The current time, for reminders. It ticks every minute, only while a screen reads it. */
    val now: StateFlow<Instant> = currentDate.minutes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), currentDate.now())

    var taskHasBeenChanged by mutableStateOf(false)
    var taskTitleState by mutableStateOf("")
    var taskDescriptionState by mutableStateOf("")
    var taskDateState by mutableLongStateOf(System.currentTimeMillis())
    var taskAddressState by mutableStateOf("")
    var taskPriority by mutableStateOf("")
    var taskDeadline by mutableStateOf("")
    var taskLabel by mutableStateOf("")
    var taskReminderTime: Long? by mutableStateOf(0L)
    var taskReminderText: String? by mutableStateOf("")

    /** Id of the task the open form was filled from, or null when no form is loaded. */
    var loadedFormId: Long? = null
        private set

    fun onFormLoaded(id: Long) {
        loadedFormId = id
    }

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState

    fun onTaskTitleChanged(newString: String) {
        taskTitleState = newString
        taskHasBeenChanged = true
    }

    fun onTaskDescriptionChanged(newString: String) {
        taskDescriptionState = newString
        taskHasBeenChanged = true
    }

    fun onTaskDateChanged(newDate: Long) {
        taskDateState = newDate
        taskHasBeenChanged = true
    }

    fun onAddressChanged(newString: String) {
        taskAddressState = newString
        taskHasBeenChanged = true
    }

    fun onTaskPriorityChanged(newString: String) {
        taskPriority = newString
        taskHasBeenChanged = true
    }

    fun onTaskDeadlineChanged(newString: String) {
        taskDeadline = newString
        taskHasBeenChanged = true
    }

    fun onTaskLabelsChanged(newLabel: String) {
        taskLabel = newLabel
        taskHasBeenChanged = true
    }

    fun onTaskReminderTimeChanged(newReminder: Long?) {
        taskReminderTime = newReminder
        taskHasBeenChanged = true
    }

    fun onTaskReminderTextChanged(newReminderText: String?) {
        taskReminderText = newReminderText
        taskHasBeenChanged = true
    }

    fun resetFormFields() {
        taskTitleState = ""
        taskDescriptionState = ""
        taskDateState = System.currentTimeMillis()
        taskAddressState = ""
        taskPriority = ""
        taskDeadline = ""
        taskLabel = ""
        taskReminderTime = null
        taskReminderText = null
        taskHasBeenChanged = false
        loadedFormId = null
    }

    fun resetUiState() {
        _uiState.value = UiState()
    }

    fun populateFieldsWithTask(task: Task) {
        taskTitleState = task.title
        taskDescriptionState = task.description
        taskAddressState = task.address
        taskDeadline = task.deadline
        taskPriority = task.priority
        taskLabel = task.label
        taskReminderTime = task.reminderTime
        taskReminderText = task.reminderText
        taskHasBeenChanged = false
    }

    val getAllTasks: Flow<List<Task>> = taskRepository.getTasks()
    val getPendingTasks: Flow<List<Task>> = taskRepository.getPendingTasks()
    val getTasksWithReminders: Flow<List<Task>> = taskRepository.getTasksWithReminders()
    val getCompletedTasks: Flow<List<Task>> = taskRepository.getCompletedTasks()
    val getDeletedTasks: Flow<List<Task>> = taskRepository.getDeletedTasks()
    val getFinishedTasks: Flow<List<Task>> = taskRepository.getFinishedTasks()
    val getAllLabels: Flow<List<String>> = taskRepository.getAllLabels()

    fun addTask(task: Task) {
        viewModelScope.launch(ioDispatcher) {
            // The repository assigns the id, so schedule from the returned instance:
            // the alarm's request code and the notification payload both use it.
            val savedTask = taskRepository.addTask(task)
            val reminderTime = savedTask.reminderTime
            if (reminderTime != null && reminderTime > System.currentTimeMillis()) {
                reminderScheduler.schedule(savedTask)
            }
        }
        resetFormFields()
        resetUiState()
    }


    fun getTaskById(id: Long): Flow<Task?> {
        return taskRepository.getTaskById(id)
    }

    fun updateTask(updatedTask: Task) {
        viewModelScope.launch(ioDispatcher) {
            // Get the existing task (with old reminder info)
            val oldTask = taskRepository.getTaskById(updatedTask.id).firstOrNull()

            if (oldTask != null) {
                reminderScheduler.cancel(oldTask) // Cancel using original PendingIntent
            }

            taskRepository.updateATask(updatedTask)

            // Schedule new reminder
            if (updatedTask.reminderTime != null && updatedTask.reminderTime!! > System.currentTimeMillis()) {
                reminderScheduler.schedule(updatedTask)
            }
        }
        resetFormFields()
        resetUiState()
    }



    fun permanentlyDeleteTask(task: Task) {
        viewModelScope.launch(ioDispatcher) {
            if (task.reminderTime != null) {
                reminderScheduler.cancel(task)
            }
            taskRepository.deleteATask(task)
        }
    }

    fun deleteTask(taskId: Long) {
        viewModelScope.launch(ioDispatcher) {
            val task = taskRepository.getTaskById(taskId).firstOrNull()
            if (task?.reminderTime != null) {
                reminderScheduler.cancel(task)
            }
            taskRepository.softDeleteTask(taskId)
        }
    }


    fun completeTask(taskId: Long) {
        viewModelScope.launch(ioDispatcher) {
            val task = taskRepository.getTaskById(taskId).firstOrNull()

            if (task?.reminderTime != null) {
                reminderScheduler.cancel(task)
            }
            taskRepository.markTaskCompleted(taskId)
        }
    }

    fun restoreTask(taskId: Long) {
        viewModelScope.launch(ioDispatcher) {
            val task = taskRepository.getTaskById(taskId).firstOrNull()

            if (task?.reminderTime != null) {
                reminderScheduler.schedule(task)
            }

            taskRepository.restoreTask(taskId)
        }
        resetFormFields()
    }

    fun getTasksByLabel(label: String): Flow<List<Task>> {
        return taskRepository.getTasksByLabel(label)
    }



    fun setShowBottomSheet(show: Boolean) {
        if (!show) loadedFormId = null
        _uiState.value = _uiState.value.copy(showBottomSheet = show)
    }

    fun setTaskBeingEdited(editing: Boolean) {
        _uiState.value = _uiState.value.copy(taskBeingEdited = editing)
    }

    fun setShowDatePicker(show: Boolean) {
        _uiState.value = _uiState.value.copy(showDatePicker = show)
    }

    fun setTaskToUpdate(task: Task) {
        _uiState.value = _uiState.value.copy(taskToUpdate = task)
    }

    fun setId(id: Long) {
        _uiState.value = _uiState.value.copy(currentId = id)
    }
}