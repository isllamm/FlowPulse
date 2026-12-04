package app.flowpulse.feature.rituals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.flowpulse.core.domain.model.Debt
import app.flowpulse.core.domain.port.ChimePort
import app.flowpulse.core.domain.port.HapticsPort
import app.flowpulse.core.domain.usecase.CompleteRitualUseCase
import app.flowpulse.core.domain.usecase.ObserveStrainUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** The player is local UI state (not in the DB), so this store uses a reducer. */
public class RitualsStore(
    private val complete: CompleteRitualUseCase,
    private val haptics: HapticsPort,
    private val chime: ChimePort,
    private val tick: Duration = 1.seconds,
    private val observeStrain: ObserveStrainUseCase? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(RitualsUiState())
    public val state: StateFlow<RitualsUiState> = _state.asStateFlow()

    private val _effects = Channel<RitualsEffect>(Channel.BUFFERED)
    public val effects: Flow<RitualsEffect> = _effects.receiveAsFlow()

    private var timer: Job? = null

    public fun onIntent(intent: RitualsIntent) {
        when (intent) {
            is RitualsIntent.Start -> start(intent)
            RitualsIntent.EndEarly -> { timer?.cancel(); reduce(RitualsPartial.Stopped) }
        }
    }

    private fun start(intent: RitualsIntent.Start) {
        timer?.cancel()
        reduce(RitualsPartial.Started(intent.ritual, intent.trigger))
        haptics.light()
        timer = viewModelScope.launch {
            while (_state.value.player?.isFinished == false) {
                delay(tick)
                reduce(RitualsPartial.Ticked)
            }
            val player = _state.value.player ?: return@launch
            val peakDebt = observeStrain?.let { obs ->
                try {
                    obs().first()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    null
                }
                    ?.filterKeys { it in player.ritual.relieves }
                    ?.values?.maxOrNull()
            } ?: Debt.of(1f)
            complete(player.ritual, player.trigger, peakDebt)
                .onSuccess {
                    haptics.success(); chime.ritualDone()
                    _effects.send(RitualsEffect.Done(player.ritual, player.ritual.waterLogged))
                }
                .onFailure { _effects.send(RitualsEffect.SaveFailed) }
            reduce(RitualsPartial.Stopped)
        }
    }

    private fun reduce(p: RitualsPartial) = _state.update { RitualsReducer.reduce(it, p) }
}
