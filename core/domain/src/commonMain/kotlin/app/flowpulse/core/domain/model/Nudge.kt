package app.flowpulse.core.domain.model

import kotlinx.datetime.LocalDate
import kotlin.time.Instant

public enum class NudgeKind(public val ritual: RitualKind, public val offersWater: Boolean) {
    Eyes(RitualKind.Gaze202020, offersWater = false),
    Water(RitualKind.GazeAndSip, offersWater = true),
    Wrists(RitualKind.CarpalGlide, offersWater = false),
    Neck(RitualKind.TechNeckOpener, offersWater = false),
    GazeAndSip(RitualKind.GazeAndSip, offersWater = true),
}

/** A local notification to show while the app is closed. Epoch millis: easy for Swift and WorkManager. */
public data class PlannedNudge(val kind: NudgeKind, val atEpochMs: Long)

/** Local-only lifecycle event for a break nudge (`nudge_event` table, plan §14 Phase 9). */
public enum class NudgeEventType { Shown, Opened, Snoozed, Ignored }

public data class NudgeEvent(
    val id: String,
    val kind: NudgeKind,
    val type: NudgeEventType,
    val at: Instant,
    val localDay: LocalDate,
)

/** Summary of today's nudge history feeding backoff, daily cap, and per-kind snooze in [PlanNudgesUseCase]. */
public data class NudgeHistory(
    val shownToday: Int = 0,
    val consecutiveIgnored: Int = 0,
    val snoozedUntil: Map<NudgeKind, Instant> = emptyMap(),
)

/** Optional anonymous counts for beta feedback ("nudges shown / acted on"). Never leaves the device automatically. */
public data class NudgeFeedbackCounts(
    val shown: Int = 0,
    val actedOn: Int = 0,
)

/** Pause durations offered on Flow, Settings, and notification actions (plan §14 Phase 9). */
public enum class PauseOption { OneHour, TwoHours, RestOfToday }
