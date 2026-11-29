package app.flowpulse.feature.rituals

import androidx.compose.runtime.Immutable
import app.flowpulse.core.domain.model.Boundary
import app.flowpulse.core.domain.model.Milliliters
import app.flowpulse.core.domain.model.RitualKind
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

@Immutable
public data class PlayerState(
    val ritual: RitualKind,
    val trigger: Boundary?,
    val elapsedSec: Int = 0,
) {
    val totalSec: Int get() = ritual.duration.inWholeSeconds.toInt()
    val secondsLeft: Int get() = (totalSec - elapsedSec).coerceAtLeast(0)
    val progress: Float get() = elapsedSec.toFloat() / totalSec
    val isFinished: Boolean get() = elapsedSec >= totalSec
}

@Immutable
public data class RitualsUiState(
    val rituals: ImmutableList<RitualKind> = RitualKind.entries.toImmutableList(),
    val player: PlayerState? = null,
)

public sealed interface RitualsIntent {
    public data class Start(val ritual: RitualKind, val trigger: Boundary? = null) : RitualsIntent
    public data object EndEarly : RitualsIntent
}

public sealed interface RitualsEffect {
    public data class Done(val ritual: RitualKind, val waterLogged: Milliliters) : RitualsEffect
    public data object SaveFailed : RitualsEffect
}

/** Internal state changes. The reducer is pure and tested without mocks. */
public sealed interface RitualsPartial {
    public data class Started(val ritual: RitualKind, val trigger: Boundary?) : RitualsPartial
    public data object Ticked : RitualsPartial
    public data object Stopped : RitualsPartial
}

public fun interface Reducer<S, P> {
    public fun reduce(state: S, partial: P): S
}

public val RitualsReducer: Reducer<RitualsUiState, RitualsPartial> = Reducer { state, p ->
    when (p) {
        is RitualsPartial.Started -> state.copy(player = PlayerState(p.ritual, p.trigger))
        RitualsPartial.Ticked -> state.player?.let { state.copy(player = it.copy(elapsedSec = it.elapsedSec + 1)) } ?: state
        RitualsPartial.Stopped -> state.copy(player = null)
    }
}
