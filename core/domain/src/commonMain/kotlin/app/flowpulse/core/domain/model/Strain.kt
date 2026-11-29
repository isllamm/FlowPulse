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

public typealias StrainSnapshot = Map<StrainKind, Debt>

public fun StrainSnapshot.debt(kind: StrainKind): Debt = this[kind] ?: Debt.None
