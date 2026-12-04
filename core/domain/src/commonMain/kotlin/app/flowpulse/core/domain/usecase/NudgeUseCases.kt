package app.flowpulse.core.domain.usecase

import app.flowpulse.core.domain.model.CalendarMeeting
import app.flowpulse.core.domain.model.HydrationPrefs
import app.flowpulse.core.domain.model.NudgeEvent
import app.flowpulse.core.domain.model.NudgeEventType
import app.flowpulse.core.domain.model.NudgeFeedbackCounts
import app.flowpulse.core.domain.model.NudgeHistory
import app.flowpulse.core.domain.model.NudgeKind
import app.flowpulse.core.domain.model.PauseOption
import app.flowpulse.core.domain.model.PlannedNudge
import app.flowpulse.core.domain.model.ReliefHistory
import app.flowpulse.core.domain.model.StrainSettings
import app.flowpulse.core.domain.port.AppearanceReader
import app.flowpulse.core.domain.port.CalendarEventsPort
import app.flowpulse.core.domain.port.HydrationPrefsReader
import app.flowpulse.core.domain.port.HydrationPrefsWriter
import app.flowpulse.core.domain.port.IdGenerator
import app.flowpulse.core.domain.port.NudgeEventReader
import app.flowpulse.core.domain.port.NudgeEventWriter
import app.flowpulse.core.domain.port.NudgeScheduler
import app.flowpulse.core.domain.port.ReliefHistoryReader
import app.flowpulse.core.domain.port.TimeSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.minus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * Plans today's "break due" nudges for when the app is closed. Pure: same input, same output.
 *
 * Rules (phase 4b + phase 5 calendar shield + phase 8 schedule + phase 9 calmer nudges):
 * - A nudge fires when a strain reaches 100% (using user's [StrainSettings] preset).
 * - Days off and vacation dates -> zero nudges.
 * - Pause (1h / 2h / rest of today) and optional quiet hours are treated like busy meetings.
 * - Per-kind 15-minute snooze shifts only that nudge, still respecting spacing and work hours.
 * - 2 ignored nudges in a row -> spacing grows from 20 min to 40 min until the next break.
 * - Daily cap: at most [MAX_DAILY_NUDGES] (8) nudges per day.
 * - Eyes + water due within [COMBO_WINDOW] and bundling on -> one Gaze + Sip nudge.
 * - Work hours only. No `offersWater` nudges in the evening wind-down.
 */
public class PlanNudgesUseCase {
    public operator fun invoke(
        now: Instant,
        history: ReliefHistory,
        prefs: HydrationPrefs,
        zone: TimeZone,
        enabled: Boolean,
        settings: StrainSettings = prefs.strainSettings,
        meetings: List<CalendarMeeting> = emptyList(),
        nudgeHistory: NudgeHistory = NudgeHistory(),
    ): List<PlannedNudge> {
        if (!enabled) return emptyList()
        val today = now.toLocalDateTime(zone).date
        if (prefs.isOnVacation(today)) return emptyList()
        val hours = prefs.hoursFor(today.dayOfWeek) ?: return emptyList()
        val workStart = today.atTime(hours.start).toInstant(zone)
        val workEnd = today.atTime(hours.end).toInstant(zone)
        if (now >= workEnd) return emptyList()

        val remainingSlots = (MAX_DAILY_NUDGES - nudgeHistory.shownToday).coerceAtLeast(0)
        if (remainingSlots == 0) return emptyList()

        val pauseEnd = prefs.pausedUntilEpochMs
            ?.let(Instant::fromEpochMilliseconds)
            ?.takeIf { it > now }
        if (pauseEnd != null && pauseEnd >= workEnd) return emptyList()

        val busyWindows = buildList {
            addAll(meetings)
            prefs.quietWindow?.takeIf { it.isValid }?.let { q ->
                add(
                    CalendarMeeting(
                        id = "quiet-hours",
                        start = today.atTime(q.start).toInstant(zone),
                        end = today.atTime(q.end).toInstant(zone),
                    ),
                )
            }
            if (pauseEnd != null) {
                add(CalendarMeeting(id = "pause", start = now, end = pauseEnd))
            }
        }.sortedBy { it.start }

        val due = DueClock(now, history.sessionStart, workStart)
        fun candidateAt(kind: NudgeKind, lastRelief: Instant?, interval: Duration): Instant {
            val base = due.at(lastRelief, interval)
            val snoozed = nudgeHistory.snoozedUntil[kind]
            val target = if (snoozed != null && snoozed > base) snoozed else base
            return deferPastMeetings(target, busyWindows)
        }

        val candidates = mutableListOf(
            Candidate(NudgeKind.Eyes, candidateAt(NudgeKind.Eyes, history.lastEyeRelief, settings.eyeInterval)),
            Candidate(NudgeKind.Water, candidateAt(NudgeKind.Water, history.lastWaterLog, settings.waterInterval)),
            Candidate(NudgeKind.Wrists, candidateAt(NudgeKind.Wrists, history.lastWristRelief, settings.wristInterval)),
            Candidate(NudgeKind.Neck, candidateAt(NudgeKind.Neck, history.lastNeckRelief, settings.neckInterval)),
        )

        // No water nudges in the 2 hours before bed.
        if (prefs.eveningWindDown) {
            candidates.removeAll { it.kind.offersWater && isNearBedtime(it.at.toLocalDateTime(zone).time, prefs.bedtime) }
        }

        // Eyes + water close together -> one combo break at the earlier time (honoring combo snooze if any).
        val eyes = candidates.firstOrNull { it.kind == NudgeKind.Eyes }
        val water = candidates.firstOrNull { it.kind == NudgeKind.Water }
        if (prefs.bundleWithEyeBreaks && eyes != null && water != null && (eyes.at - water.at).absoluteValue <= COMBO_WINDOW) {
            candidates.remove(eyes); candidates.remove(water)
            val comboBase = minOf(eyes.at, water.at)
            val comboSnooze = nudgeHistory.snoozedUntil[NudgeKind.GazeAndSip]
            val comboAt = deferPastMeetings(
                if (comboSnooze != null && comboSnooze > comboBase) comboSnooze else comboBase,
                busyWindows,
            )
            candidates += Candidate(NudgeKind.GazeAndSip, comboAt)
        }

        val spacing = if (nudgeHistory.consecutiveIgnored >= BACKOFF_IGNORED_THRESHOLD) {
            BACKOFF_SPACING
        } else {
            MIN_SPACING
        }

        // Space them out, defer out of meetings/quiet hours/pause, keep inside work hours, obey daily cap.
        val planned = mutableListOf<PlannedNudge>()
        var earliest = Instant.DISTANT_PAST
        for (c in candidates.sortedWith(compareBy({ it.at }, { PRIORITY.indexOf(it.kind) }))) {
            if (planned.size >= remainingSlots) break
            val at = deferPastMeetings(maxOf(c.at, earliest), busyWindows)
            if (at >= workEnd) break
            if (prefs.eveningWindDown && c.kind.offersWater && isNearBedtime(at.toLocalDateTime(zone).time, prefs.bedtime)) {
                continue
            }
            planned += PlannedNudge(c.kind, at.toEpochMilliseconds())
            earliest = at + spacing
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
        public val BACKOFF_SPACING: Duration = 40.minutes
        public val COMBO_WINDOW: Duration = 10.minutes
        public val OVERDUE_LEAD: Duration = 5.minutes
        public val SNOOZE_DURATION: Duration = 15.minutes
        public const val BACKOFF_IGNORED_THRESHOLD: Int = 2
        public const val MAX_DAILY_NUDGES: Int = 8
    }
}

/** Summarizes today's `nudge_event` rows against relief history for [PlanNudgesUseCase]. */
public fun summarizeNudgeHistory(
    events: List<NudgeEvent>,
    relief: ReliefHistory,
    now: Instant,
): NudgeHistory {
    val sorted = events.sortedBy { it.at }
    val shownToday = sorted.count { it.type == NudgeEventType.Shown }

    val latestBreak = listOfNotNull(
        relief.lastEyeRelief,
        relief.lastWristRelief,
        relief.lastNeckRelief,
    ).maxOrNull()

    var consecutiveIgnored = 0
    for (event in sorted.asReversed()) {
        if (latestBreak != null && event.at <= latestBreak) break
        when (event.type) {
            NudgeEventType.Ignored -> consecutiveIgnored++
            NudgeEventType.Opened -> break
            NudgeEventType.Shown, NudgeEventType.Snoozed -> Unit
        }
    }

    val snoozedUntil = buildMap {
        for (kind in NudgeKind.entries) {
            val latestSnooze = sorted.lastOrNull { it.kind == kind && it.type == NudgeEventType.Snoozed } ?: continue
            val target = latestSnooze.at + PlanNudgesUseCase.SNOOZE_DURATION
            val actedAfter = sorted.any { it.kind == kind && it.type == NudgeEventType.Opened && it.at > latestSnooze.at }
            if (target > now && !actedAfter) {
                put(kind, target)
            }
        }
    }

    return NudgeHistory(
        shownToday = shownToday,
        consecutiveIgnored = consecutiveIgnored,
        snoozedUntil = snoozedUntil,
    )
}

/** Records a local-only nudge lifecycle event (`Shown`, `Opened`, `Snoozed`, `Ignored`). */
public class RecordNudgeEventUseCase(
    private val writer: NudgeEventWriter,
    private val ids: IdGenerator,
    private val time: TimeSource,
) {
    public suspend operator fun invoke(kind: NudgeKind, type: NudgeEventType): Result<Unit> {
        val now = time.clock.now()
        val day = now.toLocalDateTime(time.zone()).date
        return writer.record(
            NudgeEvent(
                id = ids.newId(),
                kind = kind,
                type = type,
                at = now,
                localDay = day,
            ),
        )
    }
}

/** Snoozes one nudge kind by 15 minutes (plan §14 Phase 9). */
public class SnoozeNudgeUseCase(
    private val writer: NudgeEventWriter,
    private val ids: IdGenerator,
    private val time: TimeSource,
) {
    public suspend operator fun invoke(kind: NudgeKind): Result<Unit> {
        val now = time.clock.now()
        val day = now.toLocalDateTime(time.zone()).date
        return writer.record(
            NudgeEvent(
                id = ids.newId(),
                kind = kind,
                type = NudgeEventType.Snoozed,
                at = now,
                localDay = day,
            ),
        )
    }
}

/** Pauses break nudges for 1h, 2h, or the rest of today, or resumes (`null`). */
public class PauseNudgesUseCase(
    private val prefsWriter: HydrationPrefsWriter,
    private val time: TimeSource,
) {
    public suspend operator fun invoke(option: PauseOption?): Result<Unit> {
        val now = time.clock.now()
        val zone = time.zone()
        val local = now.toLocalDateTime(zone)
        return prefsWriter.update { prefs ->
            val untilMs = when (option) {
                null -> null
                PauseOption.OneHour -> (now + 1.hours).toEpochMilliseconds()
                PauseOption.TwoHours -> (now + 2.hours).toEpochMilliseconds()
                PauseOption.RestOfToday -> {
                    val end = prefs.hoursFor(local.dayOfWeek)?.end ?: prefs.workEnd
                    val workEndMs = local.date.atTime(end).toInstant(zone).toEpochMilliseconds()
                    maxOf(workEndMs, (now + 1.hours).toEpochMilliseconds())
                }
            }
            prefs.copy(pausedUntilEpochMs = untilMs)
        }
    }
}

/** Observes optional anonymous 7-day nudge counts ("shown / acted on") for beta feedback. */
public class ObserveNudgeFeedbackCountsUseCase(
    private val reader: NudgeEventReader,
    private val time: TimeSource,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    public operator fun invoke(): Flow<NudgeFeedbackCounts> =
        time.observeToday().flatMapLatest { today ->
            reader.observeCounts(today.minus(DatePeriod(days = 6)), today)
        }
}

/**
 * Re-plans nudges whenever relief history (breaks, water), nudge events (snooze/ignored),
 * or settings change, and hands them to the platform scheduler. Not driven by a ticker, so
 * pending nudges are not pushed back.
 */
public class SyncNudgesUseCase(
    private val relief: ReliefHistoryReader,
    private val hydrationPrefs: HydrationPrefsReader,
    private val appearance: AppearanceReader,
    private val plan: PlanNudgesUseCase,
    private val scheduler: NudgeScheduler,
    private val time: TimeSource,
    private val calendar: CalendarEventsPort? = null,
    private val nudgeEvents: NudgeEventReader? = null,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    public operator fun invoke(): Flow<List<PlannedNudge>> =
        time.observeToday().flatMapLatest { today ->
            val eventsFlow = nudgeEvents?.observeDay(today) ?: flowOf(emptyList())
            combine(relief.observe(today), hydrationPrefs.observe(), appearance.observe(), eventsFlow) { h, p, a, events ->
                val now = time.clock.now()
                val zone = time.zone()
                val enabled = a.breakNudges && a.onboardingDone
                val dayHours = p.hoursFor(today.dayOfWeek)
                val workEnd = dayHours?.let { today.atTime(it.end).toInstant(zone) }
                val meetings = if (enabled && a.calendarShield && workEnd != null && now < workEnd && calendar?.hasPermission() == true) {
                    calendar.busyMeetings(now, workEnd)
                } else {
                    emptyList()
                }
                val nudgeHistory = summarizeNudgeHistory(events, h, now)
                plan(
                    now = now,
                    history = h,
                    prefs = p,
                    zone = zone,
                    enabled = enabled,
                    settings = p.strainSettings,
                    meetings = meetings,
                    nudgeHistory = nudgeHistory,
                ) to a.language.tag
            }
        }
            .distinctUntilChanged()
            .onEach { (nudges, lang) -> scheduler.replaceAll(nudges, lang) }
            .map { it.first }
}
