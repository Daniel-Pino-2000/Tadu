package com.myapp.tadu.time

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.transformLatest
import java.time.Clock
import java.time.Duration
import java.time.LocalDate

/**
 * The one source of the current local date for the screens.
 *
 * [clock] is read again on every use, because a clock keeps the time zone it was created
 * with. [changes] signals a manual time, date, or time zone change.
 */
class CurrentDate(
    private val changes: Flow<Unit>,
    private val clock: () -> Clock = Clock::systemDefaultZone,
) {

    fun today(): LocalDate = LocalDate.now(clock())

    /**
     * Emits today, then every new date at midnight and after each change signal. A new
     * collection reads the clock first, so a screen that comes back is right at once.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val dates: Flow<LocalDate> = changes
        .onStart { emit(Unit) }
        .transformLatest {
            while (true) {
                val now = clock()
                emit(LocalDate.now(now))
                delay(millisToMidnight(now))
            }
        }
        .distinctUntilChanged()

    private fun millisToMidnight(clock: Clock): Long {
        val midnight = LocalDate.now(clock).plusDays(1).atStartOfDay(clock.zone).toInstant()
        // toMillis rounds down, so add one to never wake up just before midnight.
        return Duration.between(clock.instant(), midnight).toMillis().coerceAtLeast(0) + 1
    }
}
