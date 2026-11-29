package app.flowpulse.core.domain.port

import app.flowpulse.core.domain.model.GlanceSnapshot
import app.flowpulse.core.domain.model.HydrationLog
import app.flowpulse.core.domain.model.PlannedNudge
import app.flowpulse.core.domain.model.SignalTier
import app.flowpulse.core.domain.model.WorkstationSignal
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.TimeZone
import kotlin.time.Clock

/** OCP: add a connector by adding a new implementation to the Set<FlowSignalSource>. */
public interface FlowSignalSource {
    public val tier: SignalTier
    public fun signals(): Flow<WorkstationSignal>
}

/** Lets the app (and debug tools) send signals, e.g. "break taken". */
public fun interface SignalSink {
    public suspend fun send(signal: WorkstationSignal)
}

public interface HapticsPort {
    public fun light()
    public fun success()
}

public interface ChimePort {
    public fun droplet()
    public fun boundaryOpen()
    public fun ritualDone()
}

/** LSP: NoOp version behaves the same from the caller's view. */
public interface HealthSyncGateway {
    public suspend fun writeWater(log: HydrationLog): Result<Unit>
}

public fun interface IdGenerator {
    public fun newId(): String
}

/** Time sources are injected so tests can control them. */
public interface TimeSource {
    public val clock: Clock
    public fun zone(): TimeZone

    public companion object {
        public val System: TimeSource = object : TimeSource {
            override val clock: Clock = Clock.System
            override fun zone(): TimeZone = TimeZone.currentSystemDefault()
        }
    }
}

/**
 * A place outside the app that shows a [GlanceSnapshot]: iOS Live Activity + widgets,
 * Android Glance widget, Android Lock Screen notification. OCP: add a surface, not an if.
 * Non-suspend so Swift can implement it directly. Implementations must never throw.
 */
public interface GlanceSurface {
    public fun publish(snapshot: GlanceSnapshot)
}

/**
 * Schedules local notifications (iOS UNUserNotificationCenter, Android WorkManager).
 * `replaceAll` cancels every pending nudge and schedules the new list. Never throws.
 */
public interface NudgeScheduler {
    /** [languageTag] "ar" / "en": the language for notification text. */
    public fun replaceAll(nudges: List<PlannedNudge>, languageTag: String)
}
