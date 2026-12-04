package app.flowpulse.shared

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.flowpulse.core.domain.model.AppLanguage
import app.flowpulse.core.domain.model.AppearancePrefs
import app.flowpulse.core.domain.model.HydrationPrefs
import app.flowpulse.core.domain.model.Milliliters
import app.flowpulse.core.domain.model.NudgeFeedbackCounts
import app.flowpulse.core.domain.model.PauseOption
import app.flowpulse.core.domain.model.QuietWindow
import app.flowpulse.core.domain.model.StrainPreset
import app.flowpulse.core.domain.model.ThemeMode
import app.flowpulse.core.domain.model.VesselPreset
import app.flowpulse.core.domain.port.HealthPermissionPort
import app.flowpulse.core.domain.port.TimeSource
import app.flowpulse.core.domain.usecase.ObserveAppearanceUseCase
import app.flowpulse.core.domain.usecase.ObserveHydrationPrefsUseCase
import app.flowpulse.core.domain.usecase.ObserveNudgeFeedbackCountsUseCase
import app.flowpulse.core.domain.usecase.ObserveVesselPresetsUseCase
import app.flowpulse.core.domain.usecase.PauseNudgesUseCase
import app.flowpulse.core.domain.usecase.SetBreakNudgesUseCase
import app.flowpulse.core.domain.usecase.SetCalendarShieldUseCase
import app.flowpulse.core.domain.usecase.SetHealthSyncUseCase
import app.flowpulse.core.domain.usecase.SetLockScreenGlanceUseCase
import app.flowpulse.core.domain.usecase.UpdateAppearanceUseCase
import app.flowpulse.core.domain.usecase.UpdateHydrationPrefsUseCase
import app.flowpulse.core.domain.usecase.UpdateVesselPresetUseCase
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

public sealed interface AppIntent {
    public data class SetTheme(val mode: ThemeMode) : AppIntent
    public data class SetReduceTransparency(val on: Boolean) : AppIntent
    public data class SetReduceMotion(val on: Boolean) : AppIntent
    public data class FinishOnboarding(
        val dailyGoal: Milliliters,
        val workDays: Set<DayOfWeek>? = null,
        val workStart: LocalTime? = null,
        val workEnd: LocalTime? = null,
    ) : AppIntent
    public data class SetLockScreenGlance(val on: Boolean) : AppIntent
    public data class SetBreakNudges(val on: Boolean) : AppIntent
    public data class SetSoundOnSilent(val on: Boolean) : AppIntent
    public data class SetCalendarShield(val on: Boolean) : AppIntent
    public data class SetHealthSync(val on: Boolean) : AppIntent
    public data class SetLanguage(val language: AppLanguage) : AppIntent
    public data class SetDailyGoal(val goal: Milliliters) : AppIntent
    public data class ToggleWorkDay(val day: DayOfWeek) : AppIntent
    public data class SetWorkHours(val start: LocalTime, val end: LocalTime) : AppIntent
    public data class SetBedtime(val bedtime: LocalTime) : AppIntent
    public data class SetStrainPreset(val preset: StrainPreset) : AppIntent
    public data class SetBundleWithEyeBreaks(val on: Boolean) : AppIntent
    public data class SetEveningWindDown(val on: Boolean) : AppIntent
    public data class SetVesselVolume(val id: String, val amount: Milliliters) : AppIntent
    public data class PauseNudges(val option: PauseOption?) : AppIntent
    public data class SetDaysOff(val days: Int) : AppIntent
    public data class SetDayOffUntil(val until: LocalDate?) : AppIntent
    public data class SetQuietWindow(val window: QuietWindow?) : AppIntent
}

public sealed interface AppEffect {
    public data object CalendarPermissionDenied : AppEffect
    public data object HealthUnavailable : AppEffect
    public data object HealthPermissionDenied : AppEffect
    public data object NotificationPermissionDenied : AppEffect
}

/**
 * App-wide appearance, schedule, permissions + onboarding. First launch = follow the system (plan §0).
 * `null` until preferences are loaded, so returning users never see onboarding flash.
 */
public class AppStore(
    observe: ObserveAppearanceUseCase,
    private val update: UpdateAppearanceUseCase,
    private val updateHydration: UpdateHydrationPrefsUseCase,
    private val setCalendarShield: SetCalendarShieldUseCase,
    private val setHealthSync: SetHealthSyncUseCase,
    private val healthPermissions: HealthPermissionPort,
    private val setBreakNudges: SetBreakNudgesUseCase? = null,
    private val setLockScreenGlance: SetLockScreenGlanceUseCase? = null,
    observeHydrationPrefs: ObserveHydrationPrefsUseCase? = null,
    observeVesselPresets: ObserveVesselPresetsUseCase? = null,
    private val updateVesselPreset: UpdateVesselPresetUseCase? = null,
    private val pauseNudges: PauseNudgesUseCase? = null,
    observeNudgeCounts: ObserveNudgeFeedbackCountsUseCase? = null,
    private val time: TimeSource = TimeSource.System,
) : ViewModel() {
    public val appearance: StateFlow<AppearancePrefs?> =
        observe().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    public val hydrationPrefs: StateFlow<HydrationPrefs> =
        (observeHydrationPrefs?.invoke() ?: flowOf(HydrationPrefs()))
            .stateIn(viewModelScope, SharingStarted.Eagerly, HydrationPrefs())

    public val vesselPresets: StateFlow<List<VesselPreset>> =
        (observeVesselPresets?.invoke() ?: flowOf(VesselPreset.Defaults))
            .stateIn(viewModelScope, SharingStarted.Eagerly, VesselPreset.Defaults)

    public val nudgeCounts: StateFlow<NudgeFeedbackCounts> =
        (observeNudgeCounts?.invoke() ?: flowOf(NudgeFeedbackCounts()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NudgeFeedbackCounts())

    private val _effects = Channel<AppEffect>(Channel.BUFFERED)
    public val effects: Flow<AppEffect> = _effects.receiveAsFlow()

    public fun onIntent(intent: AppIntent) {
        viewModelScope.launch {
            when (intent) {
                is AppIntent.SetTheme -> update { it.copy(themeMode = intent.mode) }
                is AppIntent.SetReduceTransparency -> update { it.copy(reduceTransparency = intent.on) }
                is AppIntent.SetReduceMotion -> update { it.copy(reduceMotion = intent.on) }
                is AppIntent.SetLockScreenGlance -> {
                    val uc = setLockScreenGlance
                    if (uc != null) {
                        uc(intent.on).onSuccess { active ->
                            if (intent.on && !active) _effects.send(AppEffect.NotificationPermissionDenied)
                        }
                    } else {
                        update { it.copy(lockScreenGlance = intent.on) }
                    }
                }
                is AppIntent.SetBreakNudges -> {
                    val uc = setBreakNudges
                    if (uc != null) {
                        uc(intent.on).onSuccess { active ->
                            if (intent.on && !active) _effects.send(AppEffect.NotificationPermissionDenied)
                        }
                    } else {
                        update { it.copy(breakNudges = intent.on) }
                    }
                }
                is AppIntent.SetSoundOnSilent -> update { it.copy(soundOnSilent = intent.on) }
                is AppIntent.SetCalendarShield -> {
                    setCalendarShield(intent.on).onSuccess { active ->
                        if (intent.on && !active) _effects.send(AppEffect.CalendarPermissionDenied)
                    }
                }
                is AppIntent.SetHealthSync -> {
                    if (intent.on && !healthPermissions.isAvailable()) {
                        setHealthSync(false)
                        _effects.send(AppEffect.HealthUnavailable)
                    } else {
                        setHealthSync(intent.on).onSuccess { active ->
                            if (intent.on && !active) _effects.send(AppEffect.HealthPermissionDenied)
                        }
                    }
                }
                is AppIntent.SetLanguage -> update { it.copy(language = intent.language) }
                is AppIntent.SetDailyGoal -> updateHydration {
                    it.copy(dailyGoal = Milliliters(intent.goal.value.coerceIn(1_000, 4_000)))
                }
                is AppIntent.ToggleWorkDay -> updateHydration { prefs ->
                    val next = if (intent.day in prefs.workDays) prefs.workDays - intent.day else prefs.workDays + intent.day
                    prefs.copy(workDays = next)
                }
                is AppIntent.SetWorkHours -> {
                    if (intent.end > intent.start) {
                        updateHydration { it.copy(workStart = intent.start, workEnd = intent.end) }
                    }
                }
                is AppIntent.SetBedtime -> updateHydration { it.copy(bedtime = intent.bedtime) }
                is AppIntent.SetStrainPreset -> updateHydration { it.copy(strainPreset = intent.preset) }
                is AppIntent.SetBundleWithEyeBreaks -> updateHydration { it.copy(bundleWithEyeBreaks = intent.on) }
                is AppIntent.SetEveningWindDown -> updateHydration { it.copy(eveningWindDown = intent.on) }
                is AppIntent.SetVesselVolume -> updateVesselPreset?.invoke(intent.id, intent.amount)
                is AppIntent.PauseNudges -> pauseNudges?.invoke(intent.option)
                is AppIntent.SetDaysOff -> {
                    val today = time.clock.now().toLocalDateTime(time.zone()).date
                    val until = if (intent.days <= 0) null else today.plus(DatePeriod(days = intent.days - 1))
                    updateHydration { it.copy(dayOffUntil = until) }
                }
                is AppIntent.SetDayOffUntil -> updateHydration { it.copy(dayOffUntil = intent.until) }
                is AppIntent.SetQuietWindow -> updateHydration { it.copy(quietWindow = intent.window) }
                is AppIntent.FinishOnboarding -> {
                    updateHydration { current ->
                        current.copy(
                            dailyGoal = intent.dailyGoal,
                            workDays = intent.workDays ?: current.workDays,
                            workStart = intent.workStart ?: current.workStart,
                            workEnd = intent.workEnd ?: current.workEnd,
                        )
                    }
                    update { it.copy(onboardingDone = true) }
                }
            }
        }
    }
}
