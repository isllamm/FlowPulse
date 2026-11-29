package app.flowpulse.shared

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.flowpulse.core.domain.model.AppLanguage
import app.flowpulse.core.domain.model.AppearancePrefs
import app.flowpulse.core.domain.model.Milliliters
import app.flowpulse.core.domain.model.ThemeMode
import app.flowpulse.core.domain.usecase.ObserveAppearanceUseCase
import app.flowpulse.core.domain.usecase.UpdateAppearanceUseCase
import app.flowpulse.core.domain.usecase.UpdateHydrationPrefsUseCase
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

public sealed interface AppIntent {
    public data class SetTheme(val mode: ThemeMode) : AppIntent
    public data class SetReduceTransparency(val on: Boolean) : AppIntent
    public data class SetReduceMotion(val on: Boolean) : AppIntent
    public data class FinishOnboarding(val dailyGoal: Milliliters) : AppIntent
    public data class SetLockScreenGlance(val on: Boolean) : AppIntent
    public data class SetBreakNudges(val on: Boolean) : AppIntent
    public data class SetLanguage(val language: AppLanguage) : AppIntent
}

/**
 * App-wide appearance + onboarding. First launch = follow the system (plan §0).
 * `null` until preferences are loaded, so returning users never see onboarding flash.
 */
public class AppStore(
    observe: ObserveAppearanceUseCase,
    private val update: UpdateAppearanceUseCase,
    private val updateHydration: UpdateHydrationPrefsUseCase,
) : ViewModel() {
    public val appearance: StateFlow<AppearancePrefs?> =
        observe().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    public fun onIntent(intent: AppIntent) {
        viewModelScope.launch {
            when (intent) {
                is AppIntent.SetTheme -> update { it.copy(themeMode = intent.mode) }
                is AppIntent.SetReduceTransparency -> update { it.copy(reduceTransparency = intent.on) }
                is AppIntent.SetReduceMotion -> update { it.copy(reduceMotion = intent.on) }
                is AppIntent.SetLockScreenGlance -> update { it.copy(lockScreenGlance = intent.on) }
                is AppIntent.SetBreakNudges -> update { it.copy(breakNudges = intent.on) }
                is AppIntent.SetLanguage -> update { it.copy(language = intent.language) }
                is AppIntent.FinishOnboarding -> {
                    updateHydration { it.copy(dailyGoal = intent.dailyGoal) }
                    update { it.copy(onboardingDone = true) }
                }
            }
        }
    }
}
