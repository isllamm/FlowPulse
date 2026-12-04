package app.flowpulse.core.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.flowpulse.core.data.db.FlowPulseDatabase
import app.flowpulse.core.domain.model.Milliliters
import app.flowpulse.core.domain.model.VesselPreset
import app.flowpulse.core.domain.port.VesselPresetReader
import app.flowpulse.core.domain.port.VesselPresetWriter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** Reads and writes the user-editable vessel sizes in SQLDelight (`vessel_preset` table, SSOT). */
internal class SqlDelightVesselPresetRepository(
    db: FlowPulseDatabase,
    private val io: CoroutineDispatcher,
) : VesselPresetReader, VesselPresetWriter {

    private val q = db.vesselPresetQueries

    override fun observeAll(): Flow<List<VesselPreset>> =
        q.selectAll { id, labelKey, volumeMl, sortOrder ->
            VesselPreset(
                id = id,
                labelKey = labelKey,
                amount = Milliliters(volumeMl.toInt().coerceAtLeast(1)),
                sortOrder = sortOrder.toInt(),
            )
        }.asFlow().mapToList(io).map { list -> list.ifEmpty { VesselPreset.Defaults } }

    override suspend fun updateVolume(id: String, amount: Milliliters): Result<Unit> = withContext(io) {
        runCatching {
            q.updateVolume(volumeMl = amount.value.toLong(), id = id)
            Unit
        }
    }
}
