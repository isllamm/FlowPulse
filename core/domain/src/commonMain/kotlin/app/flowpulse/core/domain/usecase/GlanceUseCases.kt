package app.flowpulse.core.domain.usecase

import app.flowpulse.core.domain.model.AppearancePrefs
import app.flowpulse.core.domain.model.DayHydration
import app.flowpulse.core.domain.model.FlowState
import app.flowpulse.core.domain.model.GlanceFlow
import app.flowpulse.core.domain.model.GlanceSnapshot
import app.flowpulse.core.domain.model.LogSource
import app.flowpulse.core.domain.model.Milliliters
import app.flowpulse.core.domain.model.StrainSnapshot
import app.flowpulse.core.domain.port.AppearanceReader
import app.flowpulse.core.domain.port.GlanceSurface
import app.flowpulse.core.domain.port.TimeSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToInt
import kotlin.time.Instant

/** Everything a Lock Screen surface needs, from the same flows the app screens use. */
public class ObserveGlanceSnapshotUseCase(
    private val observeToday: ObserveTodayHydrationUseCase,
    private val observeFlow: ObserveFlowStateUseCase,
    private val observeStrain: ObserveStrainUseCase,
    private val appearance: AppearanceReader,
    private val time: TimeSource,
) {
    public operator fun invoke(): Flow<GlanceSnapshot> =
        combine(observeToday(), observeFlow(), observeStrain(), appearance.observe()) { day, flow, strain, app ->
            glanceSnapshotOf(day, flow, strain, app, time.clock.now(), time.zone())
        }.distinctUntilChanged()
}

/** Keeps every surface in sync. Collect it in an app-wide scope. */
public class SyncGlanceSurfacesUseCase(
    private val observe: ObserveGlanceSnapshotUseCase,
    private val surfaces: Set<GlanceSurface>,
) {
    public operator fun invoke(): Flow<GlanceSnapshot> =
        observe().onEach { snapshot -> surfaces.forEach { it.publish(snapshot) } }
}

/**
 * The "+250 ml" button on the Lock Screen, Live Activity, widget and notification.
 * Logs, then pushes a fresh snapshot right away (the app UI may not be running).
 */
public class LogWaterFromGlanceUseCase(
    private val logWater: LogWaterUseCase,
    private val observe: ObserveGlanceSnapshotUseCase,
    private val surfaces: Set<GlanceSurface>,
) {
    public suspend operator fun invoke(amount: Milliliters, source: LogSource): Result<Unit> =
        logWater(amount, source).map {
            val snapshot = observe().first()
            surfaces.forEach { it.publish(snapshot) }
        }
}

internal fun glanceSnapshotOf(
    day: DayHydration,
    flow: FlowState,
    strain: StrainSnapshot,
    app: AppearancePrefs,
    now: Instant,
    zone: TimeZone,
): GlanceSnapshot {
    val local = now.toLocalDateTime(zone)
    val inWorkHours = local.time >= day.prefs.workStart && local.time < day.prefs.workEnd
    val worst = strain.maxByOrNull { it.value.ratio }
    val strainPercent = ((worst?.value?.ratio ?: 0f).coerceAtMost(1f) * 20).roundToInt() * 5
    return GlanceSnapshot(
        waterMl = day.water.value,
        goalMl = day.totalGoal.value,
        flow = when (flow) {
            FlowState.Focus -> GlanceFlow.Focus
            FlowState.Meeting -> GlanceFlow.Meeting
            is FlowState.BoundaryOpen -> GlanceFlow.BreakOpen
        },
        strainPercent = strainPercent,
        dueKind = worst?.takeIf { it.value.isDue }?.key,
        showOnLockScreen = app.lockScreenGlance && app.onboardingDone && inWorkHours,
        workEndEpochMs = local.date.atTime(day.prefs.workEnd).toInstant(zone).toEpochMilliseconds(),
        languageTag = app.language.tag,
    )
}
