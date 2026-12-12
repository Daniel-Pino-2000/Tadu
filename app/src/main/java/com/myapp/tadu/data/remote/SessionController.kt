package com.myapp.tadu.data.remote

/**
 * Ends the signed-in session.
 *
 * [UserRepository] implements this with Firebase Auth. The interface exists so the
 * sign-out sequence can be unit tested without the Android framework.
 */
interface SessionController {
    /**
     * Ends the session, or returns [Result.Error] and keeps the user signed in.
     * Implementations must not throw.
     */
    suspend fun signOut(): Result<Unit>
}
