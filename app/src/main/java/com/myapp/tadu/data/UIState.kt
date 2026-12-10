package com.myapp.tadu.data

data class UiState(
    val showBottomSheet: Boolean = false,
    val taskBeingEdited: Boolean = false,
    val showDatePicker: Boolean = false,
    val taskToUpdate: Task = Task(
        id = 0L,
        title = "",
        description = "",
        date = 0L,
        address = "",
        priority = "",
    ),
    val currentId: Long = 0L
)

