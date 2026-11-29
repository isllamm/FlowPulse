package app.flowpulse.core.domain.usecase

import app.flowpulse.core.domain.port.TimeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

/**
 * Emits today's [LocalDate] immediately and rolls over across midnight or time-zone changes
 * without waking up repeatedly during the day.
 */
internal fun TimeSource.observeToday(): Flow<LocalDate> = flow {
    while (true) {
        val now = clock.now()
        val zone = zone()
        val today = now.toLocalDateTime(zone).date
        emit(today)
        val nextMidnight = LocalDate.fromEpochDays(today.toEpochDays() + 1)
            .atTime(LocalTime(0, 0))
            .toInstant(zone)
        delay((nextMidnight - now).coerceIn(1.seconds, 1.hours))
    }
}.distinctUntilChanged()
