package app.flowpulse.core.domain.model

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.jvm.JvmInline
import kotlin.time.Instant

@JvmInline
public value class LogId(public val value: String)

public enum class BeverageType { Water, Sparkling, Electrolyte, CoffeeTea }

public enum class LogSource { WaterTab, LockScreen, Widget, ComboRitual, HealthSync }

public data class HydrationLog(
    val id: LogId,
    val amount: Milliliters,
    val beverage: BeverageType,
    val goalOffset: Milliliters,
    val caffeineMg: Int,
    val source: LogSource,
    val loggedAt: Instant,
    val localDay: LocalDate,
) {
    /** Coffee and tea raise the goal; they do not count toward water. */
    val countsAsWater: Boolean get() = beverage != BeverageType.CoffeeTea
}

public data class HydrationPrefs(
    val dailyGoal: Milliliters = Milliliters(2_000),
    val bundleWithEyeBreaks: Boolean = true,
    val eveningWindDown: Boolean = true,
    val workStart: LocalTime = LocalTime(9, 0),
    val workEnd: LocalTime = LocalTime(18, 0),
    val bedtime: LocalTime = LocalTime(23, 0),
)

public enum class PaceStatus { OnTrack, Behind, GoalReached }

public data class DayHydration(
    val day: LocalDate,
    val logs: List<HydrationLog>,
    val prefs: HydrationPrefs,
    val pace: PaceStatus,
) {
    val water: Milliliters get() = Milliliters(logs.filter { it.countsAsWater }.sumOf { it.amount.value })
    val goalOffset: Milliliters get() = Milliliters(logs.sumOf { it.goalOffset.value })
    val totalGoal: Milliliters get() = prefs.dailyGoal + goalOffset
}

public data class DayTotal(val day: LocalDate, val water: Milliliters)
