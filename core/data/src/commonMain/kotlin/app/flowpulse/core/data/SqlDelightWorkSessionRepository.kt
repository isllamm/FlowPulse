package app.flowpulse.core.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.flowpulse.core.data.db.FlowPulseDatabase
import app.flowpulse.core.domain.model.SignalTier
import app.flowpulse.core.domain.model.WeeklyFocusStats
import app.flowpulse.core.domain.port.TimeSource
import app.flowpulse.core.domain.port.WorkSessionReader
import app.flowpulse.core.domain.port.WorkSessionWriter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.offsetAt
import kotlin.time.Instant

internal class SqlDelightWorkSessionRepository(
    db: FlowPulseDatabase,
    private val time: TimeSource,
    private val io: CoroutineDispatcher,
) : WorkSessionWriter, WorkSessionReader {

    private val sessions = db.workSessionQueries
    private val rituals = db.ritualCompletionQueries

    override suspend fun ensureSession(day: LocalDate, startedAt: Instant, activeTier: SignalTier): Result<Unit> =
        withContext(io) {
            runCatching {
                val offsetMin = time.zone().offsetAt(startedAt).totalSeconds / 60
                sessions.ensureSession(
                    id = sessionId(day),
                    startedAtMs = startedAt.toEpochMilliseconds(),
                    zoneOffsetMin = offsetMin.toLong(),
                    activeTier = activeTier.name,
                )
                Unit
            }
        }

    override suspend fun recordProgress(
        day: LocalDate,
        endedAt: Instant,
        activeTier: SignalTier,
        addFocusSeconds: Long,
        addBoundariesHit: Int,
    ): Result<Unit> = withContext(io) {
        runCatching {
            val offsetMin = time.zone().offsetAt(endedAt).totalSeconds / 60
            val id = sessionId(day)
            sessions.ensureSession(
                id = id,
                startedAtMs = endedAt.toEpochMilliseconds(),
                zoneOffsetMin = offsetMin.toLong(),
                activeTier = activeTier.name,
            )
            sessions.addProgress(
                endedAtMs = endedAt.toEpochMilliseconds(),
                activeTier = activeTier.name,
                addFocusSec = addFocusSeconds,
                addBoundaries = addBoundariesHit.toLong(),
                id = id,
            )
            Unit
        }
    }

    override fun observeRange(from: LocalDate, to: LocalDate): Flow<WeeklyFocusStats> {
        val days = (from.toEpochDays()..to.toEpochDays()).map { LocalDate.fromEpochDays(it) }
        val ids = days.map(::sessionId)
        val sessionRows = sessions.selectByIds(ids).asFlow().mapToList(io)
        val ritualRows = rituals.selectRange(from.toString(), to.toString()).asFlow().mapToList(io)
        return combine(sessionRows, ritualRows) { sRows, rRows ->
            WeeklyFocusStats(
                focusProtectedSeconds = sRows.sumOf { it.flow_protected_sec },
                boundariesHit = sRows.sumOf { it.boundaries_hit }.toInt(),
                ritualsCompleted = rRows.size,
                boundaryRitualsCompleted = rRows.count { !it.trigger_boundary.isNullOrBlank() },
            )
        }
    }

    internal companion object {
        fun sessionId(day: LocalDate): String = "session-$day"
    }
}
