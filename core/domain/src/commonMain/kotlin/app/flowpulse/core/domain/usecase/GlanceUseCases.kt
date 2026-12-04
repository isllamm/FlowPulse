package app.flowpulse.core.domain.usecase

import app.flowpulse.core.domain.model.AppearancePrefs
import app.flowpulse.core.domain.model.DayHydration
import app.flowpulse.core.domain.model.FlowState
import app.flowpulse.core.domain.model.GlanceFlow
import app.flowpulse.core.domain.model.GlanceSnapshot
import app.flowpulse.core.domain.model.LogSource
import app.flowpulse.core.domain.model.Milliliters
import app.flowpulse.core.domain.model.PauseOption
import app.flowpulse.core.domain.model.StrainSnapshot
import app.flowpulse.core.domain.model.VesselPreset
import app.flowpulse.core.domain.port.AppearanceReader
import app.flowpulse.core.domain.port.GlanceSurface
import app.flowpulse.core.domain.port.HydrationPrefsReader
import app.flowpulse.core.domain.port.HydrationReader
import app.flowpulse.core.domain.port.TimeSource
import app.flowpulse.core.domain.port.VesselPresetReader
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToInt
import kotlin.time.Instant

/** Everything a Lock Screen or widget surface needs, from the same flows the app screens use. */
public class ObserveGlanceSnapshotUseCase(
    private val observeToday: ObserveTodayHydrationUseCase,
    private val observeFlow: ObserveFlowStateUseCase,
    private val observeStrain: ObserveStrainUseCase,
    private val appearance: AppearanceReader,
    private val time: TimeSource,
    private val vesselPresets: VesselPresetReader? = null,
) {
    public operator fun invoke(): Flow<GlanceSnapshot> =
        combine(
            observeToday(),
            observeFlow(),
            observeStrain(),
            appearance.observe(),
            vesselPresets?.observeAll() ?: flowOf(VesselPreset.Defaults),
        ) { day, flow, strain, app, presets ->
            glanceSnapshotOf(day, flow, strain, app, time.clock.now(), time.zone(), presets)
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
 * Quick-log water button on the Lock Screen, Live Activity, widget and notification.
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

/** Soft-deletes today's latest water log from a widget/Lock Screen Undo button and syncs all surfaces. */
public class UndoLastWaterFromGlanceUseCase(
    private val reader: HydrationReader,
    private val undo: UndoWaterLogUseCase,
    private val observe: ObserveGlanceSnapshotUseCase,
    private val surfaces: Set<GlanceSurface>,
    private val time: TimeSource,
) {
    public suspend operator fun invoke(): Result<Boolean> {
        val today = time.clock.now().toLocalDateTime(time.zone()).date
        val last = reader.observeDay(today).first()
            .filter { it.countsAsWater }
            .maxByOrNull { it.loggedAt }
            ?: return Result.success(false)
        return undo(last.id).map {
            val snapshot = observe().first()
            surfaces.forEach { it.publish(snapshot) }
            true
        }
    }
}

/** Toggles 1h nudge pause vs immediate resume from a widget and pushes the updated snapshot. */
public class TogglePauseFromGlanceUseCase(
    private val prefsReader: HydrationPrefsReader,
    private val pauseNudges: PauseNudgesUseCase,
    private val observe: ObserveGlanceSnapshotUseCase,
    private val surfaces: Set<GlanceSurface>,
    private val time: TimeSource,
) {
    public suspend operator fun invoke(): Result<Boolean> {
        val prefs = prefsReader.observe().first()
        val paused = prefs.isPausedAt(time.clock.now())
        val option = if (paused) null else PauseOption.OneHour
        return pauseNudges(option).map {
            val snapshot = observe().first()
            surfaces.forEach { it.publish(snapshot) }
            option != null
        }
    }
}

internal fun glanceSnapshotOf(
    day: DayHydration,
    flow: FlowState,
    strain: StrainSnapshot,
    app: AppearancePrefs,
    now: Instant,
    zone: TimeZone,
    presets: List<VesselPreset> = VesselPreset.Defaults,
): GlanceSnapshot {
    val local = now.toLocalDateTime(zone)
    val dayHours = day.prefs.hoursFor(local.dayOfWeek)
    val isDayOff = day.prefs.isOnVacation(local.date) || dayHours == null
    val inWorkHours = !isDayOff && dayHours.contains(local.time)
    val pausedUntil = day.prefs.pausedUntilEpochMs?.takeIf { it > now.toEpochMilliseconds() }
    val worst = strain.maxByOrNull { it.value.ratio }
    val strainPercent = ((worst?.value?.ratio ?: 0f).coerceAtMost(1f) * 20).roundToInt() * 5
    val sipMl = presets.firstOrNull { it.id == VesselPreset.ID_SIP }?.amount?.value ?: 100
    val glassMl = presets.firstOrNull { it.id == VesselPreset.ID_GLASS }?.amount?.value ?: 250
    val bottleMl = presets.firstOrNull { it.id == VesselPreset.ID_BOTTLE }?.amount?.value ?: 500
    val lastWater = day.logs.filter { it.countsAsWater }.maxByOrNull { it.loggedAt }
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
        workEndEpochMs = local.date.atTime(dayHours?.end ?: day.prefs.workEnd).toInstant(zone).toEpochMilliseconds(),
        languageTag = app.language.tag,
        pausedUntilEpochMs = pausedUntil,
        pace = day.pace,
        isDayOff = isDayOff,
        sipMl = sipMl,
        glassMl = glassMl,
        bottleMl = bottleMl,
        lastWaterLogId = lastWater?.id?.value,
        lastWaterLogMl = lastWater?.amount?.value,
    )
}
