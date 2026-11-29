package app.flowpulse.core.domain.port

import app.flowpulse.core.domain.model.SignalTier
import app.flowpulse.core.domain.model.WeeklyFocusStats
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate
import kotlin.time.Instant

public interface WorkSessionWriter {
    public suspend fun ensureSession(day: LocalDate, startedAt: Instant, activeTier: SignalTier): Result<Unit>
    public suspend fun recordProgress(
        day: LocalDate,
        endedAt: Instant,
        activeTier: SignalTier,
        addFocusSeconds: Long,
        addBoundariesHit: Int,
    ): Result<Unit>
}

public interface WorkSessionReader {
    public fun observeRange(from: LocalDate, to: LocalDate): Flow<WeeklyFocusStats>
}
