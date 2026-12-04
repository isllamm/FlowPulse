package app.flowpulse.core.domain.port

import app.flowpulse.core.domain.model.NudgeEvent
import app.flowpulse.core.domain.model.NudgeFeedbackCounts
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate

/** Read-only observer for local-only `nudge_event` history (ISP). */
public interface NudgeEventReader {
    public fun observeDay(day: LocalDate): Flow<List<NudgeEvent>>
    public fun observeCounts(from: LocalDate, to: LocalDate): Flow<NudgeFeedbackCounts>
}

/** Write-only recorder for `nudge_event` rows. Never throws (LSP). */
public interface NudgeEventWriter {
    public suspend fun record(event: NudgeEvent): Result<Unit>
}
