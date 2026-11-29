package app.flowpulse.core.domain.model

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

public enum class RitualKind(
    public val duration: Duration,
    public val relieves: Set<StrainKind>,
    public val waterLogged: Milliliters,
) {
    GazeAndSip(25.seconds, setOf(StrainKind.Eyes, StrainKind.Water), Milliliters(250)),
    Gaze202020(20.seconds, setOf(StrainKind.Eyes), Milliliters.Zero),
    CarpalGlide(60.seconds, setOf(StrainKind.Wrists), Milliliters.Zero),
    TechNeckOpener(45.seconds, setOf(StrainKind.Neck), Milliliters.Zero),
}

public data class RitualCompletion(
    val id: String,
    val kind: RitualKind,
    val trigger: Boundary?,
    val peakDebt: Debt,
    val completedAt: Instant,
)

/** What the app should suggest right now. */
public sealed interface RitualSuggestion {
    public data object None : RitualSuggestion
    public data class Single(val ritual: RitualKind, val reason: StrainKind) : RitualSuggestion
    public data object GazeAndSipCombo : RitualSuggestion
}
