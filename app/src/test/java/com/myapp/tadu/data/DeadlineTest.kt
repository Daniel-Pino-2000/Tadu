package com.myapp.tadu.data

import java.time.LocalDate
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeadlineTest {

    private val originalLocale: Locale = Locale.getDefault()

    @After
    fun restoreLocale() {
        Locale.setDefault(originalLocale)
    }

    @Test
    fun `an iso value round trips under any locale`() {
        val date = LocalDate.of(2026, 11, 21)

        for (locale in listOf(Locale.US, Locale.FRANCE)) {
            Locale.setDefault(locale)

            val stored = Deadline.from(date)

            assertEquals("2026-11-21", stored)
            assertEquals(date, Deadline.parse(stored, 2026))
            assertEquals(stored, Deadline.normalize(stored, 2026))
        }
    }

    @Test
    fun `legacy english values written by the old formatter are read`() {
        assertEquals(LocalDate.of(2026, 11, 21), Deadline.parse("Nov 21 2026", 2026))
        assertEquals(LocalDate.of(2026, 1, 5), Deadline.parse("Jan 05 2026", 2026))
    }

    @Test
    fun `a legacy value written on a french device is read`() {
        Locale.setDefault(Locale.FRANCE)

        assertEquals(LocalDate.of(2026, 11, 21), Deadline.parse("nov. 21 2026", 2026))
    }

    @Test
    fun `a legacy value without a year uses the current year`() {
        assertEquals(LocalDate.of(2026, 11, 21), Deadline.parse("Nov 21", 2026))
        assertEquals(LocalDate.of(2026, 1, 5), Deadline.parse("Jan 05", 2026))
    }

    @Test
    fun `malformed values are rejected instead of throwing`() {
        assertNull(Deadline.parse("", 2026))
        assertNull(Deadline.parse("   ", 2026))
        assertNull(Deadline.parse("Tue Dec 10 01:06:11 UTC 2019", 2026))
        assertNull(Deadline.parse("not a date", 2026))
        assertNull(Deadline.parse("Nov 31 2026", 2026))
        assertNull(Deadline.normalize("garbage", 2026))
    }

    @Test
    fun `normalize converts legacy text to iso and keeps iso values`() {
        assertEquals("2026-11-21", Deadline.normalize("Nov 21 2026", 2026))
        assertEquals("2026-01-05", Deadline.normalize("Jan 05", 2026))
        assertEquals("2026-11-21", Deadline.normalize("2026-11-21", 2026))
    }

    @Test
    fun `a task without a deadline keeps an empty value`() {
        assertEquals("", Task().deadline)
    }

    @Test
    fun `display text follows the device locale`() {
        val date = LocalDate.of(2026, 11, 21)

        Locale.setDefault(Locale.US)
        assertEquals("Nov 21 2026", Deadline.withYear(date))
        assertEquals("Nov 21", Deadline.withoutYear(date))

        Locale.setDefault(Locale.FRANCE)
        assertEquals("nov. 21 2026", Deadline.withYear(date))
    }
}
