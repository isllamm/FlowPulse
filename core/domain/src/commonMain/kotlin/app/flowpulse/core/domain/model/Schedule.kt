package app.flowpulse.core.domain.model

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime

/** Optional daily quiet window (e.g. lunch 13:00-14:00), treated like a meeting (plan §14 Phase 9). */
public data class QuietWindow(
    val start: LocalTime = LocalTime(13, 0),
    val end: LocalTime = LocalTime(14, 0),
) {
    public val isValid: Boolean get() = end > start
    public fun contains(time: LocalTime): Boolean = isValid && time >= start && time < end
}

/** Working hours for a single day of the week (`[start, end)` half-open). */
public data class DayHours(
    val start: LocalTime = LocalTime(9, 0),
    val end: LocalTime = LocalTime(18, 0),
) {
    public fun contains(time: LocalTime): Boolean = time >= start && time < end
}

/**
 * Weekly work schedule: which days the user works, and the start/end hours for each work day.
 * Days not present in [days] are days off (no nudges, no Lock Screen glance, no pace warnings).
 */
public data class WorkSchedule(
    val days: Map<DayOfWeek, DayHours> = defaultFor(AppLanguage.Arabic).days,
) {
    public fun isWorkDay(day: DayOfWeek): Boolean = day in days
    public fun hoursFor(day: DayOfWeek): DayHours? = days[day]
    public fun isWorkingAt(local: LocalDateTime): Boolean =
        days[local.dayOfWeek]?.contains(local.time) == true

    public companion object {
        public val ARABIC_DEFAULT_DAYS: Set<DayOfWeek> = setOf(
            DayOfWeek.SUNDAY,
            DayOfWeek.MONDAY,
            DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY,
        )

        public val ENGLISH_DEFAULT_DAYS: Set<DayOfWeek> = setOf(
            DayOfWeek.MONDAY,
            DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY,
            DayOfWeek.FRIDAY,
        )

        public fun defaultDaysFor(language: AppLanguage): Set<DayOfWeek> =
            if (language == AppLanguage.Arabic) ARABIC_DEFAULT_DAYS else ENGLISH_DEFAULT_DAYS

        public fun defaultFor(
            language: AppLanguage,
            start: LocalTime = LocalTime(9, 0),
            end: LocalTime = LocalTime(18, 0),
        ): WorkSchedule {
            val hours = DayHours(start, end)
            return WorkSchedule(defaultDaysFor(language).associateWith { hours })
        }
    }
}
