package com.myapp.tadu.data.remote

import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class UserRepository(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) : SessionController, AccountEraser {

    private companion object {
        /** Firestore allows at most 500 writes in one batch. */
        const val FIRESTORE_BATCH_SIZE = 500
    }

    // Sign up a new user and save to Firestore
    suspend fun signUp(email: String, password: String, firstName: String, lastName: String): Result<User> {
        return try {
            // Create user in Firebase Auth
            auth.createUserWithEmailAndPassword(email, password).await()

            // Get UID from the created Firebase user
            val firebaseUser = auth.currentUser
                ?: return Result.Error(Exception("User creation failed"))

            // Create User object including UID
            val user = User(
                uid = firebaseUser.uid,
                email = email,
                firstName = firstName,
                lastName = lastName
            )

            // Save user to Firestore using UID as document ID. If this fails, delete the
            // auth user: login() needs the profile document, so keeping the account
            // would block both a retry and a sign-in.
            try {
                saveUserToFirestore(user)
            } catch (e: Exception) {
                runCatching { firebaseUser.delete().await() }
                throw e
            }

            Result.Success(user)
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    // Login function
    suspend fun login(email: String, password: String): Result<User> {
        return try {
            auth.signInWithEmailAndPassword(email, password).await()
            val firebaseUser = auth.currentUser
                ?: return Result.Error(Exception("Login failed"))

            // The session is enough to use the app. The profile only adds the name, so a
            // failed or missing read must not undo a successful sign-in.
            val user = signedInUser(
                uid = firebaseUser.uid,
                email = firebaseUser.email,
            ) {
                firestore.collection("users")
                    .document(firebaseUser.uid)
                    .get()
                    .await()
                    .toObject(User::class.java)
            }

            Result.Success(user)
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    // Logout
    /**
     * Ends the local session.
     *
     * Local rows must be flushed to Firestore before this call: once the user is gone,
     * the cloud service has no document to write to.
     */
    override suspend fun signOut(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            auth.signOut()
            // The SDK clears the session at once. Check it, so a silent failure is not
            // reported as success and the caller does not erase the local rows.
            if (auth.currentUser != null) {
                Result.Error(IllegalStateException("Sign-out did not end the session"))
            } else {
                Result.Success(Unit)
            }
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    // Current user ID for other repos (like TaskRepository)
    val currentUserId: String?
        get() = auth.currentUser?.uid

    // Current user email
    val currentUserEmail: String?
        get() = auth.currentUser?.email

    /**
     * Emits true while a Firebase session exists. The UI observes this instead of the
     * FirebaseAuth object, so Compose code never touches the auth SDK.
     */
    val signedIn: Flow<Boolean> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser != null)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.distinctUntilChanged()

    /**
     * Get current user data from Firestore
     */
    suspend fun getCurrentUser(): Result<User> {
        return withContext(Dispatchers.IO) {
            try {
                val firebaseUser = auth.currentUser
                    ?: return@withContext Result.Error(Exception("No authenticated user"))

                val snapshot = firestore.collection("users")
                    .document(firebaseUser.uid)
                    .get()
                    .await()

                val user = snapshot.toObject(User::class.java)
                    ?: return@withContext Result.Error(Exception("User not found in Firestore"))

                Result.Success(user)
            } catch (e: Exception) {
                Result.Error(e)
            }
        }
    }

    // Helper to save user to Firestore
    private suspend fun saveUserToFirestore(user: User) {
        firestore.collection("users")
            .document(user.uid) // Use UID as doc ID, not email
            .set(user)
            .await()
    }

    // Send password reset email
    suspend fun sendPasswordResetEmail(email: String): Result<Unit> {
        return withContext(Dispatchers.IO) {
            try {
                auth.sendPasswordResetEmail(email).await()
                Result.Success(Unit)
            } catch (e: Exception) {
                Result.Error(e)
            }
        }
    }

    // ---------- Account deletion steps ----------
    // AccountDeletionManager runs them in order. Each one reports its own failure, so a
    // failed step does not take the steps after it down with it.

    override fun currentUid(): String? = auth.currentUser?.uid

    override suspend fun reauthenticate(password: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val user = auth.currentUser
                ?: return@withContext Result.Error(IllegalStateException("User not authenticated"))

            val email = user.email
                ?: return@withContext Result.Error(IllegalStateException("User email not found"))

            user.reauthenticate(EmailAuthProvider.getCredential(email, password)).await()
            Result.Success(Unit)
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            // The caller must not report a wrong password as a network error.
            Result.Error(WrongPasswordException(e))
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    override suspend fun readProfile(uid: String): Result<User?> = withContext(Dispatchers.IO) {
        try {
            val snapshot = firestore.collection("users").document(uid).get().await()
            Result.Success(snapshot.toObject(User::class.java))
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    override suspend fun deleteTasks(uid: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val tasksRef = firestore.collection("users")
                .document(uid)
                .collection("tasks")

            tasksRef.get().await().documents.chunked(FIRESTORE_BATCH_SIZE).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { doc -> batch.delete(doc.reference) }
                batch.commit().await()
            }
            Result.Success(Unit)
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    override suspend fun deleteProfile(uid: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            firestore.collection("users").document(uid).delete().await()
            Result.Success(Unit)
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    override suspend fun restoreProfile(user: User): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            saveUserToFirestore(user)
            Result.Success(Unit)
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    override suspend fun deleteAuthUser(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val user = auth.currentUser
                ?: return@withContext Result.Error(IllegalStateException("User not authenticated"))
            user.delete().await()
            Result.Success(Unit)
        } catch (e: Exception) {
            Result.Error(e)
        }
    }
}

/**
 * The user the app shows after a successful sign-in.
 *
 * Firebase Auth already accepted the password, so the account is usable even when the
 * profile document is missing or cannot be read. Returning an error for that case left
 * the user signed in on the login screen with no way forward, because the screen only
 * moves to Home on success. A cancellation is not a read failure and still propagates.
 */
internal suspend fun signedInUser(
    uid: String,
    email: String?,
    readProfile: suspend () -> User?,
): User = try {
    readProfile() ?: User(uid = uid, email = email.orEmpty())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    User(uid = uid, email = email.orEmpty())
}