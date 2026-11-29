package app.flowpulse.core.domain.model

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
