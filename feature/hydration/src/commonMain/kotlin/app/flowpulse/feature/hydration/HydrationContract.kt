package app.flowpulse.feature.hydration

import androidx.compose.runtime.Immutable
import app.flowpulse.core.domain.model.BeverageType
import app.flowpulse.core.domain.model.LogId
import app.flowpulse.core.domain.model.Milliliters
import app.flowpulse.core.domain.model.PaceStatus
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.datetime.LocalTime

public enum class VesselId(public val amount: Milliliters) {
    Sip(Milliliters(100)), Glass(Milliliters(250)), Bottle(Milliliters(500))
}

@Immutable
public data class LogUiModel(val id: LogId, val amount: Milliliters, val beverage: BeverageType, val time: LocalTime)

/** Data only. Animation state (bubbles, wave) lives in the Composable. */
@Immutable
public data class HydrationUiState(
    val isLoading: Boolean = true,
    val logged: Milliliters = Milliliters.Zero,
    val goal: Milliliters = Milliliters(2_000),
    val coffeeOffset: Milliliters = Milliliters.Zero,
    val pace: PaceStatus = PaceStatus.OnTrack,
    val workStart: LocalTime = LocalTime(9, 0),
    val workEnd: LocalTime = LocalTime(18, 0),
    val vessels: ImmutableList<VesselId> = persistentListOf(VesselId.Sip, VesselId.Glass, VesselId.Bottle),
    val recentLogs: ImmutableList<LogUiModel> = persistentListOf(),
    val bundleWithEyeBreaks: Boolean = true,
    val eveningWindDown: Boolean = true,
) {
    val totalGoal: Milliliters get() = goal + coffeeOffset
    val fillFraction: Float get() = (logged.value.toFloat() / totalGoal.value.coerceAtLeast(1)).coerceIn(0f, 1f)
}

public sealed interface HydrationIntent {
    public data class TapVessel(val id: VesselId) : HydrationIntent
    public data object LogCoffee : HydrationIntent
    public data class SetBundling(val enabled: Boolean) : HydrationIntent
    public data class SetEveningWindDown(val enabled: Boolean) : HydrationIntent
    public data class Undo(val logId: LogId) : HydrationIntent
}

public sealed interface HydrationEffect {
    public data class Splash(val amount: Milliliters) : HydrationEffect
    public data class ShowUndo(val logId: LogId, val amount: Milliliters, val isCoffee: Boolean) : HydrationEffect
    public data object ShowSaveError : HydrationEffect
}
