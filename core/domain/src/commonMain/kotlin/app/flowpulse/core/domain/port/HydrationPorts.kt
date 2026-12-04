package app.flowpulse.core.domain.port

import app.flowpulse.core.domain.model.BeverageType
import app.flowpulse.core.domain.model.HydrationLog
import app.flowpulse.core.domain.model.HydrationPrefs
import app.flowpulse.core.domain.model.LogId
import app.flowpulse.core.domain.model.Milliliters
import app.flowpulse.core.domain.model.VesselPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate
import kotlin.time.Instant

/** Read-only. Analytics and UI can see logs but cannot change them (ISP). */
public interface HydrationReader {
    public fun observeDay(day: LocalDate): Flow<List<HydrationLog>>
    public fun observeRange(from: LocalDate, to: LocalDate): Flow<List<HydrationLog>>
}

/** Write-only. Never throws: failures come back as [Result.failure] (LSP). */
public interface HydrationWriter {
    public suspend fun insert(log: HydrationLog): Result<Unit>
    public suspend fun softDelete(id: LogId): Result<Unit>
    public suspend fun update(
        id: LogId,
        amount: Milliliters,
        beverage: BeverageType,
        goalOffset: Milliliters,
        caffeineMg: Int,
        loggedAt: Instant,
    ): Result<Unit> = Result.success(Unit)
}

public interface HydrationPrefsReader {
    public fun observe(): Flow<HydrationPrefs>
}

public interface HydrationPrefsWriter {
    public suspend fun update(transform: (HydrationPrefs) -> HydrationPrefs): Result<Unit>
}

/** Read-only observer for user-editable 1-tap vessel presets (`vessel_preset` table). */
public interface VesselPresetReader {
    public fun observeAll(): Flow<List<VesselPreset>>
}

/** Write-only updater for 1-tap vessel preset sizes (`vessel_preset` table). */
public interface VesselPresetWriter {
    public suspend fun updateVolume(id: String, amount: Milliliters): Result<Unit>
}
