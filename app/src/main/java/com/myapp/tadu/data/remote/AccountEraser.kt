package com.myapp.tadu.data.remote

/**
 * The remote steps of an account deletion.
 *
 * Each step is separate and reports its own failure, so a caller can put the account
 * back together when a later step fails. The interface is faked in JVM tests.
 */
interface AccountEraser {

    /** Uid of the signed-in account, or `null` when there is no session. */
    fun currentUid(): String?

    /** Checks the password again, which Firebase requires before a destructive change. */
    suspend fun reauthenticate(password: String): Result<Unit>

    /** Reads `users/{uid}`. A missing document is `Success(null)`, not an error. */
    suspend fun readProfile(uid: String): Result<User?>

    /** Deletes every task document under `users/{uid}/tasks`. */
    suspend fun deleteTasks(uid: String): Result<Unit>

    /** Deletes the `users/{uid}` document. */
    suspend fun deleteProfile(uid: String): Result<Unit>

    /** Writes the profile back after a failed deletion. */
    suspend fun restoreProfile(user: User): Result<Unit>

    /** Deletes the Firebase Auth user. It must be the last step. */
    suspend fun deleteAuthUser(): Result<Unit>
}

/**
 * The password did not match. Nothing was deleted, so the user can try again.
 *
 * It is its own type because the caller must not show a network error for a wrong
 * password, and the Firebase exception does not cross the repository boundary.
 */
class WrongPasswordException(cause: Throwable? = null) : Exception(cause)
