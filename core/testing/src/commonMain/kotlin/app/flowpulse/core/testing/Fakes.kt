package app.flowpulse.core.testing

import app.flowpulse.core.domain.model.AppearancePrefs
import app.flowpulse.core.domain.model.HydrationLog
import app.flowpulse.core.domain.model.HydrationPrefs
import app.flowpulse.core.domain.model.LogId
import app.flowpulse.core.domain.model.ReliefHistory
import app.flowpulse.core.domain.model.RitualCompletion
import app.flowpulse.core.domain.model.SignalTier
import app.flowpulse.core.domain.model.WorkstationSignal
import app.flowpulse.core.domain.port.AppearanceReader
import app.flowpulse.core.domain.port.AppearanceWriter
import app.flowpulse.core.domain.port.ChimePort
import app.flowpulse.core.domain.port.FlowSignalSource
import app.flowpulse.core.domain.port.HapticsPort
import app.flowpulse.core.domain.port.HealthSyncGateway
import app.flowpulse.core.domain.port.HydrationPrefsReader
import app.flowpulse.core.domain.port.HydrationPrefsWriter
import app.flowpulse.core.domain.port.HydrationReader
import app.flowpulse.core.domain.port.HydrationWriter
import app.flowpulse.core.domain.port.IdGenerator
import app.flowpulse.core.domain.port.ReliefHistoryReader
import app.flowpulse.core.domain.port.RitualWriter
import app.flowpulse.core.domain.port.SignalSink
import app.flowpulse.core.domain.port.TimeSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant

/** Controllable time. Starts Tuesday 2026-12-01 14:20 UTC unless told otherwise. */
class FakeTimeSource(
    start: LocalDateTime = LocalDateTime(2026, 12, 1, 14, 20),
    private val zone: TimeZone = TimeZone.UTC,
) : TimeSource {
    var now: Instant = start.toInstant(zone)
    override val clock: Clock = object : Clock { override fun now(): Instant = this@FakeTimeSource.now }
    override fun zone(): TimeZone = zone
    fun advance(by: Duration) { now += by }
}

class SequentialIds(private val prefix: String = "id") : IdGenerator {
    private var n = 0
    override fun newId(): String = "$prefix-${++n}"
}

/** In-memory hydration store that behaves like the DB (soft delete, reactive). */
class FakeHydrationRepository : HydrationReader, HydrationWriter {
    private val logs = MutableStateFlow<List<HydrationLog>>(emptyList())
    private val deleted = MutableStateFlow<Set<LogId>>(emptySet())
    var failWrites: Boolean = false

    val all: List<HydrationLog> get() = logs.value.filterNot { it.id in deleted.value }

    private val visible = combine(logs, deleted) { l, d -> l.filterNot { it.id in d } }

    override fun observeDay(day: LocalDate): Flow<List<HydrationLog>> =
        visible.map { l -> l.filter { it.localDay == day } }

    override fun observeRange(from: LocalDate, to: LocalDate): Flow<List<HydrationLog>> =
        visible.map { l -> l.filter { it.localDay in from..to } }

    override suspend fun insert(log: HydrationLog): Result<Unit> =
        if (failWrites) Result.failure(IllegalStateException("disk full"))
        else { if (logs.value.none { it.id == log.id }) logs.value += log; Result.success(Unit) }

    override suspend fun softDelete(id: LogId): Result<Unit> {
        deleted.value += id
        return Result.success(Unit)
    }

    override suspend fun update(
        id: LogId,
        amount: app.flowpulse.core.domain.model.Milliliters,
        beverage: app.flowpulse.core.domain.model.BeverageType,
        goalOffset: app.flowpulse.core.domain.model.Milliliters,
        caffeineMg: Int,
        loggedAt: Instant,
    ): Result<Unit> {
        if (failWrites) return Result.failure(IllegalStateException("disk full"))
        logs.value = logs.value.map { log ->
            if (log.id == id) log.copy(
                amount = amount,
                beverage = beverage,
                goalOffset = goalOffset,
                caffeineMg = caffeineMg,
                loggedAt = loggedAt,
            ) else log
        }
        return Result.success(Unit)
    }
}

class FakeVesselPresets(
    initial: List<app.flowpulse.core.domain.model.VesselPreset> = app.flowpulse.core.domain.model.VesselPreset.Defaults,
) : app.flowpulse.core.domain.port.VesselPresetReader, app.flowpulse.core.domain.port.VesselPresetWriter {
    val state = MutableStateFlow(initial)
    override fun observeAll(): Flow<List<app.flowpulse.core.domain.model.VesselPreset>> = state
    override suspend fun updateVolume(id: String, amount: app.flowpulse.core.domain.model.Milliliters): Result<Unit> {
        state.value = state.value.map { if (it.id == id) it.copy(amount = amount) else it }
        return Result.success(Unit)
    }
}

class FakeHydrationPrefs(initial: HydrationPrefs = HydrationPrefs()) : HydrationPrefsReader, HydrationPrefsWriter {
    val state = MutableStateFlow(initial)
    override fun observe(): Flow<HydrationPrefs> = state
    override suspend fun update(transform: (HydrationPrefs) -> HydrationPrefs): Result<Unit> {
        state.value = transform(state.value); return Result.success(Unit)
    }
}

class FakeAppearance(initial: AppearancePrefs = AppearancePrefs()) : AppearanceReader, AppearanceWriter {
    val state = MutableStateFlow(initial)
    override fun observe(): Flow<AppearancePrefs> = state
    override suspend fun update(transform: (AppearancePrefs) -> AppearancePrefs): Result<Unit> {
        state.value = transform(state.value); return Result.success(Unit)
    }
}

class FakeRitualRepository : RitualWriter, ReliefHistoryReader {
    val completions = mutableListOf<RitualCompletion>()
    val history = MutableStateFlow<ReliefHistory?>(null)
    override suspend fun record(completion: RitualCompletion): Result<Unit> {
        completions += completion; return Result.success(Unit)
    }
    override fun observe(day: LocalDate): Flow<ReliefHistory> =
        history.map { it ?: error("Set FakeRitualRepository.history first") }
}

/** A connector you can drive from tests. Also works as the in-app signal sink. */
class FakeSignalSource(override val tier: SignalTier = SignalTier.Manual) : FlowSignalSource, SignalSink {
    private val flow = MutableSharedFlow<WorkstationSignal>(extraBufferCapacity = 16)
    val sent = mutableListOf<WorkstationSignal>()
    override fun signals(): Flow<WorkstationSignal> = flow
    override suspend fun send(signal: WorkstationSignal) { sent += signal; flow.emit(signal) }
}

class RecordingFeedback : HapticsPort, ChimePort {
    val events = mutableListOf<String>()
    override fun light() { events += "haptic.light" }
    override fun success() { events += "haptic.success" }
    override fun droplet() { events += "chime.droplet" }
    override fun boundaryOpen() { events += "chime.boundary" }
    override fun ritualDone() { events += "chime.done" }
}

class FakeHealthGateway : HealthSyncGateway {
    val written = mutableListOf<HydrationLog>()
    val deleted = mutableListOf<LogId>()
    override suspend fun writeWater(log: HydrationLog): Result<Unit> {
        written.removeAll { it.id == log.id }
        written += log
        return Result.success(Unit)
    }
    override suspend fun deleteWater(id: LogId): Result<Unit> {
        deleted += id
        written.removeAll { it.id == id }
        return Result.success(Unit)
    }
}

class FakeHealthPermissions(
    var available: Boolean = true,
    var granted: Boolean = false,
    var grantOnRequest: Boolean = true,
) : app.flowpulse.core.domain.port.HealthPermissionPort {
    var requestCalls: Int = 0
    override fun isAvailable(): Boolean = available
    override suspend fun hasPermission(): Boolean = granted
    override suspend fun requestPermission(): Boolean {
        requestCalls++
        if (grantOnRequest) granted = true
        return granted
    }
}

class FakeCalendarEvents(
    var granted: Boolean = true,
    var grantOnRequest: Boolean = true,
    var meetings: List<app.flowpulse.core.domain.model.CalendarMeeting> = emptyList(),
) : app.flowpulse.core.domain.port.CalendarEventsPort {
    var requestCalls: Int = 0
    override fun hasPermission(): Boolean = granted
    override suspend fun requestPermission(): Boolean {
        requestCalls++
        if (grantOnRequest) granted = true
        return granted
    }
    override suspend fun busyMeetings(from: Instant, to: Instant): List<app.flowpulse.core.domain.model.CalendarMeeting> =
        if (!granted) emptyList() else meetings.filter { it.end > from && it.start < to }
}

class FakeNotificationPermissions(
    var granted: Boolean = true,
    var grantOnRequest: Boolean = true,
) : app.flowpulse.core.domain.port.NotificationPermissionPort {
    var requestCalls: Int = 0
    override suspend fun hasPermission(): Boolean = granted
    override suspend fun requestPermission(): Boolean {
        requestCalls++
        if (grantOnRequest) granted = true
        return granted
    }
}

class FakeLanDiscovery(
    initial: List<app.flowpulse.core.domain.model.DiscoveredLanPeer> = emptyList(),
) : app.flowpulse.core.domain.port.LanDiscoveryPort {
    val peers = MutableStateFlow(initial)
    override fun observePeers(): Flow<List<app.flowpulse.core.domain.model.DiscoveredLanPeer>> = peers
}

class FakeConnectorGateway(
    initial: app.flowpulse.core.domain.model.ConnectorStatus = app.flowpulse.core.domain.model.ConnectorStatus.Disconnected,
) : app.flowpulse.core.domain.port.ConnectorGateway {
    val state = MutableStateFlow(initial)
    var lastStartedRelay: String? = null
    var lastPairedLanPeer: app.flowpulse.core.domain.model.DiscoveredLanPeer? = null
    var unpairCalls: Int = 0
    override fun observeStatus(): Flow<app.flowpulse.core.domain.model.ConnectorStatus> = state
    override suspend fun startPairing(relayUrl: String): Result<Unit> {
        lastStartedRelay = relayUrl
        return Result.success(Unit)
    }
    override suspend fun pairLanPeer(peer: app.flowpulse.core.domain.model.DiscoveredLanPeer): Result<Unit> {
        lastPairedLanPeer = peer
        return Result.success(Unit)
    }
    override suspend fun unpair(): Result<Unit> {
        unpairCalls++
        state.value = app.flowpulse.core.domain.model.ConnectorStatus.Disconnected
        return Result.success(Unit)
    }
    override suspend fun ingestPushPayload(id: String, nonceB64: String, ciphertextB64: String): Result<Boolean> =
        Result.success(true)
}

class FakeWorkSessionRepository(
    initial: app.flowpulse.core.domain.model.WeeklyFocusStats = app.flowpulse.core.domain.model.WeeklyFocusStats(),
) : app.flowpulse.core.domain.port.WorkSessionReader, app.flowpulse.core.domain.port.WorkSessionWriter {
    val stats = MutableStateFlow(initial)
    override fun observeRange(from: LocalDate, to: LocalDate): Flow<app.flowpulse.core.domain.model.WeeklyFocusStats> = stats
    override suspend fun ensureSession(day: LocalDate, startedAt: Instant, activeTier: SignalTier): Result<Unit> =
        Result.success(Unit)
    override suspend fun recordProgress(
        day: LocalDate,
        endedAt: Instant,
        activeTier: SignalTier,
        addFocusSeconds: Long,
        addBoundariesHit: Int,
    ): Result<Unit> {
        stats.value = stats.value.copy(
            focusProtectedSeconds = stats.value.focusProtectedSeconds + addFocusSeconds,
            boundariesHit = stats.value.boundariesHit + addBoundariesHit,
        )
        return Result.success(Unit)
    }
}

class RecordingGlanceSurface : app.flowpulse.core.domain.port.GlanceSurface {
    val published = mutableListOf<app.flowpulse.core.domain.model.GlanceSnapshot>()
    override fun publish(snapshot: app.flowpulse.core.domain.model.GlanceSnapshot) { published += snapshot }
}

class RecordingNudgeScheduler : app.flowpulse.core.domain.port.NudgeScheduler {
    val calls = mutableListOf<List<app.flowpulse.core.domain.model.PlannedNudge>>()
    val languages = mutableListOf<String>()
    override fun replaceAll(nudges: List<app.flowpulse.core.domain.model.PlannedNudge>, languageTag: String) { calls += nudges; languages += languageTag }
}

class FakeNudgeEventRepository :
    app.flowpulse.core.domain.port.NudgeEventReader,
    app.flowpulse.core.domain.port.NudgeEventWriter {
    val events = MutableStateFlow<List<app.flowpulse.core.domain.model.NudgeEvent>>(emptyList())

    override fun observeDay(day: LocalDate): Flow<List<app.flowpulse.core.domain.model.NudgeEvent>> =
        events.map { list -> list.filter { it.localDay == day } }

    override fun observeCounts(from: LocalDate, to: LocalDate): Flow<app.flowpulse.core.domain.model.NudgeFeedbackCounts> =
        events.map { list ->
            val window = list.filter { it.localDay in from..to }
            app.flowpulse.core.domain.model.NudgeFeedbackCounts(
                shown = window.count { it.type == app.flowpulse.core.domain.model.NudgeEventType.Shown },
                actedOn = window.count { it.type == app.flowpulse.core.domain.model.NudgeEventType.Opened },
            )
        }

    override suspend fun record(event: app.flowpulse.core.domain.model.NudgeEvent): Result<Unit> {
        events.value += event
        return Result.success(Unit)
    }
}
