package com.myapp.tadu.time

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class CurrentDateTest {

    private val changes = MutableSharedFlow<Unit>()
    private var zone = ZoneId.of("UTC")
    private var start = Instant.EPOCH

    /** A device clock that moves with the virtual time of the test. */
    private fun TestScope.currentDate() = CurrentDate(changes) {
        Clock.fixed(start.plusMillis(currentTime), zone)
    }

    private fun startAt(local: String) {
        start = LocalDateTime.parse(local).atZone(zone).toInstant()
    }

    private fun TestScope.collectDates(): List<LocalDate> {
        val seen = mutableListOf<LocalDate>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            currentDate().dates.toList(seen)
        }
        return seen
    }

    private fun TestScope.collectMinutes(): List<LocalTime> {
        val seen = mutableListOf<LocalTime>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            currentDate().minutes.map { it.atZone(zone).toLocalTime() }.toList(seen)
        }
        return seen
    }

    @Test
    fun `the date changes at every midnight`() = runTest {
        startAt("2026-12-30T23:59:00")
        val seen = collectDates()

        advanceTimeBy(Duration.ofSeconds(59).toMillis())
        assertEquals(listOf(LocalDate.of(2026, 12, 30)), seen)

        advanceTimeBy(Duration.ofSeconds(2).toMillis())
        assertEquals(listOf(LocalDate.of(2026, 12, 30), LocalDate.of(2026, 12, 31)), seen)

        advanceTimeBy(Duration.ofDays(1).toMillis())
        assertEquals(LocalDate.of(2027, 1, 1), seen.last())
        assertEquals(3, seen.size)
    }

    @Test
    fun `a time zone change updates the date and the next midnight`() = runTest {
        startAt("2026-12-24T20:00:00")
        val seen = collectDates()

        // 20:00 UTC is 05:00 on the next day in Tokyo.
        zone = ZoneId.of("Asia/Tokyo")
        changes.emit(Unit)
        runCurrent()
        assertEquals(listOf(LocalDate.of(2026, 12, 24), LocalDate.of(2026, 12, 25)), seen)

        advanceTimeBy(Duration.ofHours(18).toMillis())
        assertEquals(2, seen.size)
        advanceTimeBy(Duration.ofHours(2).toMillis())
        assertEquals(LocalDate.of(2026, 12, 26), seen.last())
    }

    @Test
    fun `a manual clock change updates the date`() = runTest {
        startAt("2026-12-24T12:00:00")
        val seen = collectDates()

        startAt("2026-12-20T12:00:00")
        changes.emit(Unit)
        runCurrent()

        assertEquals(listOf(LocalDate.of(2026, 12, 24), LocalDate.of(2026, 12, 20)), seen)
    }

    @Test
    fun `a day with a daylight saving change ends at local midnight`() = runTest {
        // Madrid skips 02:00 to 03:00 on this day, so it has 23 hours.
        zone = ZoneId.of("Europe/Madrid")
        startAt("2026-03-29T00:00:00")
        val seen = collectDates()

        advanceTimeBy(Duration.ofHours(23).toMillis() + 2)

        assertEquals(listOf(LocalDate.of(2026, 3, 29), LocalDate.of(2026, 3, 30)), seen)
    }

    @Test
    fun `a new collection reads the clock again`() = runTest {
        startAt("2026-12-24T12:00:00")
        val currentDate = currentDate()
        assertEquals(LocalDate.of(2026, 12, 24), currentDate.dates.first())

        startAt("2026-12-26T12:00:00")

        assertEquals(LocalDate.of(2026, 12, 26), currentDate.dates.first())
    }

    @Test
    fun `the time ticks at the start of every minute`() = runTest {
        startAt("2026-12-24T10:00:40.500")
        val seen = collectMinutes()
        assertEquals(listOf(LocalTime.parse("10:00:40.500")), seen)

        advanceTimeBy(Duration.ofMillis(19_500).toMillis())
        assertEquals(1, seen.size)
        runCurrent()
        assertEquals(LocalTime.of(10, 1), seen.last())

        advanceTimeBy(Duration.ofMinutes(2).toMillis())
        runCurrent()
        assertEquals(LocalTime.of(10, 3), seen.last())
        assertEquals(4, seen.size)
    }

    @Test
    fun `a manual clock change updates the time and the next minute`() = runTest {
        startAt("2026-12-24T10:00:40")
        val seen = collectMinutes()

        startAt("2026-12-24T12:30:10")
        changes.emit(Unit)
        runCurrent()
        assertEquals(LocalTime.of(12, 30, 10), seen.last())

        advanceTimeBy(Duration.ofSeconds(50).toMillis())
        runCurrent()
        assertEquals(LocalTime.of(12, 31), seen.last())
        assertEquals(3, seen.size)
    }
}
