package com.myapp.tadu.time

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.transformLatest
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/**
 * The one source of the current local date and time for the screens.
 *
 * [clock] is read again on every use, because a clock keeps the time zone it was created
 * with. [changes] signals a manual time, date, or time zone change.
 */
class CurrentDate(
    private val changes: Flow<Unit>,
    private val clock: () -> Clock = Clock::systemDefaultZone,
) {

    fun today(): LocalDate = LocalDate.now(clock())

    fun now(): Instant = clock().instant()

    /**
     * Emits today, then every new date at midnight and after each change signal. A new
     * collection reads the clock first, so a screen that comes back is right at once.
     */
    val dates: Flow<LocalDate> = ticks(::millisToMidnight)
        .map { LocalDate.now(it) }
        .distinctUntilChanged()

    /**
     * Emits the time now, then at the start of every minute and after each change signal. It
     * runs only while collected, so it costs nothing when no screen shows a time.
     */
    val minutes: Flow<Instant> = ticks(::millisToNextMinute).map { it.instant() }

    /** Emits the clock at once, again after every [wait], and after each change signal. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun ticks(wait: (Clock) -> Long): Flow<Clock> = changes
        .onStart { emit(Unit) }
        .transformLatest {
            while (true) {
                val now = clock()
                emit(now)
                delay(wait(now))
            }
        }

    private fun millisToMidnight(clock: Clock): Long {
        val midnight = LocalDate.now(clock).plusDays(1).atStartOfDay(clock.zone).toInstant()
        // toMillis rounds down, so add one to never wake up just before midnight.
        return Duration.between(clock.instant(), midnight).toMillis().coerceAtLeast(0) + 1
    }

    private fun millisToNextMinute(clock: Clock): Long =
        MINUTE_MILLIS - Math.floorMod(clock.millis(), MINUTE_MILLIS)

    private companion object {
        const val MINUTE_MILLIS = 60_000L
    }
}
