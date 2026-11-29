package app.flowpulse.core.domain.port

import app.flowpulse.core.domain.model.HydrationLog
import app.flowpulse.core.domain.model.HydrationPrefs
import app.flowpulse.core.domain.model.LogId
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate

/** Read-only. Analytics and UI can see logs but cannot change them (ISP). */
public interface HydrationReader {
    public fun observeDay(day: LocalDate): Flow<List<HydrationLog>>
    public fun observeRange(from: LocalDate, to: LocalDate): Flow<List<HydrationLog>>
}

/** Write-only. Never throws: failures come back as [Result.failure] (LSP). */
public interface HydrationWriter {
    public suspend fun insert(log: HydrationLog): Result<Unit>
    public suspend fun softDelete(id: LogId): Result<Unit>
}

public interface HydrationPrefsReader {
    public fun observe(): Flow<HydrationPrefs>
}

public interface HydrationPrefsWriter {
    public suspend fun update(transform: (HydrationPrefs) -> HydrationPrefs): Result<Unit>
}
