package app.flowpulse.feature.flowsession

import androidx.compose.runtime.Immutable
import app.flowpulse.core.domain.model.Boundary
import app.flowpulse.core.domain.model.PauseOption
import app.flowpulse.core.domain.model.RitualKind
import app.flowpulse.core.domain.model.StrainKind
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime

public enum class StrainStatus { Ok, Soon, Due }

@Immutable
public data class StrainUi(val kind: StrainKind, val ratio: Float, val status: StrainStatus)

public sealed interface FlowUi {
    public data object Focus : FlowUi
    public data class BoundaryOpen(val boundary: Boundary) : FlowUi
    public data object Meeting : FlowUi
}

@Immutable
public data class SuggestionUi(val ritual: RitualKind, val isCombo: Boolean)

@Immutable
public data class FlowUiState(
    val isLoading: Boolean = true,
    val flow: FlowUi = FlowUi.Focus,
    val readiness: Float = 1f,
    val strain: ImmutableList<StrainUi> = persistentListOf(),
    val suggestion: SuggestionUi? = null,
    val sessionMinutes: Long = 0,
    val breaksToday: Int = 0,
    val now: LocalDateTime? = null,
    val pausedUntil: LocalTime? = null,
    val isDayOff: Boolean = false,
)

public sealed interface FlowIntent {
    public data object StartSuggestion : FlowIntent
    public data object SnoozeSuggestion : FlowIntent
    public data object Dismiss : FlowIntent
    public data class Pause(val option: PauseOption?) : FlowIntent
}

public sealed interface FlowEffect {
    public data class OpenRitual(val ritual: RitualKind, val trigger: Boundary?) : FlowEffect
}
