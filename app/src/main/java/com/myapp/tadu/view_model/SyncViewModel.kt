package com.myapp.tadu.view_model

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myapp.tadu.data.TaskRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Owns the cloud pull that runs when the app starts, and exposes its state to the UI.
 *
 * The pull stays out of the composables so a failed read is shown as a state instead
 * of being dropped, and so the repository keeps its place behind the ViewModel.
 */
class SyncViewModel(
    private val taskRepository: TaskRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val _syncState = MutableStateFlow(SyncState.Idle)
    val syncState: StateFlow<SyncState> = _syncState

    /**
     * Pulls the cloud copy into Room. A second call while a pull is running is ignored,
     * so the start-up trigger and a Retry tap cannot run two pulls at once.
     */
    fun sync() {
        if (_syncState.value == SyncState.Syncing) return
        _syncState.value = SyncState.Syncing
        viewModelScope.launch(ioDispatcher) {
            val merged = taskRepository.syncFromCloud()
            _syncState.value = if (merged) SyncState.Synced else SyncState.Failed
        }
    }
}
