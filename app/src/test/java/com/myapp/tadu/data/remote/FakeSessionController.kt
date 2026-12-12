package com.myapp.tadu.data.remote

/** In-memory [SessionController] that can be told to fail, for JVM tests. */
class FakeSessionController : SessionController {

    var failSignOut = false
    var signedOut = false

    override suspend fun signOut(): Result<Unit> {
        if (failSignOut) return Result.Error(IllegalStateException("sign-out failed"))
        signedOut = true
        return Result.Success(Unit)
    }
}
