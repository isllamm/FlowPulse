package app.flowpulse.core.domain.usecase

import app.flowpulse.core.domain.model.BeverageType
import app.flowpulse.core.domain.model.DayHydration
import app.flowpulse.core.domain.model.DayTotal
import app.flowpulse.core.domain.model.HydrationLog
import app.flowpulse.core.domain.model.HydrationPrefs
import app.flowpulse.core.domain.model.LogId
import app.flowpulse.core.domain.model.LogSource
import app.flowpulse.core.domain.model.Milliliters
import app.flowpulse.core.domain.model.PaceStatus
import app.flowpulse.core.domain.port.HealthSyncGateway
import app.flowpulse.core.domain.port.HydrationPrefsReader
import app.flowpulse.core.domain.port.HydrationPrefsWriter
import app.flowpulse.core.domain.port.HydrationReader
import app.flowpulse.core.domain.port.HydrationWriter
import app.flowpulse.core.domain.port.IdGenerator
import app.flowpulse.core.domain.port.TimeSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalTime
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime

public class LogWaterUseCase(
    private val writer: HydrationWriter,
    private val ids: IdGenerator,
    private val time: TimeSource,
    private val health: HealthSyncGateway,
) {
    public suspend operator fun invoke(
        amount: Milliliters,
        source: LogSource,
        beverage: BeverageType = BeverageType.Water,
    ): Result<HydrationLog> {
        val now = time.clock.now()
        val log = HydrationLog(
            id = LogId(ids.newId()),
            amount = amount,
            beverage = beverage,
            goalOffset = Milliliters.Zero,
            caffeineMg = 0,
            source = source,
            loggedAt = now,
            localDay = now.toLocalDateTime(time.zone()).date,
        )
        return writer.insert(log).map {
            health.writeWater(log) // best effort; never blocks the log
            log
        }
    }
}

/** Coffee adds +150 ml to today's goal and stores caffeine in mg (HealthKit unit). */
public class LogCoffeeUseCase(
    private val writer: HydrationWriter,
    private val ids: IdGenerator,
    private val time: TimeSource,
) {
    public suspend operator fun invoke(source: LogSource): Result<HydrationLog> {
        val now = time.clock.now()
        val log = HydrationLog(
            id = LogId(ids.newId()),
            amount = COFFEE_VOLUME,
            beverage = BeverageType.CoffeeTea,
            goalOffset = COFFEE_GOAL_OFFSET,
            caffeineMg = ESPRESSO_CAFFEINE_MG,
            source = source,
            loggedAt = now,
            localDay = now.toLocalDateTime(time.zone()).date,
        )
        return writer.insert(log).map { log }
    }

    public companion object {
        public val COFFEE_VOLUME: Milliliters = Milliliters(60)
        public val COFFEE_GOAL_OFFSET: Milliliters = Milliliters(150)
        public const val ESPRESSO_CAFFEINE_MG: Int = 63
    }
}

public class UndoWaterLogUseCase(
    private val writer: HydrationWriter,
    private val health: HealthSyncGateway? = null,
) {
    public suspend operator fun invoke(id: LogId): Result<Unit> =
        writer.softDelete(id).onSuccess { health?.deleteWater(id) }
}

public class UpdateHydrationPrefsUseCase(private val writer: HydrationPrefsWriter) {
    public suspend operator fun invoke(transform: (HydrationPrefs) -> HydrationPrefs): Result<Unit> =
        writer.update(transform)
}

/** Today's water from the database (single source of truth) + prefs + pace. */
public class ObserveTodayHydrationUseCase(
    private val reader: HydrationReader,
    private val prefsReader: HydrationPrefsReader,
    private val time: TimeSource,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    public operator fun invoke(): Flow<DayHydration> =
        time.observeToday().flatMapLatest { today ->
            combine(reader.observeDay(today), prefsReader.observe()) { logs, prefs ->
                val draft = DayHydration(today, logs, prefs, PaceStatus.OnTrack)
                val nowTime = time.clock.now().toLocalDateTime(time.zone()).time
                draft.copy(pace = calculatePace(draft.water, draft.totalGoal, nowTime, prefs))
            }
        }
}

/** Last 7 days (oldest first), including today. */
public class ObserveWeeklyWaterUseCase(
    private val reader: HydrationReader,
    private val time: TimeSource,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    public operator fun invoke(): Flow<List<DayTotal>> =
        time.observeToday().flatMapLatest { today ->
            val from = today.minus(DatePeriod(days = 6))
            reader.observeRange(from, today).map { logs ->
                (0..6).map { offset ->
                    val day = from.plus(offset)
                    DayTotal(day, Milliliters(logs.filter { it.localDay == day && it.countsAsWater }.sumOf { it.amount.value }))
                }
            }
        }

    private fun kotlinx.datetime.LocalDate.plus(days: Int) =
        kotlinx.datetime.LocalDate.fromEpochDays(toEpochDays() + days)
}

/** Expected intake grows linearly through the workday. 150 ml grace. */
internal fun calculatePace(
    water: Milliliters,
    totalGoal: Milliliters,
    now: LocalTime,
    prefs: HydrationPrefs,
): PaceStatus {
    if (water >= totalGoal) return PaceStatus.GoalReached
    val start = prefs.workStart.toSecondOfDay()
    val end = prefs.workEnd.toSecondOfDay()
    val fraction = if (end <= start) 1.0 else ((now.toSecondOfDay() - start).toDouble() / (end - start)).coerceIn(0.0, 1.0)
    val expected = totalGoal.value * fraction
    return if (water.value >= expected - PACE_GRACE_ML) PaceStatus.OnTrack else PaceStatus.Behind
}

private const val PACE_GRACE_ML = 150

public class ObserveHydrationPrefsUseCase(private val reader: HydrationPrefsReader) {
    public operator fun invoke(): Flow<HydrationPrefs> = reader.observe()
}
