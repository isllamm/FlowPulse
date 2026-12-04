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
import app.flowpulse.core.domain.model.VesselPreset
import app.flowpulse.core.domain.port.HealthSyncGateway
import app.flowpulse.core.domain.port.HydrationPrefsReader
import app.flowpulse.core.domain.port.HydrationPrefsWriter
import app.flowpulse.core.domain.port.HydrationReader
import app.flowpulse.core.domain.port.HydrationWriter
import app.flowpulse.core.domain.port.IdGenerator
import app.flowpulse.core.domain.port.TimeSource
import app.flowpulse.core.domain.port.VesselPresetReader
import app.flowpulse.core.domain.port.VesselPresetWriter
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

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
        loggedAt: Instant? = null,
    ): Result<HydrationLog> {
        val at = loggedAt ?: time.clock.now()
        val log = HydrationLog(
            id = LogId(ids.newId()),
            amount = amount,
            beverage = beverage,
            goalOffset = Milliliters.Zero,
            caffeineMg = 0,
            source = source,
            loggedAt = at,
            localDay = at.toLocalDateTime(time.zone()).date,
        )
        return writer.insert(log).map {
            if (log.countsAsWater) health.writeWater(log) // best effort; never blocks the log
            log
        }
    }
}

/** Coffee and tea add +150 ml to today's goal and store caffeine in mg (HealthKit unit). */
public class LogCoffeeUseCase(
    private val writer: HydrationWriter,
    private val ids: IdGenerator,
    private val time: TimeSource,
) {
    public suspend operator fun invoke(
        source: LogSource,
        loggedAt: Instant? = null,
    ): Result<HydrationLog> {
        val at = loggedAt ?: time.clock.now()
        val log = HydrationLog(
            id = LogId(ids.newId()),
            amount = COFFEE_VOLUME,
            beverage = BeverageType.CoffeeTea,
            goalOffset = COFFEE_GOAL_OFFSET,
            caffeineMg = ESPRESSO_CAFFEINE_MG,
            source = source,
            loggedAt = at,
            localDay = at.toLocalDateTime(time.zone()).date,
        )
        return writer.insert(log).map { log }
    }

    public companion object {
        public val COFFEE_VOLUME: Milliliters = Milliliters(60)
        public val COFFEE_GOAL_OFFSET: Milliliters = Milliliters(150)
        public const val ESPRESSO_CAFFEINE_MG: Int = 63
    }
}

/** Edits an existing log's amount, drink type, or timestamp (Phase 8.3). */
public class UpdateWaterLogUseCase(
    private val writer: HydrationWriter,
    private val time: TimeSource,
    private val health: HealthSyncGateway? = null,
) {
    public suspend operator fun invoke(
        id: LogId,
        amount: Milliliters,
        beverage: BeverageType,
        loggedAt: Instant,
    ): Result<Unit> {
        val isCoffee = beverage == BeverageType.CoffeeTea
        val effectiveAmount = if (isCoffee) LogCoffeeUseCase.COFFEE_VOLUME else amount
        val goalOffset = if (isCoffee) LogCoffeeUseCase.COFFEE_GOAL_OFFSET else Milliliters.Zero
        val caffeineMg = if (isCoffee) LogCoffeeUseCase.ESPRESSO_CAFFEINE_MG else 0
        return writer.update(id, effectiveAmount, beverage, goalOffset, caffeineMg, loggedAt).onSuccess {
            if (isCoffee) {
                health?.deleteWater(id)
            } else {
                health?.writeWater(
                    HydrationLog(
                        id = id,
                        amount = effectiveAmount,
                        beverage = beverage,
                        goalOffset = goalOffset,
                        caffeineMg = caffeineMg,
                        source = LogSource.WaterTab,
                        loggedAt = loggedAt,
                        localDay = loggedAt.toLocalDateTime(time.zone()).date,
                    ),
                )
            }
        }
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

public class ObserveVesselPresetsUseCase(private val reader: VesselPresetReader) {
    public operator fun invoke(): Flow<List<VesselPreset>> = reader.observeAll()
}

public class UpdateVesselPresetUseCase(private val writer: VesselPresetWriter) {
    public suspend operator fun invoke(id: String, amount: Milliliters): Result<Unit> =
        writer.updateVolume(id, Milliliters(amount.value.coerceIn(25, 2_000)))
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
                val nowLocal = time.clock.now().toLocalDateTime(time.zone())
                val pace = if (prefs.isOnVacation(today)) {
                    if (draft.water >= draft.totalGoal) PaceStatus.GoalReached else PaceStatus.OnTrack
                } else {
                    calculatePace(draft.water, draft.totalGoal, nowLocal.dayOfWeek, nowLocal.time, prefs)
                }
                draft.copy(pace = pace)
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

/**
 * Expected intake grows linearly through the workday. 150 ml grace.
 * On days off, pace never warns "Behind" — logging still works normally.
 */
internal fun calculatePace(
    water: Milliliters,
    totalGoal: Milliliters,
    dayOfWeek: DayOfWeek,
    now: LocalTime,
    prefs: HydrationPrefs,
): PaceStatus {
    if (water >= totalGoal) return PaceStatus.GoalReached
    val hours = prefs.hoursFor(dayOfWeek) ?: return PaceStatus.OnTrack
    val start = hours.start.toSecondOfDay()
    val end = hours.end.toSecondOfDay()
    val fraction = if (end <= start) 1.0 else ((now.toSecondOfDay() - start).toDouble() / (end - start)).coerceIn(0.0, 1.0)
    val expected = totalGoal.value * fraction
    return if (water.value >= expected - PACE_GRACE_ML) PaceStatus.OnTrack else PaceStatus.Behind
}

private const val PACE_GRACE_ML = 150

public class ObserveHydrationPrefsUseCase(private val reader: HydrationPrefsReader) {
    public operator fun invoke(): Flow<HydrationPrefs> = reader.observe()
}
