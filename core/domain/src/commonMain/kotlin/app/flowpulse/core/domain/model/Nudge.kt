package app.flowpulse.core.domain.model

public enum class NudgeKind(public val ritual: RitualKind, public val offersWater: Boolean) {
    Eyes(RitualKind.Gaze202020, offersWater = false),
    Water(RitualKind.GazeAndSip, offersWater = true),
    Wrists(RitualKind.CarpalGlide, offersWater = false),
    Neck(RitualKind.TechNeckOpener, offersWater = false),
    GazeAndSip(RitualKind.GazeAndSip, offersWater = true),
}

/** A local notification to show while the app is closed. Epoch millis: easy for Swift and WorkManager. */
public data class PlannedNudge(val kind: NudgeKind, val atEpochMs: Long)
