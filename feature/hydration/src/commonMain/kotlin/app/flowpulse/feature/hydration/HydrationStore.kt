package app.flowpulse.feature.hydration

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.flowpulse.core.domain.model.BeverageType
import app.flowpulse.core.domain.model.DayHydration
import app.flowpulse.core.domain.model.LogSource
import app.flowpulse.core.domain.model.VesselPreset
import app.flowpulse.core.domain.port.ChimePort
import app.flowpulse.core.domain.port.HapticsPort
import app.flowpulse.core.domain.port.TimeSource
import app.flowpulse.core.domain.usecase.LogCoffeeUseCase
import app.flowpulse.core.domain.usecase.LogWaterUseCase
import app.flowpulse.core.domain.usecase.ObserveTodayHydrationUseCase
import app.flowpulse.core.domain.usecase.ObserveVesselPresetsUseCase
import app.flowpulse.core.domain.usecase.UndoWaterLogUseCase
import app.flowpulse.core.domain.usecase.UpdateHydrationPrefsUseCase
import app.flowpulse.core.domain.usecase.UpdateWaterLogUseCase
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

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
    observeVessels: ObserveVesselPresetsUseCase? = null,
    private val updateLog: UpdateWaterLogUseCase? = null,
) : ViewModel() {

    private val selectedBeverage = MutableStateFlow(BeverageType.Water)
    private val vesselsFlow: Flow<List<VesselPreset>> =
        observeVessels?.invoke() ?: flowOf(VesselPreset.Defaults)

    public val state: StateFlow<HydrationUiState> =
        combine(observeToday(), vesselsFlow, selectedBeverage) { day, vessels, bev ->
            day.toUiState(vessels, bev)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HydrationUiState())

    private val _effects = Channel<HydrationEffect>(Channel.BUFFERED)
    public val effects: Flow<HydrationEffect> = _effects.receiveAsFlow()

    public fun onIntent(intent: HydrationIntent) {
        viewModelScope.launch {
            when (intent) {
                is HydrationIntent.TapVessel -> logDrink(intent.id.amount, selectedBeverage.value, null)

                is HydrationIntent.TapPreset -> logDrink(intent.preset.amount, intent.beverage, null)

                is HydrationIntent.SelectBeverage -> {
                    if (intent.beverage != BeverageType.CoffeeTea) {
                        selectedBeverage.value = intent.beverage
                    }
                }

                is HydrationIntent.LogCustom -> {
                    val at = intent.time?.let(::todayInstantAt)
                    if (intent.beverage == BeverageType.CoffeeTea) {
                        logCoffee(LogSource.WaterTab, loggedAt = at)
                            .onSuccess { log ->
                                haptics.light()
                                _effects.send(HydrationEffect.ShowUndo(log.id, log.goalOffset, isCoffee = true))
                            }
                            .onFailure { _effects.send(HydrationEffect.ShowSaveError) }
                    } else {
                        logDrink(intent.amount, intent.beverage, at)
                    }
                }

                HydrationIntent.LogCoffee -> logCoffee(LogSource.WaterTab)
                    .onSuccess { log ->
                        haptics.light()
                        _effects.send(HydrationEffect.ShowUndo(log.id, log.goalOffset, isCoffee = true))
                    }
                    .onFailure { _effects.send(HydrationEffect.ShowSaveError) }

                is HydrationIntent.SetBundling -> updatePrefs { it.copy(bundleWithEyeBreaks = intent.enabled) }
                    .onFailure { _effects.send(HydrationEffect.ShowSaveError) }

                is HydrationIntent.SetEveningWindDown -> updatePrefs { it.copy(eveningWindDown = intent.enabled) }
                    .onFailure { _effects.send(HydrationEffect.ShowSaveError) }

                is HydrationIntent.Undo -> undoLog(intent.logId)
                    .onFailure { _effects.send(HydrationEffect.ShowSaveError) }

                is HydrationIntent.DeleteLog -> undoLog(intent.logId)
                    .onFailure { _effects.send(HydrationEffect.ShowSaveError) }

                is HydrationIntent.EditLog -> {
                    val uc = updateLog ?: return@launch
                    uc(intent.logId, intent.amount, intent.beverage, todayInstantAt(intent.time))
                        .onSuccess { haptics.light() }
                        .onFailure { _effects.send(HydrationEffect.ShowSaveError) }
                }
            }
        }
    }

    private suspend fun logDrink(
        amount: app.flowpulse.core.domain.model.Milliliters,
        beverage: BeverageType,
        at: Instant?,
    ) {
        logWater(amount, LogSource.WaterTab, beverage = beverage, loggedAt = at)
            .onSuccess { log ->
                haptics.light(); chime.droplet()
                _effects.send(HydrationEffect.Splash(log.amount))
                _effects.send(HydrationEffect.ShowUndo(log.id, log.amount, isCoffee = false))
            }
            .onFailure { _effects.send(HydrationEffect.ShowSaveError) }
    }

    private fun todayInstantAt(localTime: LocalTime): Instant {
        val zone = time.zone()
        val now = time.clock.now()
        val today = now.toLocalDateTime(zone).date
        return today.atTime(localTime).toInstant(zone)
    }

    private fun DayHydration.toUiState(vessels: List<VesselPreset>, bev: BeverageType): HydrationUiState {
        val hours = prefs.hoursFor(day.dayOfWeek)
        return HydrationUiState(
            isLoading = false,
            logged = water,
            goal = prefs.dailyGoal,
            coffeeOffset = goalOffset,
            pace = pace,
            isDayOff = hours == null,
            workStart = hours?.start ?: prefs.workStart,
            workEnd = hours?.end ?: prefs.workEnd,
            vesselPresets = vessels.map { VesselUiModel(it.id, it.labelKey, it.amount) }.toImmutableList(),
            selectedBeverage = bev,
            recentLogs = logs.asReversed().take(MAX_RECENT).map {
                LogUiModel(it.id, it.amount, it.beverage, it.loggedAt.toLocalDateTime(time.zone()).time, it.goalOffset)
            }.toImmutableList(),
            bundleWithEyeBreaks = prefs.bundleWithEyeBreaks,
            eveningWindDown = prefs.eveningWindDown,
        )
    }

    private companion object { const val MAX_RECENT = 20 }
}
