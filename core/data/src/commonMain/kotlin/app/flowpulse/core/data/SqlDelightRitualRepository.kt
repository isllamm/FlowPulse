package app.flowpulse.core.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import app.flowpulse.core.data.db.FlowPulseDatabase
import app.flowpulse.core.domain.model.ReliefHistory
import app.flowpulse.core.domain.model.RitualCompletion
import app.flowpulse.core.domain.model.RitualKind
import app.flowpulse.core.domain.port.ReliefHistoryReader
import app.flowpulse.core.domain.port.RitualWriter
import app.flowpulse.core.domain.port.TimeSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

internal class SqlDelightRitualRepository(
    db: FlowPulseDatabase,
    private val time: TimeSource,
    private val io: CoroutineDispatcher,
) : RitualWriter, ReliefHistoryReader {

    private val rituals = db.ritualCompletionQueries
    private val logs = db.hydrationLogQueries
    private val sessions = db.workSessionQueries

    private val processStart: Instant = time.clock.now()

    override suspend fun record(completion: RitualCompletion): Result<Unit> = withContext(io) {
        runCatching {
            rituals.insert(
                id = completion.id,
                ritual_kind = completion.kind.name,
                trigger_boundary = completion.trigger?.name,
                peak_debt_ratio = completion.peakDebt.ratio.toDouble(),
                duration_sec = completion.kind.duration.inWholeSeconds,
                completed_at_ms = completion.completedAt.toEpochMilliseconds(),
                local_day = completion.completedAt.toLocalDateTime(time.zone()).date.toString(),
            )
            Unit
        }
    }

    override fun observe(day: LocalDate): Flow<ReliefHistory> {
        val key = day.toString()
        val lastRituals = rituals.lastByKind(key).asFlow().mapToList(io)
        val lastWater = logs.lastWaterLog(key).asFlow().mapToOneOrNull(io)
        val firstLog = logs.firstLog(key).asFlow().mapToOneOrNull(io)
        val sessionRow = sessions.selectById(SqlDelightWorkSessionRepository.sessionId(day)).asFlow().mapToOneOrNull(io)
        val breaks = rituals.countDay(key).asFlow().mapToOneOrNull(io)
        return combine(lastRituals, lastWater, firstLog, sessionRow, breaks) { byKind, water, first, session, count ->
            fun last(vararg kinds: RitualKind): Instant? = byKind
                .filter { row -> kinds.any { it.name == row.ritual_kind } }
                .mapNotNull { it.last?.let(Instant::fromEpochMilliseconds) }
                .maxOrNull()
            val firstLogAt = first?.first?.let(Instant::fromEpochMilliseconds)
            val persistedStart = session?.started_at_ms?.let(Instant::fromEpochMilliseconds)
            ReliefHistory(
                sessionStart = listOfNotNull(persistedStart, firstLogAt, processStart).min(),
                lastEyeRelief = last(RitualKind.GazeAndSip, RitualKind.Gaze202020),
                lastWaterLog = water?.last?.let(Instant::fromEpochMilliseconds),
                lastWristRelief = last(RitualKind.CarpalGlide),
                lastNeckRelief = last(RitualKind.TechNeckOpener),
                breaksToday = (count ?: 0L).toInt(),
            )
        }
    }
}
