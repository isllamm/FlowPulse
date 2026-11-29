package app.flowpulse.core.domain.model

import kotlin.jvm.JvmInline

/** A volume of liquid. Never negative. */
@JvmInline
public value class Milliliters(public val value: Int) : Comparable<Milliliters> {
    init {
        require(value >= 0) { "Milliliters must be >= 0, was $value" }
    }

    public operator fun plus(other: Milliliters): Milliliters = Milliliters(value + other.value)
    public operator fun minus(other: Milliliters): Milliliters = Milliliters((value - other.value).coerceAtLeast(0))
    override fun compareTo(other: Milliliters): Int = value.compareTo(other.value)

    public companion object {
        public val Zero: Milliliters = Milliliters(0)
    }
}

public val Int.ml: Milliliters get() = Milliliters(this)
