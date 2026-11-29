package app.flowpulse.core.domain.strain

import app.flowpulse.core.domain.model.Debt
import app.flowpulse.core.domain.model.ReliefHistory
import app.flowpulse.core.domain.model.StrainKind
import app.flowpulse.core.domain.model.StrainSettings
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * One kind of strain. Pure: no timers, no I/O.
 * Debt is calculated from timestamps, so it is correct even after the app was closed.
 */
public interface StrainDimensionStrategy {
    public val kind: StrainKind
    public fun debt(now: Instant, history: ReliefHistory, settings: StrainSettings): Debt
}

/** Debt grows linearly from the last relief (or session start) to the interval. */
public abstract class IntervalStrainStrategy : StrainDimensionStrategy {
    protected abstract fun lastRelief(history: ReliefHistory): Instant?
    protected abstract fun interval(settings: StrainSettings): Duration

    final override fun debt(now: Instant, history: ReliefHistory, settings: StrainSettings): Debt {
        val since = lastRelief(history)?.coerceAtLeast(history.sessionStart) ?: history.sessionStart
        val elapsed = (now - since).coerceAtLeast(Duration.ZERO)
        val interval = interval(settings)
        if (interval <= Duration.ZERO) return Debt.None
        return Debt.of((elapsed / interval).toFloat())
    }
}

public class EyeStrainStrategy : IntervalStrainStrategy() {
    override val kind: StrainKind = StrainKind.Eyes
    override fun lastRelief(history: ReliefHistory): Instant? = history.lastEyeRelief
    override fun interval(settings: StrainSettings): Duration = settings.eyeInterval
}

public class HydrationPacingStrategy : IntervalStrainStrategy() {
    override val kind: StrainKind = StrainKind.Water
    override fun lastRelief(history: ReliefHistory): Instant? = history.lastWaterLog
    override fun interval(settings: StrainSettings): Duration = settings.waterInterval
}

public class WristCarpalStrategy : IntervalStrainStrategy() {
    override val kind: StrainKind = StrainKind.Wrists
    override fun lastRelief(history: ReliefHistory): Instant? = history.lastWristRelief
    override fun interval(settings: StrainSettings): Duration = settings.wristInterval
}

public class NeckPostureStrategy : IntervalStrainStrategy() {
    override val kind: StrainKind = StrainKind.Neck
    override fun lastRelief(history: ReliefHistory): Instant? = history.lastNeckRelief
    override fun interval(settings: StrainSettings): Duration = settings.neckInterval
}

public fun defaultStrainStrategies(): Set<StrainDimensionStrategy> =
    setOf(EyeStrainStrategy(), HydrationPacingStrategy(), WristCarpalStrategy(), NeckPostureStrategy())
