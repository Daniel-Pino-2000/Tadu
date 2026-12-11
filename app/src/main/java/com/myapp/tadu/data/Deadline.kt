package com.myapp.tadu.data

import java.time.DateTimeException
import java.time.LocalDate
import java.time.MonthDay
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.util.Locale

/**
 * Reads and writes [Task.deadline].
 *
 * New values are ISO local dates (`2026-11-21`), so they sort and compare without a
 * locale. Older versions stored display text formatted with the device locale, so the
 * parser still reads `MMM d yyyy` and `MMM d` values. Formatting for the screen happens
 * only at the UI edge.
 */
object Deadline {

    const val EMPTY = ""

    private val ISO = DateTimeFormatter.ISO_LOCAL_DATE.withResolverStyle(ResolverStyle.STRICT)

    /** The ISO value for [date]. */
    fun from(date: LocalDate): String = ISO.format(date)

    /**
     * Reads a stored value, using [currentYear] for legacy values that left the year out.
     * Returns null when the value holds no reliable date, so callers can ask the user to
     * pick the deadline again instead of crashing on composition.
     */
    fun parse(stored: String, currentYear: Int): LocalDate? {
        val value = stored.trim()
        if (value.isEmpty()) return null
        parseIso(value)?.let { return it }
        parseLegacyWithYear(value)?.let { return it }
        return parseLegacyWithoutYear(value, currentYear)
    }

    /**
     * Returns the ISO form of [stored], or null when the value cannot be read. An ISO
     * value is returned unchanged, so this is safe to run on every write.
     */
    fun normalize(stored: String, currentYear: Int): String? {
        val value = stored.trim()
        if (value.isEmpty()) return null
        parseIso(value)?.let { return ISO.format(it) }
        return parse(value, currentYear)?.let { ISO.format(it) }
    }

    /** Display text with the year, in the device locale. */
    fun withYear(date: LocalDate): String =
        date.format(DateTimeFormatter.ofPattern("MMM dd yyyy", Locale.getDefault()))

    /** Display text without the year, in the device locale. */
    fun withoutYear(date: LocalDate): String =
        date.format(DateTimeFormatter.ofPattern("MMM dd", Locale.getDefault()))

    private fun parseIso(value: String): LocalDate? = try {
        LocalDate.parse(value, ISO)
    } catch (_: DateTimeParseException) {
        null
    }

    private fun parseLegacyWithYear(value: String): LocalDate? {
        for (locale in legacyLocales()) {
            val formatter = DateTimeFormatter.ofPattern("MMM d uuuu", locale)
                .withResolverStyle(ResolverStyle.STRICT)
            try {
                return LocalDate.parse(value, formatter)
            } catch (_: DateTimeParseException) {
                // Try the next locale.
            }
        }
        return null
    }

    private fun parseLegacyWithoutYear(value: String, currentYear: Int): LocalDate? {
        for (locale in legacyLocales()) {
            val formatter = DateTimeFormatter.ofPattern("MMM d", locale)
                .withResolverStyle(ResolverStyle.STRICT)
            try {
                // A year is required to build a LocalDate. 2000 is a leap year, so a
                // stored "Feb 29" is rejected only when the year has no 29 February.
                return MonthDay.parse(value, formatter).atYear(currentYear)
            } catch (_: DateTimeException) {
                // Try the next locale.
            }
        }
        return null
    }

    /**
     * Older versions formatted with the device locale, so the device locale and English
     * are both valid. English first keeps the result the same on an English device.
     */
    private fun legacyLocales(): List<Locale> {
        val device = Locale.getDefault()
        return if (device.language == Locale.ENGLISH.language && device.country.isEmpty()) {
            listOf(Locale.ENGLISH)
        } else {
            listOf(Locale.ENGLISH, device)
        }
    }
}
