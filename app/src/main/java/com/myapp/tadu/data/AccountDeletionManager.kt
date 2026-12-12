package com.myapp.tadu.data

import com.myapp.tadu.data.remote.AccountEraser
import com.myapp.tadu.data.remote.Result
import com.myapp.tadu.data.remote.WrongPasswordException

/** Which step stopped an account deletion. */
enum class DeleteAccountError {
    /** The user asked from a screen without a session, which the app does not expect. */
    NOT_SIGNED_IN,

    /** The password box was empty, so no request was sent. */
    EMPTY_PASSWORD,

    /** The password did not match. Nothing was deleted. */
    WRONG_PASSWORD,

    /** The password could not be checked, usually because the network is down. */
    REAUTHENTICATION_FAILED,

    /** The profile could not be read, so the deletion did not start. */
    PROFILE_UNREADABLE,

    /** The task documents could not all be deleted. The account is still active. */
    TASKS,

    /** The profile could not be deleted. The account is still active. */
    PROFILE,

    /** The account could not be deleted. The profile was written back. */
    AUTH,
}

/** What happened when the user asked to delete the account. */
sealed interface DeleteAccountOutcome {
    /** Every remote step ran, so the local rows can be cleared. */
    data object Deleted : DeleteAccountOutcome

    /** The account still exists, or part of its data does. [cause] is for the logs. */
    data class Failed(val error: DeleteAccountError, val cause: Throwable? = null) : DeleteAccountOutcome
}

/**
 * Deletes the signed-in account without leaving it half-deleted.
 *
 * The data goes first: after `user.delete()` the security rules deny writes to
 * `users/{uid}`, so the profile could never be removed afterwards. That order means a
 * late failure can leave an account with no data, so this class protects the two ways
 * out:
 *
 * - It reads the profile before it deletes anything. If the final step fails, the
 *   profile is written back, so the user can still sign in and try the deletion again.
 * - It reports the step that stopped, so the dialog can say what happened.
 *
 * A failed step changes nothing that comes after it, so running the whole deletion
 * again is the retry: every delete is idempotent.
 */
class AccountDeletionManager(private val eraser: AccountEraser) {

    suspend fun deleteAccount(password: String): DeleteAccountOutcome {
        if (password.isBlank()) return DeleteAccountOutcome.Failed(DeleteAccountError.EMPTY_PASSWORD)

        val uid = eraser.currentUid()
            ?: return DeleteAccountOutcome.Failed(DeleteAccountError.NOT_SIGNED_IN)

        // Firebase asks for the password again before it deletes an account.
        val auth = eraser.reauthenticate(password)
        if (auth is Result.Error) {
            val error = if (auth.exception is WrongPasswordException) {
                DeleteAccountError.WRONG_PASSWORD
            } else {
                DeleteAccountError.REAUTHENTICATION_FAILED
            }
            return DeleteAccountOutcome.Failed(error, auth.exception)
        }

        // Keep the only copy that can be written back if the last step fails. Without it
        // a failed `user.delete()` would leave an account that can no longer sign in.
        val profile = when (val read = eraser.readProfile(uid)) {
            is Result.Success -> read.data
            is Result.Error -> return DeleteAccountOutcome.Failed(
                DeleteAccountError.PROFILE_UNREADABLE,
                read.exception,
            )
        }

        val tasks = eraser.deleteTasks(uid)
        if (tasks is Result.Error) {
            return DeleteAccountOutcome.Failed(DeleteAccountError.TASKS, tasks.exception)
        }

        val deletedProfile = eraser.deleteProfile(uid)
        if (deletedProfile is Result.Error) {
            return DeleteAccountOutcome.Failed(DeleteAccountError.PROFILE, deletedProfile.exception)
        }

        val account = eraser.deleteAuthUser()
        if (account is Result.Error) {
            // The account still exists, so put its profile back. The tasks are gone, but
            // the user can sign in, keep working, and run the deletion again.
            if (profile != null) eraser.restoreProfile(profile)
            return DeleteAccountOutcome.Failed(DeleteAccountError.AUTH, account.exception)
        }

        return DeleteAccountOutcome.Deleted
    }
}
