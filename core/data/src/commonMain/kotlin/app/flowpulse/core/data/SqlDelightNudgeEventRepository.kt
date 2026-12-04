package app.flowpulse.core.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOne
import app.flowpulse.core.data.db.FlowPulseDatabase
import app.flowpulse.core.domain.model.NudgeEvent
import app.flowpulse.core.domain.model.NudgeEventType
import app.flowpulse.core.domain.model.NudgeFeedbackCounts
import app.flowpulse.core.domain.model.NudgeKind
import app.flowpulse.core.domain.port.NudgeEventReader
import app.flowpulse.core.domain.port.NudgeEventWriter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlin.time.Instant

/** Local-only persistence for `nudge_event` rows feeding snooze, backoff, daily cap, and optional feedback counts. */
internal class SqlDelightNudgeEventRepository(
    db: FlowPulseDatabase,
    private val io: CoroutineDispatcher,
) : NudgeEventReader, NudgeEventWriter {

    private val q = db.nudgeEventQueries

    override fun observeDay(day: LocalDate): Flow<List<NudgeEvent>> =
        q.selectDay(day.toString()) { id, kind, eventType, atMs, localDay ->
            NudgeEvent(
                id = id,
                kind = enumValueOrDefault(kind, NudgeKind.Eyes),
                type = enumValueOrDefault(eventType, NudgeEventType.Shown),
                at = Instant.fromEpochMilliseconds(atMs),
                localDay = LocalDate.parse(localDay),
            )
        }.asFlow().mapToList(io)

    override fun observeCounts(from: LocalDate, to: LocalDate): Flow<NudgeFeedbackCounts> =
        q.selectCountsInRange(from.toString(), to.toString()) { shown, acted ->
            NudgeFeedbackCounts(shown = shown.toInt(), actedOn = acted.toInt())
        }.asFlow().mapToOne(io)

    override suspend fun record(event: NudgeEvent): Result<Unit> = withContext(io) {
        runCatching {
            q.insert(
                id = event.id,
                kind = event.kind.name,
                event_type = event.type.name,
                at_ms = event.at.toEpochMilliseconds(),
                local_day = event.localDay.toString(),
            )
            Unit
        }
    }
}
