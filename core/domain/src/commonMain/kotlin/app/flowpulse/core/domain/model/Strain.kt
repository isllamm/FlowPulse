package app.flowpulse.core.domain.model

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

public enum class StrainKind { Eyes, Water, Wrists, Neck }

/** When each kind of strain was last relieved. `null` = not today. */
public data class ReliefHistory(
    val sessionStart: Instant,
    val lastEyeRelief: Instant? = null,
    val lastWaterLog: Instant? = null,
    val lastWristRelief: Instant? = null,
    val lastNeckRelief: Instant? = null,
    val breaksToday: Int = 0,
)

/** How long until each kind of strain is due. User-tunable. */
public data class StrainSettings(
    val eyeInterval: Duration = 20.minutes,
    val waterInterval: Duration = 45.minutes,
    val wristInterval: Duration = 50.minutes,
    val neckInterval: Duration = 40.minutes,
)

/** Preset intervals selectable in Settings -> "My day" (plan §14 Phase 8.2). */
public enum class StrainPreset(public val settings: StrainSettings) {
    Gentle(
        StrainSettings(
            eyeInterval = 30.minutes,
            neckInterval = 60.minutes,
            waterInterval = 60.minutes,
            wristInterval = 75.minutes,
        ),
    ),
    Default(
        StrainSettings(
            eyeInterval = 20.minutes,
            neckInterval = 40.minutes,
            waterInterval = 45.minutes,
            wristInterval = 50.minutes,
        ),
    ),
    Strict(
        StrainSettings(
            eyeInterval = 15.minutes,
            neckInterval = 30.minutes,
            waterInterval = 40.minutes,
            wristInterval = 40.minutes,
        ),
    ),
}

public typealias StrainSnapshot = Map<StrainKind, Debt>

public fun StrainSnapshot.debt(kind: StrainKind): Debt = this[kind] ?: Debt.None
