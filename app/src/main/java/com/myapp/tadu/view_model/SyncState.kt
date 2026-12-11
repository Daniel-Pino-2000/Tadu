package com.myapp.tadu.view_model

/**
 * Outcome of the last pull from Firestore.
 *
 * The UI uses it to show a progress bar while the pull runs and a retryable
 * message when the pull fails. A failed pull never changes the local rows.
 */
enum class SyncState {
    Idle,
    Syncing,
    Synced,
    Failed,
}
