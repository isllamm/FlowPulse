package app.flowpulse.shared

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.flowpulse.core.domain.model.AppLanguage
import app.flowpulse.core.domain.model.AppearancePrefs
import app.flowpulse.core.domain.model.Milliliters
import app.flowpulse.core.domain.model.ThemeMode
import app.flowpulse.core.domain.port.HealthPermissionPort
import app.flowpulse.core.domain.usecase.ObserveAppearanceUseCase
import app.flowpulse.core.domain.usecase.SetCalendarShieldUseCase
import app.flowpulse.core.domain.usecase.SetHealthSyncUseCase
import app.flowpulse.core.domain.usecase.UpdateAppearanceUseCase
import app.flowpulse.core.domain.usecase.UpdateHydrationPrefsUseCase
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

public sealed interface AppIntent {
    public data class SetTheme(val mode: ThemeMode) : AppIntent
    public data class SetReduceTransparency(val on: Boolean) : AppIntent
    public data class SetReduceMotion(val on: Boolean) : AppIntent
    public data class FinishOnboarding(val dailyGoal: Milliliters) : AppIntent
    public data class SetLockScreenGlance(val on: Boolean) : AppIntent
    public data class SetBreakNudges(val on: Boolean) : AppIntent
    public data class SetSoundOnSilent(val on: Boolean) : AppIntent
    public data class SetCalendarShield(val on: Boolean) : AppIntent
    public data class SetHealthSync(val on: Boolean) : AppIntent
    public data class SetLanguage(val language: AppLanguage) : AppIntent
}

public sealed interface AppEffect {
    public data object CalendarPermissionDenied : AppEffect
    public data object HealthUnavailable : AppEffect
    public data object HealthPermissionDenied : AppEffect
}

/**
 * App-wide appearance, permissions + onboarding. First launch = follow the system (plan §0).
 * `null` until preferences are loaded, so returning users never see onboarding flash.
 */
public class AppStore(
    observe: ObserveAppearanceUseCase,
    private val update: UpdateAppearanceUseCase,
    private val updateHydration: UpdateHydrationPrefsUseCase,
    private val setCalendarShield: SetCalendarShieldUseCase,
    private val setHealthSync: SetHealthSyncUseCase,
    private val healthPermissions: HealthPermissionPort,
) : ViewModel() {
    public val appearance: StateFlow<AppearancePrefs?> =
        observe().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _effects = Channel<AppEffect>(Channel.BUFFERED)
    public val effects: Flow<AppEffect> = _effects.receiveAsFlow()

    public fun onIntent(intent: AppIntent) {
        viewModelScope.launch {
            when (intent) {
                is AppIntent.SetTheme -> update { it.copy(themeMode = intent.mode) }
                is AppIntent.SetReduceTransparency -> update { it.copy(reduceTransparency = intent.on) }
                is AppIntent.SetReduceMotion -> update { it.copy(reduceMotion = intent.on) }
                is AppIntent.SetLockScreenGlance -> update { it.copy(lockScreenGlance = intent.on) }
                is AppIntent.SetBreakNudges -> update { it.copy(breakNudges = intent.on) }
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
                is AppIntent.FinishOnboarding -> {
                    updateHydration { it.copy(dailyGoal = intent.dailyGoal) }
                    update { it.copy(onboardingDone = true) }
                }
            }
        }
    }
}
