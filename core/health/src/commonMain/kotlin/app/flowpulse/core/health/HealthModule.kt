package app.flowpulse.core.health

import app.flowpulse.core.domain.model.HydrationLog
import app.flowpulse.core.domain.port.HealthSyncGateway
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * Used until the user grants Health permission, and on platforms without a health store.
 * Same contract as the real gateways (LSP): returns success, never throws.
 */
public object NoOpHealthSyncGateway : HealthSyncGateway {
    override suspend fun writeWater(log: HydrationLog): Result<Unit> = Result.success(Unit)
}

/**
 * TODO(phase 5): HealthKitGateway (iosMain) and HealthConnectGateway (androidMain),
 * water only for MVP, idempotent by HydrationLog.id.
 */
public val healthModule: Module = module {
    single<HealthSyncGateway> { NoOpHealthSyncGateway }
}
