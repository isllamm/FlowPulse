package app.flowpulse.core.domain.model

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.jvm.JvmInline
import kotlin.time.Instant

@JvmInline
public value class LogId(public val value: String)

public enum class BeverageType { Water, Sparkling, Electrolyte, CoffeeTea }

public enum class LogSource { WaterTab, LockScreen, Widget, ComboRitual, HealthSync }

/** User-editable 1-tap vessel button stored in SQLDelight `vessel_preset` (plan §6, §14 Phase 8.2). */
public data class VesselPreset(
    val id: String,
    val labelKey: String,
    val amount: Milliliters,
    val sortOrder: Int,
) {
    public companion object {
        public const val ID_SIP: String = "sip"
        public const val ID_GLASS: String = "glass"
        public const val ID_BOTTLE: String = "bottle"

        public val Defaults: List<VesselPreset> = listOf(
            VesselPreset(ID_SIP, "vessel_sip", Milliliters(100), 0),
            VesselPreset(ID_GLASS, "vessel_glass", Milliliters(250), 1),
            VesselPreset(ID_BOTTLE, "vessel_bottle", Milliliters(500), 2),
        )
    }
}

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
    val workDays: Set<DayOfWeek> = WorkSchedule.ARABIC_DEFAULT_DAYS,
    val dayHoursOverrides: Map<DayOfWeek, DayHours> = emptyMap(),
    val strainPreset: StrainPreset = StrainPreset.Default,
    /** Optional daily quiet hours (e.g. lunch 13:00-14:00), treated like a calendar meeting. */
    val quietWindow: QuietWindow? = null,
    /** Temporary nudge pause until this epoch ms (1h, 2h, or rest of today). Null = active. */
    val pausedUntilEpochMs: Long? = null,
    /** Vacation / sick day off through this inclusive local date. Null = normal schedule. */
    val dayOffUntil: LocalDate? = null,
) {
    public val schedule: WorkSchedule
        get() = WorkSchedule(workDays.associateWith { day -> dayHoursOverrides[day] ?: DayHours(workStart, workEnd) })

    public val strainSettings: StrainSettings
        get() = strainPreset.settings

    public fun isWorkDay(day: DayOfWeek): Boolean = day in workDays

    public fun isPausedAt(now: Instant): Boolean =
        pausedUntilEpochMs != null && now.toEpochMilliseconds() < pausedUntilEpochMs

    public fun isOnVacation(day: LocalDate): Boolean =
        dayOffUntil != null && day <= dayOffUntil

    public fun hoursFor(day: DayOfWeek): DayHours? =
        if (day in workDays) dayHoursOverrides[day] ?: DayHours(workStart, workEnd) else null
}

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
