package com.myapp.tadu.logging

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogRedactionTest {

    @Test
    fun redactedTraceKeepsTypesAndFramesButNoMessages() {
        val cause = IllegalStateException("users/abc123/tasks/7")
        val error = RuntimeException("No Activity found to handle geo:0,0?q=12 Main Street", cause)

        val trace = error.toRedactedTrace()

        assertTrue(trace.startsWith(RuntimeException::class.java.name))
        assertTrue(trace.contains("Caused by: ${IllegalStateException::class.java.name}"))
        assertTrue(trace.contains("\n    at ${javaClass.name}"))
        assertFalse(trace.contains("Main Street"))
        assertFalse(trace.contains("abc123"))
    }

    /** Unit tests run in the module directory, so the sources can be read directly. */
    @Test
    fun noLogCallReferencesTaskContentOrEmail() {
        val calls = File("src/main/java").walk()
            .filter { it.extension == "kt" }
            .flatMap { file -> logCalls(file.readText()).map { file.name to it } }
            .toList()
        assertTrue("No log calls found, so nothing was checked", calls.isNotEmpty())

        val offenders = calls.filter { (_, call) -> FORBIDDEN.containsMatchIn(codeOf(call)) }

        assertEquals(emptyList<Pair<String, String>>(), offenders)
    }

    /** Each `Log.x(...)` call, up to its matching parenthesis. */
    private fun logCalls(source: String): Sequence<String> =
        Regex("""\bLog\.(v|d|i|w|e|wtf)\(""").findAll(source).map { match ->
            var depth = 1
            var end = match.range.last + 1
            while (end < source.length && depth > 0) {
                if (source[end] == '(') depth++
                if (source[end] == ')') depth--
                end++
            }
            source.substring(match.range.first, end)
        }

    /** The call with the plain text of its string literals removed, keeping what they interpolate. */
    private fun codeOf(call: String): String =
        Regex(""""(?:\\.|[^"\\])*"""").replace(call) { literal ->
            Regex("""\$\{[^}]*}|\$\w+""").findAll(literal.value).joinToString(" ") { it.value }
        }

    private companion object {
        val FORBIDDEN = Regex(
            """(?i)title|description|\blabel|address|email|reminderText|\btask\b(?!\??\.id\b)""",
        )
    }
}
