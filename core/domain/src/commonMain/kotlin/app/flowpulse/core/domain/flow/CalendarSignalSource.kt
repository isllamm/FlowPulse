package app.flowpulse.core.domain.flow

import app.flowpulse.core.domain.model.SignalTier
import app.flowpulse.core.domain.model.WorkstationSignal
import app.flowpulse.core.domain.port.AppearanceReader
import app.flowpulse.core.domain.port.CalendarEventsPort
import app.flowpulse.core.domain.port.FlowSignalSource
import app.flowpulse.core.domain.port.TimeSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Tier 1 connector (plan §1.3, §2): reads busy events from the on-device calendar.
 * Emits [WorkstationSignal.MeetingStarted] while a meeting is active and
 * [WorkstationSignal.MeetingEnded] when it finishes (opening a natural break boundary).
 */
public class CalendarSignalSource(
    private val calendar: CalendarEventsPort,
    private val appearance: AppearanceReader,
    private val time: TimeSource,
    private val pollInterval: Duration = 30.seconds,
) : FlowSignalSource {
    override val tier: SignalTier = SignalTier.Calendar

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun signals(): Flow<WorkstationSignal> {
        var inMeeting = false
        return appearance.observe()
            .map { it.calendarShield && it.onboardingDone }
            .distinctUntilChanged()
            .flatMapLatest { enabled ->
                flow {
                    if (!enabled) {
                        if (inMeeting) {
                            inMeeting = false
                            emit(WorkstationSignal.FocusStarted(time.clock.now()))
                        }
                        return@flow
                    }
                    while (true) {
                        val now = time.clock.now()
                        val meetings = if (calendar.hasPermission()) {
                            calendar.busyMeetings(now - 1.minutes, now + 2.hours)
                        } else {
                            emptyList()
                        }
                        val activeNow = meetings.any { it.contains(now) }
                        if (activeNow && !inMeeting) {
                            inMeeting = true
                            emit(WorkstationSignal.MeetingStarted(now))
                        } else if (!activeNow && inMeeting) {
                            inMeeting = false
                            emit(WorkstationSignal.MeetingEnded(now))
                        }
                        val nextEdge = meetings
                            .flatMap { listOf(it.start, it.end) }
                            .filter { it > now }
                            .minOrNull()
                        val wait = nextEdge?.let { (it - now).coerceIn(1.seconds, pollInterval) } ?: pollInterval
                        delay(wait)
                    }
                }
            }
    }
}
