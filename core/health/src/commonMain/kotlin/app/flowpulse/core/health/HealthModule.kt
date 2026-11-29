package app.flowpulse.core.health

import app.flowpulse.core.domain.model.HydrationLog
import app.flowpulse.core.domain.model.LogId
import app.flowpulse.core.domain.model.LogSource
import app.flowpulse.core.domain.port.AppearanceReader
import app.flowpulse.core.domain.port.HealthPermissionPort
import app.flowpulse.core.domain.port.HealthSyncGateway
import kotlinx.coroutines.flow.first
import org.koin.core.module.Module
import org.koin.core.qualifier.Qualifier
import org.koin.core.qualifier.named
import org.koin.dsl.module

internal val PlatformHealth: Qualifier = named("platformHealth")

public expect fun platformHealthModule(): Module

/**
 * Used until the user grants Health permission, and on platforms without a health store.
 * Same contract as the real gateways (LSP): returns success, never throws.
 */
public object NoOpHealthSyncGateway : HealthSyncGateway {
    override suspend fun writeWater(log: HydrationLog): Result<Unit> = Result.success(Unit)
    override suspend fun deleteWater(id: LogId): Result<Unit> = Result.success(Unit)
}

public object NoOpHealthPermissions : HealthPermissionPort {
    override fun isAvailable(): Boolean = false
    override suspend fun hasPermission(): Boolean = false
    override suspend fun requestPermission(): Boolean = false
}

/**
 * Enforces MVP scope and user consent before touching Apple Health / Health Connect:
 * - Only syncs when the Settings switch (`healthSync`) is on.
 * - Water only (coffee/tea skipped; caffeine in mg comes after MVP).
 * - Never echoes records that originated from [LogSource.HealthSync].
 */
internal class PreferenceGatedHealthSyncGateway(
    private val delegate: HealthSyncGateway,
    private val appearance: AppearanceReader,
) : HealthSyncGateway {
    override suspend fun writeWater(log: HydrationLog): Result<Unit> {
        if (!log.countsAsWater || log.source == LogSource.HealthSync || log.amount.value <= 0) {
            return Result.success(Unit)
        }
        val enabled = runCatching { appearance.observe().first().healthSync }.getOrDefault(false)
        if (!enabled) return Result.success(Unit)
        return delegate.writeWater(log)
    }

    override suspend fun deleteWater(id: LogId): Result<Unit> {
        val enabled = runCatching { appearance.observe().first().healthSync }.getOrDefault(false)
        if (!enabled) return Result.success(Unit)
        return delegate.deleteWater(id)
    }
}

public val healthModule: Module = module {
    includes(platformHealthModule())
    single<HealthSyncGateway> { PreferenceGatedHealthSyncGateway(get(PlatformHealth), get()) }
}
