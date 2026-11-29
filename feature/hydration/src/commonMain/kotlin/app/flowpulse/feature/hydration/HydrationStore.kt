package app.flowpulse.feature.hydration

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.flowpulse.core.domain.model.DayHydration
import app.flowpulse.core.domain.model.LogSource
import app.flowpulse.core.domain.port.ChimePort
import app.flowpulse.core.domain.port.HapticsPort
import app.flowpulse.core.domain.port.TimeSource
import app.flowpulse.core.domain.usecase.LogCoffeeUseCase
import app.flowpulse.core.domain.usecase.LogWaterUseCase
import app.flowpulse.core.domain.usecase.ObserveTodayHydrationUseCase
import app.flowpulse.core.domain.usecase.UndoWaterLogUseCase
import app.flowpulse.core.domain.usecase.UpdateHydrationPrefsUseCase
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.toLocalDateTime

/**
 * MVI store. State comes from the database (single source of truth), so a log from the
 * Lock Screen or widget shows up here without extra code. Intents only write.
 */
public class HydrationStore(
    observeToday: ObserveTodayHydrationUseCase,
    private val logWater: LogWaterUseCase,
    private val logCoffee: LogCoffeeUseCase,
    private val undoLog: UndoWaterLogUseCase,
    private val updatePrefs: UpdateHydrationPrefsUseCase,
    private val haptics: HapticsPort,
    private val chime: ChimePort,
    private val time: TimeSource,
) : ViewModel() {

    public val state: StateFlow<HydrationUiState> = observeToday()
        .map { it.toUiState() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HydrationUiState())

    private val _effects = Channel<HydrationEffect>(Channel.BUFFERED)
    public val effects: Flow<HydrationEffect> = _effects.receiveAsFlow()

    public fun onIntent(intent: HydrationIntent) {
        viewModelScope.launch {
            when (intent) {
                is HydrationIntent.TapVessel -> logWater(intent.id.amount, LogSource.WaterTab)
                    .onSuccess { log ->
                        haptics.light(); chime.droplet()
                        _effects.send(HydrationEffect.Splash(log.amount))
                        _effects.send(HydrationEffect.ShowUndo(log.id, log.amount, isCoffee = false))
                    }
                    .onFailure { _effects.send(HydrationEffect.ShowSaveError) }

                HydrationIntent.LogCoffee -> logCoffee(LogSource.WaterTab)
                    .onSuccess { log ->
                        haptics.light()
                        _effects.send(HydrationEffect.ShowUndo(log.id, log.goalOffset, isCoffee = true))
                    }
                    .onFailure { _effects.send(HydrationEffect.ShowSaveError) }

                is HydrationIntent.SetBundling -> updatePrefs { it.copy(bundleWithEyeBreaks = intent.enabled) }
                is HydrationIntent.SetEveningWindDown -> updatePrefs { it.copy(eveningWindDown = intent.enabled) }
                is HydrationIntent.Undo -> undoLog(intent.logId)
            }
        }
    }

    private fun DayHydration.toUiState() = HydrationUiState(
        isLoading = false,
        logged = water,
        goal = prefs.dailyGoal,
        coffeeOffset = goalOffset,
        pace = pace,
        workStart = prefs.workStart,
        workEnd = prefs.workEnd,
        recentLogs = logs.asReversed().take(MAX_RECENT).map {
            LogUiModel(it.id, it.amount, it.beverage, it.loggedAt.toLocalDateTime(time.zone()).time)
        }.toImmutableList(),
        bundleWithEyeBreaks = prefs.bundleWithEyeBreaks,
        eveningWindDown = prefs.eveningWindDown,
    )

    private companion object { const val MAX_RECENT = 5 }
}
