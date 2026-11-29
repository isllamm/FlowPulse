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
 */
public class TrackWorkSessionUseCase(
    private val observeFlow: ObserveFlowStateUseCase,
    private val prefsReader: HydrationPrefsReader,
    private val writer: WorkSessionWriter,
    private val time: TimeSource,
    private val tick: Duration = 60.seconds,
) {
    public operator fun invoke(): Flow<Unit> = flow {
        var lastTickAt: Instant? = null
        var lastBoundarySince: Instant? = null
        val ticker = flow {
            while (true) {
                emit(Unit)
                delay(tick)
            }
        }
        combine(observeFlow(), prefsReader.observe(), ticker) { state, prefs, _ -> state to prefs }
            .collect { (state, prefs) ->
                val now = time.clock.now()
                val local = now.toLocalDateTime(time.zone())
                val inWorkHours = local.time >= prefs.workStart && local.time < prefs.workEnd
                val prev = lastTickAt
                lastTickAt = now

                if (!inWorkHours) {
                    emit(Unit)
                    return@collect
                }

                writer.ensureSession(local.date, now, SignalTier.Manual)
                val elapsedFocusSec = if (state is FlowState.Focus && prev != null) {
                    (now - prev).inWholeSeconds.coerceIn(0L, tick.inWholeSeconds * 2)
                } else {
                    0L
                }
                val newBoundary = if (state is FlowState.BoundaryOpen && state.since != lastBoundarySince) {
                    lastBoundarySince = state.since
                    1
                } else {
                    0
                }
                if (elapsedFocusSec > 0L || newBoundary > 0) {
                    writer.recordProgress(local.date, now, SignalTier.Manual, elapsedFocusSec, newBoundary)
                }
                emit(Unit)
            }
    }
}
