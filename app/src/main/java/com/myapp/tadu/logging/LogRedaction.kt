package com.myapp.tadu.logging

private const val MAX_CAUSES = 5
private const val MAX_FRAMES = 12

/**
 * The exception types and stack frames of this throwable, without any message.
 *
 * Use it instead of passing the throwable to `Log` when its message can quote user data:
 * a failed `startActivity` repeats the `geo:` address, and Firestore errors can repeat
 * document paths (with the user id) or field values.
 */
fun Throwable.toRedactedTrace(): String =
    generateSequence(this) { it.cause }
        .take(MAX_CAUSES)
        .joinToString("\nCaused by: ") { error ->
            error.javaClass.name + error.stackTrace.take(MAX_FRAMES).joinToString("") { "\n    at $it" }
        }
