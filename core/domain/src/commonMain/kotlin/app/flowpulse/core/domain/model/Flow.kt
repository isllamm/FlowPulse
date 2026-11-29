package app.flowpulse.core.domain.model

import kotlin.math.roundToInt
import kotlin.time.Instant

public enum class Boundary { Commit, BuildWait, MeetingEnd, IdlePause }

public enum class SignalTier { Calendar, GitRelay, Lan, Manual }

/** An event from the laptop, calendar or the app itself. */
public sealed interface WorkstationSignal {
    public val at: Instant

    public data class FocusStarted(override val at: Instant) : WorkstationSignal
    public data class BoundaryOpened(val boundary: Boundary, override val at: Instant) : WorkstationSignal
    public data class MeetingStarted(override val at: Instant) : WorkstationSignal
    public data class MeetingEnded(override val at: Instant) : WorkstationSignal
    public data class BreakTaken(override val at: Instant) : WorkstationSignal
}

public sealed interface FlowState {
    public data object Focus : FlowState
    public data class BoundaryOpen(val boundary: Boundary, val since: Instant) : FlowState
    public data object Meeting : FlowState
}

/** A busy calendar event on the user's device (all-day, canceled and declined events excluded). */
public data class CalendarMeeting(
    val id: String,
    val start: Instant,
    val end: Instant,
) {
    public fun contains(instant: Instant): Boolean = instant >= start && instant < end
}

/** 7-day focus and boundary quality metrics for the Insights screen (plan §6). */
public data class WeeklyFocusStats(
    val focusProtectedSeconds: Long = 0,
    val boundariesHit: Int = 0,
    val ritualsCompleted: Int = 0,
    val boundaryRitualsCompleted: Int = 0,
) {
    /** Share of completed breaks that started at a natural boundary (0..100), or null when none yet. */
    public val boundaryBreakPercent: Int?
        get() = if (ritualsCompleted <= 0) null else ((boundaryRitualsCompleted * 100.0) / ritualsCompleted).roundToInt().coerceIn(0, 100)
}
