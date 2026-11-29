package app.flowpulse.core.domain.model

import kotlin.jvm.JvmInline

/**
 * How much rest a body part needs. 0 = rested, 1 = due now. Capped at [MAX].
 */
@JvmInline
public value class Debt private constructor(public val ratio: Float) : Comparable<Debt> {
    public val isDue: Boolean get() = ratio >= DUE
    public val isSoon: Boolean get() = ratio >= SOON && !isDue

    override fun compareTo(other: Debt): Int = ratio.compareTo(other.ratio)

    public companion object {
        public const val MAX: Float = 1.5f
        public const val DUE: Float = 1f
        public const val SOON: Float = 0.75f
        public const val COMBO_THRESHOLD: Float = 0.85f
        public val None: Debt = Debt(0f)

        public fun of(ratio: Float): Debt = Debt(if (ratio.isNaN()) 0f else ratio.coerceIn(0f, MAX))
    }
}
