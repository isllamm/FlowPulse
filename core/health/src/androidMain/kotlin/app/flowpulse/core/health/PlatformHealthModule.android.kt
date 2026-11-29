package app.flowpulse.core.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Volume
import app.flowpulse.core.domain.model.HydrationLog
import app.flowpulse.core.domain.model.LogId
import app.flowpulse.core.domain.port.HealthPermissionPort
import app.flowpulse.core.domain.port.HealthSyncGateway
import app.flowpulse.core.domain.port.TimeSource
import app.flowpulse.core.platform.AndroidActivityLauncher
import kotlinx.datetime.offsetAt
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module
import java.time.ZoneOffset

public actual fun platformHealthModule(): Module = module {
    single { HealthConnectGateway(androidContext(), get()) }
    single<HealthSyncGateway>(PlatformHealth) { get<HealthConnectGateway>() }
    single<HealthPermissionPort> { get<HealthConnectGateway>() }
}

/**
 * Android Health Connect water sync (MVP: water only).
 * Idempotent by [HydrationLog.id] (`clientRecordId`), so retries never create duplicates.
 */
internal class HealthConnectGateway(
    private val context: Context,
    private val time: TimeSource,
) : HealthSyncGateway, HealthPermissionPort {

    private val writePermission = HealthPermission.getWritePermission(HydrationRecord::class)

    override fun isAvailable(): Boolean =
        runCatching { HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE }
            .getOrDefault(false)

    override suspend fun hasPermission(): Boolean {
        if (!isAvailable()) return false
        return runCatching {
            writePermission in HealthConnectClient.getOrCreate(context).permissionController.getGrantedPermissions()
        }.getOrDefault(false)
    }

    override suspend fun requestPermission(): Boolean {
        if (!isAvailable()) return false
        if (hasPermission()) return true
        val granted = AndroidActivityLauncher.launch(
            PermissionController.createRequestPermissionResultContract(),
            setOf(writePermission),
        )
        return granted?.contains(writePermission) == true || hasPermission()
    }

    override suspend fun writeWater(log: HydrationLog): Result<Unit> {
        if (!hasPermission()) return Result.success(Unit)
        return runCatching {
            val startMs = log.loggedAt.toEpochMilliseconds()
            val offset = ZoneOffset.ofTotalSeconds(time.zone().offsetAt(log.loggedAt).totalSeconds)
            val record = HydrationRecord(
                startTime = java.time.Instant.ofEpochMilli(startMs),
                startZoneOffset = offset,
                endTime = java.time.Instant.ofEpochMilli(startMs + 1_000L),
                endZoneOffset = offset,
                volume = Volume.milliliters(log.amount.value.toDouble()),
                metadata = Metadata.manualEntry(
                    clientRecordId = log.id.value,
                    clientRecordVersion = startMs,
                ),
            )
            HealthConnectClient.getOrCreate(context).insertRecords(listOf(record))
            Unit
        }
    }

    override suspend fun deleteWater(id: LogId): Result<Unit> {
        if (!hasPermission()) return Result.success(Unit)
        return runCatching {
            HealthConnectClient.getOrCreate(context).deleteRecords(
                recordType = HydrationRecord::class,
                recordIdsList = emptyList(),
                clientRecordIdsList = listOf(id.value),
            )
        }
    }
}
