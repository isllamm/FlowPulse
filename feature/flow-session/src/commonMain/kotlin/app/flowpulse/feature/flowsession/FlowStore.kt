package app.flowpulse.feature.flowsession

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.flowpulse.core.domain.model.Debt
import app.flowpulse.core.domain.model.FlowState
import app.flowpulse.core.domain.model.NudgeKind
import app.flowpulse.core.domain.model.RitualKind
import app.flowpulse.core.domain.model.RitualSuggestion
import app.flowpulse.core.domain.model.StrainKind
import app.flowpulse.core.domain.model.WorkstationSignal
import app.flowpulse.core.domain.port.ChimePort
import app.flowpulse.core.domain.port.HapticsPort
import app.flowpulse.core.domain.port.TimeSource
import app.flowpulse.core.domain.usecase.EvaluateBoundaryUseCase
import app.flowpulse.core.domain.usecase.ObserveFlowStateUseCase
import app.flowpulse.core.domain.usecase.ObserveHydrationPrefsUseCase
import app.flowpulse.core.domain.usecase.ObserveStrainUseCase
import app.flowpulse.core.domain.usecase.ObserveTodaySummaryUseCase
import app.flowpulse.core.domain.usecase.PauseNudgesUseCase
import app.flowpulse.core.domain.usecase.SendSignalUseCase
import app.flowpulse.core.domain.usecase.SnoozeNudgeUseCase
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

public class FlowStore(
    observeFlow: ObserveFlowStateUseCase,
    observeStrain: ObserveStrainUseCase,
    observePrefs: ObserveHydrationPrefsUseCase,
    observeSummary: ObserveTodaySummaryUseCase,
    private val evaluate: EvaluateBoundaryUseCase,
    private val sendSignal: SendSignalUseCase,
    private val haptics: HapticsPort,
    private val chime: ChimePort,
    private val time: TimeSource,
    private val snoozeNudge: SnoozeNudgeUseCase? = null,
    private val pauseNudges: PauseNudgesUseCase? = null,
) : ViewModel() {

    private val flowState = observeFlow().shareIn(viewModelScope, SharingStarted.Eagerly, replay = 1)

    public val state: StateFlow<FlowUiState> =
        combine(flowState, observeStrain(), observePrefs(), observeSummary()) { flow, strain, prefs, summary ->
            val now = time.clock.now()
            val zone = time.zone()
            val local = now.toLocalDateTime(zone)
            val suggestion = evaluate(flow, strain, prefs, now, zone)
            val pausedUntil = prefs.pausedUntilEpochMs
                ?.takeIf { it > now.toEpochMilliseconds() }
                ?.let { Instant.fromEpochMilliseconds(it).toLocalDateTime(zone).time }
            FlowUiState(
                sessionMinutes = summary.sessionMinutes,
                breaksToday = summary.breaks,
                now = local,
                isLoading = false,
                flow = flow.toUi(),
                readiness = 1f - StrainKind.entries.map { (strain[it] ?: Debt.None).ratio.coerceAtMost(1f) }.average().toFloat(),
                strain = StrainKind.entries.map { kind ->
                    val d = strain[kind] ?: Debt.None
                    StrainUi(kind, d.ratio, when { d.isDue -> StrainStatus.Due; d.isSoon -> StrainStatus.Soon; else -> StrainStatus.Ok })
                }.toImmutableList(),
                suggestion = suggestion.toUi(),
                pausedUntil = pausedUntil,
                isDayOff = prefs.isOnVacation(local.date) || prefs.hoursFor(local.dayOfWeek) == null,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FlowUiState())

    private val _effects = Channel<FlowEffect>(Channel.BUFFERED)
    public val effects: Flow<FlowEffect> = _effects.receiveAsFlow()

    init {
        // Gentle cue when a break opens. Never during focus or meetings.
        flowState.distinctUntilChangedBy { it is FlowState.BoundaryOpen }
            .onEach { if (it is FlowState.BoundaryOpen) { haptics.light(); chime.boundaryOpen() } }
            .launchIn(viewModelScope)
    }

    public fun onIntent(intent: FlowIntent) {
        viewModelScope.launch {
            when (intent) {
                FlowIntent.StartSuggestion -> {
                    val s = state.value.suggestion ?: return@launch
                    val trigger = (state.value.flow as? FlowUi.BoundaryOpen)?.boundary
                    _effects.send(FlowEffect.OpenRitual(s.ritual, trigger))
                }
                FlowIntent.SnoozeSuggestion -> {
                    val s = state.value.suggestion
                    if (s != null) {
                        val kind = when {
                            s.isCombo -> NudgeKind.GazeAndSip
                            s.ritual == RitualKind.Gaze202020 -> NudgeKind.Eyes
                            s.ritual == RitualKind.GazeAndSip -> NudgeKind.Water
                            s.ritual == RitualKind.CarpalGlide -> NudgeKind.Wrists
                            else -> NudgeKind.Neck
                        }
                        snoozeNudge?.invoke(kind)
                    }
                    sendSignal(WorkstationSignal.FocusStarted(time.clock.now()))
                }
                FlowIntent.Dismiss -> sendSignal(WorkstationSignal.FocusStarted(time.clock.now()))
                is FlowIntent.Pause -> pauseNudges?.invoke(intent.option)
            }
        }
    }

    private fun FlowState.toUi(): FlowUi = when (this) {
        FlowState.Focus -> FlowUi.Focus
        FlowState.Meeting -> FlowUi.Meeting
        is FlowState.BoundaryOpen -> FlowUi.BoundaryOpen(boundary)
    }

    private fun RitualSuggestion.toUi(): SuggestionUi? = when (this) {
        RitualSuggestion.None -> null
        RitualSuggestion.GazeAndSipCombo -> SuggestionUi(RitualKind.GazeAndSip, isCombo = true)
        is RitualSuggestion.Single -> SuggestionUi(ritual, isCombo = false)
    }
}
