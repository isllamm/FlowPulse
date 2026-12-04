package app.flowpulse.core.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.flowpulse.core.data.db.FlowPulseDatabase
import app.flowpulse.core.data.db.Hydration_log
import app.flowpulse.core.domain.model.BeverageType
import app.flowpulse.core.domain.model.HydrationLog
import app.flowpulse.core.domain.model.LogId
import app.flowpulse.core.domain.model.LogSource
import app.flowpulse.core.domain.model.Milliliters
import app.flowpulse.core.domain.port.HydrationReader
import app.flowpulse.core.domain.port.HydrationWriter
import app.flowpulse.core.domain.port.TimeSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.offsetAt
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

internal class SqlDelightHydrationRepository(
    db: FlowPulseDatabase,
    private val time: TimeSource,
    private val io: CoroutineDispatcher,
) : HydrationReader, HydrationWriter {

    private val q = db.hydrationLogQueries

    override fun observeDay(day: LocalDate): Flow<List<HydrationLog>> =
        q.selectDay(day.toString(), ::toDomain).asFlow().mapToList(io)

    override fun observeRange(from: LocalDate, to: LocalDate): Flow<List<HydrationLog>> =
        q.selectRange(from.toString(), to.toString(), ::toDomain).asFlow().mapToList(io)

    override suspend fun insert(log: HydrationLog): Result<Unit> = withContext(io) {
        runCatching {
            val offsetMin = time.zone().offsetAt(log.loggedAt).totalSeconds / 60
            q.insert(
                id = log.id.value,
                volume_ml = log.amount.value.toLong(),
                beverage_type = log.beverage.name,
                goal_offset_ml = log.goalOffset.value.toLong(),
                caffeine_mg = log.caffeineMg.toLong(),
                source = log.source.name,
                logged_at_ms = log.loggedAt.toEpochMilliseconds(),
                zone_offset_min = offsetMin.toLong(),
                local_day = log.localDay.toString(),
                updated_at_ms = time.clock.now().toEpochMilliseconds(),
            )
            Unit
        }
    }

    override suspend fun softDelete(id: LogId): Result<Unit> = withContext(io) {
        runCatching { q.softDelete(updatedAt = time.clock.now().toEpochMilliseconds(), id = id.value); Unit }
    }

    override suspend fun update(
        id: LogId,
        amount: Milliliters,
        beverage: BeverageType,
        goalOffset: Milliliters,
        caffeineMg: Int,
        loggedAt: Instant,
    ): Result<Unit> = withContext(io) {
        runCatching {
            val zone = time.zone()
            val offsetMin = zone.offsetAt(loggedAt).totalSeconds / 60
            q.updateLog(
                volumeMl = amount.value.toLong(),
                beverageType = beverage.name,
                goalOffsetMl = goalOffset.value.toLong(),
                caffeineMg = caffeineMg.toLong(),
                loggedAtMs = loggedAt.toEpochMilliseconds(),
                zoneOffsetMin = offsetMin.toLong(),
                localDay = loggedAt.toLocalDateTime(zone).date.toString(),
                updatedAt = time.clock.now().toEpochMilliseconds(),
                id = id.value,
            )
            Unit
        }
    }

    @Suppress("UNUSED_PARAMETER", "LongParameterList")
    private fun toDomain(
        id: String, sessionId: String?, volumeMl: Long, beverageType: String, goalOffsetMl: Long,
        caffeineMg: Long, source: String, loggedAtMs: Long, zoneOffsetMin: Long, localDay: String,
        updatedAtMs: Long, deleted: Long, externalId: String?,
    ): HydrationLog = HydrationLog(
        id = LogId(id),
        amount = Milliliters(volumeMl.toInt()),
        beverage = enumValueOrDefault(beverageType, BeverageType.Water),
        goalOffset = Milliliters(goalOffsetMl.toInt()),
        caffeineMg = caffeineMg.toInt(),
        source = enumValueOrDefault(source, LogSource.WaterTab),
        loggedAt = Instant.fromEpochMilliseconds(loggedAtMs),
        localDay = LocalDate.parse(localDay),
    )
}

internal inline fun <reified E : Enum<E>> enumValueOrDefault(name: String, default: E): E =
    enumValues<E>().firstOrNull { it.name == name } ?: default

@Suppress("unused")
private fun Hydration_log.keepGeneratedTypeReferenced() = Unit
