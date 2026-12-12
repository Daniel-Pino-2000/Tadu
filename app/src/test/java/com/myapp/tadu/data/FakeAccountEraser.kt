package com.myapp.tadu.data

import com.myapp.tadu.data.remote.AccountEraser
import com.myapp.tadu.data.remote.Result
import com.myapp.tadu.data.remote.User
import com.myapp.tadu.data.remote.WrongPasswordException

/** In-memory [AccountEraser] that can fail any single step, for JVM tests. */
class FakeAccountEraser : AccountEraser {

    var uid: String? = "user-a"
    var profile: User? = User(
        uid = "user-a",
        firstName = "Ada",
        lastName = "Lovelace",
        email = "ada@example.com",
    )
    val taskIds = mutableListOf("1", "2")

    var wrongPassword = false
    var failReauthentication = false
    var failProfileRead = false
    var failTaskDeletion = false
    var failProfileDeletion = false
    var failAuthDeletion = false

    /** Every step that ran, in order. */
    val calls = mutableListOf<String>()

    fun deleteEverything() {
        taskIds.clear()
        profile = null
        uid = null
    }

    override fun currentUid(): String? = uid

    override suspend fun reauthenticate(password: String): Result<Unit> {
        calls += "reauthenticate"
        return when {
            failReauthentication -> Result.Error(IllegalStateException("network down"))
            wrongPassword -> Result.Error(WrongPasswordException())
            else -> Result.Success(Unit)
        }
    }

    override suspend fun readProfile(uid: String): Result<User?> {
        calls += "readProfile"
        if (failProfileRead) return Result.Error(IllegalStateException("profile read failed"))
        return Result.Success(profile)
    }

    override suspend fun deleteTasks(uid: String): Result<Unit> {
        calls += "deleteTasks"
        if (failTaskDeletion) return Result.Error(IllegalStateException("task delete failed"))
        taskIds.clear()
        return Result.Success(Unit)
    }

    override suspend fun deleteProfile(uid: String): Result<Unit> {
        calls += "deleteProfile"
        if (failProfileDeletion) return Result.Error(IllegalStateException("profile delete failed"))
        profile = null
        return Result.Success(Unit)
    }

    override suspend fun restoreProfile(user: User): Result<Unit> {
        calls += "restoreProfile"
        profile = user
        return Result.Success(Unit)
    }

    override suspend fun deleteAuthUser(): Result<Unit> {
        calls += "deleteAuthUser"
        if (failAuthDeletion) return Result.Error(IllegalStateException("auth delete failed"))
        uid = null
        return Result.Success(Unit)
    }
}
