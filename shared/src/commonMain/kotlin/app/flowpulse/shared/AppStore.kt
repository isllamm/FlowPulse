package app.flowpulse.shared

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.flowpulse.core.domain.model.AppearancePrefs
import app.flowpulse.core.domain.model.ThemeMode
import app.flowpulse.core.domain.usecase.ObserveAppearanceUseCase
import app.flowpulse.core.domain.usecase.UpdateAppearanceUseCase
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

public sealed interface AppIntent {
    public data class SetTheme(val mode: ThemeMode) : AppIntent
    public data class SetReduceTransparency(val on: Boolean) : AppIntent
    public data class SetReduceMotion(val on: Boolean) : AppIntent
}

/** App-wide appearance. First launch = follow the system (decision in plan §0). */
public class AppStore(observe: ObserveAppearanceUseCase, private val update: UpdateAppearanceUseCase) : ViewModel() {
    public val appearance: StateFlow<AppearancePrefs> =
        observe().stateIn(viewModelScope, SharingStarted.Eagerly, AppearancePrefs())

    public fun onIntent(intent: AppIntent) {
        viewModelScope.launch {
            when (intent) {
                is AppIntent.SetTheme -> update { it.copy(themeMode = intent.mode) }
                is AppIntent.SetReduceTransparency -> update { it.copy(reduceTransparency = intent.on) }
                is AppIntent.SetReduceMotion -> update { it.copy(reduceMotion = intent.on) }
            }
        }
    }
}
