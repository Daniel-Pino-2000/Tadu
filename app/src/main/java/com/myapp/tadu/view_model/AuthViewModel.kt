package com.myapp.tadu.view_model

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myapp.tadu.data.AccountDeletionManager
import com.myapp.tadu.data.DeleteAccountError
import com.myapp.tadu.data.DeleteAccountOutcome
import com.myapp.tadu.data.TaskRepository
import com.myapp.tadu.data.SignOutManager
import com.myapp.tadu.data.SignOutOutcome
import com.myapp.tadu.data.remote.Result
import com.myapp.tadu.data.remote.User
import com.myapp.tadu.data.remote.UserRepository
import com.myapp.tadu.notifications.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AuthViewModel(
    private val taskRepository: TaskRepository,
    private val reminderScheduler: ReminderScheduler,
    private val userRepository: UserRepository,
    private val accountDeletionManager: AccountDeletionManager = AccountDeletionManager(userRepository),
    private val signOutManager: SignOutManager = SignOutManager(
        taskRepository = taskRepository,
        session = userRepository,
        reminderScheduler = reminderScheduler,
    ),
) : ViewModel() {

    /**
     * True while a session exists. MainActivity reads this instead of Firebase Auth, and
     * the repository's listener keeps it current after a sign-in or sign-out.
     */
    val signedIn: StateFlow<Boolean> = userRepository.signedIn.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = userRepository.currentUserId != null,
    )

    // ---------- AUTH ----------
    private val _authResult = MutableStateFlow<Result<User>?>(null)
    val authResult: StateFlow<Result<User>?> = _authResult

    private val _passwordResetResult = MutableStateFlow<Result<Unit>?>(null)
    val passwordResetResult: StateFlow<Result<Unit>?> = _passwordResetResult

    // ---------- CURRENT USER ----------
    private val _currentUser = MutableStateFlow<User?>(null)
    val currentUser: StateFlow<User?> = _currentUser

    /**
     * The signed-in account's email. The settings header reads this state instead of
     * calling the repository, so it updates when the account changes.
     */
    val email: StateFlow<String?> = userRepository.signedIn
        .map { signedIn -> if (signedIn) userRepository.currentUserEmail else null }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = userRepository.currentUserEmail,
        )

    // ---------- DELETE ACCOUNT ----------
    private val _accountDeleted = MutableStateFlow(false)
    val accountDeleted: StateFlow<Boolean> = _accountDeleted

    private val _deleteAccountLoading = MutableStateFlow(false)
    val deleteAccountLoading: StateFlow<Boolean> = _deleteAccountLoading

    private val _deleteAccountError = MutableStateFlow<DeleteAccountError?>(null)
    val deleteAccountError: StateFlow<DeleteAccountError?> = _deleteAccountError

    /**
     * Sign up a new user
     */
    fun signUp(email: String, password: String, firstName: String, lastName: String) {
        viewModelScope.launch {
            try {
                _authResult.value = userRepository.signUp(email, password, firstName, lastName)
            } catch (e: Exception) {
                _authResult.value = Result.Error(e)
            }
        }
    }

    /**
     * Log in an existing user
     */
    fun login(email: String, password: String) {
        viewModelScope.launch {
            try {
                _authResult.value = userRepository.login(email, password)
            } catch (e: Exception) {
                _authResult.value = Result.Error(e)
            }
        }
    }

    /**
     * Send password reset email
     */
    fun sendPasswordResetEmail(email: String) {
        viewModelScope.launch {
            try {
                _passwordResetResult.value = userRepository.sendPasswordResetEmail(email)
            } catch (e: Exception) {
                _passwordResetResult.value = Result.Error(e)
            }
        }
    }

    /**
     * Clear password reset result
     */
    fun clearPasswordResetResult() {
        _passwordResetResult.value = null
    }

    // ---------- LOGOUT ----------
    private val _logoutLoading = MutableStateFlow(false)
    val logoutLoading: StateFlow<Boolean> = _logoutLoading

    private val _logoutError = MutableStateFlow<LogoutError?>(null)
    val logoutError: StateFlow<LogoutError?> = _logoutError

    private val _loggedOut = MutableStateFlow(false)
    val loggedOut: StateFlow<Boolean> = _loggedOut

    /**
     * Logout the current user.
     *
     * The sequence lives in [SignOutManager]: local tasks are pushed to the cloud first,
     * and the local rows are erased only after every write and the sign-out succeeded.
     * A failure leaves the user signed in with their data and reports an error.
     */
    fun logout() {
        // A second tap on a slow logout must not start a second sequence.
        if (_logoutLoading.value) return
        _logoutLoading.value = true
        _logoutError.value = null

        viewModelScope.launch(Dispatchers.IO) {
            val outcome = signOutManager.signOut()

            when (outcome) {
                is SignOutOutcome.SignedOut -> {
                    // Clear previous auth result
                    _authResult.value = null
                    _logoutLoading.value = false
                    _loggedOut.value = true
                }
                is SignOutOutcome.TasksNotSynced -> {
                    _logoutLoading.value = false
                    _logoutError.value = LogoutError.TASKS_NOT_SYNCED
                }
                is SignOutOutcome.SignOutFailed -> {
                    _logoutLoading.value = false
                    _logoutError.value = LogoutError.SIGN_OUT_FAILED
                }
            }
        }
    }

    /** Clear the error shown in the logout dialog. */
    fun clearLogoutError() {
        _logoutError.value = null
    }

    /** Clear the flag that asks the UI to leave the screen after a logout. */
    fun clearLoggedOut() {
        _loggedOut.value = false
    }

    /**
     * Load current user data
     */
    fun loadCurrentUser() {
        viewModelScope.launch {
            val result = userRepository.getCurrentUser()
            when (result) {
                is Result.Success -> {
                    _currentUser.value = result.data
                }
                is Result.Error -> {
                    _currentUser.value = null
                }
            }
        }
    }

    /**
     * Clear authentication result
     */
    fun clearAuthResult() {
        _authResult.value = null
    }

    /**
     * Delete the user's account with password confirmation.
     *
     * The sequence lives in [AccountDeletionManager]: the remote data goes first, and the
     * profile is written back if the last step fails, so the account never stays
     * half-deleted. Local rows are cleared only after the whole deletion succeeded.
     */
    fun deleteUserAccount(password: String) {
        viewModelScope.launch {
            _deleteAccountLoading.value = true
            _deleteAccountError.value = null

            when (val outcome = accountDeletionManager.deleteAccount(password)) {
                is DeleteAccountOutcome.Deleted -> {
                    // Cancel all reminders before clearing tasks.
                    val tasksWithReminders = taskRepository.getTasksWithReminders().firstOrNull() ?: emptyList()
                    tasksWithReminders.forEach { task ->
                        reminderScheduler.cancel(task)
                    }

                    // Clear local data first.
                    taskRepository.clearLocalTasks()

                    // The auth user is gone, so start from a clean state.
                    _authResult.value = null
                    _accountDeleted.value = true
                }

                is DeleteAccountOutcome.Failed -> {
                    _deleteAccountError.value = outcome.error
                }
            }

            _deleteAccountLoading.value = false
        }
    }

    /**
     * Clear delete account error
     */
    fun clearDeleteAccountError() {
        _deleteAccountError.value = null
    }

    /**
     * Clear account deleted flag
     */
    fun clearAccountDeleted() {
        _accountDeleted.value = false
    }
}
/** Why a logout request stopped before the local data was cleared. */
enum class LogoutError { TASKS_NOT_SYNCED, SIGN_OUT_FAILED }
