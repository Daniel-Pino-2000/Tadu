package com.myapp.tadu.view_model

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myapp.tadu.data.TaskRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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

    private var syncJob: Job? = null

    /**
     * Starts a pull and returns its job. The start-up caller joins the job before it
     * rebuilds the alarm schedule, so a reminder that only exists in the cloud is in
     * Room on this run. A second call while a pull is running returns the running job,
     * so the start-up trigger and a Retry tap cannot run two pulls at once.
     */
    fun sync(): Job {
        syncJob?.takeIf { it.isActive }?.let { return it }
        _syncState.value = SyncState.Syncing
        val job = viewModelScope.launch(ioDispatcher) {
            val merged = try {
                taskRepository.syncFromCloud()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A failure below the cloud service, for example a Room error, must not
                // reach the UI as a crash. The local rows stay as they were.
                false
            }
            _syncState.value = if (merged) SyncState.Synced else SyncState.Failed
        }
        syncJob = job
        return job
    }

    /**
     * Stops an in-flight pull. The auth session owns the data, so a pull must not keep
     * writing rows after the user signs out and the local table is cleared.
     */
    fun stop() {
        syncJob?.cancel()
        syncJob = null
        _syncState.value = SyncState.Idle
    }
}
