package app.flowpulse.core.domain.usecase

import app.flowpulse.core.domain.model.ReliefHistory
import app.flowpulse.core.domain.model.StrainSettings
import app.flowpulse.core.domain.model.StrainSnapshot
import app.flowpulse.core.domain.port.HydrationPrefsReader
import app.flowpulse.core.domain.port.ReliefHistoryReader
import app.flowpulse.core.domain.port.TimeSource
import app.flowpulse.core.domain.strain.StrainDimensionStrategy
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Runs every strategy. New strain kinds plug in without changing this class (OCP). */
public class CalculateStrainUseCase(private val strategies: Set<StrainDimensionStrategy>) {
    public operator fun invoke(
        now: Instant,
        history: ReliefHistory,
        settings: StrainSettings = StrainSettings(),
    ): StrainSnapshot = strategies.associate { it.kind to it.debt(now, history, settings) }
}

/** Live strain for today. Ticks so debt grows on screen; no background work needed. */
public class ObserveStrainUseCase(
    private val reliefReader: ReliefHistoryReader,
    private val calculate: CalculateStrainUseCase,
    private val time: TimeSource,
    private val tick: Duration = 30.seconds,
    private val prefsReader: HydrationPrefsReader? = null,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    public operator fun invoke(settings: StrainSettings? = null): Flow<StrainSnapshot> {
        val ticker = flow {
            while (true) {
                emit(time.clock.now())
                delay(tick)
            }
        }
        val settingsFlow: Flow<StrainSettings> =
            if (settings != null) flowOf(settings)
            else prefsReader?.observe()?.map { it.strainSettings } ?: flowOf(StrainSettings())
        return time.observeToday().flatMapLatest { today ->
            combine(reliefReader.observe(today), ticker, settingsFlow) { history, now, activeSettings ->
                calculate(now, history, activeSettings)
            }
        }
    }
}

public data class TodaySummary(val sessionMinutes: Long, val breaks: Int)

/** "2h 47m in session · 4 breaks" for the Flow screen. */
public class ObserveTodaySummaryUseCase(
    private val reliefReader: ReliefHistoryReader,
    private val time: TimeSource,
    private val tick: Duration = 30.seconds,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    public operator fun invoke(): Flow<TodaySummary> {
        val ticker = flow { while (true) { emit(time.clock.now()); delay(tick) } }
        return time.observeToday().flatMapLatest { today ->
            reliefReader.observe(today).combine(ticker) { h, now ->
                TodaySummary((now - h.sessionStart).inWholeMinutes.coerceAtLeast(0), h.breaksToday)
            }
        }
    }
}
