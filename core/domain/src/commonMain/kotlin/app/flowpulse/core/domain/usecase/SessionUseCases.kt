package app.flowpulse.core.domain.usecase

import app.flowpulse.core.domain.model.FlowState
import app.flowpulse.core.domain.model.SignalTier
import app.flowpulse.core.domain.model.WeeklyFocusStats
import app.flowpulse.core.domain.port.HydrationPrefsReader
import app.flowpulse.core.domain.port.TimeSource
import app.flowpulse.core.domain.port.WorkSessionReader
import app.flowpulse.core.domain.port.WorkSessionWriter
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Observes 7-day focus-protected time and boundary break rate (plan §6). */
public class ObserveWeeklyFocusUseCase(
    private val reader: WorkSessionReader,
    private val time: TimeSource,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    public operator fun invoke(): Flow<WeeklyFocusStats> =
        time.observeToday().flatMapLatest { today ->
            reader.observeRange(today.minus(DatePeriod(days = 6)), today)
        }
}

/**
 * Tracks daily work sessions in the background while the app runs:
 * - Persists today's session start so debt survives app restarts.
 * - Counts uninterrupted focus seconds during work hours and natural boundaries opened.
 * - Credits each interval `[prev, now]` according to the previous [FlowState] (so entering a
 *   meeting/boundary still credits the preceding focus window, and exiting a meeting does not).
 */
public class TrackWorkSessionUseCase(
    private val observeFlow: ObserveFlowStateUseCase,
    private val prefsReader: HydrationPrefsReader,
    private val writer: WorkSessionWriter,
    private val time: TimeSource,
    private val tick: Duration = 60.seconds,
    private val observeTier: ObserveActiveSignalTierUseCase? = null,
) {
    public operator fun invoke(): Flow<Unit> = flow {
        var lastTickAt: Instant? = null
        var prevState: FlowState? = null
        var prevInWorkHours = false
        var lastBoundarySince: Instant? = null
        val ticker = flow {
            while (true) {
                emit(Unit)
                delay(tick)
            }
        }
        val flowWithTier: Flow<FlowWithTier> =
            observeTier?.invoke() ?: observeFlow().map { FlowWithTier(it, SignalTier.Manual) }
        combine(flowWithTier, prefsReader.observe(), ticker) { ft, prefs, _ ->
            Triple(ft.state, prefs, ft.tier)
        }
            .collect { (state, prefs, tier) ->
                val now = time.clock.now()
                val local = now.toLocalDateTime(time.zone())
                val dayHours = prefs.hoursFor(local.dayOfWeek)
                val inWorkHours = !prefs.isOnVacation(local.date) && dayHours != null && dayHours.contains(local.time)
                val prev = lastTickAt
                val wasFocus = prevState is FlowState.Focus
                val wasInWorkHours = prevInWorkHours

                lastTickAt = now
                prevState = state
                prevInWorkHours = inWorkHours

                if (!inWorkHours && !wasInWorkHours) {
                    emit(Unit)
                    return@collect
                }

                if (inWorkHours) {
                    writer.ensureSession(local.date, now, tier)
                }
                val elapsedFocusSec = if (wasFocus && wasInWorkHours && prev != null) {
                    (now - prev).inWholeSeconds.coerceIn(0L, tick.inWholeSeconds * 2)
                } else {
                    0L
                }
                val newBoundary = if (inWorkHours && state is FlowState.BoundaryOpen && state.since != lastBoundarySince) {
                    lastBoundarySince = state.since
                    1
                } else {
                    0
                }
                if (elapsedFocusSec > 0L || newBoundary > 0) {
                    writer.recordProgress(local.date, now, tier, elapsedFocusSec, newBoundary)
                }
                emit(Unit)
            }
    }
}
