package app.flowpulse.core.domain.port

import app.flowpulse.core.domain.model.ReliefHistory
import app.flowpulse.core.domain.model.RitualCompletion
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate

public interface RitualWriter {
    public suspend fun record(completion: RitualCompletion): Result<Unit>
}

/** Last relief time per strain kind, built from rituals + water logs. */
public interface ReliefHistoryReader {
    public fun observe(day: LocalDate): Flow<ReliefHistory>
}
