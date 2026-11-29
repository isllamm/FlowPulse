package app.flowpulse.core.domain.usecase

import app.flowpulse.core.domain.model.CalendarMeeting
import app.flowpulse.core.domain.model.HydrationPrefs
import app.flowpulse.core.domain.model.NudgeKind
import app.flowpulse.core.domain.model.PlannedNudge
import app.flowpulse.core.domain.model.ReliefHistory
import app.flowpulse.core.domain.model.StrainSettings
import app.flowpulse.core.domain.port.AppearanceReader
import app.flowpulse.core.domain.port.CalendarEventsPort
import app.flowpulse.core.domain.port.HydrationPrefsReader
import app.flowpulse.core.domain.port.NudgeScheduler
import app.flowpulse.core.domain.port.ReliefHistoryReader
import app.flowpulse.core.domain.port.TimeSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * Plans today's "break due" nudges for when the app is closed. Pure: same input, same output.
 *
 * Rules (phase 4b + phase 5 calendar shield):
 * - A nudge fires when a strain reaches 100% (eyes 20 min, water 45, wrists 50, neck 40).
 * - Once per strain: only the next due time, re-planned whenever you take a break or log water.
 * - Already overdue at planning time -> in [OVERDUE_LEAD] (you just used the app).
 * - Busy calendar meetings defer due nudges to the end of the meeting (natural boundary).
 * - Eyes + water due within [COMBO_WINDOW] and bundling on -> one Gaze + Sip nudge.
 * - At least [MIN_SPACING] between nudges. Work hours only. No water nudges in the evening wind-down.
 */
public class PlanNudgesUseCase {
    public operator fun invoke(
        now: Instant,
        history: ReliefHistory,
        prefs: HydrationPrefs,
        zone: TimeZone,
        enabled: Boolean,
        settings: StrainSettings = StrainSettings(),
        meetings: List<CalendarMeeting> = emptyList(),
    ): List<PlannedNudge> {
        if (!enabled) return emptyList()
        val today = now.toLocalDateTime(zone).date
        val workStart = today.atTime(prefs.workStart).toInstant(zone)
        val workEnd = today.atTime(prefs.workEnd).toInstant(zone)
        if (now >= workEnd) return emptyList()

        val sortedMeetings = meetings.sortedBy { it.start }
        val due = DueClock(now, history.sessionStart, workStart)
        val candidates = mutableListOf(
            Candidate(NudgeKind.Eyes, deferPastMeetings(due.at(history.lastEyeRelief, settings.eyeInterval), sortedMeetings)),
            Candidate(NudgeKind.Water, deferPastMeetings(due.at(history.lastWaterLog, settings.waterInterval), sortedMeetings)),
            Candidate(NudgeKind.Wrists, deferPastMeetings(due.at(history.lastWristRelief, settings.wristInterval), sortedMeetings)),
            Candidate(NudgeKind.Neck, deferPastMeetings(due.at(history.lastNeckRelief, settings.neckInterval), sortedMeetings)),
        )

        // No water nudges in the 2 hours before bed.
        if (prefs.eveningWindDown) {
            candidates.removeAll { it.kind == NudgeKind.Water && isNearBedtime(it.at.toLocalDateTime(zone).time, prefs.bedtime) }
        }

        // Eyes + water close together -> one combo break at the earlier time.
        val eyes = candidates.firstOrNull { it.kind == NudgeKind.Eyes }
        val water = candidates.firstOrNull { it.kind == NudgeKind.Water }
        if (prefs.bundleWithEyeBreaks && eyes != null && water != null && (eyes.at - water.at).absoluteValue <= COMBO_WINDOW) {
            candidates.remove(eyes); candidates.remove(water)
            candidates += Candidate(NudgeKind.GazeAndSip, minOf(eyes.at, water.at))
        }

        // Space them out, defer out of meetings, keep inside work hours.
        val planned = mutableListOf<PlannedNudge>()
        var earliest = Instant.DISTANT_PAST
        // Same time: the combo first, then the strains that build up fastest.
        for (c in candidates.sortedWith(compareBy({ it.at }, { PRIORITY.indexOf(it.kind) }))) {
            val at = deferPastMeetings(maxOf(c.at, earliest), sortedMeetings)
            if (at >= workEnd) break
            if (prefs.eveningWindDown && c.kind == NudgeKind.Water && isNearBedtime(at.toLocalDateTime(zone).time, prefs.bedtime)) {
                continue
            }
            planned += PlannedNudge(c.kind, at.toEpochMilliseconds())
            earliest = at + MIN_SPACING
        }
        return planned
    }

    private fun deferPastMeetings(initial: Instant, sortedMeetings: List<CalendarMeeting>): Instant {
        var t = initial
        for (m in sortedMeetings) {
            if (m.end <= t) continue
            if (m.start <= t) t = m.end else break
        }
        return t
    }

    private data class Candidate(val kind: NudgeKind, val at: Instant)

    /** Next due time: interval after the last relief (not before session or work start), never in the past. */
    private class DueClock(val now: Instant, val sessionStart: Instant, val workStart: Instant) {
        fun at(lastRelief: Instant?, interval: Duration): Instant {
            val base = maxOf(lastRelief?.coerceAtLeast(sessionStart) ?: sessionStart, workStart)
            return maxOf(base + interval, now + OVERDUE_LEAD)
        }
    }

    public companion object {
        private val PRIORITY = listOf(NudgeKind.GazeAndSip, NudgeKind.Eyes, NudgeKind.Water, NudgeKind.Neck, NudgeKind.Wrists)
        public val MIN_SPACING: Duration = 20.minutes
        public val COMBO_WINDOW: Duration = 10.minutes
        public val OVERDUE_LEAD: Duration = 5.minutes
    }
}

/**
 * Re-plans nudges whenever relief history (breaks, water) or settings change, and hands them
 * to the platform scheduler. Not driven by a ticker, so pending nudges are not pushed back.
 */
public class SyncNudgesUseCase(
    private val relief: ReliefHistoryReader,
    private val hydrationPrefs: HydrationPrefsReader,
    private val appearance: AppearanceReader,
    private val plan: PlanNudgesUseCase,
    private val scheduler: NudgeScheduler,
    private val time: TimeSource,
    private val calendar: CalendarEventsPort? = null,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    public operator fun invoke(): Flow<List<PlannedNudge>> =
        time.observeToday().flatMapLatest { today ->
            combine(relief.observe(today), hydrationPrefs.observe(), appearance.observe()) { h, p, a ->
                val now = time.clock.now()
                val zone = time.zone()
                val enabled = a.breakNudges && a.onboardingDone
                val workEnd = today.atTime(p.workEnd).toInstant(zone)
                val meetings = if (enabled && a.calendarShield && now < workEnd && calendar?.hasPermission() == true) {
                    calendar.busyMeetings(now, workEnd)
                } else {
                    emptyList()
                }
                plan(now, h, p, zone, enabled = enabled, meetings = meetings) to a.language.tag
            }
        }
            .distinctUntilChanged()
            .onEach { (nudges, lang) -> scheduler.replaceAll(nudges, lang) }
            .map { it.first }
}
