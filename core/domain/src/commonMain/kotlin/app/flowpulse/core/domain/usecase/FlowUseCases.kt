package app.flowpulse.core.domain.usecase

import app.flowpulse.core.domain.model.Debt
import app.flowpulse.core.domain.model.FlowState
import app.flowpulse.core.domain.model.HydrationPrefs
import app.flowpulse.core.domain.model.RitualKind
import app.flowpulse.core.domain.model.RitualSuggestion
import app.flowpulse.core.domain.model.SignalTier
import app.flowpulse.core.domain.model.StrainKind
import app.flowpulse.core.domain.model.StrainSnapshot
import app.flowpulse.core.domain.model.WorkstationSignal
import app.flowpulse.core.domain.model.debt
import app.flowpulse.core.domain.port.FlowSignalSource
import app.flowpulse.core.domain.port.SignalSink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * Merges every connector into one flow state.
 * With an app-wide [scope] the state is shared, so the Lock Screen, widgets and screens
 * all see the same current state (not a fresh "Focus" per subscriber).
 */
public class ObserveFlowStateUseCase(
    private val sources: Set<FlowSignalSource>,
    scope: CoroutineScope? = null,
) {
    private fun cold(): Flow<FlowState> =
        sources.map { it.signals() }.merge()
            .scan<WorkstationSignal, FlowState>(FlowState.Focus) { state, signal -> reduceFlow(state, signal) }
            .distinctUntilChanged()

    private val shared: StateFlow<FlowState>? = scope?.let { cold().stateIn(it, SharingStarted.Eagerly, FlowState.Focus) }

    public operator fun invoke(): Flow<FlowState> = shared ?: cold()
}

/** Atomic snapshot of current [FlowState] and the highest active [SignalTier] that produced it. */
public data class FlowWithTier(
    val state: FlowState = FlowState.Focus,
    val tier: SignalTier = SignalTier.Manual,
)

/**
 * Tracks both [FlowState] and active [SignalTier] atomically in a single stream so session tracking
 * never sees a state transition before its source tier updates.
 */
public class ObserveActiveSignalTierUseCase(
    private val sources: Set<FlowSignalSource>,
    scope: CoroutineScope? = null,
) {
    private fun cold(): Flow<FlowWithTier> =
        sources.map { source -> source.signals().map { it to source.tier } }.merge()
            .scan(FlowWithTier()) { current, (signal, incomingTier) ->
                val nextTier = if (tierRank(incomingTier) >= tierRank(current.tier)) incomingTier else current.tier
                FlowWithTier(state = reduceFlow(current.state, signal), tier = nextTier)
            }
            .distinctUntilChanged()

    private val shared: StateFlow<FlowWithTier>? = scope?.let { cold().stateIn(it, SharingStarted.Eagerly, FlowWithTier()) }

    public operator fun invoke(): Flow<FlowWithTier> = shared ?: cold()

    private fun tierRank(tier: SignalTier): Int = when (tier) {
        SignalTier.Manual -> 0
        SignalTier.Calendar -> 1
        SignalTier.GitRelay -> 2
        SignalTier.Lan -> 3
    }
}

internal fun reduceFlow(state: FlowState, signal: WorkstationSignal): FlowState = when (signal) {
    is WorkstationSignal.FocusStarted -> FlowState.Focus
    is WorkstationSignal.BreakTaken -> FlowState.Focus
    is WorkstationSignal.MeetingStarted -> FlowState.Meeting
    is WorkstationSignal.MeetingEnded ->
        FlowState.BoundaryOpen(app.flowpulse.core.domain.model.Boundary.MeetingEnd, signal.at)
    // A boundary during a meeting does not interrupt the meeting.
    is WorkstationSignal.BoundaryOpened ->
        if (state is FlowState.Meeting) state else FlowState.BoundaryOpen(signal.boundary, signal.at)
}

/** Sends a signal from inside the app, e.g. after a break, or from the debug panel. */
public class SendSignalUseCase(private val sink: SignalSink) {
    public suspend operator fun invoke(signal: WorkstationSignal): Unit = sink.send(signal)
}

/**
 * Decides what to suggest. Rules (plan §3.4):
 * - Focus or Meeting -> stay quiet.
 * - Boundary + eyes and water >= 0.85 + bundling on (and not winding down) -> Gaze + Sip combo.
 * - Boundary + any debt due -> one ritual for the highest debt.
 * - Within 2h of bedtime + wind-down on -> no water suggestions.
 */
public class EvaluateBoundaryUseCase {
    public operator fun invoke(
        state: FlowState,
        strain: StrainSnapshot,
        prefs: HydrationPrefs,
        now: Instant,
        zone: TimeZone,
    ): RitualSuggestion {
        if (state !is FlowState.BoundaryOpen) return RitualSuggestion.None
        val local = now.toLocalDateTime(zone)
        if (prefs.isPausedAt(now) || prefs.isOnVacation(local.date) || prefs.quietWindow?.contains(local.time) == true) {
            return RitualSuggestion.None
        }

        val windingDown = prefs.eveningWindDown && isNearBedtime(local.time, prefs.bedtime)
        val eyes = strain.debt(StrainKind.Eyes)
        val water = strain.debt(StrainKind.Water)

        if (prefs.bundleWithEyeBreaks && !windingDown &&
            eyes.ratio >= Debt.COMBO_THRESHOLD && water.ratio >= Debt.COMBO_THRESHOLD
        ) return RitualSuggestion.GazeAndSipCombo

        val candidates = strain
            .filterKeys { !(windingDown && it == StrainKind.Water) }
            .filterValues { it.isDue }
        val worst = candidates.maxByOrNull { it.value.ratio } ?: return RitualSuggestion.None
        return RitualSuggestion.Single(ritualFor(worst.key), worst.key)
    }

    private fun ritualFor(kind: StrainKind): RitualKind = when (kind) {
        StrainKind.Eyes -> RitualKind.Gaze202020
        StrainKind.Water -> RitualKind.GazeAndSip
        StrainKind.Wrists -> RitualKind.CarpalGlide
        StrainKind.Neck -> RitualKind.TechNeckOpener
    }
}

internal fun isNearBedtime(now: LocalTime, bedtime: LocalTime): Boolean {
    val nowMin = now.hour * 60 + now.minute
    val bedMin = bedtime.hour * 60 + bedtime.minute
    val startMin = bedMin - 120
    return if (startMin >= 0) nowMin in startMin until bedMin
    else nowMin >= startMin + 24 * 60 || nowMin < bedMin // bedtime shortly after midnight
}
